# Voice prompts

Spot Voice answers voice commands with short recorded sentences ("Okay, Timer für zehn Minuten.",
"Es ist neunzehn Uhr dreißig."). They are not synthesized on the Spot: every answer is put together
from prompt clips in `apps/voice/app/src/main/assets/prompts/<lang>/` (Ogg Opus, mono, 24 kHz,
~20 kbps, stored uncompressed in the APK).

| File | What |
|---|---|
| `phrases.py` | Every prompt key and its text, German and English (single source of truth), number words, lint |
| `render.py` | Synthesizes the clips, post-processes, encodes, writes `index.tsv` and `PROMPTS.lock` |
| `workers/` | Synthesis in the backend's own venv: `piper_worker.py`, `kugel_worker.py`, `fake.py` (dry run) |
| `verify.sh` | Checks the committed clips (sha256, lint, sizes, keys and texts vs. `phrases.py`, lock) |
| `PROMPTS.lock` | Per language: backend, voice, model sha, licence, parameters, takes, sha256 of the phrase list |
| `takes.json` | Clips rendered again with a new seed (`render.py --redo`), created when needed |

On the Spot, `speech/Composer.kt` turns an `Utterance` into keys; `PromptCoverageTest` composes every
utterance (all times, durations 1 s to 24 h, all alarm repeat masks, all dates, temperatures -30 to 45,
all weather conditions and errors) and checks that each key is in the committed `index.tsv` and that
no clip is unused. Change `phrases.py` and `Composer.kt` together, then render.

## Key grammar

```
key = kind "." name ( "." part )*          [a-z0-9_] only, so a key is also a file name
```

| Kind | Meaning | Intonation | Examples |
|---|---|---|---|
| `s` | whole fixed sentence | final | `s.ok`, `s.help`, `s.not_understood`, `s.err.spotify_failed`, `s.rain_likely` |
| `w` | whole sentence for one value (optional) | final | `w.timer_set.600`, `w.sleep_set.1800`, `w.snoozed.9` |
| `p` | lead-in, starts a sentence | continues | `p.time`, `p.timer_set`, `p.alarm_set.tomorrow`, `p.date.today.sun`, `p.wx.tomorrow.rain` |
| `v` | value inside a sentence | continues | `v.hour.19`, `v.h12.7`, `v.dur_m.4`, `v.ord.29`, `v.month.11`, `v.days.mon`, `v.at` |
| `e` | value that ends the sentence | final | `e.num.30`, `e.hour.19`, `e.min_pm.30`, `e.dur_m.10`, `e.and_s.20`, `e.temp.m5`, `e.month.11`, `e.ord.29` |

Variable parts come last, so a few hundred clips cover every value:
`Es ist` + `neunzehn Uhr` + `dreißig.` = `p.time v.hour.19 e.num.30`. The composer first asks
for the whole-sentence key (`w.*`, built from the rounded value) and uses it when the prompt set has it,
otherwise the segments. Add more `w.*` entries in `phrases.py` (`WHOLE_*`) for the most common answers;
the composer needs no change for `w.time.HHMM`, `w.timer_set.<s>`, `w.timer_left.<s>`, `w.sleep_set.<s>`,
`w.snoozed.<min>`, `w.alarm_set.<when>.HHMM`, `w.alarm_next.<when>.HHMM`, `w.volume.<n>`.

Names used in keys:

* `<when>` (alarms): `today`, `tomorrow` (one-off), `daily`, `weekdays`, `weekends`, `mon` … `sun` (one day),
  `days` (list: `p.alarm_set.days v.days.mon ~80 v.days.wed v.days_and.fri v.at …`), in `w.*` keys `r<hex mask>`.
* Date offsets: `yesterday`, `today`, `tomorrow`, `day_after`, `other`; weather: `today`, `tomorrow`, `day_after`, `other`.
* Conditions: the `WeatherCondition` names in lower case; `unknown` gives "Heute bis zu" / "Today's high is".
* Temperatures: `e.temp.<n>`, `m` = minus (`e.temp.m5`), clamped to -30 … 45.
* Durations: `e.dur_s.<1..9,10..55 step 5>`, `v.dur_m.<1..9>` + `e.and_s.<10..50>`, `e.dur_m.<1..59>`,
  `v.dur_h.<1..23>` + `e.and_m.<1..59>`, `e.dur_h.<1..24>`. German adds `_dat` to the "one" keys after "in"
  ("in einer Minute": `e.dur_m.1_dat`).
* German times: `v.hour.<0..23>` ("neunzehn Uhr") + `e.num.<1..59>`, full hours `e.hour.<0..23>`; `e.num.*` also
  says the volume. English times: `v.h12.<1..12>` + `e.min_am.<m>` / `e.min_pm.<m>` ("thirty p.m."),
  full hours `e.hour.<0..23>` ("seven a.m.", "midnight.", "noon.").
* German dates: `p.date.<off>.<wd>` + `v.ord.<day>` + `e.month.<m>`; English: `p.date.<off>.<wd>` + `v.month.<m>` + `e.ord.<day>`.

Pauses between parts are not clips: `~80` between list items, `~300` between sentences.

Rounding of durations (`speech/Durations.kt`): under 10 s exact, under 1 min to 5 s, 1 to 10 min minutes and
seconds to 10 s, 10 to 59 min minutes, from 1 h hours and minutes (at most 24 h).

## Rendering

```sh
python3 tools/voice-prompts/phrases.py                      # build/phrases.<lang>.tsv, counts, lint
python3 tools/voice-prompts/render.py --backend piper       # development voices, about a minute
python3 tools/voice-prompts/render.py --backend kugel --dry-run   # test the kugel path, no model
python3 tools/voice-prompts/render.py --backend kugel --lang de   # final voice, hours
tools/voice-prompts/verify.sh
```

Backends (outside the repo, under `~/Spot`):

* `piper`: venv `~/Spot/piper/.venv` (Piper 1.8), voices in `~/Spot/piper/voices`: `de_DE-thorsten-medium`,
  `en_US-joe-medium` (both CC0; download the `.onnx`, `.onnx.json` and `MODEL_CARD` from
  `huggingface.co/rhasspy/piper-voices`). Fast; used for the development set.
* `kugel`: KugelAudio `kugelaudio/kugelaudio-0-open` (MIT), venv `~/Spot/kugel/.venv`, code `~/Spot/kugel/src`,
  model cache `HF_HOME=~/Spot/kugel/hf` (offline, never `~/.cache`), voices `clear` (de) and
  `english_female` (en), `cfg_scale` 3.0, seed from the text. A 7B model on MPS: ~19 GB RAM and 10+ s per clip,
  hence the small clip budget (at most 900 German and 700 English clips, checked by `phrases.py`).

Raw clips are cached in `.cache/raw/<backend>/` under sha256(text|voice@model|backend|params), encoded clips in
`.cache/opus/`. An interrupted run continues where it stopped; `--limit N` renders N clips and stops. The
assets of a language are replaced only when all its clips are rendered, so a set never mixes voices. A clip
that sounds wrong (the run lists clips whose length looks odd) gets a new take with `--redo <key>,…`: a new
seed, recorded in `takes.json` and `PROMPTS.lock`, so the set stays reproducible.

Post-processing: silence trimmed to at most 20 ms before and 40 ms after the speech, 5 ms fades, RMS of the
voiced part -20 dBFS, peak at most -1 dBFS; then `ffmpeg` with libopus (24 kHz mono, 20 kbps, `-fflags
+bitexact -map_metadata -1`), so the same input gives the same file.

Licence gate: `render.py` only renders voices whose licence is CC0, public domain, CC-BY or MIT, and writes the
licence into `PROMPTS.lock`.

Lint (`phrases.py`, `verify.sh`, `PromptLintTest`): no text may contain "alexa", "alex", "jarvis",
"claude", "chatgpt" or "alles klar" (the Spot must not wake itself or another speaker), numbers are words,
sentence ends match the key kind, German umlauts are written as such.

## On the device

`PromptFeedback` (installed by `Speech.init`) plays the clips of the command language through one
AudioTrack stream (decoded with MediaCodec on the `spot-speech` thread, ~3 MB PCM cache, the most common clips
decoded at start) and the earcons (LISTEN, ACK, NACK, VOLUME) as synthesized tones. Output mode, on/off and
gain (prefs `speech_mode`, `speech_on`, `speech_gain`):

```sh
adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --es mode assistant --ez on true --ef gain 1.0
adb shell am broadcast -a ai.pocket.heyclaude.SAY -p ai.pocket.heyclaude --es utter "TimeNow:19:30"
adb shell am broadcast -a ai.pocket.heyclaude.SAY -p ai.pocket.heyclaude --es keys "p.time,v.hour.7,e.num.5" --es lang de
```

Modes: `assistant` (default; follows the music volume like an Echo), `alarm` (alarm stream, scaled by the
media volume, at least 0.3, so answers stay audible at music volume 0), `a11y` (accessibility stream; it follows the
music volume because the accessibility service does not declare `flagEnableAccessibilityVolume` — that flag put a
separate accessibility slider into the volume panel). SAY logs `EVT speak` and
`EVT speak_done` with `ms` (request to done) and `first_ms` (to the first sound). `utter` syntax:
`speech/UtteranceSyntax.kt`.
