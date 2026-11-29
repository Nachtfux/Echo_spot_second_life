# Echo Spot Second Life — maintainer spec

Single source of truth for contributors (and for the agents that helped build this repo).
User-facing docs live in `docs/en/` and `docs/de/`; this file defines the contracts they describe.

## 1. Goal

Turn an **Amazon Echo Spot, 1st gen (2017/2018, codename `rook`)** into an open device:
unlock → LineageOS 18.1 (Android 11) → a voice assistant that starts **Claude or ChatGPT
speech-to-speech (voice mode)** by wake word or by the middle button on top, plus offline voice commands (Spotify,
internet radio, timer, alarm) and a full-screen round clock. Everything is driven by **one script: `./install.sh`**.

Priorities: (1) voice control and S2S with Claude or ChatGPT, (2) reproducibility for beginners,
(3) honesty about what was tested.

## 2. Hard facts (verified on a real device, 2026-11-23/24)

| Item | Value |
|---|---|
| SoC / ABI | MediaTek MT8163, **armeabi-v7a (32-bit only)**, 2 GB RAM, `ro.config.low_ram=true` |
| Display | round, 480×480 px |
| Stock firmware tested | Fire OS 5.5.6.9, LK `c1c79aa-20220824_171625` |
| Hidden USB | micro-USB under a glued rubber cover on the back, between the power jack and the 3.5 mm audio jack. External power (original barrel PSU) must stay connected. |
| Fastboot entry | hold **all three top buttons** (vol −, action/mute, vol +) while plugging in power; screen shows "fastboot mode" |
| Unlock tool | amonet-rook **v2.0.0** (XDA thread https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/ — attachment needs an XDA login, so it is downloaded manually). Zip sha256 `be856ba4c880fc2b8664d326d7b9cbe8e2f74d2cc82718cc4aa6a895c0e2418f`. `amonet/bin/fastbrick.img` is 114294816 bytes. |
| macOS quirk | current `fastboot` refuses fastbrick.img (32 bytes over max-download-size) → use `fastboot -S 1G flash brick bin/fastbrick.img` (techo5 issue #394). Tested logic: `scripts/reference/unlock-rook-tested.sh`. First attempt prints `restricted on locked hw`, second attempt times out (= exploit running) → TWRP appears ~30 s later. |
| Recovery | TWRP 3.7.0_9-0 (from amonet) |
| ROM | LineageOS 18.1 rook **v0.3**: `https://github.com/amazon-oss/releases/releases/download/lineage-18.1-rook-v0.3/lineage-18.1-20251108-UNOFFICIAL-rook.zip`, sha256 `2755428c124df88ffd3bc6a9c36db16bbe3b7e639883fd1092dc839ac5ae9d13` (also published as `.sha256sum` next to it) |
| Flash sequence (TWRP, adb) | `twrp wipe cache` → `twrp wipe data` → `twrp wipe system` → `adb push <zip> /sdcard/` → verify sha256 on device → `twrp install /sdcard/<zip>` → `reboot` |
| Aurora Store | F-Droid `https://f-droid.org/repo/com.aurora.store_76.apk`, sha256 `fd9c75d90d0f4a7c132b9b4a5a2cf1992a45e03b8d8ff988b7dcfbc0db2c4d11`, signer SHA-256 `5c83c7672b929955dc0a1db89a5e6ae4389e2eae7ec939956041694e5815f532` |
| Claude app | `com.anthropic.claude` (Play, has armeabi-v7a split) |
| ChatGPT app | `com.openai.chatgpt` v1.2026.321, minSdk 29, has `config.armeabi_v7a.apk` split |
| Spotify | `com.spotify.music` (optional) |
| Aurora install quirk | the installer confirmation can hang on this ROM. Fallback (needs `adb root`, i.e. "Rooted debugging" on): pull `/data/data/com.aurora.store/cache/Downloads/<pkg>/<versionCode>/*.apk`, check all splits have the same signer with `apksigner verify --print-certs`, then `adb install-multiple`. |
| Vosk DE | `https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip` sha256 `b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43` |
| Vosk EN | `https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip` sha256 `30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498` |
| Weather | Open-Meteo forecast + geocoding (`https://geocoding-api.open-meteo.com/v1/search?name=<place>&count=1&language=<de|en>&format=json`), no key |
| No camera | GC0312 sensor + kernel drivers exist, but no camera HAL in LineageOS 18.1 → "0 cameras". Not fixable here. |
| Echo cancellation | the Amazon/MediaTek audio HAL supports Android's software AEC (`libaudiopreprocessing.so`, speaker output as echo reference), but LineageOS ships it switched off in `/vendor/etc/audio_effects.xml`. Phase `voice` enables it after `[y/N]` (needs root; original kept as `audio_effects.xml.orig-esl` on the Spot and `backups/audio_effects.xml.orig`; restored if the AEC does not load) → `SET_THRESHOLD --ez duplex true` (full duplex). Without it: EchoGuard half duplex, "Hey Claude" interrupts. |

## 3. Repo layout

```
install.sh                  single entry point (bash 3.2 compatible — macOS default bash!)
scripts/lib.sh              shared helpers (colors, prompts, adb wrappers, download+verify, state)
scripts/<phase>.sh          one file per phase, sourced by install.sh
scripts/build-apps.sh       builds both APKs into dist/
scripts/files/mtk-kpd.kl    key layout for the middle button (phase button)
scripts/reference/          tested one-off scripts kept for reference
apps/voice/                 Android app "Spot Voice" (package ai.pocket.heyclaude, Gradle, Kotlin)
apps/clock/                 Android app "Spot Clock" (package ai.pocket.spotclock, plain build.sh, Java 8 syntax, no lambdas)
training/                   openWakeWord training on a Mac (Apple Silicon) / Linux
models/                     trained wake/stop models (*.onnx, CC BY-NC-SA 4.0)
docs/en/, docs/de/          user docs (same files, same structure)
docs/images/                screenshots (PNG) and illustrations (SVG; text-bearing ones as *.en.svg / *.de.svg)
```

## 4. `install.sh` contract

```
./install.sh [phase ...] [options]
phases (in order): doctor unlock backup flash setup apps voice clock button verify
extra commands:    status | button-off | open-link | train | build | help
options: --assistant claude|chatgpt   --lang de|en   --place "<city>"   --device <serial|ip:port>
         --spotify | --no-spotify      --sensitivity high|normal|low
         --wake alexa|hey_jarvis|assistant|off
         --from-source   --dry-run   --yes   --force
```

* No phase given → run all phases in order, **skipping phases already marked done** in `.state/done/<phase>`
  (`--force` re-runs). Asks before each phase: `Run phase "flash" now? [Y/n/skip]`.
* A phase returns 0 (marked done), `PHASE_SKIPPED` (10, `lib.sh`: the user declined its main step inside the phase;
  not marked done, the run continues, the next run offers it again) or anything else (failed: the run stops).
  Only `button` uses `PHASE_SKIPPED` (its reboot question answered No).
* Config persists in `.state/config.env` (`CFG_KEYS`: ASSISTANT, LANG, PLACE, LAT, LON, DEVICE, SPOTIFY, TZ,
  SENSITIVITY, WAKE). First run asks for missing values interactively (assistant, language default from `$LANG`,
  weather place). `WAKE` is the wake mode (§5), set by `--wake` or asked in phase `voice` / `button`.
* `--dry-run` prints every command (`+ adb shell …`) instead of running it, and never touches the device.
  `./install.sh --dry-run` must work **without any device and without downloads** (use placeholders).
* UI language of the script follows `--lang` (de/en). All messages exist in both languages (small `msg()` helper).
* Safety: destructive steps (unlock, wipe/flash) require typing `YES`/`JA`, never just Enter. Before `unlock`:
  check exactly one fastboot device, product `ROOK`, `unlock_status false`, LK as above; abort otherwise.
  Before `flash`: adb state `recovery`, `ro.product.device=rook`, sha256 on device equals expected.
* Security-relevant device settings (accessibility service, notification access) are only set after an explicit
  `[y/N]` prompt (default No → script opens the settings screen and waits for the user instead).
* Login data is never passed on the command line. `open-link` reads a login/magic link with `read -s` and opens
  it on the Spot via `am start -a android.intent.action.VIEW -d "$link"`; never logs or stores it.
* Downloads go to `downloads/`, are verified by sha256, re-used when present.
* APKs: default = download `spot-voice.apk`, `spot-clock.apk` and `SHA256SUMS` from the latest GitHub release of
  `Nachtfux/Echo_spot_second_life`; `--from-source` = `scripts/build-apps.sh` (needs JDK 17 + Android SDK; script
  explains how to get them).
* Host support: macOS (tested), Linux (should work; untested). Uses `timeout`/`gtimeout` if present.

### Phase details

| Phase | Steps |
|---|---|
| doctor | check `adb`, `fastboot`, `curl`, `unzip`, `python3`, `shasum`/`sha256sum`; offer `brew install android-platform-tools` / `apt install adb fastboot`. Warn about USB hubs; recommend a direct port. |
| unlock | ask the user to download the amonet zip into `downloads/` (print thread URL); verify sha256; unzip; explain hidden port + 3-button fastboot entry (with image refs); wait for `fastboot devices`; pre-checks; send payload with `-S 1G` and timeout logic exactly as in the reference script; wait up to 6 min for `adb get-state == recovery`. |
| backup | in TWRP: dump every partition from `/proc/partitions` (mmcblk0 + boot0/boot1) with `adb exec-out dd`, write `MANIFEST.sha256`; keep in `backups/<date>/` (git-ignored, contains device-unique data — never share). Reuse logic of existing `scripts/backup.sh`. |
| flash | download LineageOS + verify; wipe/push/verify/install/reboot (see §2). Tell the user first boot takes ~5 min. |
| setup | guide on-device steps with clear numbered text: finish setup wizard, connect Wi-Fi, Settings → About → tap "Build number" 7× → Developer options → enable **USB debugging** and **Rooted debugging**, allow the Mac's key. Then via adb: locale (`settings put system system_locales de-DE|en-US` + `setprop persist.sys.locale`, then `setprop ctl.restart zygote` after a 6 s wait so settings flush), timezone (ask; default from host `/etc/localtime`), `wm density 120` (makes phone-sized apps usable on 480 px), `settings put system screen_off_timeout 60000`, install Aurora (verified), `adb tcpip 5555` and store `ip:5555` as DEVICE (cable can then be removed). Recommend screen lock "None". |
| apps | install the chosen assistant app (and Spotify if wanted) through Aurora: open `market://details?id=<pkg>` with `-p com.aurora.store`, user taps Install; script polls `pm list packages`; on timeout use the split-APK fallback (§2). Then tell the user to log in (Claude: email magic link → `./install.sh open-link`; ChatGPT: email+code on the device, or `scrcpy` for a big keyboard). |
| voice | install `spot-voice.apk`; push models to `/sdcard/Android/data/ai.pocket.heyclaude/files/` (claude → `hey_claude.onnx`+`danke_claude.onnx`; chatgpt → `hey_chatgpt.onnx`+`danke_chatgpt.onnx`); download+push Vosk model of the chosen language to `files/vosk-de/` or `files/vosk-en/` (folder contents, not the zip); `pm grant ai.pocket.heyclaude android.permission.RECORD_AUDIO`; `dumpsys deviceidle whitelist +ai.pocket.heyclaude`; accessibility service `ai.pocket.heyclaude/ai.pocket.heyclaude.launch.VoiceModeA11yService` (append to existing `enabled_accessibility_services`, set `accessibility_enabled 1`) after [y/N]; set assistant + language via broadcasts (§5); wake mode (`choose_wake_mode`: `--wake` or `WAKE`, else asked; recommended `alexa` when the key layout is active (`dumpsys input` shows `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl`), else `assistant`; warns when `alexa`/`hey_jarvis`/`off` would leave the assistant without the button); `SET_THRESHOLD` with `--ef wake 0.6 --ef stop 0.5 --ei frames 3/4/5` (sensitivity high/normal/low), `--ez duplex`, `--es wake_mode`, `--ef cmd_wake 0.5 --ei cmd_frames 2/3/4`; start `am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService`. |
| clock | install `spot-clock.apk`; notification listener `cmd notification allow_listener ai.pocket.spotclock/ai.pocket.spotclock.NowPlayingService` after [y/N]; `cmd package set-home-activity ai.pocket.spotclock/.ClockActivity`; screensaver: `settings put secure screensaver_components ai.pocket.spotclock/ai.pocket.spotclock.ClockDream`, `screensaver_enabled 1`, `screensaver_activate_on_sleep 1`, `screensaver_activate_on_dock 1`; geocode PLACE via Open-Meteo and `am start -n ai.pocket.spotclock/.ClockActivity --es lat <lat> --es lon <lon> --es place "<name>"`. |
| button | explain, `[y/N]` (default No, it reboots; No → `PHASE_SKIPPED`, plus a warning when `WAKE` is `alexa`/`hey_jarvis`/`off`); layout already active and no `--force` → only apply the wake mode. `ensure_root`; `choose_wake_mode button` (recommends `alexa`; a saved `assistant` is asked again unless `--wake` was given on this run); push `scripts/files/mtk-kpd.kl` to `/data/local/tmp/mtk-kpd.kl`, then as root `mkdir -p /data/system/devices/keylayout && cp … && chown system:system … && chmod 755/644 … && restorecon -R /data/system/devices`; warn that adb over Wi-Fi switches off; `reboot_and_wait` (`adbx reboot`, `ensure_device no-wifi-prompt` (USB fallback without the Wi-Fi question), wait for `sys.boot_completed`=1, then, if `DEVICE` is a network address but adb came back on USB, wait up to 30 s for a `wlan0` address and ask once to re-enable adb over Wi-Fi); `ensure_root` again (root does not survive the reboot); check `dumpsys input` for `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl`; apply the wake mode (`_voice_send_wake_mode`: start the service, wait up to 30 s for it in `dumpsys activity services`, send `SET_THRESHOLD --es wake_mode --ef cmd_wake --ei cmd_frames` up to 3 times until the newest `wakeMode=` log line since the first send (`logcat -T <device time>`) shows the mode; `[ok]` only then, else an EN/DE warning). Any failure after `choose_wake_mode` restores the previous `WAKE`. |
| button-off (command) | root; read the mode on the Spot (`wake_mode_on_spot`: `shared_prefs/hey_claude.xml` via root or `run-as`, else the last `wakeMode=` log line) and `WAKE`; if either is `alexa`/`hey_jarvis`/`off`, offer `assistant` (default Yes) and send it right away, before the reboot; `rm -f` the key layout; unmark `button`; reboot and check only if the layout was active. |
| verify | table of checks (✓/✗ + fix hint): packages installed, a11y enabled, listener allowed, home activity, models present, Vosk present, echo cancellation (`?` when off), WakeWordService running, middle button key layout active (`?` when not, never a failure), wake mode (from `wake_mode_on_spot`; `?` when unknown, when not `assistant` without the key layout, or when it differs from `WAKE`), assistant logged in (heuristic: app data size), then optional live test `am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW` and grep `adb logcat -d -s HeyClaude` for `voice-mode button tapped`. |

## 5. Voice app (`apps/voice`) contract

* Package stays `ai.pocket.heyclaude`; launcher label becomes **"Spot Voice"**.
* **Assistant profiles** (`Assistant.kt`): `CLAUDE`, `CHATGPT`, each with: id, display name, package, voice-button
  regex, voice-button exclusion regex (dictation etc.), mic-mute / mic-unmute label regexes, end-button regex,
  end-notification-action regex, assistant-name regex for spoken stop phrases, wake model file, stop model file.
  The regexes currently hard-coded in `launch/VoiceModeA11yService.kt`, `Prefs.kt` (`DEFAULT_VOICE_BUTTON_PATTERN`,
  `DICTATION_PATTERN`) and `EchoGuard.kt` (`STOP_PHRASE`) move into the profile. Claude values = current values.
  ChatGPT values are calibrated on the device with the existing `DUMP_NODES` broadcast.
* Selected via `Prefs.assistant` (default `claude`), UI switch in `MainActivity`, and broadcast
  `am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt|claude`
  (service reloads models without reinstall).
* **Command language**: `Prefs.commandLang` (`de`|`en`, default from system locale), broadcast
  `ai.pocket.heyclaude.SET_LANG --es lang de|en`. Vosk model dir `vosk-<lang>`. `CommandParser` interface with
  `GermanParser` (existing `VoiceCommands.parse` logic + `GermanNumbers`) and new `EnglishParser` (+ `EnglishNumbers`)
  producing the same `Action`s: play <query> (Spotify), radio <station>, radio off, pause/stop, resume, next,
  previous, louder/quieter (much louder), timer for <duration>, cancel timer, alarm/wake me at <time>
  (7, 7:30, "seven thirty", "half past seven", "quarter to eight", "6 am/pm"), cancel alarm.
  Spoken stop phrases in both languages ("danke Claude", "Claude stopp", "thank you Claude", "thanks ChatGPT",
  "stop ChatGPT", "bye …").
* Existing debug broadcasts stay (since v1.1 only `adb shell` may send them, see §5a; `QUERY_STATE` is peer-only):
  `RESUME`, `QUERY_STATE`, `MIC_MUTE`, `LEVEL_LOG`, `COMMAND --es text "…"`,
  `SET_THRESHOLD --ef wake 0.6 --ef stop 0.5 --ei frames 4`, `DUMP_NODES`, service action `TRIGGER_NOW`.
  `SET_THRESHOLD` also takes the session settings `--ez new_chat`, `--ez duplex`, `--es wake_in_session interrupt|end`,
  `--ei idle_sec` (3–120, default 10), `--ei park_sec` (0–600, default 60, 0 = end instead of parking), `--ez earcons`,
  and the wake mode: `--es wake_mode alexa|hey_jarvis|assistant|off` (any other value → log warning, ignored),
  `--ef cmd_wake` (command-word threshold, 0.05–0.99) and `--ei cmd_frames` (1–10). Every extra is optional. It logs
  `Thresholds: wake=… stop=… frames=… newChat=… duplex=… wakeInSession=… idle=…s park=…s earcons=… wakeMode=<mode>
  cmdWake=<thr>/<frames>`. Only the running service receives it (`SettingsReceiver` stores only `SET_ASSISTANT` /
  `SET_LANG`).
* **Wake mode** (`Prefs.wakeMode`, pref `wake_mode`, String; constants `WAKE_ALEXA`, `WAKE_JARVIS`, `WAKE_ASSISTANT`,
  `WAKE_OFF`, list `WAKE_MODES`; default and fallback for unknown values `assistant`): what listens outside a session.

  | `wake_mode` | listens for | after the word |
  |---|---|---|
  | `alexa` | `alexa_v0.1.onnx` (extra model on the shared features) | command → run; nothing said or no Vosk model → `QUIET`; other talk → `FALSE_ALARM`. Never the assistant. |
  | `hey_jarvis` | `hey_jarvis_v0.1.onnx` (extra model) | same as `alexa` |
  | `assistant` | the profile's `hey_<id>.onnx` (main model) | command → run; more than 2 words without command → `FALSE_ALARM`; else `LAUNCH` |
  | `off` | nothing, mic closed (`waitForTrigger()`) | – |

  `Prefs.isCommandWord(mode)` = `alexa`/`hey_jarvis`; `Prefs.commandWordModel(mode)` = `"<mode>_v0.1.onnx"` or null.
  Command-word values: pref `command_word_threshold` (Float, default 0.5, 0.05–0.99) and `command_word_frames`
  (Int, default 3, 1–10). `threshold` / `trigger_frames` stay the assistant wake word's values (also used during a
  session). The worker re-reads the mode every 25 frames (~2 s). A command-word model that cannot be attached →
  mic closed like `off` (`<model> (missing)`), no error state. The app's "Wake word" choice writes the pref; the
  threshold slider edits the active word's threshold.
* **Decision after a trigger** (`WakeDecision.kt`, plain Kotlin, tested by `WakeDecisionTest.kt`):
  `decide(mode, source: WAKE_WORD|BUTTON, cmd, hasAction)` → `RUN_COMMAND` | `FALSE_ALARM` | `QUIET` | `LAUNCH`.
  Rules in order: `BUTTON` → `LAUNCH`; command → `RUN_COMMAND`; command-word mode: blank/null → `QUIET`, else
  `FALSE_ALARM`; `off` → `QUIET`; `assistant`: more than `FALSE_ALARM_WORDS` (2) words → `FALSE_ALARM`, else `LAUNCH`.
  `QUIET` = log `<word> without a command -> nothing to do`, no tone, resume music we paused. Without a Vosk model a
  command word plays nothing at all (no earcon). `launchAssistant` clears a pending manual trigger, so a button press
  during the command capture cannot reopen the assistant after that session.
* **Middle button** (`CenterButton.kt`): the key layout `/data/system/devices/keylayout/mtk-kpd.kl` (installed by phase
  `button`, content in `scripts/files/mtk-kpd.kl`: `key 114 VOLUME_DOWN`, `key 116 F12 WAKE`, `key 138 HELP`) maps the
  middle button (kernel `KEY_POWER`) to `F12`. `VoiceModeA11yService.onKeyEvent` passes keys to `CenterButton.onKey`,
  which consumes only `F12`: released before 1 s → state `PAUSED`: end the session (reason `button`), otherwise high
  earcon + `WakeWordService.triggerNow` (source `BUTTON`); held ≥ 1 s → `GLOBAL_ACTION_LOCK_SCREEN`.
* Notification / app status while listening (`wakeStatus`): "Voice commands: %1$s · %2$s: middle button" /
  "Sprachbefehle: %1$s · %2$s: mittlere Taste", "Wake word: Hey %1$s" / "Wake-Word: Hey %1$s",
  "Wake word off · %1$s: middle button" / "Wake-Word aus · %1$s: mittlere Taste".
* Session behaviour (EchoGuard): every session is a new chat; hands-free until it ends. The wake word during a session
  means "listen to me" (continue a parked session, barge-in in half duplex), not "end". Nobody talks to the assistant
  for `idle_sec` (or it says it was not addressed) → parked: its mic muted, low tone; wake word or tapping its mic
  continues; `park_sec` parked → end. Never answered → end after `idle_sec`. Ends: stop-word model (always), transcript
  stop phrases (while the assistant hears the user), the middle button (short press after phase `button`; without it the
  power button turns the screen off), end button, leaving the app, 30 min cap, safety net
  (no `RESUME` for 31 min → end voice mode). Tones: high = listening, low = parked, falling double = ended.
* `STATE` broadcast to the clock additionally carries `--es assistant <display name>`.
* Unit tests (JVM, `app/src/test`): `WakeDecisionTest` (all modes × sources × command / "" / null / chatter /
  1–2 words), German and English parser tables, duration/clock parsing, profile regexes
  (Claude labels: "Mikrofon stummschalten", "Mikrofon-Stummschaltung aufheben", "Beenden", dictation "Spracheingabe
  starten" must NOT match the voice button).
* Versions: versionCode 10, versionName "1.0.0". Release signing from env (`ESL_KEYSTORE`, `ESL_KEYSTORE_PASS`,
  `ESL_KEY_ALIAS`, `ESL_KEY_PASS`), fallback = debug key.

## 5a. Voice command architecture (v1.1)

Paths below are relative to `apps/voice/app/src/main/java/ai/pocket/heyclaude/`. Contract files (`Action.kt`,
`CommandParser.kt`, `CommandExecutor.kt`, `speech/Utterance.kt`, the `Feedback`/`Earcon` declarations,
the `ClockClient` interface and data classes, `Evt.kt`) change only together with this section.

* **Flow**: wake/command word → `CommandSession.capture` (pause our music with a media key, clock state `active`,
  `Earcon.LISTEN`, overlay `LISTENING`, `VoskRecognizer.recognize` → `Heard(text, alternatives)`, log
  `Command heard: '…'`) → `CommandSession.handle` (parse, `WakeDecision.decide`) → `RUN_COMMAND`:
  `CommandExecutor.run` → `CommandResult` → overlay, then `Speech.feedback.speak(say)` or `earcon`, then music
  resume per `ResumePolicy` after the answer. `FALSE_ALARM` → NACK + resume, `QUIET` → resume, `LAUNCH` stays in
  `WakeWordService`. The mic is read through `AudioSource` (`MicSource` today; a WAV source can replace it).
* **Actions** (`command/Action.kt`, sealed): music `PlaySearch(query, kind: SearchKind = ANY)` (`ANY`, `ARTIST`,
  `ALBUM`, `SONG`, `PLAYLIST`), `Play`, `Pause`, `Next`, `Previous`, `WhatsPlaying`; radio `Radio(station)`,
  `RadioResume`, `RadioStop`, `RadioNext`; volume `Volume(steps)` (relative ±2/±4), `VolumeSet(level 0..10)`, `Mute`,
  `Unmute`; timer `Timer(seconds)`, `TimerCancel`, `TimerQuery`; alarm `Alarm(hour, minute, repeat = 0)` (day bitmask
  bit0 = Monday … bit6 = Sunday, `Repeat.ONCE/DAILY/WEEKDAYS/WEEKENDS`, `Repeat.of(isoDay)`), `AlarmCancel`,
  `AlarmQuery`, `Snooze(minutes = 0)` (0 = 9 min); info `TimeQuery`, `DateQuery(dayOffset)`, `WeatherQuery(dayOffset)`;
  sleep `SleepTimer(seconds)`, `SleepTimerCancel`; meta `Help`, `Nevermind`. `toString()` is final and compact
  (`Timer(300s)`, `Alarm(07:30 r=0x1f)`, `PlaySearch(album:thriller)`). "Stopp"/"Pause"/"Ruhe"/"aus" → `Pause`.
* **Parsers** (`CommandParser`): `parse`, `stationQuery`, plus `looksLikeCommand(text)` (default true) and
  `isIncomplete(text)` (default false).
* **Executor** (`command/CommandExecutor.kt`): handlers (`fun interface ActionHandler`) registered per action class by
  `clock/ClockActions`, `clock/InfoActions`, `media/MediaActions`; `Help` → say `Help`, `Nevermind` → silent. `run` is
  called on the main thread and answers exactly once on the main thread; unknown action → `Error(NOT_SUPPORTED)`,
  handler exception or no answer within 20 s → `Error(GENERIC)`. While the clock rings (`ClockState.ringing` or
  `ClockEvents.ringing`), `Pause`/`TimerCancel`/`AlarmCancel`/`Nevermind`/`RadioStop` only stop the ringing (silent,
  `RESUME`) and `Snooze` snoozes (`Snoozed(min)`). `CommandResult(say, earcon, resume = RESUME|KEEP_PAUSED|
  NEW_PLAYBACK, overlay, overlayKind, ok)`. v1.0 music rule kept: resume only after `Next`/`Previous`/`Volume`.
* **Speech** (`speech/`): `Utterance` (what is said, language-independent; `ErrorKind`, `WeatherCondition`) and
  `Feedback` (`speak`, `speakKeys`, `earcon(LISTEN|ACK|NACK|VOLUME)`, `stop`, `isSpeaking`; `done` always once on the
  main thread), installed in `Speech.feedback` by `Speech.init`. Interim `ToneFeedback` = the v1.0 ToneGenerator tones
  (`speak` → ACK, NACK for `Error`/`NotUnderstood`).
* **Clock** (`clock/ClockClient.kt`): `Clock.client` (`state()`, `setTimer`, `cancelTimer`, `setAlarm(h, m, repeat)`,
  `cancelAlarm`, `stopRinging`, `snooze`, `overlay(text, OverlayKind, ms)`, `media(MediaOp, …)`), `ClockState`,
  `WeatherInfo`/`WeatherDay`, `NowPlayingInfo`. Interim `BroadcastClockClient` = the v1.0 broadcasts `TIMER`, `ALARM`,
  `STOP_RINGING` (`setPackage`), no state. Planned clock API: ContentProvider `ai.pocket.spotclock.api` (methods
  `state`, `timer_set`, `timer_cancel`, `alarm_set`, `alarm_cancel`, `stop_ringing`, `snooze`, `overlay`, `media`;
  read DUMP, write SPOT), clock → voice broadcast `ai.pocket.heyclaude.CLOCK_EVENT` (`evt` = `now_playing` | `ringing` |
  `alarm_changed`) into `ClockEvents`.
* **Events** (`Evt.kt`): `EVT {"t":"<type>",…}` log lines (tag `HeyClaude`, INFO) for test scripts; types
  `capture_start`, `heard`, `decision`, `action`, `result`, `speak`, `speak_done`, `resume`, `spotify`, `radio`, `clock`,
  `error`, `feed`.
* **Receivers and permissions**: `ai.pocket.permission.SPOT` (`protectionLevel="signature"`) is declared and used by
  both apps (same signing key, any install order). `DebugReceiver` (registered with `android.permission.DUMP`, which
  `adb shell` holds): `RESUME`, `MIC_MUTE`, `LEVEL_LOG`, `COMMAND`, `SET_THRESHOLD` (log line unchanged), `SET_ASSISTANT`,
  `SET_LANG`. `PeerReceiver` (SPOT): `RESUME` (from our a11y service), `QUERY_STATE` (from the clock), `CLOCK_EVENT`.
  `SettingsReceiver` and the a11y `DUMP_NODES` receiver require DUMP. The app's own settings screen calls
  `WakeWordService.applySetting` instead of broadcasting. Voice `<queries>` also list `ai.pocket.spotclock` and
  `com.spotify.music`; voice uses `KILL_BACKGROUND_PROCESSES`.
* **Planned debug hooks** (DebugReceiver): `HEARD --es text` (run text as if heard after the command word),
  `FEED_WAV --es file <name in getExternalFilesDir("test")> --ez wake false|true` (via `AudioSource`), `SAY --es keys
  "a,b"` / `--es utter <name>`, `DUMP_STATE`. `HEARD`/`FEED_WAV` always use command-word semantics and never open the
  assistant.
* **Prefs**: `Prefs.sp(ctx)` is `internal`; each package keeps its own prefs object on top of it. Audio prompts
  (`.opus`) are stored uncompressed in the APK like the `.onnx` models.

## 6. Clock app (`apps/clock`) contract

* Label "Spot Clock". Strings in English (`res/values`) and German (`res/values-de`), chosen by system locale —
  includes complication labels (SUNRISE/AUFGANG, RAIN/REGEN, ALARM/WECKER …), weather descriptions, weekday/month
  formatting via `Locale.getDefault()`, apps screen button ("Back to clock"/"Zur Uhr").
* No personal default location anywhere (comments/examples use Berlin 52.52/13.40).
* Centre cap keeps showing assistant state; optional small assistant name from `STATE` extra.
* Same signing env vars as voice; versionCode 10, versionName "1.0.0" (`build.sh` reads `VERSION_CODE`/`VERSION_NAME`).
* Java 8 syntax, **no lambdas/method references** (android.jar lacks LambdaMetafactory with this toolchain).

## 7. Images (`docs/images/`)

Screenshots (480×480 PNG, round-masked, made with `adb exec-out screencap -p`): `shot-clock-day.png`,
`shot-clock-night.png`, `shot-now-playing.png`, `shot-timer.png`, `shot-apps.png`, `shot-claude-voice.png`,
`shot-chatgpt-voice.png`, `shot-voice-app.png`.
Illustrations (SVG, palette below, `*.en.svg` + `*.de.svg` when they contain words): `hero`, `spot-back-port`
(back view, hidden micro-USB between power and audio jack, cover removed), `fastboot-buttons` (3 top buttons held
while plugging power), `wiring` (computer ↔ USB ↔ Spot + power), `install-flow` (the 9 phases, which need hands),
`architecture` (mic → SilenceGate → openWakeWord (mel → embedding → classifiers) → Accessibility → Claude/ChatGPT
voice mode; EchoGuard; Vosk → Spotify/Radio/Timer/Alarm; Clock via STATE broadcast), `voice-session`
(timeline: wake word + beep → new chat, voice mode → Claude talks, user may talk over it (echo cancellation) → user talks → 10 s nobody talks: pause → stop word / "Stopp" / 1 min paused → home).
Palette: ivory `#FAF9F5`, dark `#141413`, accent `#D97757`, gray `#B0AEA5`; rounded, calm, lots of whitespace;
system-ui sans + a serif for headings. Must stay legible on GitHub light and dark backgrounds (use a filled
background card).

## 8. Docs outline (identical in `docs/en` and `docs/de`)

`README.md` / `README.de.md` (root): hero, what you get (with screenshots), what you need, **Quick start
(`git clone … && ./install.sh`)**, feature tour, links to chapters, limitations, credits, licence, disclaimer.
Chapters: `01-hardware.md`, `02-unlock.md`, `03-lineageos.md`, `04-setup.md`, `05-voice-assistant.md`
(Claude **and** ChatGPT S2S: how it works, switching, wake/stop words, echo guard, ending a conversation, tuning
thresholds), `06-voice-commands.md` (full command tables DE + EN), `07-clock.md`, `08-wakeword-training.md`,
`09-troubleshooting.md` (FAQ incl. camera, adb over Wi-Fi resets after reboot, false alarms, Aurora hang,
echo, recovery/unbrick via backup), `10-architecture.md`. Each chapter: goal, time needed, hands-on steps,
what `install.sh` does for you (exact phase), verify, troubleshooting links, prev/next nav, language switch link.

## 9. Privacy rules (never in the repo)

Wi-Fi names/passwords, e-mail addresses, login links/tokens, device serial numbers, LAN IPs (use
`192.168.x.y:5555` placeholders), the maintainer's home location, partition backups, personal chat content in
screenshots.

## 10. Honesty

Docs state what was tested: unlock + flash were done once on a real Spot on 2026-11-23 (macOS, Apple Silicon) and
are **not** re-run for every release; setup → verify phases are tested against a real device; Linux untested;
Windows not supported by `install.sh` (amonet itself ships `.bat/.ps1`). Third-party projects (amonet by R0rt1z2
and contributors, amazon-oss LineageOS, TWRP, openWakeWord, Vosk, Piper, Aurora Store, Open-Meteo,
radio-browser.info) are credited in `THIRD_PARTY.md`. Not affiliated with Amazon, Anthropic, OpenAI or Spotify.
