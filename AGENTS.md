# AGENTS.md

Instructions for coding agents (Claude Code, Codex, Gemini CLI, Cursor, Copilot, DeepSeek Harness and
others) working in this repository. People should start with [README.md](README.md) and
[CONTRIBUTING.md](CONTRIBUTING.md); this file repeats their rules in the form an agent needs, and links
to them for the detail.

This repository is Twilight, a home screen for Android TV in `launcher/`, on top of a fork of
[cleanyourtv](https://github.com/Gathin23/cleanyourtv): its per-TV lists in `examples/`, its tools in
`tools/` and its prompt in `PROMPT.md`.

## First: which job are you doing?

| You were asked to | Do this |
|---|---|
| Clean up a TV: debloat it, install Twilight | Read [PROMPT.md](PROMPT.md) and follow it exactly, on the real TV. Use the tools in `tools/` and the launcher in `launcher/` rather than writing new ones; a TV's options go in its `examples/<tv>/config.json`, built in with `TV_CONFIG`. Do not edit the repo's docs, tests or other code, and do not open issues or pull requests unless the person asks you to. |
| Change this repo: Twilight's code, a fix, docs | Skip the next section and read on from [Repo map](#repo-map). |

### Cleaning a TV: the rules that are not negotiable

[PROMPT.md](PROMPT.md) is the procedure. Its safety rules, in brief:

- **Disable, never uninstall.** `pm disable-user --user 0`, one package per shell call. No
  `pm uninstall`, no root, nothing flashed. Every step must be undone by `tools/restore.sh`.
- **Back up first.** Package list, disabled list, `getprop` and settings into `backup/` before the first
  change. `tools/disable.sh` also writes its own record in `~/.cleanyourtv/`; keep the list you applied.
- **Leave alone what the TV needs to work:** the TV app and input services behind HDMI and the tuner,
  the input/source menu, remote and Bluetooth pairing, the on-screen keyboard, Play Store and Play
  Services. When a package name says nothing, read `dumpsys package <name>`, then ask.
- **Never disable Android's core packages:** the permission controller, package installer, ext
  services/shared and module metadata (`com.android.*` and `com.google.android.*`; ext services/shared
  also as the bare `android.ext.services` and `android.ext.shared`),
  `com.google.android.overlay.modules*`, `com.android.providers.*` (calendar, contacts, user dictionary
  and blocked numbers aside), `com.android.systemui`, `com.android.shell`, `com.android.phone`,
  `com.android.settings`, `com.android.tv.settings`, `android`. Without them Android may not boot (#884);
  `tools/disable.sh`, `disable.ps1` and `check.py --fix` refuse such a list, with no override.
- **Never start a factory or test package** (`com.cvte.tv.hkcfac`, `mediatek.factorymenu.ui` and the like),
  not even to look. On some boards that flips a factory-mode flag the shell cannot undo.
- **Keep the Home guard.** The stock launcher is disabled only after the new launcher is installed and
  confirmed as Home (`dumpsys activity activities | grep mFocusedApp`). On Google TV, check
  `dumpsys wifi | grep -o 'cname=[^ ]*'` before disabling setupwraith: if it owns the saved Wi-Fi
  network, disabling it takes the TV off Wi-Fi and ADB. `tools/disable.sh` and
  `launcher/build-and-install.sh` already enforce this. Use `FORCE_HOME=1` or `FORCE_SETUPWRAITH=1` only in
  the situation the script's own message describes, and only with the person's agreement.
  - On a CVTE board (any `com.cvte.*` package), leave its stock launcher (`com.cvte.tv.launcher.*`) enabled
    unless the `examples/` folder for that exact board disables it. Make the new launcher Home with
    `cmd package set-home-activity`, reboot once, and confirm Home and ADB come back before anything else.
- **Ask before anything the family uses.** Streaming apps, the voice assistant, Chromecast, Miracast and
  the firmware updater go into one checklist question; disable only what the person does not tick.
- **Disable in small batches** and screenshot between them (`tools/tv.py --screenshot shots/01.png`).
  Live TV, HDMI and some streaming apps give empty screenshots; that is the TV, not damage.
- **Twilight has no key helper yet.** A remote whose Home button only works through an accessibility helper
  is not served: say so rather than promise it.
- **Close ADB afterwards.** Wireless debugging and Network/ADB debugging off, and USB debugging unless
  the person asks to keep it; authorisations revoked. Wireless debugging has its own port
  (`adb mdns services` lists it as `_adb-tls-connect._tcp`): check it with
  `tools/adb-closed.py <tv ip> <port>` straight after switching it off, before the reboot, as it takes
  a new port each start. Then reboot: `tools/adb-closed.py <tv ip>` must report 5555 closed, with
  Wireless debugging still off. If 5555 still answers with USB debugging kept on, switch that off too.
  Only the tool's "closed" counts. Port 5555 is plaintext.
- **Stop and say so** when the TV refuses: `pm disable-user` refused for every package, a sideload that
  fails verification, or an SDK below the launcher's `minSdk` 26. Do not retry in a loop, and do not lower
  `minSdk` or hand over an APK built elsewhere.
- **Not an Android TV?** No ADB port at all, or the set identifies as Tizen, webOS, Roku OS, VIDAA or
  SmartCast: stop, nothing here applies ([LG webOS](docs/devices/lg-webos.md) and
  [Samsung Tizen](docs/devices/samsung-tizen.md) notes say why).

The person's backups (`backup/`), screenshots (`shots/`), notes (`work/`) and the ADB key
(`tools/adbkey/`) are listed in `.gitignore` and must never be committed.

## Repo map

| Path | What it is |
|---|---|
| `PROMPT.md` | The prompt people paste into their agent. Brand-neutral; safety rules live here. |
| `README.md` | Front page: what Twilight is, its status, install, setup, the kept tools, safety and privacy. |
| `CONTRIBUTING.md` | The contributor guide for people. |
| `SECURITY.md` | Private vulnerability reporting. |
| `CODE_OF_CONDUCT.md` | Includes the rule against publishing device identifiers, Wi-Fi names and IPs. |
| `examples/` | One folder per tested TV model, from cleanyourtv: `debloat.txt`, `tv.json`, sometimes a `README.md` and a `config.json`. Indexed in `examples/README.md`. |
| `docs/` | `docs/TROUBLESHOOTING.md`, `docs/devices/` for models with notes but no tested list, and `docs/workflows/`. |
| `launcher/` | Twilight, application id `dev.sakwala.twilight`: Kotlin and Android Views, `minSdk` 26. Third-party notices in `launcher/THIRD_PARTY_NOTICES.md`, font licence in `launcher/licenses/`. |
| `tools/` | The ADB client (`tv.py`) and the scripts. Shell scripts have PowerShell twins. Each script's usage is in its first lines, and the larger ones have a guide beside them (`tools/*.md`): read it before running the script. |
| `tests/` | Python `unittest` suite: list format, the Home guard and the tools against fake TVs. |
| `.github/pull_request_template.md` | The PR checklist. Fill it in. |

## Where a change goes

| The change | Where it goes |
|---|---|
| Twilight's code, a fix, docs, a tool fix | A pull request here |
| A new or corrected per-TV list | Best sent upstream to [cleanyourtv](https://github.com/Gathin23/cleanyourtv) first: lists reach this fork by merge. Follow [`docs/workflows/tv-list.md`](docs/workflows/tv-list.md). |
| Safety rules in `PROMPT.md`, the Home-safety logic in the scripts, protected packages, CI | Open an issue for the owner first |

## Twilight's code rules

- **Kotlin and Android Views only.** No Compose, no dependency-injection framework, no database, no Google
  Play Services, no image-loading library.
- **New dependencies need the owner's agreement**, in an issue, before the PR.
- **Every screen works with a TV remote.** D-pad and OK reach everything; check Up, Down, Left and Right
  from every edge.
- **A change to a screen's start-up path is proven by a start on an emulator** (an Android TV emulator is
  enough), and the PR says so.
- Anything that depends on a specific TV goes in that TV's per-TV options (`examples/<tv>/config.json`),
  not in code.

## Before opening a PR

| Check | Command or rule |
|---|---|
| Tests | `tools/venv/bin/python -m unittest discover -s tests -v` after `python3 -m venv tools/venv` and `tools/venv/bin/pip install -r tools/requirements.txt`. |
| Strict tables | CI sets `CLEANYOURTV_STRICT=1` on pushes to `main` only, where `tests/test_gen_tables.py` then also wants the generated TV tables up to date. |
| Twilight, as CI builds it | From `launcher/`: `./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease`. |
| APK size | The release APK stays under 589,824 B (576 KB); CI's launcher job fails a larger one. |
| One topic per PR | A TV list never rides inside a Twilight feature PR. |
| Tested on | Say which TV or emulator, Android version and firmware you tested on, in the PR template's "Tested on" line. |
| Screenshots | Every visual change has a screenshot in the PR description, not in the tree. |

## Workflows

Procedures that are only sometimes needed. Read the one that fits before you start:

- [Add or update a TV list](docs/workflows/tv-list.md)
- [Docs and troubleshooting notes](docs/workflows/docs-notes.md)
- [HDMI/AV input switching](docs/workflows/input-sources.md)
- [Measure a launcher performance change, before and after](docs/workflows/perf-ab.md)

## Hard rules

Never do these in a PR:

- **No prebuilt APKs or binaries** in the repo, not even as CI artifacts. People build from source.
- **No uninstalling.** No `pm uninstall` in a list or a script. `pm hide` or `pm block` only with the matching
  undo written in the list header.
- **No changes to the safety rules** in `PROMPT.md`, the Home guard and other safety checks in
  `tools/disable.sh`, `tools/check.py` and `launcher/build-and-install.sh`, or the list of packages the TV
  needs, without the owner.
- **Firmware updaters are better left enabled** (commented out in the list); a list that disables one says
  why in its header.
- **No secrets or identifiers** in commits, lists or screenshots: no IP addresses, Wi-Fi names, account emails,
  serial numbers, Android IDs, MAC addresses or ADB keys. Use `<tv ip>` or `192.168.1.50` in docs.
- **No root, no getting around app-store protection, no private builds** others cannot reproduce from this repo.
- **Blur or crop** Wi-Fi names, people's names and cities before a screenshot goes anywhere public. No TV
  Settings screenshots that show accounts, emails or device names. From `tools/tv.py --probe`, `getprop` and
  backups, quote only the model, Android version and firmware build.
- **Security problems are reported privately**, as [SECURITY.md](SECURITY.md) describes, never in a public issue.

## Commit and PR style

- Titles are `area: what changed`, in plain words, with the issue in parentheses when there is one. The area
  is the folder or file the change is in: `launcher`, `examples`, `docs`, `tools`, `tests`, `README`.
- The body is one or two sentences on what changed and the TV it was tried on, then the template's checklist.
  `Fixes #N` or `Closes #N` when it resolves an issue.
- One topic per PR. Small is fine. Be kind in reviews.
- Contributions are released under the repo's MIT licence.
