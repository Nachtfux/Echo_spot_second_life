# Spot Clock (`ai.pocket.spotclock`)

A full-screen round analog clock for the 480×480 display of the Echo Spot (1st gen, LineageOS 18.1 /
Android 11). It is the Spot's home screen and its screensaver, and it shows what the voice assistant
([Spot Voice](../voice), package `ai.pocket.heyclaude`) is doing.

User documentation: [docs/en/07-clock.md](../../docs/en/07-clock.md) ·
[docs/de/07-clock.md](../../docs/de/07-clock.md). This file is for developers.

## What it shows

The look follows the design "Spot 1.1 Oberfläche" (boards U11-*): Slate ground `#141413`, Ivory
`#FAF9F5` text and hands, Gray `#B0AEA5` labels, Clay `#D97757` only where Spot is doing something
(light ring, running timer, ringing, second hand), Red `#E5534B` only for errors; Noto Serif for big
numbers, Roboto for the rest, never below 13 px; one line-icon set, no emoji. All tokens live in
`Theme.java`. Text and cards stay inside r 196 of the round 480 × 480 display.

| Face | When | Content |
|---|---|---|
| Day | default | slim 92 % Ivory hands, Clay second hand, Ivory centre ring; four complications (r 58, 100 from the middle): **sun** (next sunrise/sunset), **weather** (temperature, high/low, description), **rain** (today's max. probability as an Ivory ring), **date** (weekday, day, month) |
| Night | dark room (light sensor), or 22:00–07:00 if the device has no light sensor | black, everything in full Clay (6.7:1 at 5 % backlight): hour dots, hands, temperature, the next alarm (`Wecker 06:30`) in dark Clay, no second hand. A tap shows the time in digits for 3 s; it does **not** open the bright apps screen |
| Now playing | a media session is playing (and for 20 s after a pause) | the cover as a circle with a reading gradient, progress on the rim, the time at the top, title and `ARTIST · APP` at the bottom. A tap shows **previous / play-pause / next** for 4 s (then they fade); a tap on the time opens the apps screen; a swipe does nothing. A command without a player gives a short red ring. Needs notification access. |
| Timer / alarm | a timer, alarm or snooze is set | below the hands: Clay countdown arc on r 222 and the remaining time in a pill at the top; at the bottom a pill with the snooze end, the alarm (`06:30`, `06:30 · MO–FR`) or for 6 h an alarm missed while the Spot was off (`06:30 · MISSED`) |
| Ringing | a timer or alarm fires | Clay pulse rings, `TIMER · 10 MIN` / `ALARM · MON–FRI` and the time at the top, a big Clay **Stop** disc, for alarms "Good morning · 3° cloudy" and a **Snooze · 9 min** pill; below "Say “Alexa, stop”" (when Spot Voice has a command word, else "Tap Stop") and "or press the middle button". A tap elsewhere also stops, but not in the first second (no accidental stop). Rings at most 10 min (alarm, then shown as missed) or 3 min (timer). |

**Spot Voice on the face** (ClockApi `overlay`, text = line 1 + optional `\n` + line 2; line 1 may start
with an icon token `:timer: `, `:alarm:`, `:snooze:`, `:sleep:`, `:time:`, `:date:`, `:weather:`, `:rain:`,
`:music:`, `:radio:`, `:volume:`, `:mute:`, `:help:`, `:question:`, `:error:`, `:check:`, `:mic:`; without one
the kind's icon is used, a leading emoji of older versions becomes the matching icon and other emoji are
dropped):

| Kind | Card (over the dimmed face, fades in and out) | Light ring at the rim |
|---|---|---|
| `LISTENING` | pill "Listening" with three breathing dots | Clay, breathes (1.6 s) |
| `HEARD` | info card at the bottom: icon, line 1 (Value 24, Text 18 when longer), line 2 (14 Gray) | rotating Clay segment |
| `OK`, `MUSIC`, `INFO` | info card | short run of the segment, then it fades |
| `VOLUME` | dial with the level of 10 when the text has one (`Lautstärke 6`, `:mute:`): arc from 7:30 over 270° (27° per step), disc with icon, level and `VON 10` / `OF 10`; else the card | none (the dial's level arc is the feedback) |
| `ERROR` | info card with a red outline and icon | one red pulse, then it fades |
| none, voice state `active` (assistant conversation) | – | slow Clay pulse |

A new overlay replaces the old one at once; it disappears after its time (default 3.5 s). The night face
uses the night palette for cards and a dimmed ring. No card is ever drawn over the ringing face. The text is
never logged. The texts come from Spot Voice's `clock/ClockMath.kt` (line 2 is usually the heard text in quotes).

**Motion and screen readers.** With Android's "Remove animations" on (`Theme.motion()` false) the ring does not
breathe, spin or pulse but glows steadily, the listening dots stand still and the ringing face shows a steady ring.
TalkBack reads the clock view as "It is 21:17" (once a minute) or, while ringing, "Ringing – double-tap to stop".

Screen brightness follows the room light in four steps. Tapping the day face opens the **apps screen**
(`AppsActivity`) when the clock is the home screen and closes the clock when it was opened as an app. The
apps screen opens at the clock's brightness (never brighter), shows two apps in the top row and three in the
rows below (favourites first: Claude, Spotify, Spot Voice, ChatGPT, Aurora Store, Settings), fits the rows to the
circle while scrolling (they shrink and fade towards the edge), ends the list above the **Back to clock** pill (y 392,
faded there) and has that pill at the bottom.
The screensaver is interactive: Stop / Snooze, the now-playing controls and the night time work there too,
any other tap on the day face ends it.

The face redraws once a second (day), once a minute (night) and at 30 fps only while something visible
moves (ring, card fade, ringing, controls); it stops while it is not on screen. Ticks and complications are
cached in one layer per minute, the cover is composed off the UI thread, and a frame allocates nothing.

**Ringing:** `RingService` takes transient audio focus (music pauses and resumes by itself afterwards),
ramps the alarm sound from 25 % to 100 % over 30 s, ducks to 15 % while Spot Voice listens to a command
(STATE `active`, at most 15 s after the last STATE) and restores the volume on `listening`. Without a usable ringtone it beeps. The
notification has Stop (and Snooze) actions and a full-screen intent to the ringing face. While the ringing face is in
front, the same notification moves to a low-importance channel (`ringing_face`), so no heads-up covers Stop (the move is
debounced across `onNewIntent`); the system bars are hidden again on resume and on a new intent.

## Build

No Gradle: `build.sh` runs aapt2, javac, d8, zipalign and apksigner directly.

```sh
cd apps/clock
VERSION_CODE=11 VERSION_NAME=1.1.0 bash build.sh
# -> build/spot-clock.apk
```

Requirements:

* **JDK 17 or newer.** Found via `JAVA_HOME`, `/usr/libexec/java_home`, Homebrew (`openjdk@17`) or
  `/usr/lib/jvm/…`. macOS: `brew install openjdk@17`; Debian/Ubuntu: `apt install openjdk-17-jdk`.
* **Android SDK** with any build-tools and a platform `android-30` or newer. Found via `ANDROID_HOME`,
  `ANDROID_SDK_ROOT`, `~/Library/Android/sdk` (macOS) or `~/Android/Sdk` (Linux). The newest build-tools
  and the newest platform present are used.
* `zip`.

Environment variables (all optional):

| Variable | Default | Meaning |
|---|---|---|
| `VERSION_CODE` | `11` | integer version code |
| `VERSION_NAME` | `1.1.0` | version name |
| `ESL_KEYSTORE`, `ESL_KEYSTORE_PASS`, `ESL_KEY_ALIAS`, `ESL_KEY_PASS` | unset | release signing key. Used only when **all four** are set (passwords are handed to apksigner through the environment, not the command line). Otherwise the APK is signed with the standard debug key `~/.android/debug.keystore` (alias `androiddebugkey`, password `android`), which is created with `keytool` if it is missing. |

`build.sh` warns when a German string is missing and prints the locales in the APK at the end. Check by
hand with:

```sh
aapt2 dump badging build/spot-clock.apk | grep -E "^(package|application-label|locales)"
aapt2 dump resources build/spot-clock.apk | grep -A2 "string/app_name"
```

From the repo root, `scripts/build-apps.sh` builds both apps into `dist/`, and `./install.sh --from-source`
uses that instead of downloading the release APKs.

**Code rules:** Java 8 syntax only and **no lambdas or method references** (android.jar lacks
`LambdaMetafactory` with this toolchain). Use anonymous classes. Every user-visible text goes into
`res/values/strings.xml` and `res/values-de/strings.xml`.

## Install and set up by hand

`./install.sh clock` does all of this for you. By hand (device reachable via `adb`, e.g. `192.168.x.y:5555`):

```sh
adb install -r build/spot-clock.apk
# "Now playing" face: lets the app read media sessions (Android only grants this via notification access)
adb shell cmd notification allow_listener ai.pocket.spotclock/ai.pocket.spotclock.NowPlayingService
# Clock as home screen
adb shell cmd package set-home-activity ai.pocket.spotclock/.ClockActivity
# Clock as screensaver
adb shell settings put secure screensaver_components ai.pocket.spotclock/ai.pocket.spotclock.ClockDream
adb shell settings put secure screensaver_enabled 1
adb shell settings put secure screensaver_activate_on_sleep 1
adb shell settings put secure screensaver_activate_on_dock 1
```

Notification access technically allows reading notifications. The app ignores them and only reads title,
artist, cover and position of the active media session (`NowPlayingService`).

## Weather location

There is **no default location**. Until one is set, nothing is fetched and the weather complications show
`—` (the weather description reads "NO LOCATION" / "ORT FEHLT").
Set it with string extras on `ClockActivity`:

```sh
adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
```

| Extra | Type | Meaning |
|---|---|---|
| `lat` | string (`--es`) | latitude, −90…90 |
| `lon` | string (`--es`) | longitude, −180…180 |
| `place` | string (`--es`), optional | name, stored for reference only |

Both `lat` and `lon` are needed; invalid values are ignored (see `adb logcat -s SpotClock`). A new location
clears the cached weather. `install.sh` finds the coordinates through the Open-Meteo geocoding API:

```sh
curl 'https://geocoding-api.open-meteo.com/v1/search?name=Berlin&count=1&language=en&format=json'
```

Weather comes from the Open-Meteo forecast API (no key): current values plus the daily forecast for
today, tomorrow and the day after (high, low, weather code, max. rain probability). Fetched at most every
15 minutes while a face is on screen (retry after a minute on errors), on request through ClockApi
(`weather_refresh`), and cached so the clock has data right after a restart. The request contains only
the coordinates. To forget the location, clear the app data (`adb shell pm clear ai.pocket.spotclock`;
this also clears a set timer/alarm).

## Clock API (`ClockApi` content provider)

Spot Voice talks to the clock through the provider `content://ai.pocket.spotclock.api`, methods only
(`ContentResolver.call`). Callers need the signature permission `ai.pocket.permission.SPOT` (Spot Voice) or
`android.permission.DUMP` (adb shell); `call()` checks this itself. Parameters are extras (any number type
or a string) or the string `--arg`:

| Method | Parameters | Effect |
|---|---|---|
| `state` | – | returns the state (below) |
| `timer_set` | `seconds` (or arg) | starts a countdown, replacing a running one |
| `timer_cancel` | – | cancels the timer (and a snoozed timer); `had` = there was one |
| `alarm_set` | `hour`, `minute`, `repeat` (or arg `06:30` / `06:30,31`) | sets the alarm to its next occurrence; `repeat` = day mask, bit0 = Monday … bit6 = Sunday, `0` = once, `31` = Mon–Fri, `127` = daily |
| `alarm_cancel` | – | while an alarm is snoozed: ends the snooze only (a repeating alarm keeps its days); otherwise deletes the alarm |
| `stop_ringing` | – | stops what rings; `was` = something rang |
| `snooze` | `minutes` (default 9) | snoozes what rings; `ok` false when nothing rings |
| `overlay` | `text` (line 1, optional `\n` + line 2, optional icon token, see above), `kind` (`LISTENING`, `HEARD`, `OK`, `ERROR`, `MUSIC`, `VOLUME`, `INFO`), `ms` (0.5–15 s, default 3500) | shows the card and the light ring |
| `media` | `op` (`PLAY_SEARCH`, `PLAY_URI`, `PLAY`, `PAUSE`, `NEXT`, `PREVIOUS`), `query`, `focus` (`artist`, `album`, `song`, `playlist`, `genre` or a MediaStore content type), `uri`, `pkg` | media command on the session of `pkg` (or the active one) via `NowPlayingService`; `ok` false without such a session |
| `weather_refresh` | `max_age_ms` (default 15 min) | fetches now if the data is older (blocks up to ~10 s) |

Every result has `ok` (boolean) and `api` (int, 1); all but `overlay` and `media` also carry the state:
`now`, `timer_end` (ms, 0 = none), `timer_total_s`, `alarm_at` (ms, 0 = none), `alarm_hour` (−1 = none),
`alarm_minute`, `alarm_repeat`, `snooze_at`, `snooze_kind`, `missed_at`, `ringing` (`timer`, `alarm` or
empty), `weather_at`, `temp_now`, `wmo_now`, `days` (0–2) with `day0_…` (today) and `day1_…` (tomorrow):
`max`, `min`, `wmo`, `rain` (−1 = unknown); and while a media session is known `np_pkg`, `np_state`,
`np_title`, `np_artist`, `np_album`, `np_at`.

```sh
adb shell content call --uri content://ai.pocket.spotclock.api --method state
adb shell content call --uri content://ai.pocket.spotclock.api --method timer_set --arg 600
adb shell content call --uri content://ai.pocket.spotclock.api --method alarm_set --arg 06:30,31
adb shell content call --uri content://ai.pocket.spotclock.api --method overlay --arg "Hallo" --extra kind:s:INFO
```

## Broadcasts

### Received from Spot Voice: `ai.pocket.heyclaude.STATE`

| Extra | Type | Values |
|---|---|---|
| `state` | string | `off` \| `listening` \| `active` (anything else is drawn like `off`) |
| `wake` | string, optional | command word for the ringing hint ("Say “Alexa, stop”"); empty = none (then "Tap to stop") |

Received for the whole app process, only from holders of `ai.pocket.permission.SPOT` (Spot Voice) or
`android.permission.DUMP` (adb). When a face appears, the clock sends `ai.pocket.heyclaude.QUERY_STATE`
to `ai.pocket.heyclaude` (if installed) so Spot Voice answers with its current state. The last `wake` word
is stored. `active` also ducks a ringing timer or alarm to 15 %, for at most 15 s after the last `STATE`: long
enough for a command, while an assistant conversation (also `active`, up to 30 min) never keeps it quiet.

```sh
adb shell am broadcast -a ai.pocket.heyclaude.STATE -p ai.pocket.spotclock --es state active --es wake Alexa
```

### Test hook: `ai.pocket.spotclock.DEBUG_LUX`

Registered for the whole app process with `android.permission.DUMP`, so only `adb shell` can send it. Extra `lux`
(float, `--ef`) replaces the light sensor until `-1` or an app restart; the face jumps straight to that level, without
the settle time. Only on a device with a light sensor. Used for screenshots and tests of the night face.

```sh
adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux 0    # night face
adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux -1   # back to the sensor
```

### Sent to Spot Voice: `ai.pocket.heyclaude.CLOCK_EVENT`

To package `ai.pocket.heyclaude`, only for receivers holding `ai.pocket.permission.SPOT`. Extra `evt`:

| `evt` | Extras | When |
|---|---|---|
| `now_playing` | `pkg`, `state` (`PlaybackState.STATE_*`), `title`, `artist`, `album`, `at` | the media session changed (debounced 500 ms, only real changes); `pkg` empty = nothing plays |
| `ringing` | `kind` = `timer` \| `alarm`, empty = stopped | at once |
| `alarm_changed` | – | timer, alarm or snooze changed (debounced 500 ms) |

### Received: timer and alarm (`Timers` receiver)

For adb: the receiver requires `android.permission.DUMP` (adb shell holds it). `TimersPeer` takes the same
broadcasts from holders of `ai.pocket.permission.SPOT` (Spot Voice's fallback when the API is
unreachable). They go to manifest receivers, so they must name the package (`-p ai.pocket.spotclock`).
Every handler is idempotent.

| Action | Extras | Effect |
|---|---|---|
| `ai.pocket.spotclock.TIMER` | `seconds` (**long**, `--el`) | starts a countdown of that many seconds, replacing a running one. `0`, negative or missing = cancel. |
| `ai.pocket.spotclock.ALARM` | `hour` (int, `--ei`, 0–23), `minute` (int, `--ei`, 0–59, default 0), `repeat` (int, `--ei`, day mask, default 0 = once) | sets the alarm to its next occurrence, replacing the previous one. `hour -1`, missing or any out-of-range value = cancel. |
| `ai.pocket.spotclock.STOP_RINGING` | none | stops a ringing timer or alarm |
| `ai.pocket.spotclock.SNOOZE` | `minutes` (int, `--ei`, default 9) | snoozes what rings |

```sh
adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600
adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30 --ei repeat 31
adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour -1
adb shell am broadcast -a ai.pocket.spotclock.STOP_RINGING -p ai.pocket.spotclock
adb shell am broadcast -a ai.pocket.spotclock.SNOOZE -p ai.pocket.spotclock --ei minutes 5
```

Note the types: `--ei seconds 600` is read as a missing long and **cancels** the timer.
One timer, one alarm and one snooze exist at a time. They fire through `AlarmManager` (alarm and snooze as
alarm-clock entries, the timer exact and allowed while idle) into the non-exported `AlarmFire` receiver, so
they also ring when the clock is not on screen. A callback whose time no longer matches the stored one is
ignored. `BootReceiver` puts everything back after boot, an app update, a clock change or a time zone change:
a timer or snooze still ahead is rescheduled (else dropped), an alarm keeps its time or moves to its next
occurrence (DST-safe; a time zone change recomputes the wall time), and a one-off alarm that passed while
the Spot was off is dropped and shown as missed.

## Tests

`./test.sh` compiles and runs two host self-tests, no device needed (JDK 11 or newer):

* `AlarmMathTest` (42 checks): next occurrence with repeat masks, today/tomorrow, midnight, DST changes in
  Europe/Berlin, repeat labels.
* `UiLogicTest` (86 checks): the pure Java UI logic in `OverlayText` (icon tokens, two lines, legacy emoji, volume
  level), `UiText` (timer length with units, greeting, remaining time) and `RoundLayout` (apps rows in the circle).

On 2026-11-29 all 42 + 86 checks passed.

## Languages

All texts live in `res/values/strings.xml` (English, default) and `res/values-de/strings.xml` (German) and
follow the system locale. Weekday and month names come from `Locale.getDefault()`. Times use the
24-hour format in every language (design choice).

To add a language, copy `res/values-de/strings.xml` to `res/values-<code>/strings.xml` and translate it.
Complication labels are upper case and should stay at about 13 characters or fewer.

## Stored data

SharedPreferences file `spotclock` (app-private): `lat`, `lon`, `place`, the last weather response,
`timer_end`/`timer_total`, `alarm_at`/`alarm_hour`/`alarm_minute`/`alarm_repeat`, `snooze_at`/`snooze_kind`,
`missed_at`/`missed_until`, `wake_word`, and a flag for the one-time dark wallpaper that is set when the
clock first runs as the home screen.

## Code map

| File | Role |
|---|---|
| `ClockActivity.java` | clock as app / home screen, location extras, brightness, taps |
| `ClockDream.java` | the same face as screensaver (`DreamService`, interactive) |
| `ClockView.java` | picks the face and stacks the layers; ticking, light sensor, taps and touch zones |
| `Theme.java` | design tokens: colours, opacity steps, type, round grid, motion |
| `FacePainter.java`, `NightPainter.java`, `MusicPainter.java`, `RingingPainter.java` | the day, night, now-playing and ringing faces |
| `TimerLayer.java`, `RingPainter.java`, `CardPainter.java` | timer arc and pills, light ring, info card / listening pill / volume dial |
| `Frame.java`, `Icons.java` | time and formats of a frame, next frame due; the tinted line-icon set |
| `OverlayText.java`, `UiText.java`, `RoundLayout.java` | overlay text parsing (tokens, lines, volume), computed texts, apps rows (pure Java) |
| `ClockApi.java` | the content provider API for Spot Voice and adb |
| `Overlay.java`, `Changes.java` | overlay state; change notifications to faces and ring service |
| `VoiceLink.java` | STATE in, CLOCK_EVENT out |
| `Weather.java` | Open-Meteo fetch, cache, WMO code → label/icon |
| `NowPlayingService.java`, `NowPlaying.java` | media session reader, media commands, its state |
| `Timers.java`, `TimersPeer.java`, `AlarmFire.java`, `BootReceiver.java` | timer/alarm/snooze state, broadcasts, `AlarmManager`, rescheduling |
| `AlarmMath.java` | next occurrence, day offsets, repeat labels (pure Java, `test.sh`) |
| `RingService.java` | ringing: sound, focus, ramp, ducking, notification |
| `AppsActivity.java` | apps screen in the clock's look |
| `res/drawable/icon_*.xml` | the line-icon set (24 grid, 2 px strokes, round caps) and the media glyphs |
| `res/mipmap-anydpi-v26/`, `res/drawable/ic_launcher_foreground.xml` | adaptive launcher icon; `ic_notification.xml` for the ringing notification |

Logs: `adb logcat -s SpotClock`.
