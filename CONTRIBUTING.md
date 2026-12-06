# Contributing

Thanks for helping. This repository is Twilight, a home screen for Android TV in `launcher/`, on top of a
fork of [cleanyourtv](https://github.com/Gathin23/cleanyourtv) and its per-TV lists, tools and prompt.

Working with a coding agent? Point it at [`AGENTS.md`](AGENTS.md): the same rules, written for agents.

## Where does my idea go?

| Your idea | Where it goes |
|---|---|
| A change to Twilight, a fix, docs, a tool fix | A pull request here (sections 2 and 3 below) |
| A new or corrected TV list | Best sent upstream to [cleanyourtv](https://github.com/Gathin23/cleanyourtv) first: lists reach this fork by merge (section 1) |
| A report that Twilight runs, or does not run, on your TV | An issue here, with the model, the board, the Android version and what worked |

## 1. Add your TV model

Every brand ships different bloat. A list is best sent to cleanyourtv first, so everyone who uses
those lists gets it; it reaches this fork with the next merge. The same steps for a coding agent are in
[`docs/workflows/tv-list.md`](docs/workflows/tv-list.md).

1. Create `examples/<brand>-<model>/debloat.txt`. Copy the format from
   `examples/xiaomi-mi-tv-4a/debloat.txt`: one package per line, grouped with a comment that says
   what the group is, and a trailing comment on anything non-obvious ("re-enable for firmware
   updates", "needed for HDMI-CEC", etc.).
2. Put the exact model name, Android version and firmware build in the header so people can tell
   whether it matches theirs. `tools/tv.py --probe` prints all three.
3. Only list packages you have actually disabled and lived with for a few days. Restart the TV once with
   the list applied and write in the header what held: the packages still disabled, Home still working,
   and Wi-Fi back on its own. Note anything that broke and what you re-enabled.
4. Add `examples/<brand>-<model>/tv.json`, the row the TV tables show for your list. Copy
   `examples/xiaomi-mi-tv-4a/tv.json`: `tv`, `os`, `brand` and `notes`. `readme_os` is optional and best left out: `tools/gen_tables.py`
   still accepts it, for a translated README's table this fork no longer has. Change nothing outside your folder:
   the TV table in `examples/README.md` is generated from every folder's `tv.json`.
5. If your TV's Live TV app or stock launcher has a different package name, say so in the header. If an
   active line sends the stock launcher, the header also says what comes first: the new launcher installed
   and set as Home, then the list. `tools/disable.sh` keeps the package the TV answers Home with
   while nothing else can take Home, so a list applied in the other order leaves that line enabled.
   Where a script needs the stock launcher, `tools/restore.sh` takes it as its second argument
   (`tools/restore.sh <list> <package>`) and `launcher/build-and-install.sh` takes it in the
   environment, as `STOCK_LAUNCHER=<package>` (`none` keeps it enabled). Twilight shows your Live TV app in
   its inputs row from `live_tv_package` in the TV's `config.json`.

Never list packages to *uninstall*. Everything in this repo disables with `pm disable-user`, which
is reversible from the TV's own settings if the tools are gone.

Android's own packages are not bloat either. Never list the permission controller, the package
installer, ext services or ext shared, module metadata, a `com.google.android.overlay.modules*`
overlay, systemui, shell, phone, settings, tv.settings, `android`, or a `com.android.providers.*`
package other than calendar, contacts, user dictionary and blocked numbers. A TV that loses one of
them may never boot again ([#884](https://github.com/Gathin23/cleanyourtv/issues/884), and
[what to do if it already happened](docs/TROUBLESHOOTING.md#working-on-the-tv)), so
`tools/disable.sh`, `disable.ps1` and `check.py --fix` refuse such a list outright, with no switch to
override it.

## 2. Improve Twilight

Twilight lives in `launcher/`, application id `dev.sakwala.twilight`, `minSdk` 26. In every change:

- Kotlin and Android Views only. No Compose, no dependency-injection framework, no database, no Google
  Play Services, no image-loading library.
- New dependencies need the owner's agreement: open an issue before the pull request.
- Every screen works with a TV remote. Keep D-pad navigation deterministic and test Up, Down, Left and
  Right from every edge.
- A change to a screen's start-up path is proven by a start on an emulator (an Android TV emulator is
  enough). Say so in the pull request.
- Anything that depends on a specific TV goes in that TV's per-TV options (`examples/<tv>/config.json`,
  built in with `TV_CONFIG`), not in code.
- On a real TV, remote key injection plus a screenshot is the easiest check:
  `tools/tv.py --screenshot shots/after.png DPAD_DOWN` presses the key, waits a second
  (`--wait` changes that), captures on the TV and pulls the PNG, creating the folder if it is missing.
  Include a screenshot in your pull request for any visual change.

Build and install with `TV_HOST=<tv ip> launcher/build-and-install.sh` (see the README for what it needs).

To build the APK without a TV, run `./gradlew --no-daemon assembleRelease` from `launcher/`. CI runs
`./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease` there. The APK lands in
`launcher/app/build/outputs/apk/release/app-release.apk`, and CI fails a release APK of 589,824 bytes
(576 KB) or more: Twilight is meant for TVs with 1 GB of memory.

Two things stop a hand build. The JDK has to be a full JDK 17 or newer: a JRE answers `java -version` as a
17 but has no `jlink`, which the Android Gradle plugin needs. And Gradle has to find the Android SDK, with
`platforms;android-36` installed, the platform `launcher/app/build.gradle.kts` compiles against: set
`ANDROID_HOME`, or write `sdk.dir` into `launcher/local.properties`. Without either it stops with
`SDK location not found`. `launcher/build-and-install.sh` writes that file for you, and `.gitignore` keeps it
out of the tree.

## 3. Improve the prompt and tools

`PROMPT.md` is what most people will actually use. If your assistant got stuck somewhere, the fix
usually belongs in the prompt as one extra sentence, not in a script. Keep it brand-neutral; put
brand-specific knowledge in `examples/`. Tool fixes that are not about Twilight are best sent to
cleanyourtv too.

## Pull requests

- One topic per PR. Small is fine.
- Say which TV or emulator you tested on.
- No prebuilt APKs or binaries in the repo. People build from source.
- [docs/DOS-AND-DONTS.md](docs/DOS-AND-DONTS.md) lists the reasons pull requests most often came back for changes.
- Be kind in reviews.

By contributing you agree your work is released under the repo's MIT licence.
