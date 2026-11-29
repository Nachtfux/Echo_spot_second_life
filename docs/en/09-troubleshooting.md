<sub>**English** · [Deutsch](../de/09-troubleshooting.md)</sub>

# 9 · Troubleshooting and FAQ

> **Goal:** find and fix a problem quickly, by installer phase and by symptom · **Time:** 5–30 min per problem · **Installer:** `./install.sh verify`

This chapter is sorted like the installation: computer, unlock, LineageOS, Android setup, apps, voice
assistant, voice commands, clock. Each problem has a heading you can link to. At the end you find the FAQ,
how to restore a backup and how to uninstall.

| Area | Problems |
|---|---|
| [Quick checks](#quick-checks) · [Collect logs](#collect-logs) · [Verify output explained](#verify-output-explained) | start here |
| [Computer and USB](#computer-and-usb) | [doctor reports missing tools](#doctor-reports-missing-tools) · [USB hubs and cables](#usb-hubs-and-cables) · [Linux: adb or fastboot says no permissions](#linux-adb-or-fastboot-says-no-permissions) |
| [Unlock](#unlock) | [fastboot does not see the Spot](#fastboot-does-not-see-the-spot) · [The safety checks stop the unlock](#the-safety-checks-stop-the-unlock) · [Exploit timeout](#exploit-timeout) · [TWRP does not appear](#twrp-does-not-appear) |
| [Backup and LineageOS](#backup-and-lineageos) | [sha256 mismatch](#sha256-mismatch) · [TWRP is not found](#twrp-is-not-found) · [First boot loops](#first-boot-loops) |
| [Android setup](#android-setup) | [adb unauthorized](#adb-unauthorized) · [Rooted debugging is off](#rooted-debugging-is-off) · [adb over Wi-Fi lost after reboot](#adb-over-wi-fi-lost-after-reboot) · [More than one device](#more-than-one-device) |
| [Apps and login](#apps-and-login) | [Aurora install hangs](#aurora-install-hangs) · [Login problems](#login-problems) · [The app release cannot be downloaded](#the-app-release-cannot-be-downloaded) |
| [Voice assistant](#voice-assistant) | [Accessibility service turned off by Android](#accessibility-service-turned-off-by-android) · [Voice button not found](#voice-button-not-found) · [The Spot wakes up by itself](#the-spot-wakes-up-by-itself) · [Wake word not recognised](#wake-word-not-recognised) · [The Spot beeps but nothing opens](#the-spot-beeps-but-nothing-opens) · [Assistant interrupts itself](#assistant-interrupts-itself) · [Conversation does not end](#conversation-does-not-end) · [Claude answers although nobody talks to it](#claude-answers-although-nobody-talks-to-it) · ["Stop Claude" is ignored](#stop-claude-is-ignored) · [Spot Voice stopped listening](#spot-voice-stopped-listening) · [The middle button acts as the power button again](#the-middle-button-acts-as-the-power-button-again) · [Other Echo devices answer "Alexa" too](#other-echo-devices-answer-alexa-too) |
| [Voice commands](#voice-commands) | [Voice commands misunderstood](#voice-commands-misunderstood) · [Spot Voice runs as two processes](#spot-voice-runs-as-two-processes) · [Radio station not found](#radio-station-not-found) · [Spotify does not play](#spotify-does-not-play) · [Spoken answers are too quiet or missing](#spoken-answers-are-too-quiet-or-missing) |
| [Clock](#clock) | [Weather missing](#weather-missing) · [Clock not shown after wake](#clock-not-shown-after-wake) · [Now playing is not shown](#now-playing-is-not-shown) |
| [Wake-word training](#wake-word-training) · [FAQ](#faq) · [Restore from backup](#restore-from-backup) · [Uninstall and back to stock](#uninstall-and-back-to-stock) | |

## Quick checks

1. Show the settings, the finished phases and what is connected:

   ```bash
   ./install.sh status
   ```

2. Check the whole installation (needs the Spot running LineageOS and reachable over adb):

   ```bash
   ./install.sh verify
   ```

3. If a phase failed, fix the cause shown above the error and run that phase again, for example
   `./install.sh voice`. Every phase can be run again safely. `./install.sh` alone continues with the
   first phase that is not done yet.
4. Is Spot Voice listening? Open **Spot Voice** on the Spot (tap the clock, then the app). The big line on the start
   page says what is going on, for example **Listening for “Alexa”** with an orange breathing ring. If the ring is red
   or it says **Listening is off**, tap the status. **Advanced** → **Diagnostics** shows the details. When you then say
   the wake word, the light ring at the clock's rim breathes orange.

## Collect logs

Spot Voice logs with the tag `HeyClaude`, its wake-word detector with `OpenWakeWord`, and Spot Clock with `SpotClock`.

1. Watch the log live (stop with Ctrl+C):

   ```bash
   adb logcat -s HeyClaude OpenWakeWord SpotClock
   ```

2. Or record one attempt into a file: clear the log, reproduce the problem, then save it.

   ```bash
   adb logcat -c
   # now reproduce the problem on the Spot
   adb logcat -d -s HeyClaude OpenWakeWord SpotClock > spot-log.txt
   ```

These commands talk to the Spot through `adb`. If `adb devices` lists nothing, connect first with
`adb connect 192.168.x.y:5555` (the address is shown by `./install.sh status` under "Device"). If it lists the Spot
twice (over USB and over Wi-Fi), add `-s 192.168.x.y:5555` after `adb`, see [More than one device](#more-than-one-device).

Useful lines:

| Log line | Meaning |
|---|---|
| `State -> LISTENING` | Spot Voice waits for the wake word. |
| `Thresholds: wake=0.6 stop=0.5 frames=4 … wakeMode=alexa cmdWake=0.5/3` | The settings after a `SET_THRESHOLD` broadcast. `wakeMode` is the [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button), `cmdWake` the threshold and frames of the command word ("Alexa", "Hey Jarvis"). |
| `Detector ready for claude, model=hey_claude (external)` | The wake-word model is loaded. `alexa_v0.1 (fallback)` = no own model found; in mode `assistant` the wake word is then "Alexa". |
| `Wake word detected (word=alexa, score=0.83, threshold=0.5, frames=3)` | The wake word fired. `word=` names the word that fired: the command word in the modes `alexa` and `hey_jarvis`, otherwise the assistant's model. |
| `Wake word off: mic closed, waiting for the button` | Wake mode `off`: the microphone stays closed until the middle button starts a conversation. |
| `Center button -> start conversation` / `Center button -> end conversation` / `Center button held -> screen off` | The middle button (after `./install.sh button`). A start is followed by `Manual trigger`. |
| `Center button -> stop the ringing timer (ok=true)` | The middle button stopped a ringing timer (or `alarm`); no conversation starts. |
| `Command heard: '…'` | What the offline speech recognition understood after the wake word. |
| `Grammar pass: '…' -> '…' (accepted: …)` | The second recognition pass with the command words re-read a misheard command (`rejected: …` = the first reading stays). |
| `Grammar helper crashed (…) after … ms -> first pass kept` / `Grammar helper unavailable (…) -> first pass kept` | The helper process for the second pass crashed or is still loading; the command is handled with the first reading. See [Spot Voice runs as two processes](#spot-voice-runs-as-two-processes). |
| `Word without a command -> nothing to do` | Modes `alexa` and `hey_jarvis`: the word fired, but nothing was said after it (or there is no Vosk model). No tone, nothing opens. |
| `No command in '…' -> probably a false alarm, ignored` | Room talk after the wake word: ignored, no tone. |
| `'…' sounds like a command, but none matched -> not understood` | The words sounded like a command but made none: the Spot says "Sorry, I didn't catch that." |
| `Voice command '…' -> Timer(300s)` | The command that runs. |
| `Play '…' -> SPOTIFY (12 ms)` / `Artist: '…' -> '…' (0.93)` | Where "play …" goes (`RADIO`, `RADIO_OR_SPOTIFY`, `SPOTIFY`, `RADIO_RESUME`), and a corrected artist name. |
| `EVT {"t":"spotify","strategy":"S3","result":"playing","ms":…}` | How Spotify was started and whether it plays (`result` = `playing`, `timeout`, `no_button`, `disabled` …). |
| `Speech: on=true mode=assistant …` | The settings of the spoken answers after a `SET_SPEECH` broadcast. |
| `Launcher: started com.anthropic.claude (autoTap=true, a11y=true)` | The assistant app was opened. `a11y=false` = accessibility service not running. |
| `A11y: voice-mode button tapped` | The auto-tap worked. |
| `EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)` | The echo guard watches the conversation. `duplex=full` = echo cancellation on, you can talk over the assistant. `duplex=half` = half duplex. |
| `EchoGuard: Claude speaks -> mic muted` / `EchoGuard: Claude done -> mic open` | Half duplex at work. |
| `EchoGuard: parked (idle) -> mic muted` | Nobody talked to the assistant for 10 s: parked, two falling notes. `(not_addressed)` = the assistant said it was not addressed. |
| `Wake word during conversation (score=…) -> listen` | "Hey Claude" during a conversation. `-> end it` only with `wake_in_session end`. |
| `EchoGuard: wake word -> continue (unparked)` / `EchoGuard: wake word -> barge-in, mic open` | "Hey Claude" continued a parked conversation, or interrupted the assistant in half duplex. |
| `EchoGuard: late answer -> unparked` / `EchoGuard: mic unmuted by hand -> unparked` | A parked conversation continued: the assistant answered after all, or you tapped its mic button. |
| `Stop word during conversation (score=…) -> end it` | The stop-word model heard "Danke Claude" (or another stop word). |
| `EchoGuard: end conversation (stop word) -> end button` | Why a conversation ended: `stop word`, `stop phrase`, `wake word`, `no answer in 10 s`, `parked 60 s`, `30 min cap`, `timeout`. |
| `A11y: sending RESUME (…)` | The conversation is over; Spot Voice listens again. |
| `Voice commands off: no Vosk model in …` | The speech model for voice commands is missing. |
| `room light 12 lux -> level 1` (tag `SpotClock`) | The clock adapts its brightness. |

> [!WARNING]
> Logs can contain private text. `Command heard`, `Grammar pass` and `Voice command` show what you said after the wake word, and `DUMP_NODES`
> (see [Voice button not found](#voice-button-not-found)) lists texts on the screen, which can include parts of
> your chat or your account name. Read a log before you post it anywhere and remove what is private.

## Verify output explained

`./install.sh verify` prints one row per check. `✓` = ok, `✗` = failed (with a fix after `->`),
`?` = could not tell for sure (never counts as a failure), `·` = not checked (dry run). With at least one `✗`
it stops with `N check(s) failed - see the hints (->) above.` and skips the live test. A failed row looks like this:

```
==> Checks
   ✓ Spot Voice installed (ai.pocket.heyclaude)
   ✓ Spot Clock installed (ai.pocket.spotclock)
   ✓ Claude installed (com.anthropic.claude)
   ✗ Accessibility service enabled
       -> ./install.sh voice, or on the Spot: Settings > Accessibility > Spot Voice
```

| Row | What is checked | If it fails |
|---|---|---|
| Spot Voice installed (ai.pocket.heyclaude) | the package exists | `./install.sh voice` |
| Spot Clock installed (ai.pocket.spotclock) | the package exists | `./install.sh clock` |
| Claude installed (com.anthropic.claude) or ChatGPT installed (com.openai.chatgpt) | the assistant app exists | `./install.sh apps`, see [Aurora install hangs](#aurora-install-hangs) |
| Spotify installed | only if you chose Spotify | `./install.sh apps --spotify` |
| Accessibility service enabled | Spot Voice's service is in the list of enabled accessibility services, and accessibility is on | `./install.sh voice`, see [Accessibility service turned off by Android](#accessibility-service-turned-off-by-android) |
| Notification access for Spot Clock | the clock may read media sessions | `./install.sh clock`. Only needed for the now-playing face. |
| Spot Clock is the home screen | the HOME intent opens the clock | `./install.sh clock` |
| Spot Clock is the screensaver | the screensaver is the clock | `./install.sh clock` |
| Wake-word models on the Spot (hey_claude.onnx, danke_claude.onnx) | the wake model is in the app's files folder | `./install.sh voice`. Shows `?` with `No trained hey_chatgpt.onnx - the wake word is "Alexa"` when `models/` has no model for your assistant: [chapter 8](08-wakeword-training.md). |
| Vosk speech model on the Spot (vosk-de or vosk-en) | the speech model for voice commands is there | `./install.sh voice --force` |
| Echo cancellation on (you can talk over the assistant) | the audio service has loaded the echo canceller (`dumpsys media.audio_flinger` lists "Acoustic Echo Canceler") | Never fails. `?` with `Echo cancellation off - say "Hey Claude" to interrupt the assistant`: run `./install.sh voice` and answer `y` (needs Rooted debugging), see [chapter 5](05-voice-assistant.md#echo-cancellation-talking-over-the-assistant). |
| WakeWordService running | the listening service runs | `./install.sh voice`, or open Spot Voice (it then listens by itself; otherwise tap the status), see [Spot Voice stopped listening](#spot-voice-stopped-listening) |
| Middle button key layout active | `dumpsys input` shows `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl` for `mtk-kpd` | Never fails. `?` with `Middle button key layout not active (optional)` = the `button` phase has not run, or the file is gone: `./install.sh button`, see [The middle button acts as the power button again](#the-middle-button-acts-as-the-power-button-again). |
| Wake mode, for example `Wake mode alexa: Alexa → commands · Claude: middle button` | the [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button), read from the app's settings file or its `wakeMode=` log line | Never fails. `?` with `but the middle button is not set up, Claude only starts from the app`: `./install.sh button`, or `./install.sh voice --wake assistant`. `?` with `(installer settings: assistant)` = the mode was changed in the app; to keep it for later installer runs: `./install.sh voice --wake <mode>`. `Wake mode unknown`: open Spot Voice on the Spot, or set it with `./install.sh voice --wake <mode>`. |
| Claude logged in (heuristic) | the app keeps at least 10 MB of data (needs Rooted debugging) | Never fails. `?` = open the app on the Spot and look. Claude: `./install.sh open-link`. |
| Live test: voice-mode button tapped | opens voice mode as if you had said the wake word (with the key layout active: as if you had pressed the middle button), waits up to 25 s for `voice-mode button tapped` in the log | Is the assistant logged in? Is the accessibility service on? See [Voice button not found](#voice-button-not-found). |

When everything is fine, verify ends with `All checks passed.` (14 rows without Spotify, plus the live test).

## Computer and USB

### doctor reports missing tools

`./install.sh doctor` checks your computer and prints `[xx] <tool> not found` for everything that is missing.
It offers to install adb and fastboot for you (Homebrew on macOS, apt on Linux).

| Tool | Needed for | Install |
|---|---|---|
| `adb`, `fastboot` | everything that talks to the Spot | macOS: `brew install android-platform-tools` (needs [Homebrew](https://brew.sh)). Linux: `sudo apt install adb fastboot` |
| `curl`, `unzip` | downloads | `brew install curl unzip` or `sudo apt install curl unzip` |
| `python3` | reading the weather place search (JSON) | macOS: `xcode-select --install`. Linux: `sudo apt install python3` |
| `shasum` or `sha256sum` | checksums | part of macOS and of most Linux systems |
| `gtimeout` (optional) | time limits | `brew install coreutils`; without it the installer uses its own |
| `apksigner` (optional) | signature check of Aurora Store and the [Aurora fallback](#aurora-install-hangs) | Android SDK build-tools |
| `scrcpy` (optional) | shows the Spot's screen on your computer | `brew install scrcpy` |

Doctor also warns when less than about 5 GB of disk space is free (LineageOS, backup, speech model).
After installing, run `./install.sh doctor` again until it says `This computer is ready.`

### USB hubs and cables

Most connection problems are the cable or a hub.

1. Plug the cable **directly** into the computer. No USB hub, no dock, no monitor port.
2. Use a micro-USB **data** cable. Many cheap cables can only charge. If the computer does not react at all
   when you plug in the Spot, try another cable.
3. Keep the Spot's original power supply connected the whole time. The USB port does not power the Spot.
4. Run `./install.sh doctor`. It checks the tools and prints these hints too.

<p align="center">
  <img src="../images/wiring.en.svg" alt="Computer to hidden micro-USB with a data cable; the original power supply stays connected" width="800">
</p>

### Linux: adb or fastboot says no permissions

Linux is untested. If `adb devices` or `fastboot devices` shows `no permissions`, install the udev rules and
plug the Spot in again, for example:

```bash
sudo apt install android-sdk-platform-tools-common
```

## Unlock

### fastboot does not see the Spot

The unlock phase waits up to 10 minutes and prints `No fastboot device found.` if nothing appears.

1. Unplug the Spot's power supply. The Spot must be completely off.
2. Press and hold **all three** top buttons (Volume −, the middle button, Volume +).
3. Keep holding and plug the power back in. Let go when the screen shows **"fastboot mode"**.
4. Check on the computer:

   ```bash
   fastboot devices
   ```

   You should see one line with a serial number and `fastboot`.
5. Still empty? Check [USB hubs and cables](#usb-hubs-and-cables). On a Mac, install or update the platform tools:
   `brew install android-platform-tools` (or `brew upgrade android-platform-tools`). Run `./install.sh unlock` again.

<p align="center">
  <img src="../images/fastboot-buttons.en.svg" alt="Hold all three top buttons while plugging in power to enter fastboot mode" width="800">
</p>

### The safety checks stop the unlock

Before anything is written, the installer reads four values. If one does not match, it stops and **nothing is changed**.

| Message | Meaning and fix |
|---|---|
| `Expected exactly 1 fastboot device, found: N` | Unplug other phones and tablets. |
| `product='…' (expected ROOK) - this is not an Echo Spot 1st gen` | Only the 1st generation Echo Spot (2017/2018, "rook") is supported. |
| `unlock_status = true: this Spot is already unlocked - the payload is NOT sent again.` | Good news. Answer `Y` to mark the unlock as done. Start TWRP: unplug power, hold Volume + while plugging it back in. |
| `Unexpected bootloader version lk_build_desc='…'` | Only Fire OS 5.5.6.9 (bootloader `c1c79aa-20220824_171625`) was tested. Ask in the [XDA thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/) before you try anything else. |

### Exploit timeout

A timeout is **expected**. This is what a successful unlock looked like on the tested Spot:

1. Attempt 1 prints `restricted on locked hw`. That is normal.
2. Attempt 2 hangs and times out after 8 seconds (`exit=124`). That means the exploit is running.
   The installer says `Timeout while sending -> the exploit is most likely running.` and sends nothing more.
3. About 30 seconds later TWRP appears. The installer waits up to 6 minutes for it.

> [!WARNING]
> From the moment you type `YES` until TWRP appears, do **not** unplug the cable or the power.

Other messages:

| Message | What to do |
|---|---|
| `eMMC-RO` … `permanently read-only (hardware defect)` | The Spot's storage is defective. The device is unchanged; the unlock cannot work on it. |
| `Device mismatch - wrong payload for this device.` | The payload does not fit this device. Stop and ask in the XDA thread. |
| `fastboot refuses the image (-S had no effect)` | Your fastboot is too old: `brew upgrade android-platform-tools`, then run `./install.sh unlock` again. |
| `No success after 15 attempts. Do NOT cut the power - look at the screen first.` | Look at the Spot. If it still shows "fastboot mode", nothing is running: unplug power, enter fastboot mode again and run `./install.sh unlock` again. If it shows anything else, wait a few minutes before you touch it. |

<a id="the-unlock-stops-or-twrp-does-not-appear"></a>

### TWRP does not appear

After the timeout the installer waits up to 6 minutes for TWRP (`adb get-state` = `recovery`).

1. Wait the full 6 minutes. Do not unplug anything.
2. TWRP is on the screen, but the installer does not see it? Check the cable and run `adb devices`.
   Then run `./install.sh unlock` again: it notices `TWRP is already running - the Spot is unlocked.`
3. The screen stays black or shows something else after 6 minutes: unplug the power, hold **Volume +** and
   plug it back in. If the unlock worked, TWRP starts.
4. Not sure whether the unlock worked? Enter fastboot mode (three buttons) and run `./install.sh unlock` again.
   The read-only checks report `unlock_status = true` if the Spot is unlocked; the payload is then **not** sent again.
5. Neither fastboot nor TWRP starts: the [XDA thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/)
   of amonet describes how to unbrick a Spot.

## Backup and LineageOS

### sha256 mismatch

Every download and every copy is checked with sha256.

| Where | Message | What to do |
|---|---|---|
| A download (LineageOS, Aurora, Vosk, app release) | `Checksum mismatch for …` with `expected` / `got` | The file was renamed to `….bad`. Run the same command again; it downloads the file fresh. |
| amonet zip | `This is not the tested amonet-rook v2.0.0 zip.` | Download `amonet-rook-v2.0.0.zip` again from the XDA thread. Other versions are not supported by the installer. |
| LineageOS on the Spot (flash) | `sha256 on the Spot is wrong (…) - the copy is damaged.` | Nothing was installed yet. Check the cable, then `./install.sh flash`. |
| Backup | `size mismatch` or `sha256 mismatch`, then `… partition(s) failed verification` | Run `./install.sh backup` again **before** you flash anything. |
| App release | `… is not listed in SHA256SUMS of the release` | Try again later, or build the apps yourself: `./install.sh voice clock --from-source`. |

Check a backup later at any time:

```bash
(cd backups/<date> && shasum -a 256 -c MANIFEST.sha256)
```

### TWRP is not found

Backup and flash need TWRP. If the installer says `TWRP not found.`:

1. Unplug the Spot's power. Keep the USB cable connected.
2. Hold **Volume +** and plug the power back in.
3. Let go when the blue TWRP screen appears, then run the phase again.

<a id="lineageos-does-not-start"></a>

### First boot loops

The first start of LineageOS takes **about 5 minutes**. The boot animation may run for a long time. That is normal.

If the Spot still shows the boot animation after about 15 minutes, or restarts again and again:

1. Unplug the power, hold **Volume +** and plug it back in to start TWRP.
2. Run the flash phase again. It wipes cache, data and system, copies and checks LineageOS again and installs it:

   ```bash
   ./install.sh flash
   ```

3. If the installation in TWRP reports an error, the installer says so and the Spot stays in TWRP.
   Do not reboot it; copy the TWRP output and ask for help (see [If something goes wrong](#if-something-goes-wrong)).

## Android setup

<a id="adb-shows-unauthorized-or-no-device"></a>

### adb unauthorized

`adb devices` shows `unauthorized`, or the installer says
`The Spot asks for permission: tap "Allow" in the "Allow USB debugging?" dialog`.

1. Look at the Spot's screen. In the dialog **"Allow USB debugging?"**, tick
   **"Always allow from this computer"** and tap **"Allow"**.
2. No dialog? Unplug the USB cable and plug it in again.
3. Still nothing? On the Spot open Settings > System > Advanced > Developer options and tap
   **"Revoke USB debugging authorizations"**. Then restart adb on the computer and plug in again:

   ```bash
   adb kill-server
   adb devices
   ```

After a new LineageOS installation you have to allow the computer again.

**No device at all** (`adb devices` lists nothing, or the setup phase ends with
`The Spot did not show up with USB debugging.` after waiting up to 30 minutes):

1. LineageOS must be running (not TWRP, not the boot animation).
2. Developer options must be on: Settings > About tablet, tap **"Build number"** 7 times.
3. In Settings > System > Advanced > Developer options, switch on **"USB debugging"** (LineageOS may call it
   "Android debugging") and **"Rooted debugging"**.
4. Check the cable and the port: [USB hubs and cables](#usb-hubs-and-cables). Then run `./install.sh setup` again.

### Rooted debugging is off

Message: `adb could not switch to root`. Several steps need adb as root: language and time zone, starting the
listening service, the Aurora fallback and the login check.

1. On the Spot: Settings > System > Advanced > Developer options.
2. Switch on **"Rooted debugging"**.
3. Run the phase again.

<a id="adb-over-wi-fi-is-gone-after-a-reboot"></a>

### adb over Wi-Fi lost after reboot

`adb tcpip 5555` only lasts until the Spot restarts, unless you made adb over Wi-Fi permanent (see below). The Spot's
IP address can also change.
The installer notices this: `The Spot does not answer at 192.168.x.y:5555.`

1. Connect the USB cable (hidden port on the back).
2. Wait until the Spot shows its clock.
3. Answer `Y` to `Switch adb over Wi-Fi on again (cable can be removed afterwards)?`. The new address is saved.

By hand:

```bash
adb tcpip 5555
adb connect 192.168.x.y:5555
```

> [!TIP]
> Give the Spot a fixed IP address in your router (DHCP reservation), so the saved address stays valid.
> LineageOS 18.1 has **no** "ADB over network" switch. To keep adb over Wi-Fi across reboots, answer `Y` to
> `Keep adb over Wi-Fi on permanently, also after reboots?`, or set it by hand (as root): `adb root`, then
> `adb shell setprop persist.adb.tcp.port 5555`. Undo with `adb shell setprop persist.adb.tcp.port ""`.

**After `./install.sh button` or `button-off`.** Both restart the Spot, so adb over Wi-Fi is off afterwards, as after
every reboot. The installer says so before the restart and then waits for the Spot. If it comes back over USB, the
installer waits until Android has finished booting and the Spot's Wi-Fi has an address (up to 30 s), and only then
asks once `Switch adb over Wi-Fi on again (cable can be removed afterwards)?`. Plug in the USB cable for that. If adb
over Wi-Fi is permanent, you need no cable: the Spot is reachable at `192.168.x.y:5555` again by itself once it has
booted, and the installer connects.

### More than one device

Message: `More than one Android device is connected.` Unplug the others, or choose the Spot with
`--device <serial>` (USB) or `--device 192.168.x.y:5555` (Wi-Fi). `adb devices -l` lists what is connected.

This also happens with **one** Spot: after the setup phase it can be connected twice, over USB and over Wi-Fi.
`adb devices` then shows two lines, a serial number with `device` and `192.168.x.y:5555` with `device`. Your own
`adb shell …` commands then stop with `adb: more than one device/emulator`, and phases that start on USB (such as
`setup`) wait with the message above. Any of these fixes it:

1. Unplug the USB cable (the power supply stays in). Everything after setup works over Wi-Fi.
2. Or drop the Wi-Fi connection for now: `adb disconnect 192.168.x.y:5555`.
3. Or name the device in your own commands: `adb -s 192.168.x.y:5555 shell …`.

## Apps and login

<a id="aurora-store-hangs-while-installing"></a>

### Aurora install hangs

On this ROM, Aurora Store's install confirmation sometimes hangs. The installer waits up to 10 minutes for the
app, then offers a fallback: it takes the files Aurora has already downloaded and installs them directly with adb.

1. Answer `Y` to `Try the fallback now?`.
2. The fallback needs **Rooted debugging** ([see above](#rooted-debugging-is-off)) and `apksigner` from the
   Android SDK build-tools, to check that all parts of the app have the same valid signature.

| Message | What to do |
|---|---|
| `Aurora has not downloaded <pkg> yet.` | Tap "Install" in Aurora, wait until the download has finished, then run `./install.sh apps` again. |
| `The fallback needs apksigner (Android SDK build-tools)` | Install `apksigner` as described below, then run `./install.sh apps` again. |
| `No armeabi-v7a split found` | The app version may not run on the Spot (32-bit ARM). Try again later, a newer version may have it. |
| `The split APKs do not all have the same valid signer - not installing them.` | The files cannot be trusted, so nothing was installed. Try again later; if it happens again, ask for help. |

First time in Aurora: go through its welcome screens and choose the **anonymous** login. No Google account is needed.

**Getting `apksigner`.** The installer looks for `apksigner` on your path, or in the newest `build-tools/<version>/`
folder of an Android SDK in `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `~/Library/Android/sdk` (macOS) or `~/Android/Sdk`
(Linux). That SDK folder must also contain a `platforms/` folder. `apksigner` is a Java program, so you also need
JDK 17 or newer. Two ways on a Mac (neither was tried on a clean Mac for this guide):

1. **With Android Studio** (easiest): install [Android Studio](https://developer.android.com/studio), start it once
   and let its setup wizard download the SDK. It goes to `~/Library/Android/sdk` and includes build-tools and a
   platform. Then install Java: `brew install openjdk@17`.
2. **Without Android Studio**, in one terminal window:

   ```bash
   brew install openjdk@17
   brew install --cask android-commandlinetools
   export JAVA_HOME="$(brew --prefix openjdk@17)"
   export ANDROID_HOME="$(brew --prefix)/share/android-commandlinetools"
   sdkmanager "build-tools;36.0.0" "platforms;android-30"
   ./install.sh apps
   ```

   `ANDROID_HOME` only lasts for this terminal window. In a new window, set it again before you run the installer.

`./install.sh doctor` shows `[ok] apksigner: …` when it is found.

<a id="the-login-link-does-not-open"></a>

### Login problems

**Claude** signs in with a link from an e-mail ("magic link"). The link must be opened **on the Spot**:

1. On the Spot, in the Claude app, continue with e-mail and type your address.
2. On your computer, open the e-mail. Right-click the sign-in button and copy the link. Do not click it.
3. Run:

   ```bash
   ./install.sh open-link
   ```

4. Paste the link and press Enter. You will not see the text. The link is not saved anywhere.
5. Look at the Spot: the app opens and finishes the sign-in.

| Problem | What to do |
|---|---|
| `That does not look like a link (must start with https://).` | Copy the whole link, starting with `https://`. |
| The app says the link is invalid or expired | Request a new e-mail and use the new link right away. |

**ChatGPT** signs in with e-mail and a code that you type on the Spot. "Continue with Google" needs Google
services and does not work. Typing on the small round screen is fiddly; `scrcpy` shows the Spot on your
computer so you can use your keyboard:

```bash
brew install scrcpy
scrcpy                          # over Wi-Fi: scrcpy -s 192.168.x.y:5555
```

**Microphone:** if the assistant app asks for the microphone, allow it. The apps phase can also grant it for you.

### The app release cannot be downloaded

The `voice` and `clock` phases download `spot-voice.apk`, `spot-clock.apk` and `SHA256SUMS` from the latest
[GitHub release](https://github.com/Nachtfux/Echo_spot_second_life/releases) of this project. If that fails, the
installer stops with:

```
[xx] Could not download the app release from GitHub: https://github.com/Nachtfux/Echo_spot_second_life/releases/latest/download
     No internet, or no release published yet. You can build the apps yourself: add --from-source
```

1. Check your computer's internet connection and run the same phase again.
2. Open the releases page in your browser. If it lists no release yet, build the apps yourself. This needs JDK 17
   and the Android SDK; `./install.sh build` tells you what is missing and how to get it:

   ```bash
   ./install.sh voice clock --from-source
   ```

3. If you have built the apps before (`dist/spot-voice.apk`), the installer offers to use them:
   `Use the locally built dist/spot-voice.apk instead? [Y/n]`.

## Voice assistant

### Accessibility service turned off by Android

Spot Voice needs its accessibility service (shown in Settings as **"Spot Voice Auto-Tap"**) to tap the voice-mode
button, to mute the assistant's microphone (while parked, and in half duplex while it talks) and to notice when a
conversation is over.

**Symptoms:** the assistant opens but voice mode does not start; the Spot does not go back to the clock;
the middle button does nothing; "play …" does not start Spotify (log `"result":"disabled"`);
verify shows `✗ Accessibility service enabled`; the Spot Voice app shows "Accessibility service: no";
the log says `a11y=false`.

**Why Android switches it off:**

- Spot Voice was **force-stopped** (Settings > Apps > Spot Voice > Force stop, or `am force-stop`).
- Spot Voice was **uninstalled and installed again**, for example after the installer said
  `An older ai.pocket.heyclaude with a different signature is installed.` and you answered `Y` to
  `Uninstall it (its settings are lost) and install again?` (this happens when you switch between the release APK
  and a self-built one). Installing Spot Clock with a different signer can also remove it: the installer then asks
  `Uninstall ai.pocket.heyclaude (its settings are lost) and install ai.pocket.spotclock?`.
- The service **crashed**. Settings then marks it as not working.

**Fix:**

1. Run the voice phase. It notices the missing service and asks `Enable the accessibility service for Spot Voice now via adb? [y/N]`:

   ```bash
   ./install.sh voice
   ```

2. Or on the Spot: Settings > Accessibility > **Spot Voice Auto-Tap** > switch on and confirm with "Allow".
3. Check:

   ```bash
   adb shell settings get secure enabled_accessibility_services
   ```

   The output must contain `ai.pocket.heyclaude/ai.pocket.heyclaude.launch.VoiceModeA11yService`.

<a id="voice-mode-does-not-start"></a><a id="chatgpt-buttons-are-not-found"></a>

### Voice button not found

The assistant opens, but voice mode does not start. In the log you see lines like these:

```
A11y: try 1/8: no node matches (?i)voice|sprach|stimm|sound ?wave|audio
A11y: 42 candidate nodes (of 180):
  cand[0] ImageView desc="…" [click] [0,0][48,48]
A11y: giving up auto-tap after 8 tries; set claude_voice_button_pattern to a label above
```

Spot Voice looks for the voice-mode button by its label. If the app was updated and the label changed, or a
dialog (update hint, login) covers the chat screen, the search fails.

1. Open the assistant on the Spot and check that its normal chat screen is visible (no dialog, logged in).
2. Dump the labels of everything on the screen:

   ```bash
   adb logcat -c
   adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude
   adb logcat -d -s HeyClaude > nodes.txt
   ```

3. In `nodes.txt`, find the voice-mode button and its `desc="…"`.
4. Do the same once more while voice mode is open, to see the labels of the mute, unmute and end buttons.

> [!NOTE]
> **ChatGPT support is new and tested less than Claude.** The ChatGPT labels in `Assistant.kt` are still being
> calibrated on the device. If voice mode, mute or end do not work with ChatGPT, please open an issue with the
> relevant `desc="…"` lines from the dump (remove private text first).

**Quick test with your own label (advanced, needs Rooted debugging).** Spot Voice reads three overrides from its
settings file `shared_prefs/hey_claude.xml`: `<id>_voice_button_pattern`, `<id>_new_chat_pattern` and
`<id>_package`, where `<id>` is `claude` or `chatgpt`. The value is a regular expression.

1. Stop the app and copy its settings file to the computer:

   ```bash
   adb root
   adb shell am force-stop ai.pocket.heyclaude
   adb pull /data/data/ai.pocket.heyclaude/shared_prefs/hey_claude.xml
   ```

2. Open `hey_claude.xml` and add a line before `</map>`, with the label you found:

   ```xml
   <string name="chatgpt_voice_button_pattern">(?i)sprachmodus|voice mode</string>
   ```

   In XML, write `&` as `&amp;` and `<` as `&lt;`.
3. Write the file back into the existing file (this keeps its owner and security label), then run the voice phase:

   ```bash
   adb push hey_claude.xml /data/local/tmp/hey_claude.xml
   adb shell 'cat /data/local/tmp/hey_claude.xml > /data/data/ai.pocket.heyclaude/shared_prefs/hey_claude.xml && rm /data/local/tmp/hey_claude.xml'
   ./install.sh voice
   ```

   The force-stop switched the accessibility service off; answer `y` when the voice phase asks to enable it.
4. Test without speaking:

   ```bash
   adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW
   ```

Limits of the override: the built-in exclusion list (dictation, read aloud, mute, end …) still applies, and the
mute, unmute and end labels cannot be overridden. For those, change the profile in
`apps/voice/app/src/main/java/ai/pocket/heyclaude/Assistant.kt` and build the app yourself
(`./install.sh voice --from-source`), see [chapter 10](10-architecture.md#add-another-assistant).

### The Spot wakes up by itself

The screen turns on and the assistant opens although nobody said the wake word. Usually the TV, a radio or a
conversation in the room contained something that sounded similar. This happens in the wake mode `assistant`, where
the wake word opens the assistant.

**What already protects you:**

- In the wake modes `alexa` and `hey_jarvis` no word can open the assistant; only the middle button does. A false
  "Alexa" costs a chime; room talk after it gets no answer. This is the most reliable fix:
  [Alexa for commands, Claude via the button](05-voice-assistant.md#alexa-for-commands-claude-via-the-button).
- The score must stay above the threshold for **4 frames in a row** (320 ms, setting "normal").
- After the wake word, the offline speech recognition listens briefly. If it hears **more than two words that
  are not a command**, Spot Voice treats it as room talk: it stays silent and the assistant does **not**
  open. This needs the Vosk speech model ([check](#verify-output-explained)).
- If the assistant opens anyway and nobody talks to it, the session ends by itself after 10 s, because the assistant
  never answered. If it answers room talk, the conversation is parked after 10 s without anyone talking to it
  (two falling notes) and ends 60 s later. Every session starts in a new chat, so nothing carries over. See also
  [Claude answers although nobody talks to it](#claude-answers-although-nobody-talks-to-it).

**What you can do:**

1. Find out what happened. Look for these lines:

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Wake word detected|Command heard|false alarm|without a command"
   ```

   `word=` in `Wake word detected (word=…)` shows which word fired.
2. Let "Alexa" run the commands and start the assistant with the middle button (needs "Rooted debugging" and
   restarts the Spot once):

   ```bash
   ./install.sh button
   ./install.sh voice --wake alexa
   ```

3. Or make the wake word less sensitive. This re-runs the voice phase and keeps the setting for later runs:

   ```bash
   ./install.sh voice --sensitivity low
   ```

   Or change it right away without the installer: choose the sensitivity **Low** under **Advanced** in Spot Voice, or by
   broadcast (the listening service must be running):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 5
   ```

   `--sensitivity low` also makes "Alexa" stricter (0.5 / 4 frames). By broadcast: `--ef cmd_wake 0.5 --ei cmd_frames 4`.
4. Move the Spot away from the TV or the loudspeaker. Most false wakes come from there.
5. Spot Voice shows `alexa_v0.1 (fallback)` in mode `assistant`? Then the assistant's wake word is **"Alexa"**,
   which is said a lot on TV. Run `./install.sh voice` again to copy the trained models; see [chapter 8](08-wakeword-training.md).
   (`alexa_v0.1 (commands)` is the command word of mode `alexa` and opens nothing.)
6. A word in your home keeps triggering it? Add it as a negative phrase and train your own model
   ([chapter 8](08-wakeword-training.md#negative-phrases)).
7. To stop listening for a while: in Spot Voice, switch off **Listening** under **Advanced** → **Diagnostics**, or tap
   **"Turn off"** in the Spot Voice notification. To turn it on again: the same switch, or tap **Listening is off** on
   the start page. With the middle button set up, the wake mode `off` keeps
   the microphone closed outside conversations: `--es wake_mode off`.

Measured for "Hey Claude" and "Hey ChatGPT" (false wakes on 10.7 h of real-world audio; recall on synthetic clips):

| `--sensitivity` | Threshold / frames | Hey Claude: recall | false wakes/h | Hey ChatGPT: recall | false wakes/h |
|---|---|---|---|---|---|
| `high` | 0.6 / 3 | 63 % | 0.93 | 79 % | 0.65 |
| `normal` (default) | 0.6 / 4 | 55 % | 0.28 (about once every 3.5 h) | 73 % | 0.19 (about once every 5 h) |
| `low` | 0.6 / 5 | 45 % | 0 in 10.7 h | 67 % | 0.09 |

More about these numbers: [chapter 8](08-wakeword-training.md#sensitivity-what-the-numbers-mean-on-the-spot).
The numbers for "Alexa" and "Hey Jarvis" are in [chapter 5](05-voice-assistant.md#false-alarms).

<a id="the-wake-word-does-not-react"></a>

### Wake word not recognised

1. Is Spot Voice listening? Open Spot Voice: the start page shows **Listening for “Alexa”** (or "Hey Claude") with an
   orange breathing ring, and the Spot Voice notification shows the same, for example
   `Listening for “Alexa” · Claude: middle button`. If it says **Listening is off**, or the ring is red, see
   [Spot Voice stopped listening](#spot-voice-stopped-listening). When the word gets through, the light ring at the
   clock's rim breathes orange; if it stays off, Spot Voice did not recognise the word.
2. Which word does it expect? That depends on the [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button).
   The Spot Voice start page shows it: **Listening for “Alexa”** (modes `alexa` and `hey_jarvis`), **Listening for “Hey Claude”**
   (mode `assistant`) or **Activation word off** (mode `off`: the microphone is closed, only the middle button works).
   The loaded model is under **Advanced** → **Diagnostics** → **Model**: `alexa_v0.1 (commands)` in mode `alexa`,
   `hey_claude (external)` in mode `assistant`. If mode `assistant` shows `alexa_v0.1 (fallback)`, the wake word is
   "Alexa": run `./install.sh voice` (and for ChatGPT see [chapter 8](08-wakeword-training.md)).
3. Speak towards the Spot, from a normal distance, and make a short pause after the word. "Alexa" on its own works
   best; "Hey Alexa" is missed more often. How well "Alexa" hears you on a real Spot is still being tested.
4. Make it more sensitive (more false wakes, see the table above). This also lowers the command word to 0.5 / 2 frames:

   ```bash
   ./install.sh voice --sensitivity high
   ```

   Or choose the sensitivity **High** under **Advanced** in Spot Voice. "Alexa" alone, by broadcast:
   `--ef cmd_wake 0.5 --ei cmd_frames 2`.

5. Test the microphone: in Spot Voice open **Advanced** → **Test the microphone**. If Spot Voice is listening right now,
   tap **Pause and test**; listening starts again by itself afterwards. The ring shows how loud it is, and **Detected**
   appears when the word gets through. The exact values (detection now, highest so far) are in **Diagnostics**.
6. The start page shows **The microphone hears only silence** (in Diagnostics: "hears only silence – restart listening"):
   tap the status, which restarts listening.
7. Still bad with your voice? Train your own model and test it with recordings of your voice
   ([chapter 8](08-wakeword-training.md#test-with-your-own-voice)).

### The Spot beeps but nothing opens

After the wake word Spot Voice listens about two seconds for an offline voice command. The card on the clock shows what it heard ([chapter 7](07-clock.md#the-info-card-what-spot-voice-heard)). What happens next:

| You hear | Meaning |
|---|---|
| two short rising notes, then the assistant opens | Mode `assistant`: nothing was said or only a short reply, so voice mode starts. |
| only the chime, then nothing | Modes `alexa` and `hey_jarvis`: nothing was said after the word. "Alexa" never opens the assistant; press the middle button for that. |
| nothing at all after "Alexa" | Modes `alexa` and `hey_jarvis` without the Vosk speech model: the word fired (log `Word without a command -> nothing to do`), but no voice command can follow, so Spot Voice stays silent. Run `./install.sh voice --force` to copy the model ([verify](#verify-output-explained) row `Vosk speech model on the Spot`). |
| the chime, you talk, then silence | Words without a command (modes `alexa` and `hey_jarvis`: any words; mode `assistant`: more than two), treated as room talk and ignored. |
| a short sentence ("Okay, timer for five minutes.") or a short note up | A voice command was understood and done. |
| "Sorry, I didn't catch that." | The words sounded like a command but made none. Use a phrase from [chapter 6](06-voice-commands.md). |
| an error sentence ("Sorry, I couldn't find that station.") or a soft note down | A command failed (station not found, Spotify missing, no internet). With spoken answers off you only hear the tone. |

So: in mode `alexa`, start the assistant with the middle button. In mode `assistant`, say **"Hey Claude"**, wait for voice mode, then talk to Claude. If you say "Hey Claude, how far away is the moon?" in one
breath, Spot Voice hears a sentence that is not a command and ignores it. A sentence that happens to be a voice
command ("Hey Claude, what's the weather tomorrow?") is answered by the Spot itself, and Claude does not open.
`Command heard: '…'` in the [log](#collect-logs) shows what it understood.

<a id="the-assistant-hears-itself"></a>

### Assistant interrupts itself

Without echo cancellation the assistant hears its own voice from the speaker and interrupts itself. There are two
ways to prevent that:

- **Echo cancellation** (full duplex): `./install.sh voice` switches on the echo canceller of the Spot's audio
  driver, which LineageOS ships switched off ([chapter 5](05-voice-assistant.md#echo-cancellation-talking-over-the-assistant)).
  The assistant then does not hear itself, and you can talk over it.
- **EchoGuard in half duplex**: it watches the speaker output and taps the assistant's mute button while the
  assistant talks, then unmutes it.

1. Look for these log lines:

   ```bash
   adb logcat -s HeyClaude | grep EchoGuard
   ```

   - `EchoGuard on (claude, visualizer=true, duplex=full, …)` or `duplex=half` at the start of a conversation.
   - In half duplex: `EchoGuard: Claude speaks -> mic muted` and `EchoGuard: Claude done -> mic open` while it works.
2. No `EchoGuard on`? The accessibility service is off, see [above](#accessibility-service-turned-off-by-android).
3. `duplex=full`, but the assistant still interrupts itself? Check that the echo canceller runs:

   ```bash
   adb shell dumpsys media.audio_flinger | grep "Acoustic Echo Canceler"
   ```

   No output: the echo canceller is off. Run `./install.sh voice` again and answer `y`. Until then, switch to
   half duplex:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ez duplex false
   ```

4. `duplex=half`, `EchoGuard on` but never `mic muted`? The mute button label was not found. For ChatGPT the labels
   are still being calibrated; dump them as in [Voice button not found](#voice-button-not-found) while voice mode is open.
5. `visualizer=false`: Spot Voice cannot read the speaker level and falls back to a coarser signal. Lower the
   volume a bit.
6. You muted the microphone yourself in the app: EchoGuard never undoes that. Tap unmute.

> [!NOTE]
> Without echo cancellation EchoGuard is half duplex: while the assistant talks, it cannot hear you. Say "Hey Claude"
> to interrupt it. See also [Can I interrupt the assistant?](#can-i-interrupt-the-assistant)

### Conversation does not end

A conversation ends when one of these happens:

| Way | Details |
|---|---|
| Stop-word model | "Danke Claude", "Claude stopp", "Stopp Claude", "Tschüss Claude", "Sei still Claude" ("Danke ChatGPT", "ChatGPT stopp", "thanks ChatGPT"). It runs on the Spot's own microphone and always works, also while the assistant talks and while the conversation is parked. |
| Transcript | a goodbye with the name ("Thank you Claude", "Bye ChatGPT"), a whole sentence that only says "Stopp." or "Sei still!", or the assistant saying "Okay, I'll be quiet." or "Bye!". It only works while the assistant hears you: always with echo cancellation, in half duplex only while the assistant is silent. |
| Parked for 60 s | When nobody talks to the assistant for 10 s, the conversation is parked (two falling notes) and ends 60 s later. "Nobody talks to it" means: the assistant does not speak, no new text appears in the transcript, nobody says "Hey Claude". It does not mean silence in the room. If the assistant never answered, it ends after 10 s. |
| Middle button | after `./install.sh button`: a short press ends the conversation (three falling notes), holding it for 1 s turns the screen off. Without the `button` phase it is the power button: the screen goes off and the conversation ends. |
| The assistant's own End button, or going home | the Spot goes back to the clock. |
| 30 minutes | the limit for one session. |

"Hey Claude" does not end a conversation any more: it means "listen to me" (continue after parking, interrupt the
assistant). For the old behaviour, send `--es wake_in_session end` with `SET_THRESHOLD`
([chapter 5](05-voice-assistant.md#conversation-settings)).

If it does not end:

1. Press the **middle top button** (a short press after the `button` phase, otherwise it is the power button), or
   say "Danke Claude". `Center button -> end conversation` in the [log](#collect-logs) shows that the press arrived.
2. Sound in the room alone does not keep a conversation open. But if the assistant transcribes and answers what is
   said in the room, new text keeps appearing, and that counts as talking to it. See
   [Claude answers although nobody talks to it](#claude-answers-although-nobody-talks-to-it).
3. **The assistant says it will "check back in 9 minutes" (or similar).** Then Claude used its built-in pause
   function: on a bare "Stopp" or "be quiet" it mutes its own microphone and pauses instead of closing voice mode.
   Spot Voice recognises the bare "Stopp." and Claude's "I'll be quiet" and ends the conversation. If neither shows
   up, the conversation is parked after 10 s and ends 60 s later. Every session starts in a new chat, so the pause
   does not come back in the next conversation.
4. Check the [log](#collect-logs) for `EchoGuard: end conversation (…) -> end button`. If that line appears
   but voice mode stays open, the End button label was not found (likely with ChatGPT): see
   [Voice button not found](#voice-button-not-found).
5. Safety net: if Spot Voice hears nothing about the session ending for 31 minutes, it ends voice mode itself and
   listens for the wake word again. Voice mode is really ended then; it does not stay open in the background.

### Claude answers although nobody talks to it

Claude reacts to the TV, the radio or people in the room who are talking to each other. Hands-free voice mode
hears everything while Claude's microphone is open, just like on a phone.

**What the Spot already does:**

- When nobody talks to Claude for 10 s, the conversation is parked: two falling notes, Claude's microphone is muted. Sound in
  the room alone does not keep it open.
- When Claude says it was not addressed ("Sounds like you're talking to …", "Klingt, als würdest du gerade mit …
  reden"), the conversation is parked at once. The log shows `EchoGuard: parked (not_addressed) -> mic muted`.
- After 60 s parked, the conversation ends.

**What you can do:**

1. Add the [tip for Claude's personal preferences](05-voice-assistant.md#tip-set-claude-up-for-the-speaker).
   Then Claude answers "Sounds like you're talking to someone." to talk that is not meant for it, and the Spot
   parks the conversation right away.
2. End the conversation when you are done: "Danke Claude".
3. Park sooner, for example after 5 s:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ei idle_sec 5
   ```

   Or end instead of parking: `--ei park_sec 0`.
4. The conversation started by itself? See [The Spot wakes up by itself](#the-spot-wakes-up-by-itself).

### "Stop Claude" is ignored

Two things can end a conversation: the stop-word model on the Spot and the transcript check
([chapter 5](05-voice-assistant.md#wake-words-and-stop-words)).

1. Look in the [log](#collect-logs):

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Stop word|end conversation|No stop word model"
   ```

   - `Stop word during conversation (score=…) -> end it` and `EchoGuard: end conversation (stop word) -> end button`,
     but voice mode stays open: the End button was not found, see [Voice button not found](#voice-button-not-found).
   - `No stop word model (danke_claude.onnx); …`: the stop-word model is missing on the Spot. Run
     `./install.sh voice`; it copies the models from `models/`. `./install.sh verify` checks them.
   - No line at all: the stop-word model did not hear you.
2. "Stopp Claude", "Tschüss Claude" and "Sei still Claude" are known to the current stop-word model in `models/`.
   If an older model is on the Spot, `./install.sh voice` copies the new one.
3. Say the phrase in one go, with the name, towards the Spot. A bare "Stopp" is only found in the transcript, so it
   only works while Claude hears you (always with echo cancellation, in half duplex only while Claude is silent).
4. Still missed? Make the stop word a little more sensitive (it then ends a conversation by mistake more often):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef stop 0.4
   ```

   The best fix is a stop word trained with your own voice: [chapter 8](08-wakeword-training.md).
5. Meanwhile, the middle top button always ends the conversation (a short press after the `button` phase,
   otherwise as the power button).

### Spot Voice stopped listening

The Spot Voice start page shows **Listening is off** or a red ring, no light ring appears on the clock when you say
the wake word, or verify shows `✗ WakeWordService running`.

1. Open **Spot Voice** on the Spot (tap the clock, then the app). If listening should be on, the app starts it by
   itself when it opens. Otherwise tap the status: with **Listening is off** the tap turns it on, after an error
   ("Tap here to restart") it restarts listening, and **Microphone not allowed** opens Setup.
2. Or from the computer (needs Rooted debugging):

   ```bash
   adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
   ```

3. After a reboot Spot Voice starts by itself, **unless** you switched it off with "Turn off" in its notification or
   with the **Listening** switch in Diagnostics. That choice is remembered; tap **Listening is off** once, or switch
   **Listening** on again.
4. **Advanced** → **Diagnostics** shows what exactly is missing: **State**, **Microphone**, **Accessibility service**,
   **Display over other apps** and **Last error**. If a permission is missing, Setup leads you to it
   ([chapter 5](05-voice-assistant.md#the-spot-voice-app)).

### The middle button acts as the power button again

A short press on the middle button turns the screen off instead of starting a conversation, and verify shows
`? Middle button key layout not active (optional)`. The key layout file `/data/system/devices/keylayout/mtk-kpd.kl` is missing:

- the `button` phase has not run yet, you answered No to its question (it is then not marked done, and the next
  `./install.sh` offers it again), or you ran `./install.sh button-off`,
- or `/data` was erased, for example by a factory reset or a fresh flash of LineageOS. The file lives there.

**Fix:**

1. Run the phase again. It needs "Rooted debugging" and restarts the Spot
   ([adb over Wi-Fi is off afterwards](#adb-over-wi-fi-lost-after-reboot)):

   ```bash
   ./install.sh button
   ```

2. Check:

   ```bash
   adb shell dumpsys input | grep KeyLayoutFile
   ```

   One of the lines must show `/data/system/devices/keylayout/mtk-kpd.kl`.

**The button does nothing at all** (neither the screen nor a conversation)? The key layout works, but the
accessibility service that catches the button is off: see
[Accessibility service turned off by Android](#accessibility-service-turned-off-by-android). The log shows
`Center button -> …` lines only while it runs.

As long as the button does not work, the wake modes `alexa`, `hey_jarvis` and `off` leave you without a way to start
the assistant except the Spot Voice app. Switch back if you need to: `./install.sh voice --wake assistant`.

### Other Echo devices answer "Alexa" too

With the wake mode `alexa`, an Amazon Echo in the same room hears "Alexa" as well and answers, or runs the command
itself. Use the other pre-trained word, "Hey Jarvis":

```bash
./install.sh voice --wake hey_jarvis
```

Or in the Spot Voice app: **Wake word** → Hey Jarvis. Or by broadcast:
`adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode hey_jarvis`.
Then say "Hey Jarvis … set a timer for five minutes". "Hey Jarvis" works like "Alexa": it only runs voice commands.
On openWakeWord's validation audio it fired falsely 0.19 times per hour at the default 0.5 / 3
([chapter 5](05-voice-assistant.md#false-alarms)). Like "Alexa", it is a pre-trained English model; how often it
misses you on a real Spot has not been measured.

## Voice commands

<a id="voice-commands-are-not-recognised"></a>

### Voice commands misunderstood

Voice commands are recognised offline on the Spot with a small Vosk model (German or English). They are short:
wait for the chime after the wake word, start within about 2 seconds, and keep them under about 8 seconds.
All commands: [chapter 6](06-voice-commands.md).

1. See what was understood:

   ```bash
   adb logcat -s HeyClaude | grep -E "Command heard|Grammar pass|Voice command|sounds like a command"
   ```

   `Grammar pass: … (accepted: …)` means the second pass with the command words corrected a misheard command;
   `rejected` means it found nothing better. Artist, song and station names never come from that pass.

2. Check the command language. The Spot Voice start page shows the **Language**, and under **Advanced** →
   **Diagnostics** **Voice commands (vosk-de)** shows `present`. To switch the Spot and the commands to English:

   ```bash
   ./install.sh setup voice --lang en
   ```

   Only the command language, without the installer:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en
   ```

   The Vosk model of that language must be on the Spot (`./install.sh voice` puts it there).
3. `Voice commands off: no Vosk model in …`: run `./install.sh voice --force`. Without the model, "Alexa" and "Hey Jarvis"
   give no chime at all, because no command could follow.
4. Test the text parser without speaking. This really runs the command (here: a 5-minute timer):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer five minutes"
   ```

   The log shows `Test command 'timer five minutes' (en) -> Timer(300s)`. `HEARD` with the same `--es text` takes
   the whole path after "Alexa", including the decision "not understood" or "false alarm".
5. Speak clearly and simply. Spelled letters are joined: "s w r drei" becomes "swr3".
6. An unfinished phrase ("play …", "set a timer for …") waits up to 4 more seconds for the rest. Say it in one go,
   or finish it within those seconds.

### Spot Voice runs as two processes

`adb shell ps -A | grep heyclaude` shows two entries: `ai.pocket.heyclaude` and `ai.pocket.heyclaude:grammar`. That
is normal. The second one is a helper process for the second recognition pass with the command words
([above](#voice-commands-misunderstood)). The Vosk library now and then crashes during that pass on the Spot (in
tests one to three times in about 40 passes). In its own process such a crash only ends the helper, not the
listening, and the command is still not lost.

- The log then shows `Grammar helper crashed (…) after … ms -> first pass kept`: the command was handled with the
  first reading, and the helper restarts by itself after about a second. Until it has loaded its model again (about
  5 seconds), a command that would need the second pass shows `Grammar helper unavailable (…) -> first pass kept`.
- The helper holds a second copy of the speech model in memory (about 100 MB). After 30 minutes without a request it
  frees it and may end; then you see only one process. When the next command needs the second pass, the helper
  starts again; that one command stays with the first reading.
- You do not need to do anything. The recording reaches the helper in memory only and is never stored.

### Radio station not found

The Spot says "Sorry, I couldn't find that station." and the log says `No station for '…' (…)`. Stations are looked
up by name on [radio-browser.info](https://www.radio-browser.info) in one worldwide search; among the matches,
stations from the country of the command language come first (German commands: Germany; English commands: the
country of the Spot's language setting).

1. Say "radio" before the name ("radio BBC one", "spiel Radio SWR drei"). With just "play <name>" the Spot only asks
   the directory when the name looks like a station (a station word such as "radio", "FM" or "Antenne", or a
   broadcaster such as SWR or BBC) or contains digits; otherwise Spotify searches for it. The log line
   `Play '…' -> RADIO|RADIO_OR_SPOTIFY|SPOTIFY` shows the choice.
2. A band whose name contains a station word ("play Welle Erdball") can be searched as a station and end here. Say
   "play music by …" („spiel Musik von …"): that always goes to Spotify.
3. Use the name as it is listed on radio-browser.info. Spell letters if needed ("s w r drei").
4. Test with text and look at the log:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "radio bbc one"      # English commands
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "radio s w r drei"   # German commands
   adb logcat -d -s HeyClaude | grep -i radio
   ```

   A station that is found starts playing; `Radio: <name> <stream>` in the log shows which one.

5. The Spot says "I'm not connected to the internet right now." and the log shows `radio-browser <server> failed: …`
   for every server: the Spot has no internet connection, or the directory is not reachable.
6. "radio on" or "next station" answer "Sorry, I couldn't find that station."? They only use stations you have
   played before. Ask for a station by name once ("radio BBC one").

### Spotify does not play

1. Spotify must be installed and logged in: `./install.sh apps --spotify`, then open Spotify once on the Spot and log in.
2. "play <something>" opens Spotify's own search, opens the best hit and presses play there with the accessibility
   service; the clock comes back as soon as the music plays (measured: 6–13 s). Spotify ignores play requests from
   other apps, so this needs the accessibility service ([chapter 6](06-voice-commands.md#spotify)).
3. The Spot says "I couldn't play that on Spotify."? Look at the log:

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Play '|Artist:|\"t\":\"spotify\"|Spotify is not installed"
   ```

   | Log | Meaning and fix |
   |---|---|
   | `Spotify is not installed` | `./install.sh apps --spotify` |
   | `"result":"disabled"` | The taps in Spotify are off or the accessibility service is not running. In the Spot Voice app, under **Advanced**, switch on **Start Spotify automatically**, or `adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y true`; check the service with `./install.sh verify`. |
   | `"result":"no_button"` or `"timeout"` | The play button was not found or Spotify did not start in time (the whole try has 22 s). A Spotify dialog (login, update, offer) may cover the page: open Spotify on the Spot once and close it. |
   | `"strategy":"S4"` with `"result":"no_artist"` | The fallback found no artist on MusicBrainz (it often answers 503 = busy). Try again later, or say the album or song ("play the album …"). |
   | `"strategy":"S4"` with `"result":"not_artist"` | The fallback only runs for an artist: a name from the artist list or "play music by …". For a song, album or other words it is skipped and nothing goes to MusicBrainz. Say "play music by …" if you meant an artist. |

4. The wrong artist plays? `Artist: '<heard>' -> '<name>'` shows a name correction. Say the name more clearly, or add
   the album or song, which turns the correction off ([chapter 6](06-voice-commands.md#spotify)).

### Spoken answers are too quiet or missing

The Spot answers voice commands with short spoken sentences ([chapter 6](06-voice-commands.md#spoken-answers)).

1. **Too quiet or silent?** The answers follow the music volume. Say "Alexa … volume five" or press volume up on top.
   After "mute" the answers are silent too: say "unmute".
2. **Audible even at music volume 0:** in the Spot Voice app, under **Advanced**, set **Answer at volume 0** to **On**, or
   `adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --es mode alarm`.
3. **Only tones, no sentences:** **Spoken answers** is off in the Spot Voice app. Switch it on, or send
   `SET_SPEECH --ez on true`. Check with `adb logcat -d -s HeyClaude | grep "Speech:"`.
4. **Too loud compared with the music:** `SET_SPEECH --ef gain 0.6` (0 to 2, default 1.0).
5. **Music stays paused after an answer:** that is intended after "pause", "stop", "radio off" and a failed
   "play …". After other commands music comes back about 0.3 s after the answer.

## Clock

<a id="no-weather-on-the-clock"></a>

### Weather missing

| On the clock | Meaning | What to do |
|---|---|---|
| `—` and **NO LOCATION** | No weather place is set. | `./install.sh clock --place "Berlin"` |
| **LOADING …** for a long time | No answer from Open-Meteo yet. | Check the Spot's Wi-Fi. The clock retries after a minute and refreshes every 15 minutes. |
| The weather of the wrong place | Another place with the same name. | `./install.sh clock --place "Neustadt, Holstein"` (name plus region) and pick the right entry. |

Open-Meteo finds places by **name**, not by postal code. The installer lists several places with the same name and
lets you choose. You can also set the coordinates directly:

```bash
adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
```

Logs: `adb logcat -s SpotClock`.

<a id="the-clock-is-not-the-home-screen"></a>

### Clock not shown after wake

After a conversation, or when the screen turns on, the Spot should show the clock. If it shows the LineageOS home
screen, the assistant app or a black screen:

1. Run `./install.sh verify`. The rows `Spot Clock is the home screen` and `Spot Clock is the screensaver` must be `✓`.
2. If not, run:

   ```bash
   ./install.sh clock
   ```

   By hand: `adb shell cmd package set-home-activity ai.pocket.spotclock/.ClockActivity`. If Android asks which
   home app to use, choose Spot Clock ("Always").
3. A lock screen appears first? Set Settings > Security > Screen lock to **None** (recommended in
   [chapter 4](04-setup.md)).
4. The assistant stays in front after a conversation? Turn the screen off with the middle top button (after the
   `button` phase hold it for 1 s; without that phase a short press, it is the power button then): the conversation ends
   and the clock comes back. If that happens often, see [Conversation does not end](#conversation-does-not-end).

<a id="the-now-playing-face-does-not-appear"></a>

### Now playing is not shown

The now-playing face needs notification access for Spot Clock (it only reads media sessions, not your notifications).

1. Run `./install.sh clock` and answer `y`, or on the Spot allow notification access for "Spot Clock".
2. The face appears while music plays and for 20 seconds after a pause.

## Wake-word training

Problems while training on your computer (`uv`, path length, pronunciations, disk space) are listed in
[chapter 8: If something goes wrong](08-wakeword-training.md#if-something-goes-wrong).

## FAQ

### Why does the camera not work?

The Spot has a front camera (GC0312 sensor), and the LineageOS kernel even has its driver. But LineageOS 18.1 for
the Spot has **no camera HAL**, the piece of software Android needs to use a camera. Android therefore sees
0 cameras. The MediaTek camera libraries that would fit exist only for Fire OS 5 (Android 5.1) and do not work with
Android 11. This cannot be fixed in this project, so video calls and camera features in Claude or ChatGPT are not possible.

### Can I interrupt the assistant?

Yes. With echo cancellation (a step of `./install.sh voice`) you just talk over the assistant; it hears you and
stops. Without echo cancellation (half duplex) say "Hey Claude": you hear two rising notes, the microphone opens for
2.5 s, the assistant hears you and stops. To end the conversation completely, say "Danke Claude" or press the
middle top button. Details: [chapter 5](05-voice-assistant.md#talking-over-claude-and-interrupting).

### Who can talk to the assistant?

Anyone in the room. Hands-free voice mode answers every voice it hears, and anybody can say the wake word.
The conversation runs in **your** Claude or ChatGPT account. When nobody talks to the assistant for 10 s, Spot Voice
parks the conversation and mutes the assistant's microphone ([chapter 5](05-voice-assistant.md#parking-when-nobody-talks-to-claude)).

### What runs offline, what goes to the internet?

| Part | Where |
|---|---|
| Wake word, stop word | offline on the Spot |
| Voice commands (speech recognition) | offline on the Spot (Vosk) |
| Spoken answers | offline on the Spot (recorded clips inside the app) |
| Echo cancellation | offline on the Spot (audio driver) |
| Radio station lookup | only the station name goes to radio-browser.info |
| Spotify fallback | only the artist name goes to MusicBrainz |
| Weather | only the coordinates go to Open-Meteo |
| The conversation itself | the Claude or ChatGPT app, in the cloud, after the wake word |

Spot Voice does not store or send audio itself.

### Does it work on Windows?

`install.sh` runs on macOS (tested) and Linux (should work, untested). Windows is not supported. amonet itself
ships Windows scripts for the unlock, but the other phases need the installer.

### Which wake word do I have without trained models?

That depends on the [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button). The command words
of the modes `alexa` and `hey_jarvis` are openWakeWord's pre-trained "Alexa" and "Hey Jarvis" models, built into the
app, so they need no trained model; they only run voice commands, and the middle button starts the assistant. In mode
`assistant`, Spot Voice falls back to the built-in "Alexa" model when `hey_<assistant>.onnx` is missing; then
"Alexa" opens the assistant. The repository contains the Claude and ChatGPT models; to train your own see
[chapter 8](08-wakeword-training.md).

<a id="restore-a-backup"></a>

## Restore from backup

The backup phase saved every partition of the Spot in `backups/<date>/`: one file per partition
(`mmcblk0p<N>_<name>.img`, plus `mmcblk0boot0.img` and `mmcblk0boot1.img`), `PARTITIONS.txt` (which number is
which partition) and `MANIFEST.sha256`.

> [!WARNING]
> Restoring is **not automated** and was **not tested** in this project. Writing the wrong image to the wrong
> partition can brick the Spot for good. The installer never writes images to partitions itself: its safety guard
> refuses any `dd` to a block device and any command that would flash or wipe the boot chain.

High level, if you need it:

1. Keep a copy of the backup folder in a safe place. It contains device-unique data: never upload or share it.
2. Check that it is complete: `(cd backups/<date> && shasum -a 256 -c MANIFEST.sha256)`.
3. Start TWRP (hold **Volume +** while plugging in the power).
4. Read the instructions and recent posts in the amonet [XDA thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/)
   before you write anything. It explains which partitions are safe to write on an unlocked Spot and how to unbrick it.
5. Never write `preloader`, `lk`, `tee` or `boot0`/`boot1` unless those instructions explicitly tell you to.

## Uninstall and back to stock

**Remove Spot Voice and Spot Clock, keep LineageOS:**

```bash
adb uninstall ai.pocket.heyclaude
adb uninstall ai.pocket.spotclock
```

Android then uses the LineageOS home screen again; it may ask which home app to use. Choose another screensaver
(or none) in Settings > Display > Screen saver. The assistant apps can be removed in Settings > Apps.

**Back to Fire OS:** in principle this is possible by writing the Fire OS partitions from your backup back in TWRP
(see [Restore from backup](#restore-from-backup)). It is **not automated** and was not tested in this project.
The bootloader stays unlocked either way.

## What the installer does for you

- `./install.sh verify` runs all the checks above, prints a fix for each `✗` and does a live test that opens voice mode.
- `./install.sh status` shows the settings (`.state/config.env`), the finished phases, the latest backup and the connected devices.
- When a phase fails, the installer stops, says which command runs it again and points to this chapter.
- Several problems are handled automatically: the Wi-Fi connection is switched on again after a reboot (with
  your OK), Aurora's hanging installer gets a fallback, a damaged download is renamed to `….bad` so the next run
  fetches it fresh, and an app with a different signature can be replaced after asking you.

## Check

After a fix, run:

```bash
./install.sh verify
```

It ends with `All checks passed.` and the live test reports `voice-mode button tapped`.

## If something goes wrong

If you are stuck, open an issue on [GitHub](https://github.com/Nachtfux/Echo_spot_second_life/issues) with:

1. which phase or chapter, and the exact command you ran,
2. the installer output around the error,
3. a log ([Collect logs](#collect-logs)), with private text removed,
4. your computer (macOS or Linux) and the assistant (Claude or ChatGPT).

Never attach your backup, login links, Wi-Fi details or serial numbers.

---
[← 8 · Train your own wake word](08-wakeword-training.md) · [Overview](../../README.md) · [10 · How it works →](10-architecture.md)
