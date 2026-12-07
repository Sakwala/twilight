<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/twilight-wordmark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/brand/twilight-logo-light.svg">
    <img alt="Twilight" src="docs/brand/twilight-logo-light.svg" width="408">
  </picture>
</h1>

<p align="center"><strong>Where the evening begins.</strong></p>

<p align="center">
  <img src="docs/screenshots/home.png" width="100%" alt="Twilight's home screen on a 1920x1080 TV in the afternoon: a large clock and the date at the top left, the weather at the top right with a sun in the sky between them, the focused app's name in large letters, dark hills across the lower part, a row of coloured app tiles in the ground with the focused one wider, and a row of input chips below">
</p>

A calm home screen for Android TV: a clock, the weather and your apps.<br>
No ads and no recommendations.<br>
It comes with tools that switch off a TV's preinstalled apps, and undo that.

<p align="center">
  <a href="docs/video/twilight-a-day.mp4"><img src="docs/screenshots/a-day.webp" width="70%" alt="The home screen over one day, midnight to midnight: the sky goes from night through a purple twilight, a golden hour and the day sky and back, the sun and the moon cross it, and the clock stays at the real time"></a><br>
  <b>A day on the screen.</b> One day from midnight to midnight, with the sky, the sun and the moon fast-forwarded; the clock shows the real time.<br>
  <a href="docs/video/twilight-a-day.mp4">Full video (MP4, 70 seconds)</a>
</p>

<table>
  <tr>
    <td width="33%"><img src="docs/screenshots/tile-menu.png" alt="The menu on an app tile over the dimmed home screen: Play, Move left, Move right, Remove from home, Close and App info"></td>
    <td width="33%"><img src="docs/screenshots/all-apps.png" alt="All apps: a grid of every installed app as a coloured tile with its name, on a near-black background"></td>
    <td width="33%"><img src="docs/screenshots/settings.png" alt="Twilight's settings panel over the home screen: Sky (Auto), Look (Vivid), Glow, Accent, Motion, Now playing, Ambient photos, Ambient screen, Ambient screen after, Location (Colombo) and TV settings"></td>
  </tr>
  <tr>
    <td>The tile menu. Close appears only on a privileged system install, not on an ordinary one.</td>
    <td>All apps, every app on the TV in one grid.</td>
    <td>The settings panel: sky, look (Deep, Bright or Vivid), colours, motion, ambient screen, location.</td>
  </tr>
</table>

The pictures are screenshots, and the day video a screen recording, from a 1920x1080 Android 14 TV running the published build, in the default Vivid look, with the place set to Colombo. A screenshot shows what Twilight draws; a TV's own picture mode usually makes it brighter still.

## Quick start

You need a computer on the same network as the TV with Python 3, a JDK 17 (with `JAVA_HOME` set)
and the Android SDK with platform 36, and USB debugging switched on at the TV
([how](#install)). From a clone of this repository:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=192.168.1.50 launcher/build-and-install.sh
```

`TV_HOST` is your TV's IP address. Accept the "Allow USB debugging?" prompt if the TV shows it. The
script builds Twilight, installs it, switches off a stock launcher it recognises, and pressing Home
then lands on Twilight; if it does not, the stock launcher is put back. The full steps, per-TV
options and how to undo it are under [Install](#install).

No JDK or Android SDK? Download the signed APK from the
[latest release](https://github.com/Sakwala/twilight/releases/latest) and install it without building
([how](#without-building)).

**Contents:** [About this fork](#about-this-fork) · [Status](#status) ·
[What Twilight shows](#what-twilight-shows) · [What it does not do yet](#what-it-does-not-do-yet) ·
[Install](#install) · [Setup after install](#setup-over-adb) · [Safety](#safety) ·
[Privacy](#privacy) · [TVs with a tested list](#tvs-with-a-tested-list) ·
[Debloating with the kept tools](#doing-it-by-hand) ([protecting Home](#how-the-scripts-protect-home),
[restoring](#restoring-your-tv), [after a firmware update](#after-a-firmware-update)) ·
[Keeping up with cleanyourtv](#keeping-up-with-cleanyourtv) · [Credits and licence](#credits-and-licence)

## About this fork

Twilight is a home screen for Android TV. Twilight is the soft light between day and night: where the evening begins. This repository
is a fork of [cleanyourtv](https://github.com/Gathin23/cleanyourtv) and stands on its work: the
per-TV lists of preinstalled apps that are safe to switch off (one folder per TV model in
[`examples/`](examples/)), the tools that apply and undo those lists over ADB with safety checks
([`tools/`](tools/)), and the prompt that lets a coding agent do the job for you
([`PROMPT.md`](PROMPT.md)). cleanyourtv's own small Java home screen, its themes and its add-ons
were removed from this fork and Twilight, in [`launcher/`](launcher/), took their place.

Translations of the old README were removed; this page is in English only for now.
The logo, icon and banner, their colours and font are in [`docs/brand/`](docs/brand/README.md).

## Status

The per-TV lists were each run on a real TV by cleanyourtv's contributors. Twilight itself is
**confirmed on one TV so far**:

| TV | Board | Android | What was checked | Who |
|---|---|---|---|---|
| Evvoli TV | HiSilicon Hi3751V560 | 14 | Runs as Home | `Sakwala` |

It has also been run on an Android TV 14 emulator. Everything else is untested. If you run Twilight
on another TV, please open an issue with the model, the board, the Android version and what
worked or did not.

## What Twilight shows

Twilight is written in Kotlin with Android Views. Application id `dev.sakwala.twilight`, Android 8
(SDK 26) and newer, about 5,500 lines of source, a release APK of about 360 KB. It draws on a fixed
1280x720 dp canvas scaled to the TV, so it looks the same on every screen.

- A large clock and the date.
- Weather for a place you pick, from Open-Meteo. On first run Twilight asks once whether to find
  your town from your internet address through ipwho.is; nothing is looked up unless you say yes
  (or choose "Guess from internet address" in settings).
- A sky that follows the sun. With Sky on Auto it goes from night through a purple twilight and a golden hour, with an orange band along the horizon, to the day sky by the sun's height, and back in the evening. A sun by day and the moon in its real phase cross one arc from the left to the right, from the real sun and moon for the chosen place. Dark hills run across the lower part, with the tiles in them. Clouds and rain follow the weather. Dusk, Night, Dawn or Dark can be chosen instead of Auto.
- One row of pinned apps, shown as coloured glyph tiles; the focused tile is a wider card.
- An inputs row: the TV's HDMI and other inputs through Android's TV Input Framework, plus the TV's
  own source picker and Live TV app where the per-TV options name them.
- All apps.
- A tile menu: Play for media apps, move, hide, remove, app info. Close appears only where Twilight is
  installed as a privileged system app.
- A settings panel.
- A "now playing" card with album art. This needs notification access (see
  [Setup after install](#setup-after-install)).
- An ambient screen, which is an Android screensaver: clock, weather, what is playing, and
  optionally the TV's photos.

### Per-TV options

Building with `TV_CONFIG=examples/<tv>/config.json` compiles that TV's options into the app. Twilight
honours `dock_apps`, `hidden_apps`, `source_panel_service`, `source_panel_action`,
`source_panel_extra` and `live_tv_package`. Other keys in those files are ignored for now.

## What it does not do yet

- There is no Windows PowerShell installer for Twilight yet. The install script runs on Linux, macOS
  and Git Bash.
- Twilight has no accessibility key helper. Remotes whose Home button only works through such a
  helper (some Xiaomi, TCL and Fire TV sets: see the notes in their `examples/` folders) are not
  served yet.
- Per-TV option keys other than the six above are ignored.
- It has been confirmed on one TV only (see [Status](#status)).

## Install

You need, on a computer on the same network as the TV:

- Python 3, for the tools in `tools/`.
- A JDK 17 and the Android SDK with platform 36, to build Twilight (`launcher/app/build.gradle.kts`
  compiles against SDK 36 with Java 17). On Linux the install script looks in `~/Android/Sdk`.
  Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK before building. Without `JAVA_HOME`,
  Gradle uses the system's default Java, and when that is a runtime without a compiler the build
  stops with `Toolchain installation '…' does not provide the required capabilities: [JAVA_COMPILER]`
  ([Troubleshooting](docs/TROUBLESHOOTING.md)).
- ADB switched on at the TV: Settings → Device Preferences → About → press OK on **Build** seven
  times → back → Developer options → **USB debugging** on. If you see a Network or ADB debugging
  toggle, turn that on too.

Then, from the root of this repository:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=192.168.1.50 TV_CONFIG=examples/<your tv>/config.json launcher/build-and-install.sh
```

`TV_HOST` is your TV's IP address. `TV_CONFIG` is optional; leave it out when your TV's folder has
no `config.json`.

What [`launcher/build-and-install.sh`](launcher/build-and-install.sh) does:

1. Checks that the TV's Android version is at least Twilight's `minSdk` (26) before building anything.
   An older TV stops there; the `INSTALL_FAILED_OLDER_SDK` entry in
   [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) says what still works on it.
2. Builds Twilight, with your TV's options when `TV_CONFIG` is set.
3. Installs it on the TV.
4. Disables the stock launcher (only one it recognises: see
   [How the scripts protect Home](#how-the-scripts-protect-home)) and makes Twilight Home.
5. If Home does not land on Twilight, it puts the stock launcher back.

It no longer installs accessibility key helpers. To undo the launcher switch when you only installed
Twilight, run the two commands the script itself runs when it rolls back: enable the stock launcher
again, then give Home back to it. `<stock launcher>` is the package on the `Stock launcher: …` line
the script printed during the install (when that line says `none`, nothing was disabled):

```bash
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/tv.py 'pm enable --user 0 <stock launcher>'
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/tv.py 'cmd package set-home-activity --user 0 $(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME <stock launcher> | tail -n 1)'
```

If you also applied a debloat list with `tools/disable.sh`, use `tools/restore.sh` as in
[Restoring your TV](#restoring-your-tv) instead. Either way Twilight stays installed until you remove it
in the TV's Settings → Apps.

### Without building

Each [release](https://github.com/Sakwala/twilight/releases) carries a signed APK
(`twilight-<version>.apk`) and its SHA-256 checksum. You then need only Python 3 and ADB switched on
at the TV, not a JDK or the Android SDK. Put the APK where the script expects a build and tell it to
skip building:

```bash
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
mkdir -p launcher/app/build/outputs/apk/release
cp ~/Downloads/twilight-0.1.0.apk launcher/app/build/outputs/apk/release/app-release.apk
SKIP_BUILD=1 TV_HOST=192.168.1.50 launcher/build-and-install.sh
```

The script installs it, switches the stock launcher off and makes Twilight Home, as above. A released
APK is built without per-TV options, so `TV_CONFIG` has no effect here; build it yourself if your TV's
folder has a `config.json`. Every release is signed with the same key (certificate SHA-256
`d3afd109e7e3e655d8d7d0f2967d15a71ba253ad2dab7ea72e4b71b79222146a`), so a newer release installs over
an older one. A Twilight you built yourself is signed with your own debug key: remove it in the TV's
Settings → Apps before installing a release, and the other way round.

### With a coding agent

| Step | What to do |
|---|---|
| **1. On the TV** | Switch on USB debugging as above. |
| **2. On your computer** | Clone this repository (`git clone https://github.com/Sakwala/twilight`), then paste [`PROMPT.md`](PROMPT.md) into a coding agent opened in that folder. |

The clone is what lets the agent use this repository's `tools/disable.sh`, which records how to undo
each change and never leaves the TV without a Home app, and `launcher/build-and-install.sh`, which
puts the stock launcher back if Home does not land on Twilight, instead of writing scripts of its own.

<a id="setup-over-adb"></a>
## Setup after install

This is the Setup over ADB that Twilight's settings panel points to. Each of these is one adb command,
run with `tools/tv.py` (for example
`TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/tv.py '<command>'`). All are optional.

On a TV whose settings have no screensaver picker, the "Ambient screen" row in Twilight's settings
reads "Off" until the `screensaver_components` command below has been run from the computer, and
nothing on the TV says so.

| Command | What it enables |
|---|---|
| `cmd notification allow_listener dev.sakwala.twilight/dev.sakwala.twilight.media.MediaListener` | Notification access, for the "now playing" card and its album art. Android 8 and 8.1 have no `allow_listener`: there, read the current list with `settings get secure enabled_notification_listeners`, then write it back with Twilight's listener added after a colon, `settings put secure enabled_notification_listeners <current value>:dev.sakwala.twilight/dev.sakwala.twilight.media.MediaListener`. When it printed `null` or nothing, leave out `<current value>:` and put only Twilight's listener. Putting only Twilight's over a non-empty list drops the other apps' notification access. |
| `appops set dev.sakwala.twilight WRITE_SETTINGS allow` | The idle time setting in Twilight's settings panel. |
| `settings put secure screensaver_components dev.sakwala.twilight/dev.sakwala.twilight.ambient.AmbientDream` | The ambient screen as the TV's screensaver. |
| `pm grant dev.sakwala.twilight android.permission.READ_MEDIA_IMAGES` | The TV's photos on the ambient screen (Android 13 and newer; below that, grant `android.permission.READ_EXTERNAL_STORAGE`). |

## Safety

Network ADB is an open door: it is plaintext on port 5555, and on some firmware any device on the
network gets a shell. Close it when you are done:

1. On the TV: Developer options → turn **USB debugging**, **Network/ADB debugging** and
   **Wireless debugging** off, whichever the TV has, and revoke the USB debugging authorisations.
2. Reboot the TV, then confirm from your computer that the port is gone:
   `python3 tools/adb-closed.py <tv ip>` must say the port is closed.

Wireless debugging has a port of its own, which has to be checked before the reboot: the full steps
are in [docs/faq.md](docs/faq.md#isnt-adb-access-a-security-hole).

<details>
<summary><b>Is this safe? Can it brick the TV?</b></summary>

Nothing is flashed, rooted or deleted; packages are disabled in the user profile, and the TV's own
Settings → Apps page can re-enable them even without the tools. If the TV no longer starts far
enough for that, a factory reset from its recovery menu is usually the way back.

More: [docs/faq.md](docs/faq.md#is-this-safe-can-it-brick-the-tv)

</details>

Twilight keeps working without debugging. This fork works only through settings the TV itself offers
its owner: it does not root the TV, flash firmware, or bypass any lock, DRM or copy protection, and
it contains no manufacturer software, firmware or APKs. You run it on a TV you own, at your own
risk, and changing a TV's software may affect its warranty or support.

## Privacy

What leaves the TV because of Twilight:

- Weather requests to Open-Meteo, for the place you picked.
- One lookup at ipwho.is to guess that place from your internet address, only if you say yes when
  Twilight asks on first run, or choose "Guess from internet address" in settings.
- Album cover fetches for the "now playing" card.

Twilight's permissions: internet (weather, album covers), network state, Wi-Fi state, read images,
kill background processes, write settings, and force-stop (only granted to a system install).

## TVs with a tested list

Brands with a debloat list under [`examples/`](examples/README.md), most lists first:

<!-- tv-brands:start: generated by tools/gen_tables.py from examples/*/tv.json; edit those, not this -->

| | | | | | |
|---|---|---|---|---|---|
| [TCL](https://cleanyour.tv/tvs?q=TCL) · 94 | [Sony](https://cleanyour.tv/tvs?q=Sony) · 53 | [Xiaomi](https://cleanyour.tv/tvs?q=Xiaomi) · 47 | [Philips](https://cleanyour.tv/tvs?q=Philips) · 27 | [Hisense](https://cleanyour.tv/tvs?q=Hisense) · 21 | [Skyworth](https://cleanyour.tv/tvs?q=Skyworth) · 20 |
| [SHARP](https://cleanyour.tv/tvs?q=SHARP) · 12 | [Amazon Fire TV](https://cleanyour.tv/tvs?q=Amazon%20Fire%20TV) · 9 | [BenQ](https://cleanyour.tv/tvs?q=BenQ) · 8 | [Haier](https://cleanyour.tv/tvs?q=Haier) · 8 | [JVC](https://cleanyour.tv/tvs?q=JVC) · 8 | [Panasonic](https://cleanyour.tv/tvs?q=Panasonic) · 8 |
| [Thomson](https://cleanyour.tv/tvs?q=Thomson) · 6 | [Toshiba](https://cleanyour.tv/tvs?q=Toshiba) · 6 | [Acer](https://cleanyour.tv/tvs?q=Acer) · 4 | [CHiQ](https://cleanyour.tv/tvs?q=CHiQ) · 4 | [Formovie](https://cleanyour.tv/tvs?q=Formovie) · 4 | [Nokia](https://cleanyour.tv/tvs?q=Nokia) · 4 |
| [NVIDIA Shield](https://cleanyour.tv/tvs?q=NVIDIA%20Shield) · 4 | [OnePlus](https://cleanyour.tv/tvs?q=OnePlus) · 4 | [Artel](https://cleanyour.tv/tvs?q=Artel) · 3 | [FFalcon](https://cleanyour.tv/tvs?q=FFalcon) · 3 | [Google](https://cleanyour.tv/tvs?q=Google) · 3 | [Grundig](https://cleanyour.tv/tvs?q=Grundig) · 3 |
| [Master-G](https://cleanyour.tv/tvs?q=Master-G) · 3 | [Motorola](https://cleanyour.tv/tvs?q=Motorola) · 3 | [Noblex](https://cleanyour.tv/tvs?q=Noblex) · 3 | [onn](https://cleanyour.tv/tvs?q=onn) · 3 | [RCA](https://cleanyour.tv/tvs?q=RCA) · 3 | [Redmi](https://cleanyour.tv/tvs?q=Redmi) · 3 |

<details>
<summary>+99 more brands and 18 projector brands</summary>

**RockTek** 3 · **Vidda** 3 · **Vu** 3 · **BTV** 2 · **Challenger** 2 · **DEXP** 2 · **EKO** 2 · **Hitachi** 2 ·
**Insignia Fire TV** 2 · **Kalley** 2 · **Kogan** 2 · **Lumio** 2 · **MECOOL** 2 · **Metz** 2 · **Next** 2 ·
**PRISM+** 2 · **Sankey** 2 · **Sber** 2 · **Síragon** 2 · **TIM** 2 · **Verizon** 2 ·
AiPro2K · AiPro4K · AIWA · AQUA · ASUS · Beko · Bell Canada · BGH · BPL · Caxium · Cecotec · Compac ·
Continental Edison · Daewoo · Dcolor · Dialog · Durabrand · DYON · Element · ENGY · Essentiel b · Formuler · Freebox ·
Glofiish · HAAM · Hikeen · Homatics · Home+ · Impex · INCLO · Indurama · Jio · Karbonn · KIVI · Kodak · Koryo · KTC ·
KUNFT · Liberton · LYNCAST · Magyar Telekom · MarQ · MediaTek · MTC · OK. · OPPO · Panavox · PEAQ · Philco · Polytron ·
PPTV · Prosonic · realme · Rockchip · Salora · SAMPO · SANYO · Seleco · Smarttech · STRONG · SunWind · Super General ·
Supersonic · TD Systems · Tele System · Tesla · TiVo · Tornado · Turbo-X · Turkcell · Tuvio · VISIO · Vision · Vityas ·
Vivensis · VSTV · Walton · X.Vision ·
Alwtniet, Anker Nebula, Aurzen, BYINTEK, Chihi, Dangbei, Epson, Gadnic, HOTACK, HY320, JMGO, Magcubic, Nonete, Portronics, Stellamore, Wanbo, WiMiUS and XGIMI projectors

</details>

<!-- tv-brands:end -->

Samsung (Tizen) and LG webOS TVs do not run Android, so neither the lists nor Twilight apply to them:
[docs/devices/samsung-tizen.md](docs/devices/samsung-tizen.md) and
[docs/devices/lg-webos.md](docs/devices/lg-webos.md) record what was tried.

The notes in `examples/` come from cleanyourtv and may mention its launcher, themes and `config.xml`,
which this fork does not have.

<a id="doing-it-by-hand"></a>
## Debloating with the kept tools

The lists and tools come from cleanyourtv unchanged in purpose. Nothing is uninstalled: every list
is applied with `pm disable-user`, so `tools/restore.sh` can undo each step.

The tools talk to network ADB on port 5555. On a TV that offers Wireless debugging instead (the
Chromecast with Google TV, the Google TV Streamer), that port refuses until the TV has been paired
once and opened with `adb tcpip 5555`: the steps are under Connecting in
[docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md#connecting).

```bash
export TV_HOST=192.168.1.50                                   # your TV's IP address
tools/venv/bin/python -I tools/tv.py --probe                 # model, Android version, firmware
tools/disable.sh examples/<your tv>/debloat.txt              # apply a debloat list
tools/restore.sh examples/<your tv>/debloat.txt              # undo it, stock launcher back
tools/venv/bin/python -I tools/check.py examples/<your tv>/debloat.txt   # what a firmware update undid
```

| Tool | What it does |
|---|---|
| [`tools/tv.py`](tools/tv.py) | The ADB client the other tools use: runs a shell command on the TV; `--probe` prints the model, Android version and firmware, `--screenshot` saves a PNG, `--reboot` restarts the TV and returns once the request is accepted. |
| [`tools/disable.sh`](tools/disable.sh), [`restore.sh`](tools/restore.sh) | Apply or undo a debloat list, the undo from the state recorded before the change. |
| [`tools/recovery.py`](tools/recovery.py) | Writes the record `disable.sh` needs to undo itself, and prints the restore batch. |
| [`tools/check.py`](tools/check.py) | Compares the TV with the list that was applied, for what a firmware update undid; `--fix` puts it back. |
| [`tools/match.py`](tools/match.py) | Reads a saved `pm list packages` and prints, for each package, how many lists in `examples/` disable it, how many keep it commented out, and their most common note. Offline, changes nothing. |
| [`tools/adb-closed.py`](tools/adb-closed.py) | Checks that the TV's network ADB port is closed once debugging is off: exits 0 when the TV refuses the connection, 1 while it is still open, 2 when nothing answered or the check itself could not run. |
| [`tools/privacy.py`](tools/privacy.py) | Lists what the TV runs for voice, ACR and telemetry, with the evidence for each name; `--write` turns it into a list for `disable.sh`. |
| [`tools/philips-api.py`](tools/philips-api.py) | Checks that a Philips TV's JointSpace control API still answers, before and after a debloat. |
| [`tools/b64push.py`](tools/b64push.py) | Fallback file transfer: sends a file to the TV as base64 chunks through plain shell commands. |
| [`tools/relay.py`](tools/relay.py) | Forwards a port on this computer to the TV's ADB port, for assistants whose sandbox cannot reach the network. |
| [`tools/bench.py`](tools/bench.py) | Measures the launcher's key latency, jank and idle cost on a TV ([perf workflow](docs/workflows/perf-ab.md)). |
| [`tools/trace.py`](tools/trace.py), [`trace_report.py`](tools/trace_report.py) | Record Perfetto traces around a launcher scenario, and report the numbers per run, median and range ([guide](tools/trace.md)). |
| [`tools/flamechart.py`](tools/flamechart.py) | Draws a before/after flame chart from those traces ([guide](tools/flamechart.md)). |
| [`tools/screendiff.py`](tools/screendiff.py) | Compares a before and an after screenshot pixel by pixel ([guide](tools/screendiff.md)). |
| [`tools/docker-build.sh`](tools/docker-build.sh) | Builds the APK in Docker, so the computer needs no JDK or Android SDK; not yet tried with Twilight's Kotlin project ([guide](tools/docker-build.md)). |
| [`tools/theme_restart.py`](tools/theme_restart.py) | Restarts Home after a theme push and checks that the accessibility helpers of cleanyourtv's launcher are bound again; Twilight has none. |

Find your TV in the table in [examples/README.md](examples/README.md), one folder per tested model.
Your own lists can live outside the repository: list paths are relative to the directory you run
from, and absolute paths work too.

### How the scripts protect Home

The scripts never leave the TV without a Home app. The install script asks the TV which launcher
owns Home and only disables one it recognises, the six in `KNOWN_STOCK_LAUNCHERS`:
`com.google.android.tvlauncher`, `com.google.android.apps.tv.launcherx`,
`com.google.android.leanbacklauncher`, Xiaomi's `com.mitv.tvhome` (PatchWall), Amlogic's
`com.droidlogic.mboxlauncher` and Zeasn's (Whale TV) `com.zeasn.launcher`. Pass `STOCK_LAUNCHER=<package>` to override, or `none` to leave it
alone.

`tools/disable.sh` applies the same rule before it disables anything:

- If the list contains the app that owns Home and no other app on the TV answers HOME, it skips that
  entry, says why, and disables the rest of the list.
- The setup wizard, the settings apps, a vendor `FallbackHome` and factory-test apps answer HOME too
  and don't count.
- On Google TV it also keeps the owner while setupwraith answers HOME and stays enabled, because
  setupwraith answers ahead of an installed launcher that is not Home yet.
- On Google's own Chromecast and on the Google TV Streamer, disabling setupwraith also costs phone casting, see [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).

Run the same list again once `launcher/build-and-install.sh` has made Twilight Home, and the skipped
entry is applied. `FORCE_HOME=1` disables it anyway.

### Restoring your TV

Keep the list you applied. One line puts the TV back the way it was:

```bash
TV_HOST=192.168.1.50 tools/restore.sh examples/<your tv>/debloat.txt                                    # Android TV
TV_HOST=192.168.1.50 tools/restore.sh examples/<your tv>/debloat.txt com.google.android.apps.tv.launcherx  # Google TV
```

Before `tools/disable.sh` changes anything it writes down what the TV looked like, in
`~/.cleanyourtv/`. Restore replays it: a package you had disabled yourself stays disabled, and Home
goes back to the component that owned it. If the TV is unreachable, its own Settings → Apps page
can re-enable packages too. [docs/restore.md](docs/restore.md) has more.

### After a firmware update

An update installs over the cleaned-up system: the listed packages come back, Home goes to the
stock launcher, and new preloads appear that no list mentions. Open ADB again, then compare the TV
with the list you applied; `--fix` puts it back:

```bash
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/check.py examples/<your tv>/debloat.txt
```

[docs/firmware-updates.md](docs/firmware-updates.md) has more.

Two more pages for the lists: [docs/privacy.md](docs/privacy.md) on the microphone and what can be
said about it, and [docs/REMOTE.md](docs/REMOTE.md) on helping someone in another home.

## Keeping up with cleanyourtv

The per-TV lists and the tools flow from cleanyourtv into this fork by merge. A new or corrected
list is best sent to [cleanyourtv](https://github.com/Gathin23/cleanyourtv) first; it reaches this
fork with the next merge. Issues and pull requests about Twilight belong here: see
[CONTRIBUTING.md](CONTRIBUTING.md), and [AGENTS.md](AGENTS.md) for coding agents.

## Credits and licence

- The lists, the tools and the prompt are the work of cleanyourtv and its contributors
  (https://github.com/Gathin23/cleanyourtv). Parts of Twilight's tile code are translated from
  cleanyourtv's launcher; see [`launcher/THIRD_PARTY_NOTICES.md`](launcher/THIRD_PARTY_NOTICES.md).
- Twilight is an independent project, not affiliated with, endorsed by or sponsored by any TV maker or
  platform. Brand and model names are used only to say which TV a list was tested on, and remain
  the trademarks of their owners.
- Licence: MIT, see [`LICENSE`](LICENSE). Twilight's code is copyright `Sakwala`; cleanyourtv's
  copyright notice stays. The Space Grotesk font is under the SIL Open Font License, see
  [`launcher/licenses/`](launcher/licenses/).
