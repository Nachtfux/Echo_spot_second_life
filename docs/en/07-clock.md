<sub>**English** · [Deutsch](../de/07-clock.md)</sub>

# 7 · The clock

> **Goal:** Understand everything the round clock shows, and set the place for its weather. · **Time:** about 5 minutes · **Installer:** `./install.sh clock`

**Spot Clock** turns the round 480 × 480 screen into a calm analog clock with weather, sun times and date. It is the Spot's **home screen** and its **screensaver**, so you see it whenever no app is open. It switches to a night face in a dark room, shows the cover of the music that is playing, and displays your timers and alarms. A light ring at the rim and a card at the bottom show what the voice assistant is doing.

---

## The day face

<p align="center">
  <img src="../images/shot-clock-day.png" alt="Spot Clock day face on the round screen, German UI: dark background, sunrise 07:54 at the top, weather 1 degree with a high of 3 and a low of minus 1 degree, overcast, on the left, the rain ring at 78 percent on the right, the date Sunday 29 November at the bottom, light hands and a thin orange second hand" width="300">
</p>
<p align="center"><sub>The day face (German UI: AUFGANG = SUNRISE, BEDECKT = OVERCAST, REGEN = RAIN, SO = SUN).</sub></p>

Four round "complications" sit around the centre:

| Position | Shows | Details |
|---|---|---|
| Top | **Sun** | A sun icon above the time of the next sun event: before sunrise **SUNRISE** with today's time, during the day **SUNSET**, after sunset tomorrow's **SUNRISE**. Without weather data it reads **SUN**. |
| Left | **Weather now** | The current temperature; below, today's high and low (`↑3°  ↓−1°`, with a real minus sign) and a short description: CLEAR, MAINLY CLEAR, PARTLY CLOUDY, OVERCAST, FOG, DRIZZLE, RAIN, SNOW, SHOWERS, SNOW SHOWERS, THUNDERSTORM. |
| Right | **Rain** | Today's highest probability of precipitation, as a number and as a light ring that fills up (0 % = no ring, 100 % = full circle). |
| Bottom | **Date** | Weekday (short), day of the month and month. |

The hands: light, slim hour and minute hands, a thin orange **second hand** that ticks once a second, and a light ring in the centre. Orange only appears where the Spot is doing something (second hand, light ring, running timer, ringing), red only for errors. Times are always shown in 24-hour format.

Without weather data the complications show `—`. The weather line then reads **NO LOCATION** (no weather place set yet) or **LOADING …** (waiting for the first answer). See [The weather place](#the-weather-place).

---

## The light ring: what the assistant is doing

A light ring at the rim of the clock shows what Spot Voice (chapters 5 and 6) is doing. It glows inwards, on every face, dimmed on the night face. While nothing happens, it is off.

| Light ring | Meaning |
|---|---|
| **Orange, breathing slowly** | Spot Voice is listening for your command after the command word (or the wake word). The "Listening" card appears with it. |
| **An orange segment circles** | Spot Voice heard something and is working on it. |
| **The segment runs a little and fades** | Done: the answer is on the card (music and info too). For the volume the ring stays off; the dial shows the level instead. |
| **One red pulse** | Not understood, or an error; the card says what. Also when a tap on the music buttons reaches no player. |
| **Slow orange pulse** | A conversation with Claude (or ChatGPT) is running. |
| **Off** | Nothing to do. Whether Spot Voice is listening is shown in the Spot Voice app ([chapter 5](05-voice-assistant.md#the-spot-voice-app)). |

Pictures of it are in [chapter 5](05-voice-assistant.md#the-clock-shows-what-is-happening).

---

## The info card: what Spot Voice heard

After the command word and after a voice command (chapter 6) a card lies over the dimmed face for a few seconds (3.5 seconds by default). It fades in and out softly, and a new card replaces the old one at once.

- **While Spot Voice listens:** the **Listening** card with three breathing dots.
- **Afterwards:** an info card at the bottom with an icon. The first line says what the Spot did, for example `Timer · 10:00`. The second line shows in quotes what it heard, for example "Timer for ten minutes".
- **Not understood, or an error:** the same card with a red outline and a red icon, for example `Didn't catch that`, `Station not found` or `No internet`.
- **Volume:** instead of the card, a round dial with a speaker icon and the level, for example **6 OF 10**. A light arc shows the level.

<p align="center">
  <img src="../images/shot-volume.png" alt="Volume display over the dimmed face, German UI: a round disc with a speaker icon, the number 6 and VON 10 (OF 10), and a light arc for the level" width="300">
</p>
<p align="center"><sub>The volume display: level 6 of 10 (German UI: VON 10 = OF 10).</sub></p>

On the night face the card and the light ring are dimmed. A card never appears over the ringing face. The card's text is never written to the log.

---

## Night face and brightness

The Spot has a **light sensor**. Spot Clock reads it and sets the screen brightness in four levels:

| Room light | Face | Screen brightness |
|---|---|---|
| Dark (below about 4 lux: a dark bedroom) | **Night face** | 5 % |
| Dim (about 4–30 lux) | Day face | 25 % |
| Normal (about 30–250 lux) | Day face | 60 % |
| Bright (above about 250 lux) | Day face | your Android brightness setting |

To avoid flicker, the level only changes when the light is clearly past a boundary (by about 40 %) and stays there for 4 seconds. A hand moving past the sensor does not change anything.

<p align="center">
  <img src="../images/shot-night.png" alt="Spot Clock night face on a black background: orange hour dots and orange hands, the temperature 1 degree at the top, no second hand" width="300">
</p>
<p align="center"><sub>The night face.</sub></p>

The **night face** is made for a dark bedroom: everything in orange on black. You see the hour dots and hands, the current temperature at the top and the next alarm at the bottom (`Alarm 06:30`, `Snooze until 07:09` or `Missed alarm 06:30`). There is no second hand, and the face only updates once a minute. A **tap** shows the time in big digits for 3 seconds. The bright apps screen does not open at night.

If a Spot reports no light sensor, the clock shows the night face from 22:00 to 07:00 instead. A ringing timer or alarm always uses the bright ringing face at your normal Android brightness, so you can see it.

---

## Now playing

While music plays on the Spot, the clock switches to the **now-playing face**. This works with any app that offers standard media controls: Spotify, and the internet radio of Spot Voice (chapter 6).

<p align="center">
  <img src="../images/shot-music.png" alt="Spot Clock now-playing face: the cover as a circle, the time 21:54 and a light progress arc along the rim at the top, the previous-track, pause and next-track buttons in the middle, the example title "Beispieltitel" at the bottom and below it the artist and the app in capitals" width="300">
</p>
<p align="center"><sub>The now-playing face with the three buttons after a tap.</sub></p>

- The **cover** (or the station logo) fills the circle, darker towards the bottom so the text stays readable.
- The current time at the top (while a timer runs, its time left), the **title** at the bottom and below it **artist · app** in capitals.
- A light **progress arc** along the rim, for tracks with a known length. Live radio has no length, so there is no progress.
- **Paused:** the cover gets darker, a play icon appears in the middle, and **Paused** shows under the artist. 20 seconds after a pause the clock returns to the normal face.
- **Touch controls:** a tap shows three buttons for 4 seconds: **previous track**, **pause/play** and **next track**. Then tap one of them; a tap next to them hides them again. A swipe does not count as a tap. A tap on the time at the top opens the apps screen.
- If a tap reaches no player, the light ring pulses red and the card **Music isn't responding** appears.

This face needs **notification access** for Spot Clock. Android only lets an app see other apps' media sessions (title, artist, cover, position) through notification access. Notification access could technically read all notifications; Spot Clock ignores them and reads only the media session. The code is open: `apps/clock/src/ai/pocket/spotclock/NowPlayingService.java`. The installer asks before it allows it ([What the installer does for you](#what-the-installer-does-for-you)). Without it the clock works normally; only the now-playing face stays off.

---

## Timer and alarm on the face

Timers and alarms are set by voice (chapter 6) and live in Spot Clock.

<p align="center">
  <img src="../images/shot-timer.png" alt="Clock face with an orange timer arc along the rim and a capsule with a timer icon and 9:58 remaining at the top (German UI)" width="300">
</p>
<p align="center"><sub>A timer with 9:58 left.</sub></p>

- **Timer:** an orange **arc along the rim** that shrinks as time runs out, and at the top a capsule with a timer icon and the **remaining time** (`9:58`, or `1:05:00` for longer timers).
- **Alarm:** a capsule with an alarm icon at the bottom, **22:17 · ALARM**. A repeating alarm shows its days instead: **06:30 · MON–FRI**, **06:30 · MON, WED, FRI** or **08:00 · DAILY**.
- **Snooze:** **07:09 · SNOOZE** at the bottom while a snoozed alarm or timer waits.
- **Missed alarm:** an alarm that could not ring because the Spot was off, or that rang for 10 minutes without anyone stopping it, shows **06:30 · MISSED** for 6 hours.

When one goes off, Spot Clock brings the ringing face to the front:

<p align="center">
  <img src="../images/shot-ringing.png" alt="Ringing timer, German UI: TIMER · 3 SEK (3 SEC) and 0:00 at the top, a big orange Stopp (Stop) button between pulsing rings in the middle, below it Sag „Alexa, stopp“ (Say Alexa, stop) and oder drück die mittlere Taste (or press the middle button)" width="300">
  <img src="../images/shot-alarm.png" alt="Ringing alarm, German UI: WECKER (ALARM) and 20:30 at the top, below it Guten Abend · 1° bedeckt (Good evening · 1° overcast), a big orange Stopp (Stop) button, below it the button Schlummern · 9 Min (Snooze · 9 min) and the hint „Alexa, stopp“ · „Alexa, schlummern“ (Alexa, stop · Alexa, snooze)" width="300">
</p>
<p align="center"><sub>Left a ringing timer, right a ringing alarm (German UI: Stopp = Stop, Schlummern = Snooze).</sub></p>

- **Timer:** **TIMER** with its length at the top (`TIMER · 3 SEC`, `TIMER · 1 MIN 30 SEC`, `TIMER · 10 MIN`) and `0:00`, a big orange **Stop** button between pulsing rings in the middle. Below it `Say “Alexa, stop”` with the command word of Spot Voice (in mode `hey_jarvis` "Hey Jarvis") and `or press the middle button`. Without a command word it says `Tap Stop`.
- **Alarm:** **ALARM** at the top (for an alarm with days, for example `ALARM · MON–FRI`), the time and a greeting with the weather (`Good morning · 3° partly cloudy`), then the **Stop** button and below it **Snooze · 9 min**. At the very bottom `“Alexa, stop” · “Alexa, snooze”`, without a command word `The middle button stops it too`.
- The Spot's default alarm sound plays in a loop. It starts at a quarter of the volume and gets louder over 30 seconds. Music that was playing pauses and comes back afterwards. While Spot Voice listens to a command, the sound turns down for at most 15 seconds so that your "stop" is understood.
- An alarm rings for at most **10 minutes** (then it shows as missed), a timer for at most **3 minutes**.
- The notification shade shows "Timer finished" or "Alarm", with Stop (and Snooze) buttons and the hint `Tap the clock or say “Alexa, stop”`. While the ringing face is in front, the notification does not pop up over it. If another app is open, it brings the ringing face to the front.

**To stop it:** tap Stop (or anywhere outside Snooze; in the first second a tap elsewhere does not count, so nothing stops by accident), say the wake word and "stop" ("stopp" in German), or press the middle button (after `./install.sh button`). To snooze: tap Snooze, or say "snooze" or "five more minutes" (a ringing timer has no Snooze button; snooze it by voice).

There is one timer and one alarm at a time. Both keep working when the clock is not on screen, and they survive a restart of the Spot, an app update and a change of the time or the time zone.

---

## The apps screen

<p align="center">
  <img src="../images/shot-apps.png" alt="Spot Clock apps screen on the round display, German UI: Claude and Spotify at the top, below them Spot Voice, ChatGPT and Aurora Store, then Einstellungen (Settings), AudioFX and Browser, a half-faded row of more apps, and the Zur Uhr (Back to clock) button at the bottom" width="300">
</p>
<p align="center"><sub>The apps screen (German UI: "Zur Uhr" = "Back to clock").</sub></p>

The Spot has no app drawer of its own. Spot Clock brings one in the same look:

1. **Tap the clock.** The apps screen opens, as bright as the clock is right now (never brighter).
2. Your most-used apps come first: **Claude, Spotify, Spot Voice, ChatGPT, Aurora Store, Settings** (each only if installed), two at the top, three per row below. All other apps follow in alphabetical order. Swipe up for more. Towards the edge the rows get smaller and fade out, so they fit the circle.
3. **Tap an app** to open it. When you leave that app (Home), you are back at the clock.
4. **"Back to clock"** at the bottom returns to the clock.

What a tap on the clock does:

| Situation | A tap … |
|---|---|
| The clock is the home screen (normal case) | opens the apps screen |
| A timer or alarm is ringing | stops it (except a tap on Snooze; in the first second only the Stop button) |
| The now-playing face is shown | shows the three buttons; then previous track, pause or play, next track. A tap on the time at the top opens the apps screen. |
| The night face is shown | shows the time big for 3 seconds |
| You opened Spot Clock from the app list as a normal app | closes it |

---

## Home screen and screensaver

The installer makes Spot Clock both:

- **Home screen.** After a conversation, after pressing Home and after a reboot you land on the clock. The screen stays on while the clock is in front. As the home screen, Back does nothing, because there is nothing to go back to. The first time it runs as home screen, it also sets a plain dark wallpaper (seen behind the lock screen) to match.
- **Screensaver.** When the Spot is idle, Android's screensaver shows the same clock face, with the same automatic brightness. Stop, Snooze, the now-playing buttons and the big time on the night face work there too; any other tap ends the screensaver.

---

## Animations and screen reader

- If Android's **"Remove animations"** is on (Settings > Accessibility), the motion stops: the light ring does not breathe, circle or pulse but glows steadily, the three dots of "Listening" stand still, and the ringing face shows a steady ring instead of the pulses.
- With **TalkBack** the clock reads out the time ("It is 21:17"), and while ringing "Ringing – double-tap to stop". A double tap then stops the ringing.

---

## The weather place

Weather and sun times come from [Open-Meteo](https://open-meteo.com/), a free weather service without account or API key. The clock asks for new data at most every 15 minutes while a face is on screen, and when you ask Spot Voice for the weather ("what's the weather tomorrow", chapter 6). It keeps the last answer, so it has data right after a restart. The request contains only the coordinates of your weather place.

There is **no default place**. Until you set one, the clock shows no weather.

### Set or change it with the installer

1. Run the `clock` phase with your town:

   ```bash
   ./install.sh clock --place "Berlin"
   ```

2. The installer looks the name up with Open-Meteo. If several places have that name, it lists them:

   ```text
   [..] Looking up "Berlin" (Open-Meteo) ...
   Several places are called "Berlin":
       1) Berlin, Berlin, Stadt, State of Berlin, Germany
       2) Berlin, City of Berlin, Coos, New Hampshire, United States
       3) Berlin, Borough of Berlin, Camden, New Jersey, United States
      ...
   ?? Which one? Number 1-10 (0 = none of these) [1]:
   ```

3. Type the number of your place and press Enter.
4. Confirm the place and its coordinates with `Y`.
5. The installer sends the place to the clock on the Spot. The weather appears a few seconds later.

**Tips for the name:**

- Use the **town name, not a postal code**. Open-Meteo finds places by name. If you type digits, the installer says: `Open-Meteo finds places by name, not by postal code. Type the town name, e.g. "Neustadt, Holstein".`
- Add the region after a comma to narrow the list: `"<town>, <region>"`, for example `--place "Neustadt, Holstein"` or `--place "Hamburg, Germany"`. The part after the comma is matched against state, district and country.
- If nothing fits, answer `0`. The installer then lets you try another name (up to 5 tries). An empty answer means no weather; the clock then simply runs without it.

### Set it by hand

If you know the coordinates (latitude and longitude, as decimal numbers), send them directly:

```bash
adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
```

Both `lat` and `lon` are needed. `place` is optional and only stored for reference. A new place clears the cached weather.

To forget the place completely, clear the app's data. This also deletes a set timer and alarm:

```bash
adb shell pm clear ai.pocket.spotclock
```

---

## Languages

Spot Clock speaks **English** or **German**. It follows the Spot's system language, which the installer sets with `--lang` during `setup` (chapter 4). The labels, weather descriptions and weekday and month names change with it:

| English | German |
|---|---|
| SUNRISE / SUNSET | AUFGANG / UNTERGANG |
| RAIN | REGEN |
| NO LOCATION / LOADING … | ORT FEHLT / LÄDT … |
| Paused | Pausiert |
| 22:17 · ALARM | 22:17 · WECKER |
| 06:30 · MON–FRI / 08:00 · DAILY | 06:30 · MO–FR / 08:00 · TÄGLICH |
| 07:09 · SNOOZE | 07:09 · SCHLUMMERN |
| 06:30 · MISSED | 06:30 · VERPASST |
| TIMER · 3 SEC / TIMER · 1 MIN 30 SEC | TIMER · 3 SEK / TIMER · 1 MIN 30 SEK |
| Stop / Snooze · 9 min | Stopp / Schlummern · 9 Min |
| Say “Alexa, stop” / Tap Stop | Sag „Alexa, stopp“ / Tipp auf Stopp |
| or press the middle button | oder drück die mittlere Taste |
| Listening | Ich höre zu |
| 6 OF 10 | 6 VON 10 |
| Music isn't responding | Musik reagiert nicht |
| Back to clock | Zur Uhr |
| Spot Clock (app name) | Spot-Uhr |

Times are always in 24-hour format, in both languages. The screenshots in this guide show the German UI.

---

## Broadcasts the clock accepts

For tests and automation from your computer. If `adb devices` lists nothing, connect first with `adb connect 192.168.x.y:5555` (address from `./install.sh status`). If it lists more than one device, add `-s 192.168.x.y:5555` after `adb`.

| Action | Command | Effect |
|---|---|---|
| Set a timer | `adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600` | Starts a 10-minute timer and replaces a running one. `seconds` must be a **long** (`--el`); `0` cancels. |
| Cancel the timer | `adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 0` | Cancels the countdown. |
| Set an alarm | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30` | Alarm at the next 06:30, today or tomorrow. |
| Set a repeating alarm | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30 --ei repeat 31` | `repeat` = the days as a bit mask: Monday 1, Tuesday 2, Wednesday 4, Thursday 8, Friday 16, Saturday 32, Sunday 64, added up. `31` = Monday to Friday, `96` = weekend, `127` = every day, `0` = once. |
| Cancel the alarm | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour -1` | Cancels the alarm. |
| Stop ringing | `adb shell am broadcast -a ai.pocket.spotclock.STOP_RINGING -p ai.pocket.spotclock` | Silences a ringing timer or alarm. |
| Snooze | `adb shell am broadcast -a ai.pocket.spotclock.SNOOZE -p ai.pocket.spotclock --ei minutes 5` | Snoozes what is ringing (default 9 minutes). |
| Show an assistant state | `adb shell am broadcast -a ai.pocket.heyclaude.STATE -p ai.pocket.spotclock --es state active --es wake Alexa` | `state` = `off`, `listening` or `active`. Spot Voice normally sends this itself. `active` makes the light ring pulse slowly (as during a conversation). `wake` is the command word shown in the ringing hint (empty = "Tap Stop"). |
| Test the night face | `adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux 0` | Pretends the room is dark (0 lux) and shows the night face at once. `--ef lux -1` hands back to the light sensor (so does restarting the app). Only works from `adb shell`, and only on a Spot with a light sensor. |
| Set the weather place | `adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin` | See [Set it by hand](#set-it-by-hand). |

> [!IMPORTANT]
> Always include `-p ai.pocket.spotclock`. Android does not deliver these broadcasts to the app without it. Also watch the type: `--ei seconds 600` (an int instead of a long) is read as "no value" and **cancels** the timer.

The timer and alarm broadcasts only work from `adb shell` (they need the permission `android.permission.DUMP`, which adb holds and other apps do not) and from Spot Voice (through the shared permission `ai.pocket.permission.SPOT`).

**The clock API.** Spot Voice talks to the clock through a small content provider, `content://ai.pocket.spotclock.api`. You can call it from adb too, for example to read the state (timer, alarm, ringing, weather, now playing) or to set a timer:

```bash
adb shell content call --uri content://ai.pocket.spotclock.api --method state
adb shell content call --uri content://ai.pocket.spotclock.api --method timer_set --arg 600
adb shell content call --uri content://ai.pocket.spotclock.api --method alarm_set --arg 06:30,31
adb shell content call --uri content://ai.pocket.spotclock.api --method overlay --arg "Hello" --extra kind:s:INFO
```

A card's text (`overlay`) has up to two lines, separated by a line break, and the first line may start with an icon, for example `:timer: Timer · 10:00`. The clock does not show emoji. All methods, fields and icons are listed in [apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider).

The clock logs to `adb logcat -s SpotClock`.

---

## What the installer does for you

The `clock` phase:

1. Downloads `spot-clock.apk` from the latest GitHub release, checks its SHA-256 and installs it. With `--from-source` it builds the app instead.
2. Allows notification access for the now-playing face, **after asking `[y/N]`**. If you answer No, it opens the settings on the Spot instead. Tap **"Spot Clock"**, switch on **"Allow notification access"** and confirm with **"Allow"**. The installer waits up to 5 minutes for the switch.
3. Makes Spot Clock the home screen and the screensaver.
4. Looks up your weather place with Open-Meteo, lets you pick and confirm it, and saves it in `.state/config.env`.
5. Starts the clock with the coordinates.

`./install.sh --dry-run clock` shows the commands:

```text
==> Home screen and screensaver
+ adb shell cmd package set-home-activity ai.pocket.spotclock/.ClockActivity
+ adb shell settings put secure screensaver_components ai.pocket.spotclock/ai.pocket.spotclock.ClockDream
+ adb shell settings put secure screensaver_enabled 1
+ adb shell settings put secure screensaver_activate_on_sleep 1
+ adb shell settings put secure screensaver_activate_on_dock 1
[ok] Spot Clock is the home screen and the screensaver
     On the Spot: tap the clock to open the app list; "Back to clock" returns.
```

---

## Check

1. Run the checks:

   ```bash
   ./install.sh verify
   ```

   These lines must show ✓: `Spot Clock installed`, `Spot Clock is the home screen`, `Spot Clock is the screensaver`. `Notification access for Spot Clock` is only needed for the now-playing face.
2. On the Spot, press Home: the clock appears.
3. The weather complication shows a temperature and a description, not `—` and NO LOCATION. Right after setting the place, wait a few seconds.
4. Say your command word ("Alexa", in mode `assistant` "Hey Claude"): the light ring at the rim breathes orange and the "Listening" card appears.
5. Tap the clock: the apps screen opens. Tap "Back to clock".
6. Play some music: the now-playing face appears with cover and title. A tap shows the three buttons.
7. Optionally the night face, without darkening the room: `adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux 0`, then `--ef lux -1`.

---

## If something goes wrong

| Symptom | See |
|---|---|
| The weather shows `—` / NO LOCATION | [No weather on the clock](09-troubleshooting.md#no-weather-on-the-clock) |
| `Could not download the app release from GitHub` | [The app release cannot be downloaded](09-troubleshooting.md#the-app-release-cannot-be-downloaded) |
| No cover or title while music plays | [The now-playing face does not appear](09-troubleshooting.md#the-now-playing-face-does-not-appear) |
| Home shows another launcher, or the clock does not come back | [The clock is not the home screen](09-troubleshooting.md#the-clock-is-not-the-home-screen) |
| No light ring when you say the wake word | [The wake word does not react](09-troubleshooting.md#the-wake-word-does-not-react) |

---
[← 6 · Voice commands](06-voice-commands.md) · [Overview](../../README.md) · [8 · Train your own wake word →](08-wakeword-training.md)
