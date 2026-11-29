<sub>**English** · [Deutsch](../de/10-architecture.md)</sub>

# 10 · How it works

> **Goal:** understand how the parts fit together, so you can debug, extend or contribute · **Time:** about 20 minutes of reading · **Installer:** —

This chapter is for the curious and for developers. You do not need it to use the Spot.
It describes the code as it is; the contracts between the parts are in [docs/SPEC.md](../SPEC.md).

<p align="center">
  <img src="../images/architecture.en.svg" alt="How Spot Voice works: microphone, SilenceGate, openWakeWord with mel spectrogram, embedding and two classifiers, then Vosk and the command parser, either a local command or the accessibility service that opens Claude or ChatGPT voice mode; EchoGuard next to voice mode; Spot Clock receives the state" width="900">
</p>

## The big picture

| Part | Folder | What it is |
|---|---|---|
| **Spot Voice** | `apps/voice` | Android app (Kotlin, Gradle), package `ai.pocket.heyclaude`. Listens for the wake word, runs offline voice commands, opens Claude or ChatGPT voice mode and guards the conversation. |
| **Spot Clock** | `apps/clock` | Android app (Java 8, plain build script), package `ai.pocket.spotclock`. Home screen, screensaver, timers and alarms, weather, now playing. |
| **Installer** | `install.sh`, `scripts/` | Bash. Takes the Spot from Fire OS to a finished installation, in ten phases. |
| **Training** | `training/` | Trains the wake-word and stop-word models on a computer. |
| **Models** | `models/` | Trained `hey_<assistant>.onnx` and `danke_<assistant>.onnx` (CC BY-NC-SA 4.0). |

What runs where:

- On the Spot, **offline**: the wake word, the stop word, the speech recognition for voice commands, the spoken
  answers (recorded clips inside the app), timers and alarms.
- **Online**, with little data: the radio station lookup (only the spoken name goes to radio-browser.info), the
  weather (only the coordinates go to Open-Meteo), Spotify, and the artist lookup of Spotify's fallback (only the
  artist name goes to MusicBrainz).
- **In the cloud**: only the conversation itself, inside the official Claude or ChatGPT app, after the wake word.

## Spot Voice (`apps/voice`)

Package `ai.pocket.heyclaude`, launcher label "Spot Voice", minSdk 26, targetSdk 30, `armeabi-v7a` only.

| File | Role |
|---|---|
| `WakeWordService.kt` | foreground service with the listening loop |
| `CommandSession.kt` | everything after a trigger up to the answer: quiet the music, chime, hear (Vosk), decide, run, answer, bring the music back |
| `WakeDecision.kt` | what happens after a trigger (run a command, not understood, false alarm, nothing to do, open the assistant) and when the music comes back (`ResumeRule`); plain Kotlin, no Android imports |
| `CenterButton.kt` | the middle button as talk button: short press stops a ringing timer or alarm, otherwise starts or ends a conversation; hold 1 s = screen off |
| `wake/` | openWakeWord port: `SilenceGate`, `FeatureBuffer`, `OnnxFeatureModels`, `OpenWakeWordDetector` |
| `command/` | `VoiceCommands` and `VoskRecognizer` (Vosk with alternatives and the grammar pass, `CommandGrammar`), `GrammarClient` / `GrammarService` (the grammar pass in the helper process `:grammar`), `GermanParser` / `EnglishParser` → `Action`, `CommandExecutor` (runs an action through its handler), `RadioBrowser`, `RadioService` |
| `speech/` | the spoken answers: `Utterance` (what is said), `Composer` (utterance → prompt keys), `PromptFeedback` (plays the clips and the earcons), `Tones` (the tone family), `SpeechPrefs` (output mode, on/off, gain) |
| `media/` | `MediaActions` (music, radio, volume, sleep timer), `SpotifyPlayer` (start strategies), `ArtistMatcher` / `ArtistStore` (name correction), `StationStore` (stations played before), `MusicBrainz`, `Volume` |
| `clock/` | `ClockActions` and `InfoActions` (timer, alarm, snooze, time, date, weather), `ClockMath` (the texts of the cards on the clock), `ClockClient` (the clock API), `ClockEvents` (events from the clock) |
| `launch/` | `AssistantLauncher` (opens the app), `VoiceModeA11yService` (taps buttons, notices leaving, presses play in Spotify), `LaunchState` |
| `Evt.kt`, `DebugReceiver.kt` | `EVT {…}` log lines for the test scripts; the adb hooks (they need `android.permission.DUMP`) |
| `EchoGuard.kt`, `MicMeter.kt` | duplex (half duplex mutes the assistant while it talks), parking, barge-in and the end-of-conversation logic |
| `Earcons.kt`, `speech/Tones.kt` | one tone family of soft bell notes in D major, synthesized in code (no audio files): two rising notes "listening" (the same sound as after the command word), the same falling "parked", three falling notes "ended"; for voice commands a note up "done", a soft note down "error" and a short tick for the volume |
| `Assistant.kt` | one profile per assistant: package, labels, names, model files; `StopPhrases` (goodbyes, bare stop lines, "not addressed") |
| `Prefs.kt` | settings (assistant, command language, wake mode, thresholds of the wake word and the command word, the sensitivity levels `Sensitivity`, duplex, parking, tones, overrides) in `shared_prefs/hey_claude.xml` |
| `MainActivity.kt` | start page: round status (`ui/StatusOrb`, text from `ui/StatusModel`), activation word, spoken answers, language, assistant; starts listening when the app opens if it should be on |
| `ui/` | the other round full-screen pages: `AdvancedActivity` (sensitivity Low/Normal/High, Spotify, chimes, answer at volume 0), `MicTestActivity` (level ring, detection), `DiagnosisActivity` (state, values, permissions; the Listening switch, "Open Claude now"), `SetupActivity` (the missing permissions in turn), `BootStartActivity` (invisible start after boot); shared building blocks in `SpotTokens`, `SpotUi`, `Widgets`, `SpotIcons` |
| `BootReceiver.kt`, `SettingsReceiver.kt` | start after boot or update (through the invisible `BootStartActivity`, so the microphone service starts in the foreground); store `SET_ASSISTANT` / `SET_LANG` while the service is stopped |

### WakeWordService: the listening loop

A foreground service (type `microphone`) with a partial wake lock. Outside a conversation its worker thread looks at
the wake mode (`Prefs.wakeMode`: `alexa`, `hey_jarvis`, `assistant` or `off`; an unknown value counts as `assistant`).
In mode `off` it runs `waitForTrigger()`: the microphone stays closed
(log `Wake word off: mic closed, waiting for the button`) until the middle button or `TRIGGER_NOW` starts a
conversation, or the mode changes. In every other mode it runs `listen()`, this loop:

1. Open the microphone: 16 kHz, mono, 16 bit (`VOICE_RECOGNITION`, falling back to `MIC`).
2. Read 1280 samples (80 ms) at a time.
3. Pass the frame through the `SilenceGate`, then to the detector, which returns a score between 0 and 1. In the
   command-word modes `alexa` and `hey_jarvis` the detector still processes every frame (that keeps the shared
   features up to date), but the score that counts is the one of the extra model `<mode>_v0.1.onnx`
   (`extraScore`). In mode `assistant` it is the score of the main model, the assistant's wake word.
4. Ignore the first 12 frames (about 1 s) after every (re)start.
5. When the score stays above the threshold long enough (see [Trigger rule](#trigger-rule)), log
   `Wake word detected (word=…, score=…, threshold=…, frames=…)`, set the trigger source to `WAKE_WORD`, keep the
   microphone open and capture a possible voice command (`CommandSession.capture`: a short chime, then Vosk; the clock's
   light ring breathes meanwhile). Without a Vosk model there is nothing to capture (`cmd` = null): in mode `assistant` the two
   rising notes play before the assistant opens, in the command-word modes nothing plays at all. A manual trigger (middle button,
   `TRIGGER_NOW`, "Open Claude now" in the app's Diagnostics) sets the source to `BUTTON` and skips the command capture.
6. Decide with `WakeDecision.decide(mode, source, cmd, hasAction, looksLikeCommand)` (`CommandSession.handle`, rules
   below): run the command, say "not understood", ignore a false alarm, do nothing, or release the microphone and open
   the assistant. Only opening the assistant makes the state
   `PAUSED` (`launchAssistant`); after the other outcomes the loop goes straight back to step 1. Before that it sends
   `listening` to the clock, which ends the `active` state of the command capture.
7. While `PAUSED`, run the [stop listener](#stop-listener-listenforstop) on our own microphone (stop word ends the
   conversation, wake word means "listen to me") and EchoGuard.
8. Wait for the `RESUME` broadcast (sent when the conversation is over), at most 31 min (the 30 min session cap
   plus 60 s), then go back to step 1.

Every 25 frames (2 s) `listen()` checks whether the wake mode has changed and returns, so the worker starts again in
the new mode. If the command-word model cannot be attached, it logs an error once and behaves like `off`: only the
button starts a conversation. The app's Diagnostics then shows the model as `alexa_v0.1 (missing)` (or `hey_jarvis_v0.1 (missing)`).

`WakeDecision` (`WakeDecision.kt`, covered by `WakeDecisionTest.kt` for every mode and source) applies these rules in order:

| # | Condition | Outcome |
|---|---|---|
| 1 | source `BUTTON` | `LAUNCH`: open the assistant |
| 2 | the text is a command (`VoiceCommands.parseHeard`: the best text, then the Vosk alternatives) | `RUN_COMMAND` |
| 3 | command-word mode, nothing said or no Vosk model (`cmd` empty or null) | `QUIET`: log `Word without a command -> nothing to do`, no tone, resume music that was paused for the command |
| 4 | command-word mode, the text looks like a command (`CommandParser.looksLikeCommand`: starts with a command verb or names a timer, alarm, radio, volume, weather …) | `NOT_UNDERSTOOD`: say `NotUnderstood` ("Sorry, I didn't catch that."), resume music |
| 5 | command-word mode, any other text | `FALSE_ALARM`: silent, resume music |
| 6 | mode `off` (should not happen) | `QUIET` |
| 7 | mode `assistant`, more than `FALSE_ALARM_WORDS` (2) words | `NOT_UNDERSTOOD` or `FALSE_ALARM`, as in 4 and 5 |
| 8 | mode `assistant`, otherwise | `LAUNCH` |

A command word therefore never opens the assistant; only the button does. The test hooks `HEARD` and `FEED_WAV` use
`decideHeard`, which applies the command-word rules (mode `alexa` when the mode is `assistant` or `off`), so a test never
opens the assistant.

Microphone errors are retried with a back-off from 1 s up to 30 s. A `SET_ASSISTANT` broadcast makes the worker drop
and reload the models for the new assistant, also in the middle of a conversation.

### SilenceGate

The neural networks cost CPU on the MT8163. `SilenceGate` computes only the level (RMS) of each frame. While the room
is quiet it skips the networks. When sound starts, it replays the last 16 frames, so the detector is warm and the
beginning of the wake word is not lost. It stays open about 3 s after the last sound. The noise floor adapts, but is
capped: in a loud room (TV, music) the gate simply stays open.

### openWakeWord pipeline

`FeatureBuffer` is a faithful Kotlin port of the streaming path of openWakeWord 0.6.0, run with ONNX Runtime:

| Step | Model | Details |
|---|---|---|
| 1 | `melspectrogram.onnx` | the new 1280 samples plus 480 samples of history → mel frames (32 bins), transformed `x / 10 + 2`, appended to a 76-frame window |
| 2 | `embedding_model.onnx` | the last 76 mel frames → one 96-value embedding per 80 ms |
| 3 | classifier (`hey_claude.onnx` …) | the last 16 embeddings (16 × 96) → score |

`OpenWakeWordDetector` holds the main classifier (the assistant's wake model) and any number of **extra**
classifiers in a map keyed by model file name. `attachExtra(context, modelFile)` loads one (idempotent per file),
`extraScore(modelFile)` returns its score (0 when it is absent or not warm yet), and `close()` closes them all. The
extra models are the stop model `danke_<assistant>.onnx` during a conversation (`listenForStop` uses
`extraScore(stopModel)`) and, outside one, the command word `alexa_v0.1.onnx` or `hey_jarvis_v0.1.onnx`. All of them
**share** steps 1 and 2 with the main classifier, so there is no second mel or embedding run. An extra model may not
need more embeddings than the buffer keeps for the main model: `alexa`, `hey_jarvis`, `hey_claude` and `danke_claude`
take 16 × 96; `hey_chatgpt` takes 26, so 16 fits.
The score is 0 until the window holds only real embeddings.

Model lookup for the active assistant, in this order:

1. `/sdcard/Android/data/ai.pocket.heyclaude/files/hey_<assistant>.onnx` (pushed by the installer),
2. `assets/models/hey_<assistant>.onnx` inside the APK,
3. `assets/models/alexa_v0.1.onnx`, openWakeWord's pre-trained "Alexa" (wake word only).

Extra models use steps 1 and 2 only, without a fallback. The command words `alexa_v0.1.onnx` and
`hey_jarvis_v0.1.onnx` ship in the APK (the build downloads them into `assets/models/`).
A file that exists but does not load is logged and skipped. `apps/voice/tools/oww_reference.py` compares the app's
scores with the official openWakeWord package frame by frame.

### Trigger rule

| | Wake word | Command word (`alexa`, `hey_jarvis`) | Wake word during a conversation | Stop word |
|---|---|---|---|---|
| When | listening for the wake word (mode `assistant`) | listening outside a conversation, modes `alexa` and `hey_jarvis` | only while a conversation runs | only while a conversation runs |
| Rule | score > threshold on **N consecutive frames** | extra-model score > command-word threshold on **N consecutive frames** | the same rule as the wake word (same threshold, same N) | score > stop threshold on **2 consecutive frames** (ChatGPT: 3; `stopFrames` in `Assistant.kt`) |
| Defaults set by the installer | threshold 0.6, N = 3 / 4 / 5 for `--sensitivity high / normal / low` | threshold 0.5, N = 2 / 3 / 4 for `--sensitivity high / normal / low` | as the wake word | stop threshold 0.5 |
| Built-in defaults (no broadcast) | threshold 0.5, N = 4 | threshold 0.5, N = 3 (`command_word_threshold`, `command_word_frames`) | as the wake word | 0.5 |
| After a trigger | microphone released for the session | `CommandSession.capture`, then `WakeDecision` (never `LAUNCH`) | `EchoGuard.onWakeWord()` ("listen to me"), or end with `wake_in_session=end`; 3 s cooldown | `EchoGuard.endFromStopWord()`; 4 s cooldown for stop and wake word |

The number of frames matters much more than the threshold. Measurements: [chapter 8](08-wakeword-training.md#sensitivity-what-the-numbers-mean-on-the-spot),
for "Alexa" and "Hey Jarvis" [chapter 5](05-voice-assistant.md#false-alarms).
Change at runtime: `SET_THRESHOLD --ef wake 0.6 --ef stop 0.5 --ei frames 4`, for the command word
`SET_THRESHOLD --ef cmd_wake 0.5 --ei cmd_frames 3`.
While Spot Voice speaks an answer, and for 300 ms after it, the threshold of whichever word is listening is raised by
0.15 (at most 0.99; `WakeDecision.SPEAKING_BOOST`), so its own voice cannot trigger it. A trigger in that time still
works ("Alexa" said over the answer) and stops the answer (barge-in).

### Stop listener (`listenForStop`)

While the state is `PAUSED`, `WakeWordService.listenForStop` opens its own `AudioRecord` on the Spot's microphone,
with its own `SilenceGate`. The assistant's mute button only mutes the app's recording, so the stop listener hears
the room also while the assistant talks and while the conversation is parked.

- The wake classifier and the stop classifier (`danke_<assistant>.onnx`) score the same embeddings. Each has its own
  counter and cooldown, so "Hey Claude, stopp" can trigger both.
- Stop word → `EchoGuard.endFromStopWord()`. Log: `Stop word during conversation (score=…) -> end it`.
- Wake word → `EchoGuard.onWakeWord()`, or with `wake_in_session=end` → `endFromStopWord("wake word")`.
  Log: `Wake word during conversation (score=…) -> listen` (or `-> end it`).
- Without a stop model it logs `No stop word model (…); conversations end via the transcript, parking and the other end rules` once.
- Safety net: the deadline is `max(resume_timeout_s, 30 min + 60 s)`, so 31 min by default. When it passes,
  `EchoGuard.endFromTimeout()` ends the voice mode for real (reason `timeout`); 5 s later the service listens for
  the wake word again even without `RESUME`.
- Microphone trouble: it falls back to plain waiting for `RESUME`.

### After the wake word: commands with Vosk

`CommandSession` takes over while the microphone is still open. Every step logs an `EVT` line with the session
number `sid` ([Testing on the Spot](#testing-on-the-spot)).

1. **Capture** (`capture`): if Spot Voice is speaking, stop it (barge-in). Quiet the music: our own radio only ducks
   (`Hooks.duckForCapture`), other music (Spotify) is paused with a media key. Tell the clock `active` (a ringing alarm
   turns down), play `Earcon.LISTEN`, show the card `LISTENING` ("Listening", the light ring breathes). Without voice
   commands (no Vosk model) `Earcons.listenOn` (the same sound) plays instead, so the wake word is confirmed in both cases.
2. **Hear** (`VoskRecognizer.recognize`): feed the audio to Vosk (`vosk-model-small-de-0.15` or
   `vosk-model-small-en-us-0.15`, unpacked to `files/vosk-de/` or `files/vosk-en/`) with `setMaxAlternatives(3)`. The
   result is `Heard(text, alternatives)`, best text first. The capture window (`CaptureWindow` in `VoskResults.kt`):
   `""` if nobody speaks within 2 s; a final result that `CommandParser.isIncomplete` calls unfinished ("stell einen
   Timer auf", "play") waits up to 4 s more and is joined with the next one; 8 s at most. If the text is not empty, the
   clock shows it as a `HEARD` card (the light ring circles) while Spot Voice decides.
3. **Grammar pass**: the samples of the utterance stay in memory (`PcmBuffer`, never written). If the first pass gives
   no command (or only a one-word station such as "radio shop"), Vosk decodes the same samples again with a grammar of
   the command words (`CommandGrammar`: 552 German and 324 English words including `[unk]`, all checked against the
   model vocabularies). `GrammarPass.judge` takes the second text only if it has no `[unk]`, parses to an action
   without a free-form name (never `PlaySearch` or `Radio(station)`), has at most one word more and re-reads the first
   pass (one word always; two or three words share a key word; longer texts share at least half the words). Audio
   longer than 6 s or a first pass of more than 10 words is not decoded again. Log:
   `Grammar pass: 'heimat fünf minuten' -> 'timer fünf minuten' (accepted: …) … ms for … ms of audio`.
   The second pass runs in a process of its own, `ai.pocket.heyclaude:grammar` (`GrammarService`, not exported),
   because `libvosk` now and then crashes natively during it on the Spot's 32-bit build (SIGSEGV in openfst's lookahead
   composition; before, about 3 crashes in 40 passes, each one ended Spot Voice and lost the command). `GrammarClient`
   binds the helper once the main model is loaded, hands it the samples over Binder (in memory only, zeroed afterwards)
   and waits at most 2.5 s. On a timeout, a crash, or while the helper is still loading, the first reading stays
   (`Grammar helper … -> first pass kept`). After a crash it binds again after 1 s (with a growing delay); a watchdog
   ends a pass that hangs for more than 15 s. The helper holds its own copy of the model (about 100 MB) and frees it
   after 30 min without a request. Measured on the Spot: median pass 891 ms (at most 1410 ms); one real helper crash in
   39 passes left the main process running (same PID), and the helper was back with its model after 5.5 s.
4. **Decide** (`handle`): `CommandParser.parseHeard` tries the best text, then the alternatives, and returns the
   action and the text that parsed. Then `WakeDecision` (rules above).
5. **Run**: `CommandExecutor.run` hands the action to the handler registered for its class (`clock/ClockActions`,
   `clock/InfoActions`, `media/MediaActions`; `Help` says the help text, `Nevermind` is silent). A handler answers
   exactly once with a `CommandResult(say, earcon, resume, overlay, overlayKind, ok)`; an unknown action gives
   `Error(NOT_SUPPORTED)`, an exception or no answer within 20 s `Error(GENERIC)`. While the clock rings, `Pause`,
   `TimerCancel`, `AlarmCancel`, `Nevermind` and `RadioStop` only stop the ringing, and `Snooze` snoozes.
6. **Answer**: the card on the clock (`ClockMath.resultOverlay`: icon, what was done, below it the heard text in
   quotes; errors and "not understood" as `ERROR`), then `Speech.feedback.speak(say)` or the earcon
   ([Spoken answers](#spoken-answers-speech)).
7. **Music back**: 300 ms after the answer, `ResumeRule` restores what the capture held, per `ResumePolicy`: `RESUME`
   (unduck, media key play if we paused), `KEEP_PAUSED` (pause, radio off, failed play) or `NEW_PLAYBACK` (the command
   started music). A safety net counts the answer as finished after 20 s.

`GermanParser` and `EnglishParser` (the `CommandParser` of the command language) produce the same `Action`s: music
(`PlaySearch(query, kind)` with `ANY`, `ARTIST`, `ALBUM`, `SONG`, `PLAYLIST`; play, pause, next, previous, what's
playing), radio (station, resume, next, stop), volume (relative, `VolumeSet` 0–10, mute, unmute), timer (set, cancel,
query), alarm (`Alarm(hour, minute, repeat)` with a day mask, cancel, query, snooze), info (time, date, weather with a
day offset), sleep timer, help, never mind. Spelled letters and digits are joined ("s w r drei" → "swr3"). The
contracts are in [docs/SPEC.md §5a](../SPEC.md#5a-voice-command-architecture-v11).

Without a Vosk model the voice commands are off and the assistant opens directly.

### Spoken answers (`speech/`)

Spot Voice does not synthesize speech on the Spot. It plays short recorded clips that ship in the APK
(`assets/prompts/<lang>/`, Ogg Opus, mono, 24 kHz, about 20 kbps, stored uncompressed like the `.onnx` models):
about 610 German and 660 English clips, about 2 MB per language.

- `Utterance` says what to answer, independent of the language (`TimerSet(300)`, `AlarmSet(6, 30, repeat, dayOffset)`,
  `Weather(…)`, `Error(SPOTIFY_FAILED)`, `NotUnderstood` …). `Composer` (German or English) turns it into prompt keys:
  `TimeNow(19, 30)` → `p.time v.hour.19 e.num.30` ("Es ist" + "neunzehn Uhr" + "dreißig."). A whole-sentence clip
  (`w.timer_set.300`) is used when the set has one. `Durations.kt` rounds durations the way people say them.
- `PromptFeedback` (installed by `Speech.init`) decodes the clips with `MediaCodec` on the `spot-speech` thread (a
  PCM cache of about 3 MB, the most common clips decoded at start) and plays them, and the synthesized earcons, through
  one `AudioTrack`. Measured on the Spot: the first sound comes about 160–220 ms after the request. With speech off or a
  clip missing it answers with tones (ACK, NACK for errors).
- Output mode (prefs `speech_mode`, `speech_on`, `speech_gain`; `SET_SPEECH`, or the app, "Answer at volume 0" = `alarm`): `assistant` (default,
  `USAGE_ASSISTANT`, follows the music volume like an Echo), `alarm` (`USAGE_ALARM`, scaled with the music volume but at
  least 0.3) or `a11y` (`USAGE_ASSISTANCE_ACCESSIBILITY`; follows the music volume too). The earcons use the same
  mode. An earlier build declared `flagEnableAccessibilityVolume` so that answers had their own accessibility volume;
  that put a second slider into the volume panel while the hardware keys still moved the music volume, so the panel
  looked stuck at 50 %. It was removed.
- No clip contains "Alexa", "Jarvis", "Claude", "ChatGPT" or "alles klar" (lint in `phrases.py`, `verify.sh` and
  `PromptLintTest`), so the Spot cannot wake itself or another speaker. `PromptCoverageTest` composes every utterance
  (all times, durations, repeat masks, dates, temperatures, conditions and errors) and checks that every key exists.

**How the clips are made** (`tools/voice-prompts/`, on the maintainer's Mac, never on the Spot; neither the models
nor the tools ship in the app): `phrases.py` holds every key and its German and English text, `render.py` synthesizes,
post-processes and encodes the clips (backends `piper` and `kugel`), `verify.sh` checks the committed set, and
`PROMPTS.lock` records backend, voice, model hash, licence and parameters per language. Both languages:
[KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) `kugelaudio-0-open` (MIT), voice `clear` (German) and
`english_female` (English), with the sound preset "smart speaker" (high-pass at 140 Hz, −3 dB at 250 Hz,
+4 dB at 3 kHz, +3 dB at 9 kHz, light compression, 7 % faster). KugelAudio puts an inaudible AudioSeal watermark into
its output. The Piper backend (voices `de_DE-thorsten-medium`, `en_US-joe-medium`, CC0) made the earlier development
set and stays for quick test renders. `render.py` only accepts voices under CC0, public domain, CC BY or MIT. Details:
[tools/voice-prompts/README.md](../../tools/voice-prompts/README.md).

### Media: Spotify and radio

`media/MediaActions` handles music, radio, volume and the sleep timer.

- **Routing** (`PlayRouter`, from the name alone, without the network): "play radio" resumes the radio
  (`RADIO_RESUME`). `ALBUM`, `SONG`, `PLAYLIST` and `ARTIST` searches go to Spotify. For `ANY`: a stored station plays
  (`RADIO`); an exact artist match (score ≥ 0.99) goes to Spotify; a name that looks like a station (a station word
  such as radio, fm, welle, antenne, sender, a broadcaster such as swr, bbc, bigfm, or a code such as `swr3`) goes to
  radio-browser.info with the forgiving rule and never to Spotify (`RADIO`); a name whose only hint is a digit goes to
  the strict rule (exact name, at least 20 votes) and then Spotify (`RADIO_OR_SPOTIFY`), or to Spotify when a fuzzy
  artist match exists; everything else goes to Spotify (`SPOTIFY`). Log:
  `Play '<query>' -> RADIO|RADIO_OR_SPOTIFY|SPOTIFY|RADIO_RESUME (N ms)`.
- **Artist names** (`ArtistMatcher`, `Phonetics`, `ArtistStore`): for `ANY` and `ARTIST` searches the heard text and
  the Vosk alternatives are compared by sound with the artist list: about 1500 seed artists (`assets/artists/seed.txt`,
  from Wikidata, CC0, built by `tools/artists/fetch_seed.py`), up to 300 artists learned from the clock's now-playing
  reports (stored only on the Spot) and the favourites (pref `artist_favourites`). Log:
  `Artist: '<heard>' -> '<name>' (0.93)`.
- **Spotify** (`SpotifyPlayer`): a chain of start strategies, order from the pref `spotify_strategies`
  (`SET_MEDIA --es spotify_strategies "S3,S4"`, default `S3,S4`), 22 s budget in all. `S1` = the clock's media
  controller (`playFromSearch`), `S2` = `MEDIA_PLAY_FROM_SEARCH` to a freshly started Spotify, `S3` = open
  `spotify:search:<query>` and let `VoiceModeA11yService.tapSpotifyPlay` open the best result (exact name first, after
  3.5 s the top hit) and press play (a "Play" / "Wiedergeben" / "Playlist wiedergeben" button, the unlabelled green
  button in the row with "Follow" / "Folgen", or the first track after scrolling), `S4` = MusicBrainz artist id (only
  the name is sent) → `spotify:artist:<id>` → the same tap. `S4` runs only for `SearchKind.ARTIST` (an `ArtistMatcher`
  match or "play music by …"; otherwise it logs `not_artist`), and the MusicBrainz lookup starts only when `S4` runs. Success = a now-playing report of Spotify in state
  `PLAYING` with new metadata (without reports: other music active for 1 s); then back to the clock. Measured on the
  Spot with Spotify 9.2: `S1`, `S2` and the `spotify:artist:<id>:play` link are ignored by Spotify; `S3` starts artists,
  albums, songs and playlists in 6–13 s. The pref `spotify_a11y` (`SET_MEDIA --ez spotify_a11y false`, or the app
  switch "Start Spotify automatically" under Advanced) forbids the taps. Each attempt logs
  `EVT {"t":"spotify","strategy":"S3","result":"playing","ms":…}`.
- **Volume** (`Volume`): relative steps on `STREAM_MUSIC` (0–15), `VolumeSet` 0–10 scaled to it, mute remembers the
  level for unmute.
- **Sleep timer** (`SleepTimer`): stops the music after up to 24 h.

### Clock link (`clock/`)

`Clock.client` is a `ProviderClockClient`: it calls the clock's content provider `content://ai.pocket.spotclock.api`
(`state`, `timer_set`, `timer_cancel`, `alarm_set` with a repeat mask, `alarm_cancel`, `stop_ringing`, `snooze`,
`overlay`, `media`, `weather_refresh`). When the provider is missing it falls back to the v1.0 broadcasts
(`BroadcastClockClient`). The clock reports back with the broadcast `ai.pocket.heyclaude.CLOCK_EVENT` (`evt` =
`now_playing`, `ringing`, `alarm_changed`) into `ClockEvents`; the now-playing reports also tell `SpotifyPlayer` that
Spotify really plays. `ClockActions` and `InfoActions` turn timer, alarm, snooze, time, date and weather actions into
calls and answers; weather comes from the clock's cached Open-Meteo data (today and tomorrow; refreshed first when it is
older than 1 h, "no weather data" when it is older than 12 h, the current temperature only when it is at most 3 h
old). `ClockMath` builds the card texts following the clock's overlay protocol: line 1, optionally `\n` and line 2;
line 1 may start with an icon token such as `:timer: `
([apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider)); there is no emoji.

### Opening the assistant: AssistantLauncher and VoiceModeA11yService

There is no official deep link into the voice mode of the Claude or ChatGPT app. So Spot Voice opens the app and
taps the button, like a person would, with an accessibility service.

1. `AssistantLauncher` wakes the screen (10 s wake lock), marks a pending tap and starts the app: with "new chat each session" on and a `newChatUri` in the profile (Claude: `https://claude.ai/new`) as a package-restricted `ACTION_VIEW`, otherwise with its launch intent.
2. `VoiceModeA11yService` waits for the app's window, then every 400 ms (up to 8 tries, within 15 s):
   - If voice mode is already open (a mute or unmute button is visible), it takes over the session and unmutes if needed.
   - Otherwise it scores all nodes against the profile's voice-button regex: a matching content description beats a
     view id, which beats a short text; visible and clickable nodes win; nodes that match the exclusion regex
     (dictation, read aloud, mute …) are never tapped.
   - It clicks the node (or a clickable parent up to 6 levels up), or taps its centre with a gesture.
   - If nothing matches, it tries the "new chat" button once and gets 4 more tries. The candidates are logged.
3. It notices when the assistant leaves the foreground (1.5 s debounce) or the screen goes off. Then it fires the
   end action of the assistant's ongoing notification, if one was seen, and sends `RESUME`.
4. It offers EchoGuard four helpers: mute/unmute the assistant's mic, tell whether that mic is muted, press the end
   button, read the visible texts.

Every label comes from the `Assistant` profile. `DUMP_NODES` writes the whole accessibility tree to logcat.

### Middle button (`CenterButton`)

The kernel reports the middle button as `KEY_POWER`, which Android handles itself; apps never see it. The `button`
phase installs the key layout `/data/system/devices/keylayout/mtk-kpd.kl` for the Spot's key device `mtk-kpd`. It maps
scan code 116 to `F12` (with the `WAKE` flag) and also lists the other top keys (114 → `VOLUME_DOWN`, 138 → `HELP`),
because a key layout file replaces the default one for its device. Android does nothing with `F12`.
`VoiceModeA11yService` asks for key events (`flagRequestFilterKeyEvents`, `canRequestFilterKeyEvents`) and passes
every key to `CenterButton.onKey`, which consumes only `F12`:

- Released before 1 s while a timer or alarm rings: `Clock.client.stopRinging()` and nothing else
  (log `Center button -> stop the ringing timer|alarm (ok=…)`).
- Released before 1 s otherwise: if a conversation runs (state `PAUSED`), `EchoGuard.endFromStopWord("button")`
  (log `Center button -> end conversation`); otherwise the two rising notes and `WakeWordService.triggerNow`
  (log `Center button -> start conversation`), which reaches the worker as a manual trigger with source `BUTTON`.
- Held for 1 s or longer: `GLOBAL_ACTION_LOCK_SCREEN` (log `Center button held -> screen off`).

A press while the worker still captures a command after the word (state `LISTENING`) is kept as a pending manual
trigger. After a command, a false alarm or nothing, the next `listen()` takes it and opens the assistant ("Alexa",
then the button). If the word itself opens the assistant, `launchAssistant` drops the pending press, so it cannot
open the assistant again once that conversation is over.

Without the key layout the button stays the power button and this code never sees it. Without the accessibility
service nobody handles `F12`, so the button does nothing. `./install.sh button-off` deletes the file and reboots.

### EchoGuard

LineageOS ships the echo canceller switched off, the assistant apps record with `VOICE_RECOGNITION`, and the Spot's
audio HAL ignores the system microphone mute. Without the [echo cancellation](#echo-cancellation-audio_effectsxml)
step the assistant would hear itself and interrupt itself. EchoGuard runs while the state is `PAUSED`. The log line
`EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)` shows its settings.

| Task | How |
|---|---|
| Is the assistant speaking? | `Visualizer` on the output mix (session 0), peak/RMS mode, polled every 50 ms. Louder than −5500 mB = speaking, with a 700 ms tail for pauses between sentences. Without a Visualizer it falls back to `isMusicActive`. |
| Duplex | `Prefs.fullDuplex` (`--ez duplex`, set by the installer after the echo-cancellation step). Full duplex: never mute while the assistant speaks. Half duplex: while it speaks, tap the app's mute button ("Mikrofon stummschalten"); 700 ms after it stops, tap unmute. A mute you set yourself is never undone. |
| Wake word during the session | `onWakeWord()` ("listen to me", two rising notes). Parked → unmute (`wake word -> continue (unparked)`). Half duplex and muted by EchoGuard → unmute and do not mute again for 2.5 s although the assistant still talks (`wake word -> barge-in, mic open`); the assistant hears you and stops. Otherwise only the tone. For 800 ms after the wake word, our own tone does not count as the assistant speaking. |
| Is the user speaking? | `MicMeter` measures the room level in 20 ms frames (levels only, nothing stored). Mic activity counts only while it is recent (1.5 s), not within 600 ms after the assistant's voice (echo), and not while the assistant's mic is muted. It never resets the idle timer by itself. If Android hands it silence, the transcript is used instead. |
| Idle → park | Idle since the latest of: session start, the assistant's voice, new transcript text, the wake word. Limit: `idle_sec` (10 s); 20 s while someone is talking; 30 s while waiting for an answer (new transcript text more than 1.5 s after the assistant last spoke). Over the limit: if the assistant never spoke in this session → end (`no answer in 10 s`, typically a false wake); otherwise park (`parked (idle)`). |
| Not addressed | a new transcript line matches `StopPhrases.isNotAddressed` (see [below](#stop-phrases-in-the-transcript)) → park at once (`parked (not_addressed)`). |
| Parked | tap mute, two falling notes, `EchoGuard: parked (idle\|not_addressed) -> mic muted`. Chat and screen stay. Continue: wake word; the user unmutes by hand (`mic unmuted by hand -> unparked`); or, after idle parking, the assistant speaks more than 1 s after parking (`late answer -> unparked`, the mic opens when it has finished). After `park_sec` (60 s) parked → end (`parked 60 s`). With `park_sec 0` it ends instead of parking (`10 s idle` or `not addressed`). |
| Stop phrase | about every 500 ms, new on-screen texts of the assistant are matched against `Assistant.isStopPhrase` ([lists below](#stop-phrases-in-the-transcript)) → end (`stop phrase`). Only lines that are new since the voice-mode screen appeared count. |
| Session cap | 30 min after the voice-mode screen appeared → end (`30 min cap`). |
| End | `EchoGuard: end conversation (<reason>) -> end button`: unmute if EchoGuard muted, three falling notes, press the end button (`endButton` regex). If there is none, go home. Reasons: `stop phrase`, `stop word`, `wake word`, `no answer in 10 s`, `parked 60 s`, `30 min cap`, `timeout`. |
| Back to the clock | voice-mode screen gone for about 1.5 s → go home. The accessibility service sees the app leave and sends `RESUME`. |

The times in the log follow the settings: with `--ei idle_sec 15` the reason reads `no answer in 15 s`, and
`no answer in 20 s` or `30 s` when one of the longer limits applied.

<p align="center">
  <img src="../images/voice-session.en.svg" alt="Timeline of one voice conversation: Hey Claude, voice mode starts in a new chat within about 3 seconds, Claude speaks, you speak, and so on, without the wake word between questions. When nobody talks to Claude for 10 seconds, the conversation is parked; it ends with Danke Claude, after 60 seconds parked or with the middle button. Below: the light ring at the clock's rim shows the state" width="900">
</p>

### Stop phrases in the transcript

`StopPhrases` in `Assistant.kt` holds every phrase. All matches ignore case.

| Kind | Matches | Effect |
|---|---|---|
| Goodbye with the name | the name (`nameRegex`; Claude: claude, claud, klaud, clod, cloud, klod; ChatGPT: chat gpt, chatgbt, tschatt gpt …) with at most 3 spaces or punctuation marks next to one of these words. **Before** the name: danke, dankeschön, stopp, stop, tschüss, tschüs, ciao, ende, beenden, auf wiedersehen, bye, gute nacht, sei (jetzt / mal) still, ruhe, hör (jetzt) auf, das war's, thank you (very / so much), thanks (a lot), goodbye, good bye, see you, good night. **After** the name: stopp, stop, danke, tschüss, ende, beenden, aus, sei (jetzt) still, ruhe, hör (jetzt) auf, schluss, gute nacht, das war's, bye, goodbye, good night, that's all, that is all. | end |
| Bare stop line | a whole line, optionally with okay / ok / so / jetzt / bitte / na before and bitte / jetzt / please / now after: stopp, stop, halt, ruhe, schluss, aufhören, hör (jetzt / bitte) auf, beenden, beende, ende, tschüss, sei (jetzt / mal / bitte / doch) still / ruhig / leise, das war's, das wär's, danke das war's, nein danke, gute nacht, good night, stop it, be quiet, quiet, shut up, that's it, that's all, enough, bye, goodbye | end |
| The assistant goes quiet | anywhere in a line: ich bin (jetzt / ab jetzt / mal / ganz) still / ruhig / leise, ich sag(e) (jetzt) nichts mehr, ich halte (jetzt) den Mund, I'll / I will be / stay / keep quiet / silent | end |
| The assistant says goodbye | a whole line: (okay) tschüss, ciao, bis bald / später / dann / zum nächsten Mal, mach's gut, bye, goodbye, see you (later / soon), take care | end |
| Not addressed | anywhere in a line: klingt, als (ob) würdest du (gerade) mit …; da / hier redet / spricht / unterhält sich (gerade) jemand / wer / ihr; nicht an / für mich gerichtet / gemeint; ich lass(e) euch; sprichst / redest du (gerade) mit mir; ich bin da / hier, wenn du mich brauchst; sounds like you're / you are talking / speaking to / with; are you talking to me; I'll let you (two / guys) talk / chat | park |

Not a stop phrase: "Danke" alone, "Okay", "Warte", "Moment", "Pause", the name alone, "Hey Claude". Without the bare
stop lines and the quiet acknowledgement, Claude treated a bare "Stopp" as a pause: it muted itself and announced it
would check back in a few minutes. The regexes are covered by JVM tests (`AssistantTest.kt`).

### Echo cancellation (`audio_effects.xml`)

The Spot's audio HAL (Amazon/MediaTek) supports Android's software pre-processing, `libaudiopreprocessing.so`,
with the speaker output as the echo reference. LineageOS ships `/vendor/etc/audio_effects.xml` with these entries
commented out. `_voice_echo_cancel` in `scripts/voice.sh` switches them on:

1. If `adb shell dumpsys media.audio_flinger` already lists "Acoustic Echo Canceler", it reports "already on".
   Without root (`id -u` ≠ 0) it warns and skips. Otherwise it asks `[y/N]` (`--yes` answers No).
2. It pulls the file to `backups/audio_effects.xml.orig` (once) and patches a copy with `python3 -I`
   (`_voice_aec_patch`). The patch is idempotent and checks that the result is still valid XML.
3. It remounts `/` read-write, keeps the original on the Spot as `/vendor/etc/audio_effects.xml.orig-esl` (once),
   pushes the patched file, sets `chmod 644` and the SELinux label `u:object_r:vendor_configs_file:s0`, and remounts
   read-only.
4. `killall audioserver` restarts the audio service (no reboot). After 5 s it checks `dumpsys media.audio_flinger`
   again. If the echo canceller is not listed, it restores the original file.
5. The step runs before the listening service starts, because restarting the audio service would cut its microphone.
6. The result goes to Spot Voice as `SET_THRESHOLD --ez duplex true|false`. `./install.sh verify` shows the row
   `Echo cancellation on` (✓) or `off` (`?`, never a failure).

The patch adds:

```xml
<libraries>
    …
    <library name="pre_processing" path="libaudiopreprocessing.so"/>
</libraries>
<effects>
    …
    <effect name="aec" library="pre_processing" uuid="bb392ec0-8d4d-11e0-a896-0002a5d5c51b"/>
    <effect name="ns" library="pre_processing" uuid="c06c8400-8e06-11e0-9cb6-0002a5d5c51b"/>
</effects>
<!-- Echo Spot Second Life: echo cancellation -->
<preprocess>
    <stream type="voice_recognition">
        <apply effect="aec"/>
    </stream>
    <stream type="voice_communication">
        <apply effect="aec"/>
    </stream>
    <stream type="mic">
        <apply effect="aec"/>
    </stream>
</preprocess>
```

Only `aec` is applied; `ns` (noise suppression) is declared but not used. Tested on a real Spot on 2026-11-24 in
full duplex: Claude finished its answers without interrupting itself, and it could be interrupted. To undo it by
hand, see [chapter 5](05-voice-assistant.md#echo-cancellation-talking-over-the-assistant).

### RadioService

A foreground service (type `mediaPlayback`) with a `MediaPlayer` and a `MediaSession`. Because it has a media session,
the media keys (pause, resume) work as for Spotify, and Spot Clock shows the station name and logo on its now-playing
face. `RadioBrowser` searches radio-browser.info by name in one worldwide query (the 40 most-voted matches); within
each rule, stations from the country of the command language come first, then the most votes. It asks several
servers of the directory in turn (`de1`, `de2`, `fi1`, `at1`, `all.api.radio-browser.info`) with short timeouts, at
most 7.5 s per lookup; when none answers, the Spot says "no internet". Which "play X" requests reach the directory,
and with which rule, `PlayRouter` decides (see [Media](#media-spotify-and-radio)). `StationStore` keeps the
last 12 stations in the app's prefs: a known name plays without a lookup, "radio on" (`RadioResume`) plays the last one,
"next station" (`RadioNext`) cycles through them. While a command is captured, the radio only ducks. A short loss of
audio focus mutes it, a permanent one (another music app) ends it.

### Broadcasts

All broadcasts name the target package. Sent by Spot Voice:

| Broadcast | To | Extras | Meaning |
|---|---|---|---|
| `ai.pocket.heyclaude.STATE` | `ai.pocket.spotclock` | `state` = `off` / `listening` / `active`, `assistant` = display name, `wake` = command word for the ringing hint ("Alexa", "Hey Jarvis", empty) | `active` without a card makes the clock's light ring pulse slowly (conversation running) and ducks a ringing timer or alarm, for at most 15 s after the last `STATE` |
| `ai.pocket.spotclock.TIMER` | `ai.pocket.spotclock` | `seconds` (long, 0 = cancel) | timer (fallback when the clock API is missing) |
| `ai.pocket.spotclock.ALARM` | `ai.pocket.spotclock` | `hour`, `minute`, `repeat` (int, `hour -1` = cancel) | alarm (fallback) |
| `ai.pocket.spotclock.STOP_RINGING` | `ai.pocket.spotclock` | none | stop a ringing timer or alarm (fallback) |
| `ai.pocket.spotclock.SNOOZE` | `ai.pocket.spotclock` | `minutes` (int, default 9) | snooze (fallback) |

Sent by Spot Clock to Spot Voice, only to holders of `ai.pocket.permission.SPOT`: `ai.pocket.heyclaude.CLOCK_EVENT`
(`evt` = `now_playing` with `pkg`, `state`, `title`, `artist`, `album`; `ringing` with `kind`; `alarm_changed`) and
`ai.pocket.heyclaude.QUERY_STATE` (when a face appears).

**Receivers and permissions.** Both apps declare and use the signature permission `ai.pocket.permission.SPOT`, so
only apps signed with the same key can use the peer broadcasts and the clock API's write methods
(`scripts/build-apps.sh` checks that both APKs carry the same certificate). Every debug and settings broadcast needs
`android.permission.DUMP`: `adb shell` has it, other apps do not, so the installer and the adb commands in these docs
keep working. `QUERY_STATE`, `RESUME` from the accessibility service and `CLOCK_EVENT` go through the SPOT receiver;
`RESUME` also works from adb. Spot Clock accepts `STATE` only from holders of `ai.pocket.permission.SPOT` (Spot Voice)
or `android.permission.DUMP` (adb), so no other app can keep a ringing alarm quiet.

Received by Spot Voice (`adb shell am broadcast -p ai.pocket.heyclaude -a ai.pocket.heyclaude.<ACTION> …`):

| Action | Extras | Effect |
|---|---|---|
| `SET_ASSISTANT` | `--es assistant claude\|chatgpt` | switch assistant, reload wake and stop models |
| `SET_LANG` | `--es lang de\|en` | switch command language, load `vosk-<lang>` |
| `SET_THRESHOLD` | `--ef wake 0.6 --ef stop 0.5 --ei frames 4` | detection thresholds and frame count of the assistant's wake word and the stop word |
| `SET_THRESHOLD` | `--es wake_mode alexa\|hey_jarvis\|assistant\|off`, `--ef cmd_wake 0.5` (0.05–0.99), `--ei cmd_frames 3` (1–10) | [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button) (an invalid value is logged as a warning and ignored) and the command word's threshold and frames |
| `SET_THRESHOLD` | `--ez duplex true\|false`, `--es wake_in_session interrupt\|end`, `--ei idle_sec 10` (3–120), `--ei park_sec 60` (0–600, 0 = end instead of parking), `--ez earcons true\|false`, `--ez new_chat true\|false` | conversation settings ([chapter 5](05-voice-assistant.md#conversation-settings)); every extra is optional, the service logs `Thresholds: wake=… stop=… frames=… newChat=… duplex=… wakeInSession=… idle=…s park=…s earcons=… wakeMode=… cmdWake=…/…` |
| `SET_THRESHOLD` | `--ez speech true\|false`, `--es speech_mode assistant\|alarm\|a11y`, `--ez spotify_a11y true\|false` | the same switches as in the app; logged on a separate `Speech: on=… mode=… spotifyA11y=…` line |
| `SET_SPEECH` | `--ez on true\|false`, `--es mode assistant\|alarm\|a11y`, `--ef gain 1.0` (0–2) | spoken answers ([chapter 6](06-voice-commands.md#spoken-answers)); logs `Speech: on=… mode=… gain=…` |
| `SET_MEDIA` | `--es spotify_strategies "S3,S4"`, `--ez spotify_a11y true\|false`, `--es artist_favourites "A; B"` | Spotify start order, taps in Spotify, favourite artists for the name correction; logs `Media: spotify_strategies=… spotify_a11y=… favourites=…` |
| `COMMAND` | `--es text "…"` | parse and run a voice command as if spoken (executor and answer only, the music is not touched) |
| `HEARD` | `--es text "…"` | the whole path as if Vosk had heard the text after the command word: music pause, decision, answer, music back; never opens the assistant |
| `FEED_WAV` | `--es file <name>.wav --ez wake false\|true` | a 16 kHz mono 16-bit WAV from `files/test/` replaces the microphone: `false` = after the command word (Vosk only), `true` = with the wake word, in real time |
| `SAY` | `--es utter "TimerSet:300"` or `--es keys "p.time,v.hour.19,e.num.30"`, optional `--es lang de\|en` | speak an utterance or raw prompt keys; logs `EVT speak` and `EVT speak_done` with `ms` and `first_ms` (time to the first sound) |
| `DUMP_STATE` | – | one `EVT {"t":"state",…}` line: wake mode, language, last heard text and outcome, speaking, music, volume, clock |
| `RESUME` | – | listen for the wake word again |
| `MIC_MUTE` | `--ez on true\|false` | press the assistant's mute button (EchoGuard test) |
| `LEVEL_LOG` | `--ez on true\|false` | log microphone and speaker levels |
| `DUMP_NODES` | – | dump the accessibility tree of all windows to logcat |

`QUERY_STATE` is no longer accepted from adb (only from Spot Clock). Since version 1.1 all of the actions above need
`android.permission.DUMP`, so they only work from `adb shell`.

Start a session without speaking:
`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW`.
The middle button takes the same path (`WakeWordService.triggerNow`).

## Spot Clock (`apps/clock`)

Package `ai.pocket.spotclock`, label "Spot Clock" (German "Spot-Uhr"). It is the home screen and the screensaver.

| Class | Role |
|---|---|
| `ClockView` | picks the face and stacks the layers, in a 480-unit coordinate space: face, timer, light ring, card. Ticks once a second (day), once a minute (night) and at 30 fps only while something moves; it stops while it is not visible. Reads the light sensor and the touch zones (Stop, Snooze, music buttons, the night's big time, apps screen; a swipe is not a tap). For TalkBack it describes itself as "It is 21:17" or "Ringing – double-tap to stop". |
| `Theme` | the design tokens: colours (Slate, Ivory, Gray, Clay only for activity, red only for errors), opacity steps, type (Noto Serif for big numbers, Roboto otherwise, never below 13 px), round grid, motion; `Theme.motion()` is false when "Remove animations" is on. |
| `FacePainter`, `NightPainter`, `MusicPainter`, `RingingPainter` | day face (four complications: sun, weather, rain ring, date; ticks and complications cached in one layer per minute), night face (everything in Clay on black, tap = time big for 3 s), now playing (round cover, progress on the rim, a tap shows previous / play-pause / next for 4 s, paused = dimmed cover, play icon, "Paused"), ringing face (big Stop button, hints, Snooze for alarms). |
| `TimerLayer`, `RingPainter`, `CardPainter` | the timer arc and the capsules at the top (time left) and the bottom (alarm, snooze, missed); the light ring at the rim (`LISTENING` breathes, `HEARD` circles, `OK`/`MUSIC`/`INFO` run briefly and fade, `ERROR` one red pulse, state `active` without a card a slow pulse, no ring for `VOLUME`); the info card, the "Listening" card and the volume dial. |
| `OverlayText`, `UiText`, `RoundLayout` | plain Java without Android: overlay text parsing (icon token, two lines, volume), computed texts (timer length with units, greeting), the apps screen rows. Checked by `UiLogicTest` in `test.sh`. |
| `Overlay`, `Changes` | the current card (a new one replaces the old one at once); change notifications to the faces and the ring service. |
| `VoiceLink` | receives `STATE` (state and the `wake` word for the ringing hint) and sends `QUERY_STATE` when a face appears; sends `CLOCK_EVENT` to Spot Voice. Also receives the test hook `DEBUG_LUX` (only with `android.permission.DUMP`, so from `adb shell`): `--ef lux 0` replaces the light sensor and shows the night face, `--ef lux -1` hands back to the sensor. |
| `ClockApi` | the content provider `content://ai.pocket.spotclock.api` for Spot Voice and adb (methods in [apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider)); callers need `ai.pocket.permission.SPOT` or `android.permission.DUMP`. |
| light sensor (in `ClockView`) | room light in four levels (bounds 4, 30, 250 lux) → screen brightness 5 %, 25 %, 60 % or the system setting. The darkest level shows the night face. Without a light sensor: night face from 22:00 to 07:00. |
| `Weather` | Open-Meteo forecast (no key) for the stored coordinates; at most every 15 minutes, retry after 60 s, cached for restarts. WMO weather code → label and icon. No default location. |
| `NowPlayingService`, `NowPlaying` | a notification listener, because that is what Android requires to read other apps' media sessions. Reads title, artist, cover and position only; notifications are ignored. The face stays for 20 s after a pause. |
| `Timers`, `AlarmFire`, `BootReceiver`, `RingService` | one timer, one alarm (with a repeat day mask) and one snooze, set through `ClockApi` or broadcast, fired by `AlarmManager` (exact, allowed while idle). After boot, an app update or a change of time or time zone they are scheduled again; a one-off alarm that passed while the Spot was off shows as missed. `RingService` takes transient audio focus (music pauses and comes back), ramps the alarm sound from 25 % to 100 % over 30 s, ducks to 15 % while Spot Voice listens (`STATE active`, at most 15 s after the last `STATE`), rings at most 10 min (alarm) or 3 min (timer) and brings the clock to the front. While the ringing face is in front, the notification sits in a low-importance channel, so nothing pops up over the Stop button. |
| `ClockDream` | the same face as a `DreamService` (screensaver). |
| `ClockActivity` | the clock as an activity (home or app), takes the location (`--es lat --es lon --es place`), sets the brightness. A tap stops ringing, opens the apps screen (as home) or closes the clock (as app). |
| `AppsActivity` | apps screen in the clock's look: two apps at the top, three per row below, fitted to the circle and smaller and faded towards the edge; favourites first (Claude, Spotify, Spot Voice, ChatGPT, Aurora, Settings); opens at most as bright as the clock; the list ends above the "Back to clock" capsule. |

Texts are in `res/values` (English) and `res/values-de` (German) and follow the system language; times are always 24-hour. Every class with its role: [apps/clock/README.md](../../apps/clock/README.md#code-map).

## The installer (`install.sh`)

<p align="center">
  <img src="../images/install-flow.en.svg" alt="The ten phases of ./install.sh: doctor, then unlock, backup, flash (once, with the USB cable), setup and apps (Android setup, hands needed), voice, clock, button (optional), verify (repeatable, over Wi-Fi)" width="900">
</p>

```
install.sh                  entry point: options, phase table, run order, commands
scripts/lib.sh              shared helpers (output, prompts, adb/fastboot wrappers, downloads, state)
scripts/doctor.sh           phase_doctor     ┐
scripts/unlock.sh           phase_unlock     │
scripts/backup.sh           phase_backup     │
scripts/flash.sh            phase_flash      │ one file per phase,
scripts/setup.sh            phase_setup      │ each defines phase_<name>
scripts/apps.sh             phase_apps       │
scripts/voice.sh            phase_voice      │ (and phase_button)
scripts/clock.sh            phase_clock      │
scripts/verify.sh           phase_verify     ┘
scripts/build-apps.sh       build_apps (./install.sh build, --from-source)
scripts/files/mtk-kpd.kl    key layout for the middle button (./install.sh button)
scripts/reference/          unlock-rook-tested.sh, the unlock script tested on the device
```

How a run works:

1. `install.sh` finds the repository from its own path (it works from any folder) and loads `lib.sh` and all phase files.
   Running a phase file directly (`bash scripts/voice.sh`) runs `./install.sh voice`.
2. It reads `.state/config.env`, applies the options and asks for missing values (language, assistant, weather place).
3. Phases run in their fixed order. Without phases on the command line, finished phases are skipped and you are asked
   `Run phase "X" now? [Y/n/skip]` before each one. Phases you name explicitly always run, without that question.
4. A phase that returns success is marked in `.state/done/<phase>`. A failed phase stops the run and prints how to
   run it again. A phase that you declined inside it returns `PHASE_SKIPPED` (10, `lib.sh`): it is not marked done, the
   run goes on, and the next `./install.sh` offers it again (`Phase "button" skipped - not marked done, …`). Only the
   `button` phase does this, when you answer No to its restart question.

| Topic | How it is done |
|---|---|
| State | `.state/config.env` holds `ASSISTANT`, `LANG`, `PLACE`, `LAT`, `LON`, `DEVICE`, `SPOTIFY`, `TZ`, `SENSITIVITY`, `WAKE` (the wake mode, `--wake`) as `KEY="value"`. It is read line by line, never sourced, into `CFG_*` variables (so `LANG` and `TZ` never clobber the environment). `ESL_STATE_DIR` moves the folder. |
| Dry run | every device, network and build action goes through a few wrappers (`adbx`, `adb_q`, `adb_t`, `fb_t`, `run`, `download`). With `--dry-run` they print `+ command` and return placeholders. A dry run touches no device, downloads nothing and writes no state. |
| Languages | every message exists in English and German: `L "English" "Deutsch"`. `--lang` chooses. |
| Safety | unlock and flash need a typed `YES`/`JA` (`--yes` alone never confirms them). Read-only pre-checks before unlock and flash. `guard_write` refuses every write to a block device and every flash, erase, format or wipe that names `preloader`, `lk`, `tee` or `boot0`/`boot1`. Accessibility and notification access only after `[y/N]`. `open-link` reads the link hidden, sends it to the Spot via stdin and never stores it. |
| Downloads | to `downloads/`, sha256-checked, reused when present, renamed to `.bad` when wrong. |
| Portability | bash 3.2 (macOS default): no associative arrays, no `mapfile`, no `${var,,}`, `"${arr[@]+…}"` for empty arrays. A built-in fallback when GNU `timeout` is missing. |

Excerpt of a real dry run (`./install.sh --dry-run --yes --lang en --assistant claude --place Berlin --sensitivity low voice`):

```
==> Select assistant, language and thresholds
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant claude
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 5 --ez duplex false --es wake_mode assistant --ef cmd_wake 0.5 --ei cmd_frames 4
[ok] assistant=claude, language=en, wake=0.6/5 frames (low), stop=0.5
[ok] Wake mode assistant: Hey Claude → Claude + commands (threshold/frames 0.6/5)
     half duplex: say "Hey Claude" to interrupt the assistant
+ adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
[ok] Spot Voice is listening.
```

## Training pipeline (`training/`)

`train.sh` runs everything in one command; [chapter 8](08-wakeword-training.md) explains how to use it.

| Piece | Role |
|---|---|
| `setup.sh` | uv venv with Python 3.11 and the exact tested versions (`constraints.txt`); clones openWakeWord and piper-sample-generator at pinned commits; applies `patches/`; downloads voices and feature models (sha256). Idempotent. |
| `patches/` | openWakeWord `data.py`: no DeepPhonemizer (its download is gone), pronunciations from the word file. `train.py`: DataLoader without worker processes (macOS), no accidental TFLite export. |
| `piper_shim/` | lets openWakeWord's `train.py` use piper-sample-generator v3 with an English (904 speakers) and a German (236 speakers) voice; `german_words` decides which voice reads a phrase. |
| `fetch_features.py`, `prep_data.py` | two 4 GB parts of the ACAV100M negative features via HTTP range requests; room impulse responses and music for augmentation. |
| `make_configs.py` | one config per model from the word file; removes outdated clips and features. |
| `evaluate.py` | runs mel → embedding → classifier exactly like the app and reports recall, near-miss and false alarms per hour. |

## Build and signing

| | Spot Voice | Spot Clock |
|---|---|---|
| Build | Gradle 8.10.2, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17 | `apps/clock/build.sh`: aapt2 → javac → d8 → zipalign → apksigner, no Gradle |
| Command | `cd apps/voice && ./gradlew testDebugUnitTest assembleRelease` | `cd apps/clock && VERSION_CODE=11 VERSION_NAME=1.1.0 bash build.sh` |
| Output | `app/build/outputs/apk/release/app-release.apk` | `build/spot-clock.apk` |
| Notes | the first build downloads openWakeWord's `melspectrogram.onnx`, `embedding_model.onnx`, `hey_jarvis_v0.1.onnx` and `alexa_v0.1.onnx` into `assets/models/` (CC BY-NC-SA 4.0, not committed). Dependencies: ONNX Runtime Android 1.20.0, Vosk Android 0.3.75. | Java 8 syntax and **no lambdas or method references**: compiled with javac against `android.jar`, which lacks `LambdaMetafactory` with this toolchain. Use anonymous classes. |

`./install.sh build` (or `scripts/build-apps.sh`) builds both into `dist/spot-voice.apk`, `dist/spot-clock.apk` and
`dist/SHA256SUMS`. `--from-source` uses that instead of the release download. The clock's plain Java logic is checked
without a device by `cd apps/clock && ./test.sh` (`AlarmMathTest` and `UiLogicTest`). You need JDK 17 or newer and the Android
SDK with platforms android-34 and android-30 plus build-tools.

**Signing.** With all four variables `ESL_KEYSTORE`, `ESL_KEYSTORE_PASS`, `ESL_KEY_ALIAS` and `ESL_KEY_PASS` set, both
builds sign with that key; otherwise with the local debug key. The release APKs on GitHub (`spot-voice.apk`,
`spot-clock.apk`, `SHA256SUMS`) are signed with the project's release key. Check a download:

```bash
apksigner verify --print-certs spot-voice.apk
```

The line `Signer #1 certificate SHA-256 digest` must read
`4804b0ebd063a5828a38325adda7e893c506fe19c8c8e9964b46afdcdbb4a40e`
(the same as `48:04:B0:EB:D0:63:A5:82:8A:38:32:5A:DD:A7:E8:93:C5:06:FE:19:C8:C8:E9:96:4B:46:AF:DC:DB:B4:A4:0E`).

> [!NOTE]
> Android only updates an app with the same signature. Switching between the release APK and a self-built one
> (debug key) needs an uninstall first; the installer offers it, but the app's settings and its accessibility
> permission are lost and must be set again (`./install.sh voice` does that).
>
> Both apps also declare the signature permission `ai.pocket.permission.SPOT`, so Spot Voice and Spot Clock must have
> the same signer: both from the release, or both with `--from-source`. If they differ, Android refuses the second one
> (`INSTALL_FAILED_DUPLICATE_PERMISSION`); uninstalling that app does not help, because the other one holds the
> permission. The installer explains this and offers to uninstall the other app (default: no); then install that one
> again the same way (`./install.sh clock` or `./install.sh voice`, with `--from-source` if you build).

## Android 11 constraints and how we deal with them

| Constraint | What it means here | What the code does |
|---|---|---|
| Package visibility (Android 11) | An app cannot see or launch other apps it has not declared. | Spot Voice declares `com.anthropic.claude`, `com.openai.chatgpt`, `ai.pocket.spotclock` and `com.spotify.music` in `<queries>`. Spot Clock declares the launcher intent, so its apps screen can list all apps. |
| Exported receivers | Any app could send broadcasts to an exported receiver. | Debug and settings broadcasts need `android.permission.DUMP` (only `adb shell` has it); the traffic between the two apps uses the signature permission `ai.pocket.permission.SPOT`. |
| Background activity starts (Android 10+) | A service cannot simply bring an app to the front. | Allowed because Spot Voice hosts a bound accessibility service. The installer also grants "display over other apps" (`appops set … SYSTEM_ALERT_WINDOW allow`). |
| Low-RAM device (`ro.config.low_ram=true`) | Android does not offer the "display over other apps" switch in Settings on low-RAM devices. | The installer sets it with `appops` over adb; the wake-word launch does not depend on it. |
| Microphone in the background (Android 11 "while-in-use") | A microphone service started from the background can receive silence. | Foreground service of type `microphone`. After boot, `BootReceiver` starts the service through the invisible `BootStartActivity` when it may start activities (nothing flashes on the screen), otherwise directly. When you open the app, it starts listening from the foreground. The app shows "The microphone hears only silence". |
| Implicit broadcasts (Android 8+) | Manifest receivers do not get broadcasts without a package. | Every broadcast names its package (`-p` on the command line, `setPackage` in code). |
| Doze | Background work is throttled. | The installer puts Spot Voice on the `deviceidle` whitelist; the service holds a partial wake lock. |
| 32-bit only (`armeabi-v7a`) | 64-bit-only apps do not run. | Spot Voice ships `armeabi-v7a` only; the Aurora fallback warns when an app has no `armeabi-v7a` split. |
| Echo canceller switched off in LineageOS; system mic mute ignored | The assistant hears itself. | The installer switches on the software echo canceller in `audio_effects.xml` (full duplex). Without it EchoGuard taps the app's own mute button (half duplex). |

## Add another assistant

1. Install the app on the Spot and find its labels: run `DUMP_NODES` once on the chat screen and once in voice mode
   (see [Voice button not found](09-troubleshooting.md#voice-button-not-found)).
2. Add an entry to the `Assistant` enum in `apps/voice/app/src/main/java/ai/pocket/heyclaude/Assistant.kt`:
   `id` (lower case; used in prefs, broadcasts and model file names), `displayName`, `packageName`, and the regexes
   `voiceButton`, `voiceButtonExclude`, `newChatButton`, `micMuteLabel`, `micUnmuteLabel`, `endButton`,
   `endNotificationAction` and `nameRegex` (how the app's transcript spells the name, for stop phrases).
3. Add the package to `<queries>` in `apps/voice/app/src/main/AndroidManifest.xml`.
4. Add JVM tests to `AssistantTest.kt`: labels that must match and labels that must not (dictation must never match
   the voice button). Run `./gradlew testDebugUnitTest`.
5. Train the models: a word file with the models `hey_<id>` and `danke_<id>`
   ([chapter 8](08-wakeword-training.md#how-a-word-file-works)); put the results into `models/`.
6. Teach the installer the new id: `assistant_label`, `assistant_pkg`, `assistant_wake_model` and
   `assistant_stop_model` in `scripts/lib.sh`, and the `claude|chatgpt` checks and help texts in `install.sh`.
7. Optional: add the package to the favourites in `apps/clock/src/ai/pocket/spotclock/AppsActivity.java`.
8. Build and test on a real Spot: `./install.sh apps voice --assistant <id> --from-source`, then `./install.sh verify`.

The Spot Voice app's assistant picker and the `SET_ASSISTANT` broadcast use the enum, so they need no change.

## Testing on the Spot

`scripts/test-voice.sh` tests Spot Voice on a connected Spot over adb. It sends the test hooks (`HEARD`, `FEED_WAV`,
`SAY`, `DUMP_STATE`) and checks the `EVT` log lines with `scripts/test/assert.py` against the cases in
`scripts/test/cases.de.tsv` and `cases.en.tsv` (text as Vosk writes it, expected action, expected answer, extra
checks such as the volume, the clock's timer or Spotify's media session).

```bash
scripts/test-voice.sh heard --lang de          # every case as if heard after "Alexa"
scripts/test-voice.sh clock prompts            # timer and alarm cases; every kind of spoken answer once
scripts/test/render-utterances.sh --lang en    # speak the cases into WAV files (on this computer)
scripts/test-voice.sh wav wav_wake --lang en   # the WAVs through Vosk, with and without "Alexa"
scripts/test-voice.sh unit                     # the JVM unit tests, no Spot needed
```

| Suite | What it does |
|---|---|
| `unit` | the JVM unit tests of `apps/voice` (this computer only) |
| `heard` | every case as if Vosk heard it after "Alexa" (`HEARD`) |
| `wav` | rendered speech through Vosk (`FEED_WAV --ez wake false`) |
| `wav_wake` | "Alexa, <command>" replaces the microphone: wake word plus Vosk (`FEED_WAV --ez wake true`) |
| `spotify` | the music and radio cases, checking the media session (playing, artist or station) |
| `clock` | the timer and alarm cases, checking Spot Clock's state through its API |
| `prompts` | every kind of spoken answer once (`SAY`) |
| `all` | all of them |

On the Spot the suites play audio and set timers and alarms, so the script asks first (`[y/N]`, `--yes` answers yes)
and `--dry-run` only prints the commands. It switches the wake mode to `alexa` and turns the music volume down to
index 1 (`--loud`: 40 % of the maximum), and back to that right after every volume case. The checks read the `EVT`
log lines and the system state (volume, media session, the clock's API), not the sound, so the low volume does not
change the results. At the end it restores volume, wake mode, command language, play/pause, timer and alarm and
deletes its test folder on the Spot.
Logs go to `.state/test-logs/` (local, never committed). `scripts/test/render-utterances.sh` speaks the test phrases
with macOS `say` (default) or Piper (`--engine piper`) into 16 kHz WAV files under `.state/test-audio/`; no real voice
is recorded, and nothing is sent to the Spot until a `wav` suite pushes the files.

`scripts/spike-spotify.sh` measures how reliably and how fast each Spotify start strategy works on the Spot, per
Spotify state (not running, idle, playing), and suggests the strategy order for `SET_MEDIA`. It plays music and
sends only artist names to MusicBrainz.

Results on a real Spot (2026-11-29): `heard` German 90 of 90, English 76 of 76; `clock` (German) 32 of 32; `prompts`
34 of 34; `wav` and `wav_wake` together 170 of 178 (German cases, macOS voice "Anna", small German Vosk model; the
remaining misses come from that model, for example "Queen" → "wen" and "Ed Sheeran" → "engagieren"). `unit`: 312 JVM
tests, one of them skipped. Spot Clock: `test.sh` with 42 `AlarmMath` checks and 86 `UiLogicTest` checks. Details in
[chapter 6](06-voice-commands.md#check).

## Contributing

- Read [docs/SPEC.md](../SPEC.md) first; it defines the contracts between installer, apps and docs.
- **Shell:** keep bash 3.2 compatible, keep it shellcheck-clean, route every device or network action through the
  `lib.sh` wrappers so that `./install.sh --dry-run --yes` keeps working without a device, and write every message
  in both languages with `L "…" "…"`.
- **Spot Voice:** run the JVM tests (`./gradlew testDebugUnitTest`) and, with a Spot, `scripts/test-voice.sh`
  ([Testing on the Spot](#testing-on-the-spot)). The Claude labels are pinned by a test because they were calibrated
  on a real Spot; change them only after re-testing with `DUMP_NODES`. New spoken answers: change
  `tools/voice-prompts/phrases.py` and `speech/Composer.kt` together, then render.
- **Spot Clock:** Java 8, no lambdas, every visible text in `res/values` and `res/values-de`; run `./test.sh`.
- **Docs:** `docs/en` and `docs/de` have the same files and structure. Screenshots must not show private chat content.
- **Privacy:** never commit `.state/`, `downloads/`, `backups/`, keystores, Wi-Fi details, serial numbers or real IP
  addresses (`.gitignore` covers the folders).
- **Honesty:** say what you tested on a real Spot and what you did not.

## What the installer does for you

Which phase sets up which part:

| Phase | Components |
|---|---|
| `setup` | language and time zone, display density 120, screen-off after 60 s, Aurora Store, adb over Wi-Fi |
| `apps` | Claude or ChatGPT (and Spotify) through Aurora, with the split-APK fallback; login help |
| `voice` | installs Spot Voice; microphone permission; `appops SYSTEM_ALERT_WINDOW`; `deviceidle` whitelist; echo cancellation in `/vendor/etc/audio_effects.xml` after `[y/N]` (needs root); starts `WakeWordService`; pushes `hey_/danke_<assistant>.onnx` and the Vosk model; accessibility service after `[y/N]`; asks for the wake mode (`choose_wake_mode`, `--wake`); sends `SET_ASSISTANT`, `SET_LANG`, `SET_THRESHOLD` (with `--ez duplex`, `--es wake_mode`, `--ef cmd_wake`, `--ei cmd_frames`) |
| `clock` | installs Spot Clock; notification access after `[y/N]`; home activity; screensaver settings; looks up the weather place and starts `ClockActivity` with `lat`, `lon`, `place` |
| `button` | after `[y/N]` (default No; declined = `PHASE_SKIPPED`, not marked done) and with root: key layout `/data/system/devices/keylayout/mtk-kpd.kl` (`system:system`, 644, `restorecon`); reboot and wait (`reboot_and_wait`: waits for `sys.boot_completed`, asks about adb over Wi-Fi only after the boot); `adb root` again; checks `KeyLayoutFile` in `dumpsys input`; applies the wake mode (`_voice_send_wake_mode`: waits up to 30 s for `WakeWordService`, sends `SET_THRESHOLD` up to 3 times until the log confirms `wakeMode=`). A failure after the wake-mode question restores the previous `WAKE`. `button-off` reads the mode on the Spot (`wake_mode_on_spot`) and `WAKE`; if either is `alexa`, `hey_jarvis` or `off`, it offers `assistant` and sends it before it deletes the file; it reboots if the layout was active |
| `verify` | checks all of the above and runs a live test |
| `build` / `--from-source` | builds both apps from this repository |
| `train` | runs `training/train.sh` |

## Check

Each part can be checked on its own (Spot connected over adb):

```bash
# the listening service runs
adb shell dumpsys activity services ai.pocket.heyclaude | grep WakeWordService
# start a session without speaking, watch the log
adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW
adb logcat -s HeyClaude OpenWakeWord
# make the clock's light ring pulse slowly (as during a conversation)
adb shell am broadcast -a ai.pocket.heyclaude.STATE -p ai.pocket.spotclock --es state active --es wake Alexa
# a 10-minute timer on the clock, then cancel it
adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600
adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 0
# a spoken answer, and Spot Voice's state as one log line
adb shell am broadcast -a ai.pocket.heyclaude.SAY -p ai.pocket.heyclaude --es utter "TimerSet:300"
adb shell am broadcast -a ai.pocket.heyclaude.DUMP_STATE -p ai.pocket.heyclaude
```

After the `STATE` test, send `--es state listening`, or press Home: when a face appears, the clock asks Spot Voice for
its real state. Or run everything at once: `./install.sh verify`, and with a Spot `scripts/test-voice.sh`.

## If something goes wrong

- Logs and their meaning: [Collect logs](09-troubleshooting.md#collect-logs).
- The auto-tap does not find the button: [Voice button not found](09-troubleshooting.md#voice-button-not-found).
- The assistant hears itself: [Assistant interrupts itself](09-troubleshooting.md#assistant-interrupts-itself).
- A conversation does not end: [Conversation does not end](09-troubleshooting.md#conversation-does-not-end).
- The middle button is the power button again: [The middle button acts as the power button again](09-troubleshooting.md#the-middle-button-acts-as-the-power-button-again).
- Building the apps fails: the build scripts print what is missing (JDK 17, Android SDK platforms 34 and 30,
  build-tools); `./install.sh build` explains how to install them.
- Everything else: [9 · Troubleshooting and FAQ](09-troubleshooting.md).

---
[← 9 · Troubleshooting and FAQ](09-troubleshooting.md) · [Overview](../../README.md)
