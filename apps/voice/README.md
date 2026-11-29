# Spot Voice (Android app)

Wake-word companion app for an Echo Spot (1st gen) running LineageOS 18.1 (Android 11).
It listens on the device with [openWakeWord](https://github.com/dscripka/openWakeWord) (ONNX Runtime),
wakes the screen, opens **Claude** or **ChatGPT** and taps its voice-mode button through an
accessibility service. Short offline voice commands (Spotify, radio, volume, timer, alarm, time, date, weather,
sleep timer) are recognised with [Vosk](https://alphacephei.com/vosk/) in German or English and answered with
pre-recorded voice prompts (no TTS on the device).

What listens outside a conversation is the **wake mode** (pref `wake_mode`): `alexa` or `hey_jarvis` (that
pre-trained word only starts the voice commands, never the assistant), `assistant` ("Hey Claude" / "Hey ChatGPT"
opens the assistant or runs a command; the default) or `off` (microphone closed). After `./install.sh button` the
middle button on top sends `F12`, which the accessibility service hands to `CenterButton`: a short press stops a
ringing timer or alarm, otherwise starts or ends a conversation; holding it for 1 s turns the screen off. For
"play …" the same accessibility service opens Spotify's search result and presses play (Spotify ignores remote play
requests); the pref `spotify_a11y` switches that off.

**App UI (v1.1).** Round full-screen pages for the 480 × 480 display, all texts in `res/values/strings.xml` and
`res/values-de/strings.xml` (Du form, no jargon: "Activation word" / "Aktivierungswort", "Sensitivity" /
"Empfindlichkeit"):

| Page | Content |
|---|---|
| Start (`MainActivity`) | status orb (`ui/StatusOrb`: breathing Clay ring = listening, still = conversation, red = problem, none = nothing listens), headline and hint from `ui/StatusModel` (e.g. "Listening for “Alexa”" · "Claude: middle button"; tapping the status starts, restarts or opens Setup), rows Activation word, Spoken answers (switch), Language, Assistant, then "Advanced ⌄". Opening the app starts the listener when the user wants it on. |
| Advanced (`ui/AdvancedActivity`) | sensitivity Low / Normal / High (`Prefs.Sensitivity`, sets both words like `--sensitivity`; no numbers), Start Spotify automatically (`spotify_a11y`), Chimes (`earcons`), Answer at volume 0 (`speech_mode` `alarm` instead of `assistant`), Test the microphone, Diagnostics |
| Test the microphone (`ui/MicTestActivity`) | level ring and "Detected" with the listener's threshold and frames; "Pause and test" stops listening for the test and starts it again afterwards |
| Diagnostics (`ui/DiagnosisActivity`) | state, live and peak score, wake status, model, threshold · frames, permissions, assistant app, Vosk model, last error, version; the Listening switch (`service_enabled`) and "Open Claude now" (`triggerNow`, source `BUTTON`) |
| Setup (`ui/SetupActivity`) | opens instead of Start while a permission is missing: microphone, accessibility service, display over other apps, one step at a time with "Open settings" / "Later" |

After boot `BootReceiver` starts the listener through the invisible `ui/BootStartActivity` (no flash on screen). The
launcher icon is a microphone on a dark disc with a Clay ring. "Remove animations" keeps the orb still; switches,
setup steps and the status are labelled for TalkBack.

**Tones.** One family of synthesized soft bell notes (`speech/Tones.kt`, no audio files): rising pair = listening
(command word `LISTEN` and the conversation's "I hear you"), the same pair falling = parked, three falling notes =
conversation ended, ACK up, NACK soft and down, one tick for the volume. `Earcons.kt` plays the three conversation
tones (pref `earcons`).

**Grammar helper process.** The grammar second pass of `VoskRecognizer` runs in `command/GrammarService`
(`android:process=":grammar"`, not exported), because libvosk now and then crashes natively during it on the
Spot. `GrammarClient` hands it the PCM over Binder (memory only), waits at most 2.5 s and keeps the first pass on a
timeout, a crash or while the helper is still loading; it rebinds after a crash. The helper holds a second copy of the
model (~100 MB) and releases it after 30 min without a request. Two processes in `ps` (`ai.pocket.heyclaude`,
`ai.pocket.heyclaude:grammar`) are normal.

The command flow (`CommandSession`), the contracts (`Action`, `CommandParser`, `CommandExecutor`, `Utterance`,
`Feedback`, `ClockClient`, `Evt`) and the debug hooks are specified in [docs/SPEC.md §5a](../../docs/SPEC.md#5a-voice-command-architecture-v11).

* Package `ai.pocket.heyclaude`, launcher label "Spot Voice", minSdk 26, targetSdk 30, `armeabi-v7a` only.
* End users don't need this file: `./install.sh` in the repo root builds or downloads the APK and sets
  everything up (phase `voice`). See [`docs/en/05-voice-assistant.md`](../../docs/en/05-voice-assistant.md)
  and [`docs/en/06-voice-commands.md`](../../docs/en/06-voice-commands.md).

## Build

Needs JDK 17 and the Android SDK (platform 34, build-tools). Set `ANDROID_HOME` or create
`local.properties` with `sdk.dir=…`.

```bash
./gradlew testDebugUnitTest assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

* The first build downloads the openWakeWord base models (`melspectrogram.onnx`, `embedding_model.onnx`,
  `hey_jarvis_v0.1.onnx`, `alexa_v0.1.onnx`) into `app/src/main/assets/models/`. They are
  CC BY-NC-SA 4.0 and therefore not committed.
* Release signing: set `ESL_KEYSTORE`, `ESL_KEYSTORE_PASS`, `ESL_KEY_ALIAS` and `ESL_KEY_PASS` to sign
  with your own key. Without all four the release APK is signed with the debug key (fine for sideloading).
* Unit tests (`app/src/test`, plain JVM): German/English command parsers, duration and clock parsing, miss handling
  (`looksLikeCommand`, `isIncomplete`), the Vosk result handling and the grammar pass, the command executor and the
  session flow, the speech composers, prompt coverage and lint (they read the committed `assets/prompts/<lang>/index.tsv`),
  artist matching, Spotify strategies, play routing, the clock client and events and the card texts (`ClockMathTest`),
  assistant label regexes, openWakeWord windowing, `WakeDecisionTest` (every wake mode × trigger source), the grammar
  helper protocol (`GrammarClientTest`) and the app UI logic (`StatusModelTest`, `SensitivityTest`,
  `TriggerCounterTest`). On 2026-11-29: 312 tests, 1 skipped.
* Assets besides the models: `assets/prompts/de|en/` (voice prompts, Ogg Opus, made with `tools/voice-prompts/`, see
  its README) and `assets/artists/seed.txt` (artist names from Wikidata, CC0, made with `tools/artists/fetch_seed.py`).
  Both are committed; the build does not create them.
* On-device tests: `scripts/test-voice.sh` (suites `heard`, `wav`, `wav_wake`, `spotify`, `clock`, `prompts`, `unit`),
  see [docs/en/10-architecture.md](../../docs/en/10-architecture.md#testing-on-the-spot).

## Model files on the device

Everything lives in `/sdcard/Android/data/ai.pocket.heyclaude/files/`:

| File / folder | Purpose |
|---|---|
| `hey_claude.onnx`, `hey_chatgpt.onnx` | wake word of the assistant (`hey_<id>.onnx`). Missing → in wake mode `assistant` the pre-trained "Alexa" opens the assistant (`alexa_v0.1 (fallback)`). |
| `alexa_v0.1.onnx`, `hey_jarvis_v0.1.onnx` | optional: command word of the wake modes `alexa` / `hey_jarvis`. Built into the APK (`assets/models/`); a file here takes precedence. Missing in both places → that mode keeps the mic closed like `off` (`alexa_v0.1 (missing)`). |
| `danke_claude.onnx`, `danke_chatgpt.onnx` | optional stop word that ends a conversation (`danke_<id>.onnx`). |
| `vosk-de/`, `vosk-en/` | unpacked Vosk model of the command language (`vosk-<lang>/am/…`). Missing → no voice commands. |

Wake/stop models are also looked up in `assets/models/`. After pushing new files, send `SET_ASSISTANT`
(even with the same id) to reload them; no reinstall needed.

## Assistants

`Assistant.kt` holds one profile per assistant (`claude` → `com.anthropic.claude`,
`chatgpt` → `com.openai.chatgpt`): voice-button and dictation-exclusion regexes, mic mute/unmute, end
button, end notification action, the name used in spoken stop phrases and the model file names. The
Claude labels were calibrated on a real Spot. The ChatGPT labels are best guesses: check them with
`DUMP_NODES` and adjust the profile.

Settings live in `shared_prefs/hey_claude.xml`, among them `wake_mode` (`alexa`, `hey_jarvis`, `assistant`, `off`;
unknown → `assistant`), `threshold` / `trigger_frames` (assistant wake word, also used during a conversation) and
`command_word_threshold` (default 0.5, 0.05–0.99) / `command_word_frames` (default 3, 1–10) for the command word (the
app's sensitivity levels write both pairs), `service_enabled` (listening on/off, survives reboots), `earcons`,
`speech_on` (default true), `speech_mode` (`assistant` default, `alarm`, `a11y`), `speech_gain` (0–2, default 1.0),
`spotify_a11y` (default true), `spotify_strategies` (default `S3,S4`), `artist_favourites` and the radio stations played
before (at most 12). Artists learned from now-playing reports (at most 300) are kept in an app-private file; all of this
stays on the Spot.

For quick experiments on a rooted device the prefs can override
`<id>_package`, `<id>_voice_button_pattern` and `<id>_new_chat_pattern`. Claude also still honours the older
`voice_button_pattern` and `new_chat_pattern` keys.

## Debug broadcasts

All of them: `adb shell am broadcast -p ai.pocket.heyclaude -a ai.pocket.heyclaude.<ACTION> …`

| Action | Extras | Effect |
|---|---|---|
| `SET_ASSISTANT` | `--es assistant claude\|chatgpt` | switch assistant, reload wake + stop models |
| `SET_LANG` | `--es lang de\|en` | switch command language, load `vosk-<lang>` |
| `SET_THRESHOLD` | `--ef wake 0.6 --ef stop 0.5 --ei frames 4`; `--es wake_mode alexa\|hey_jarvis\|assistant\|off`, `--ef cmd_wake 0.5`, `--ei cmd_frames 3`; `--ez duplex`, `--es wake_in_session interrupt\|end`, `--ei idle_sec`, `--ei park_sec`, `--ez earcons`, `--ez new_chat`; `--ez speech`, `--es speech_mode`, `--ez spotify_a11y` | assistant wake word and stop word; wake mode (invalid value → warning, ignored) and command word; conversation settings; speech and Spotify switches. Every extra is optional; logs `Thresholds: … wakeMode=… cmdWake=…/…` (and `Speech: on=… mode=… spotifyA11y=…` for the last three) |
| `SET_SPEECH` | `--ez on true\|false`, `--es mode assistant\|alarm\|a11y`, `--ef gain 1.0` | spoken answers on/off, output channel, gain (0–2) |
| `SET_MEDIA` | `--es spotify_strategies "S3,S4"`, `--ez spotify_a11y true\|false`, `--es artist_favourites "A; B"` | Spotify start order, taps in Spotify, favourite artists |
| `COMMAND` | `--es text "play queen"` | parse + run a voice command as if spoken (executor and answer only) |
| `HEARD` | `--es text "timer fünf minuten"` | the whole command path as if Vosk heard the text after the command word (never the assistant) |
| `FEED_WAV` | `--es file <name>.wav --ez wake false\|true` | a 16 kHz mono 16-bit WAV from `files/test/` replaces the mic (after the command word, or with the wake word) |
| `SAY` | `--es utter "TimerSet:300"` or `--es keys "p.time,v.hour.7,e.num.5"`, `--es lang de\|en` | speak an utterance (syntax: `speech/UtteranceSyntax.kt`) or raw prompt keys; logs `EVT speak_done` with `ms` and `first_ms` |
| `DUMP_STATE` | – | log one `EVT {"t":"state",…}` line |
| `RESUME` | – | listen for the wake word again |
| `MIC_MUTE` | `--ez on true\|false` | press the assistant's mic mute button (EchoGuard test) |
| `LEVEL_LOG` | `--ez on true\|false` | log mic and speaker levels |
| `DUMP_NODES` | – | dump the accessibility tree of all windows to logcat |

All of these need `android.permission.DUMP` (adb shell has it, apps do not). `SET_ASSISTANT` and `SET_LANG` are also
stored while the service is stopped (`SettingsReceiver`); the others only reach the running service. `QUERY_STATE`
(resend `STATE`) and `CLOCK_EVENT` are only accepted from holders of the signature permission `ai.pocket.permission.SPOT`,
i.e. Spot Clock.

Trigger a session without speaking:
`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW`

To the clock (`ai.pocket.spotclock`) the app sends `ai.pocket.heyclaude.STATE` with
`--es state off|listening|active`, `--es assistant Claude|ChatGPT` and `--es wake Alexa|"Hey Jarvis"|""` (the command
word for the clock's ringing hint). Timers, alarms, snooze, the overlay card (text built by `clock/ClockMath.kt`: line 1
with an optional icon token such as `:timer: `, optional `\n` + line 2 with the heard text in quotes, no emoji; see
[apps/clock/README.md](../clock/README.md#clock-api-clockapi-content-provider)), media commands and the weather go through
the clock's content provider `content://ai.pocket.spotclock.api` (`clock/ProviderClockClient.kt`); the v1.0 broadcasts
`TIMER` / `ALARM` / `STOP_RINGING` / `SNOOZE` are only the fallback.

## Logs

```bash
adb logcat -s HeyClaude OpenWakeWord
```

`HeyClaude` is the app's tag. `A11y: voice-mode button tapped` means the auto-tap worked.
`Wake word detected (word=alexa, …)` names the word that fired; `Word without a command -> nothing to do` is a
command word with nothing after it (no tone), `No command in '…' -> probably a false alarm, ignored` is room talk
(silent), `'…' sounds like a command, but none matched -> not understood` gets the spoken "not understood". The middle
button logs `Center button -> start conversation`, `Center button -> end conversation`,
`Center button -> stop the ringing timer|alarm (ok=…)` and `Center button held -> screen off`. The grammar helper logs
`Grammar pass via helper: N ms (decode N ms)` or `Grammar helper crashed|unavailable (…) after N ms -> first pass kept`.
Lines starting with `EVT {` are for `scripts/test-voice.sh` (`Evt.kt`).

## Code map

| Path | What |
|---|---|
| `WakeWordService.kt` | foreground service: mic → SilenceGate → openWakeWord (wake mode) → command or assistant launch |
| `CommandSession.kt` | after a trigger: duck/pause music, capture with Vosk, decide, run, answer, resume the music |
| `WakeDecision.kt` | what happens after a trigger: `RUN_COMMAND`, `NOT_UNDERSTOOD`, `FALSE_ALARM`, `QUIET` or `LAUNCH`, per wake mode and source (wake word or button), and `ResumeRule`; plain Kotlin |
| `CenterButton.kt` | middle button (`F12` from the key layout): short press stops ringing or starts/ends a conversation, hold 1 s = screen off |
| `Prefs.kt` | settings (assistant, language, wake mode, thresholds of wake word and command word, sensitivity levels, conversation) |
| `Assistant.kt` | assistant profiles (all assistant-specific labels and regexes) |
| `EchoGuard.kt` | duplex, parking and barge-in; ends conversations (stop phrase/word, middle button, parking, wake word with `wake_in_session end`) |
| `launch/` | `AssistantLauncher` (opens the app), `VoiceModeA11yService` (taps buttons, notices leaving, receives the middle button, presses play in Spotify) |
| `wake/` | openWakeWord port (mel → embedding → classifier) |
| `command/` | Vosk recognition (alternatives, capture window, grammar pass with `CommandGrammar` in the `:grammar` helper via `GrammarClient` / `GrammarService`), `GermanParser` / `EnglishParser` → `Action`, `CommandExecutor`, radio player and radio-browser lookup |
| `speech/` | `Utterance`, `Composer` (utterance → prompt keys), `PromptFeedback` (Opus clips + earcons via one AudioTrack), `Tones` (the tone family), `SpeechPrefs`, `SpeechDebug` (`SET_SPEECH`, `SAY`) |
| `media/` | `MediaActions` (music, radio, volume, sleep timer, `SET_MEDIA`), `SpotifyPlayer`, `ArtistMatcher` / `ArtistStore` / `Phonetics`, `MusicBrainz`, `StationStore`, `Volume` |
| `clock/` | `ClockClient` / `ProviderClockClient` (clock API), `ClockActions`, `InfoActions`, `ClockMath` (card texts), `ClockEvents` |
| `Evt.kt`, `DebugReceiver.kt`, `Hooks.kt` | EVT log lines; adb hooks (DUMP) and the peer receiver (SPOT); hooks between the areas |
| `Earcons.kt` | the conversation tones (listen, pause, end) from `speech/Tones.kt` |
| `MainActivity.kt` | start page: status orb, activation word, spoken answers, language, assistant |
| `ui/` | Advanced, mic test, Diagnostics, Setup, invisible boot start; `StatusModel` (plain Kotlin), shared tokens, widgets and icons (`SpotTokens`, `SpotUi`, `Widgets`, `SpotIcons`) |
