<sub>**English** · [Deutsch](../de/06-voice-commands.md)</sub>

# 6 · Voice commands

> **Goal:** Control music, internet radio, timers and alarms by voice and ask for the time, the date and the weather, recognised offline on the Spot, without opening the assistant. · **Time:** 10 minutes to read · **Installer:** `./install.sh voice`

Not every request needs Claude or ChatGPT. "Set a timer for ten minutes" or "play radio BBC one" should just happen, quickly and without the cloud. That is what the offline voice commands are for. The speech recognition runs on the Spot itself with a small [Vosk](https://alphacephei.com/vosk/) model, in English or German. The Spot answers like a smart speaker, with a short spoken sentence in the command language ("Okay, timer for five minutes.").

---

## How a command works

1. Say the wake word. Which one depends on the [wake mode](05-voice-assistant.md#alexa-for-commands-claude-via-the-button): "Alexa" in mode `alexa`, "Hey Jarvis" in mode `hey_jarvis`, "Hey Claude" (or "Hey ChatGPT") in mode `assistant`.
2. You hear a short **chime** (two rising notes). The Spot pauses its own music, if any is playing (its internet radio only turns down). The light ring at the clock's rim breathes orange, and the "Listening" card appears.
3. Say your command within about **2 seconds**, for example "set a timer for five minutes". The Spot listens until you stop talking, for at most about 8 seconds in total. If you stop after an unfinished phrase such as "play …" or "set a timer for …", it waits up to 4 more seconds for the rest.
4. Vosk turns what you said into text **on the Spot**, with up to three readings, and the command parser checks them against the tables below. If none of them is a command, the Spot listens to the same recording once more, this time only for command words (see [Tips for good recognition](#tips-for-good-recognition)).
5. The Spot **answers**: a short spoken sentence, or for music and volume a tone or the music itself ([Spoken answers](#spoken-answers)). A card at the bottom of the clock shows what it did and what it heard ([chapter 7](07-clock.md#the-info-card-what-spot-voice-heard)). Then paused music comes back.

For example: "Alexa … set a timer for five minutes", "Alexa … play radio BBC one", "Alexa … louder", "Alexa … wake me up at seven", "Alexa … what's the weather tomorrow". Make a short pause after "Alexa" and wait for the chime.

What happens next depends on what the Spot heard and on the wake mode:

| The Spot heard | "Alexa" or "Hey Jarvis" (modes `alexa`, `hey_jarvis`) | "Hey Claude" (mode `assistant`) |
|---|---|---|
| A command | It runs, and the Spot confirms it with a short sentence or a tone ([Spoken answers](#spoken-answers)). For "play …" and "radio …" the music starting is the confirmation. The assistant does **not** open. | the same |
| Nothing within 2 seconds | **Nothing to do:** no tone, nothing opens, and paused music continues. | The assistant opens in voice mode (chapter 5). |
| One or two words that are no command | **Not understood**, if the words sound like a command ("timer for blue"): the Spot says "Sorry, I didn't catch that." Any other words are a **false alarm**: the Spot stays silent, nothing opens, and music that was playing continues. | The assistant opens. The words themselves are not passed on. |
| More than two words that are no command | **Not understood** or **false alarm**, as above. | The same as in the left column: a real wake word is followed by a pause, so ongoing talk means the wake word fired on room conversation. Nothing opens. |

The outcomes without a command differ on purpose. **Nothing to do** means the word fired but nobody said anything after it, for example a false wake on the TV, or "Alexa" said by mistake. There is nothing to report, so there is no tone; the log shows `Word without a command -> nothing to do`. **False alarm** means someone kept talking without a command, usually room conversation after a false "Alexa". The Spot stays silent so that it does not interrupt anyone; the log shows `No command in '…' -> probably a false alarm, ignored`. **Not understood** means the words were meant as a command (they start with a command word such as "set" or "play", or name something like a timer, an alarm, the radio, the volume or the weather) but did not make one; the log shows `'…' sounds like a command, but none matched -> not understood`. The "more than two words" rule only applies in mode `assistant`, where a short reply after "Hey Claude" should still open the assistant. "Alexa" and "Hey Jarvis" never open it.

Music after a command: paused music continues after the answer, after every command except "pause", "stop", "radio off" and commands that start new music. If "play …" fails, the music stays paused.

> [!TIP]
> Wait for the chime, then say the command in one go. Use the phrases from the tables below. The parser understands many variants, but it does not understand free sentences.

> [!NOTE]
> Without a Vosk model on the Spot, voice commands are off. In mode `assistant` the wake word then opens the assistant right away, after the two rising notes. In the modes `alexa` and `hey_jarvis` the word then does nothing at all, not even a chime (the log shows `Word without a command -> nothing to do`), so these modes need the Vosk model.

---

## Spoken answers

The Spot answers in the command language, in short sentences like a smart speaker:

| You ask for | The Spot says (examples) |
|---|---|
| a timer | "Okay, timer for five minutes." |
| the time left | "Your timer goes off in three minutes." |
| cancelling the timer | "Okay, timer cancelled." or "There's no timer running." |
| an alarm | "I'll wake you tomorrow at seven a.m.", "I'll wake you on weekdays at six thirty a.m." |
| the next alarm | "Your alarm goes off tomorrow at seven a.m." |
| cancelling the alarm | "Okay, alarm cancelled." or "There's no alarm set." |
| snooze | "Okay, I'll wake you again in nine minutes." |
| a sleep timer | "Okay, I'll stop the music in thirty minutes.", "Okay, the sleep timer is off." |
| the time | "It's seven thirty p.m." |
| the date | "Today is Sunday, November twenty-ninth." |
| the weather | today with the current temperature, or tomorrow: "Tomorrow, cloudy with a high of nine degrees. Rain is likely." |
| help | "You can say, for example: Timer for ten minutes. Play the radio. Or ask: What's the weather tomorrow?" |
| something that did not work | "I couldn't play that on Spotify.", "Sorry, I couldn't find that station.", "I'm not connected to the internet right now.", "I don't have any weather data right now." |
| words that sound like a command but are none | "Sorry, I didn't catch that." |

Music, radio, volume, "pause" and "stop" get no sentence: a short tone, or the music itself, is the answer. "What's playing" shows title and artist (or the station) on a card on the clock. Room talk after a false "Alexa" gets no answer at all.

**The voice.** The answers are short recordings that ship inside the app: about 610 German and 660 English clips, about 2 MB per language (Ogg Opus). Nothing is synthesized on the Spot and nothing is sent anywhere for it. Spot Voice puts each answer together from these clips ("It's" + "seven" + "thirty p.m."); the first sound comes about 160–220 ms after it starts an answer (measured on the Spot). The voice is a female voice made with [KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) (`kugelaudio-0-open`, MIT licence; voice "clear" for German, "english_female" for English). It was rendered once on a Mac when the app was built, with a "smart speaker" sound preset (less bass, clearer highs, light compression, 7 % faster). KugelAudio puts an inaudible AudioSeal watermark into its output. How the clips are made: [chapter 10](10-architecture.md#spoken-answers-speech).

**How loud.** The answers follow the music volume, like on an Echo: "volume five", "louder" or the volume keys change both. The volume keys on top move the music volume (0 to 15), and the volume panel shows the music slider. With the music muted ("mute") you do not hear the answers either. In the Spot Voice app, **Advanced** → **Answer at volume 0** sets the audio channel:

| Answer at volume 0 | `mode` | Volume |
|---|---|---|
| Off (default) | `assistant` | follows the music volume |
| On | `alarm` | the alarm volume, scaled with the music volume but never below 30 %, so answers stay audible at music volume 0 |
| by broadcast only | `a11y` | the accessibility channel; on this ROM it also follows the music volume |

**Switching it off.** In the Spot Voice app, switch off **Spoken answers**: then you only hear the tones (a short note up for "done", a soft note down for an error). By adb (the listening service must be running):

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --ez on false
adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --es mode alarm --ef gain 1.0
```

`--ez on true` switches the answers on again. `--ef gain` (0 to 2, default 1.0) makes the voice and the tones louder or quieter than the channel's volume.

**Interrupting.** Say "Alexa" while the Spot is talking: it stops at once and listens. While it talks, the wake word needs a slightly higher score, so the Spot does not wake itself; none of the clips contains "Alexa", "Jarvis", "Claude" or "ChatGPT".

---

## Command language

Voice commands work in **English** or **German**, one at a time. The default follows the Spot's system language. The command language is independent of the assistant: Claude can talk to you in any language, but the offline commands need the language you chose here. The spoken answers use the command language too.

Each language needs its own Vosk model on the Spot (`vosk-en` or `vosk-de`). The installer copies only the model of your language. To switch:

| Way | Command or step | Notes |
|---|---|---|
| Installer (recommended) | `./install.sh voice --lang en` | Downloads and copies the English model, then switches. `--lang` is saved and also sets the installer's language and, the next time `setup` runs, the Spot's system language. |
| Spot Voice app | **Language** → Deutsch / English | Only works if the model of that language is already on the Spot. **Advanced** → **Diagnostics** tells you: **Voice commands (vosk-en)** shows `present`. |
| Broadcast | `adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en` | Same as the app picker. |

---

## English commands

Words like "please", "can you", "could you", "just", "for me", "on Spotify" and a leading "hey Claude" or "ok ChatGPT" are ignored, so "can you play Queen on Spotify please" works like "play Queen". Numbers can be words or digits.

### Music

| You say | What happens |
|---|---|
| "play Queen", "play Queen on Spotify", "play some jazz", "play songs by Adele", "play music by the Rolling Stones", "put on …", "listen to …" | Spotify ([Spotify](#spotify)). Only a name that looks like a station ("play SWR3", "play BBC Radio 1") or a station you played before goes to the radio (see [Internet radio](#internet-radio-how-stations-are-found)). |
| "play the album Thriller by Michael Jackson", "play the song Bohemian Rhapsody", "play the playlist chill vibes" | Spotify: that album, song or playlist. |
| "pause", "stop", "stop the music", "pause the music", "be quiet", "stop playing" | Pause (any player). Also stops a ringing timer or alarm. |
| "resume", "continue", "play", "play some music", "keep playing", "unpause", "music on" | Play / continue. |
| "next", "skip", "next song", "skip this song", "play the next song" | Next track (with the radio: the next station). |
| "previous", "go back", "previous song", "last song", "play the previous song" | Previous track. |
| "what's playing", "what song is this", "who is singing" | Title and artist appear on the clock. |

### Volume

| You say | What happens |
|---|---|
| "louder", "volume up", "turn it up", "increase the volume" | Media volume up by 2 steps. |
| "much louder", "a lot louder" | Up by 4 steps. |
| "quieter", "softer", "volume down", "turn it down", "lower the volume" | Down by 2 steps. |
| "much quieter" | Down by 4 steps. |
| "volume five", "set the volume to three", "volume seven" | Volume level 0 to 10 (here 5, 3, 7). |
| "mute", "sound off" / "unmute", "sound on" | Music volume to 0 / back to where it was. |

### Radio

| You say | What happens |
|---|---|
| "radio BBC one", "play radio KEXP", "turn on radio Antenne Bayern", "turn on the radio station KEXP", "start radio …", "listen to radio …" | Searches the station and plays it. |
| "radio on", "turn on the radio" | The last station again. |
| "next station", "another station" | The next of the stations you played before. |
| "radio off", "turn off the radio", "stop the radio", "turn the radio off" | Stops the radio. |

### Timer

| You say | Timer |
|---|---|
| "set a timer for 5 minutes", "set a timer for five minutes" | 5 min |
| "timer ten minutes", "timer 10 minutes", "ten minutes" | 10 min |
| "timer twenty five minutes" | 25 min |
| "timer for 90 seconds", "set a timer for one and a half minutes" | 1 min 30 s |
| "set a timer for half an hour", "half an hour" | 30 min |
| "a quarter of an hour", "three quarters of an hour" | 15 min, 45 min |
| "timer for one and a half hours", "set a timer for an hour and a half" | 1 h 30 min |
| "1 hour 30 minutes", "set a timer for an hour and fifteen minutes" | 1 h 30 min, 1 h 15 min |
| "wake me up in twenty minutes" | 20 min (a timer, because of "in") |
| "how much time is left", "how much time is left on the timer", "how long" | Says the time left. |
| "cancel the timer", "stop the timer", "timer off", "delete the timer" | Cancels the running timer. |

Units: hours, minutes and seconds (also "hrs", "mins", "secs"). The longest timer is 24 hours.

### Alarm

| You say | Alarm |
|---|---|
| "wake me up at 7", "wake me up at seven", "wake me up at seven in the morning" | 07:00 |
| "set an alarm for 6:30", "set an alarm for 6.30", "alarm at six thirty", "wake me up at seven thirty" | 06:30, 07:30 |
| "alarm at seven oh five" | 07:05 |
| "set an alarm for half past seven" | 07:30 |
| "alarm at quarter past eight" | 08:15 |
| "wake me at quarter to eight" | 07:45 |
| "wake me up at ten past six", "alarm at twenty to seven" | 06:10, 06:40 |
| "alarm at 6 am", "wake me up at 6 a.m.", "set an alarm for seven a m" | 06:00, 06:00, 07:00 |
| "alarm at 6 pm", "set an alarm for 7pm", "set an alarm for six thirty p m", "alarm at seven in the evening" | 18:00, 19:00, 18:30, 19:00 |
| "alarm at noon", "alarm at midnight" | 12:00, 00:00 |
| "wake me up on weekdays at six" | 06:00, Monday to Friday |
| "set an alarm every day at eight" | 08:00, every day |
| "alarm at nine on weekends" | 09:00, Saturday and Sunday |
| "wake me up every monday at eight", "set an alarm for eight on mondays and fridays" | 08:00 on those days |
| "when is my alarm" | Says when it rings next. |
| "snooze", "snooze for five minutes", "five more minutes" | Snoozes a ringing alarm or timer (9 minutes, or as many as you say). |
| "cancel the alarm", "turn off the alarm", "alarm off", "don't wake me" | Cancels the alarm. During a snooze it only ends the snooze. |

Without "am", "pm", "in the morning" or "in the evening" the hour counts as written in 24-hour time: "alarm at seven" is 07:00, "alarm at nineteen" is 19:00. Without days the alarm rings once, the next time that clock time comes round, today or tomorrow. With days ("on weekdays", "every day", "on weekends", "on mondays") it repeats. A single day without "every" ("on Monday at seven") does not work as a one-off alarm for that day: the alarm rings at the next 07:00. There is one alarm at a time; a new one replaces the old one.

### Time, date and weather

| You say | The Spot says |
|---|---|
| "what time is it", "what's the time" | the time |
| "what day is it today", "what's the date tomorrow" | the date of today or tomorrow |
| "what's the weather", "what's the weather tomorrow", "will it rain tomorrow" | the weather of today or tomorrow at your weather place ([chapter 7](07-clock.md#the-weather-place)) |

### Sleep timer, help, never mind

| You say | What happens |
|---|---|
| "sleep timer thirty minutes", "sleep timer one hour" | Stops the music after that time (at most 24 hours). |
| "cancel the sleep timer" | Cancels it. |
| "help", "what can you do" | A short spoken help. |
| "never mind", "forget it" | Nothing; paused music continues. |

---

## German commands (Deutsch)

Set the command language to German first. Filler words such as "bitte", "mal", "doch", "auf Spotify" and the assistant's name are ignored. Numbers can be words or digits; "fünf und zwanzig", "fünfundzwanzig" and "zwo" all work.

### Music

| You say (German) | What happens |
|---|---|
| „spiel Queen", „spiel Queen auf Spotify", „spiele Musik von Queen", „spiel bitte die Beatles", „spiel Kings of Leon" | Spotify. Only a name that looks like a station („spiel SWR3", „spiel Antenne Bayern") or a station you played before goes to the radio. |
| „spiel das Album Thriller von Michael Jackson", „spiel das Lied Yellow von Coldplay", „spiel die Playlist entspannen" | Spotify: that album, song or playlist. |
| „Pause", „stopp", „stop", „anhalten", „halt", „Ruhe", „aus", „Musik aus" | Pause. Also stops a ringing timer or alarm. |
| „weiter", „weiterspielen", „fortsetzen", „Musik", „Musik an", „spiel Musik", „spiel weiter" | Play / continue. |
| „nächstes Lied", „nächster Song", „überspringen", „skip" | Next track (with the radio: the next station). |
| „vorheriges Lied", „zurück", „nochmal", „das letzte Lied" | Previous track. |
| „was läuft gerade", „wer singt das" | Title and artist appear on the clock. |

A sentence that starts with „spiel" is always music: „spiel Zurück zum Glück" searches that song and does not go back a track.

### Volume (Lautstärke)

| You say (German) | What happens |
|---|---|
| „lauter" / „viel lauter" | Volume up by 2 / 4 steps. |
| „leiser" / „viel leiser" | Volume down by 2 / 4 steps. |
| „Lautstärke fünf", „Lautstärke auf drei", „Lautstärke zwo" | Volume level 0 to 10 (here 5, 3, 2). |
| „stumm", „Ton aus" / „Ton an", „nicht mehr stumm" | Music volume to 0 / back to where it was. |

### Radio

| You say (German) | What happens |
|---|---|
| „Radio SWR drei", „spiel Radio Bayern drei", „Sender Eins Live", „schalte das Radio an Antenne Bayern", „mach Radio …", „starte Radio …" | Searches the station and plays it. |
| „Radio an", „Radio" | The last station again. |
| „nächster Sender", „anderer Sender" | The next of the stations you played before. |
| „Radio aus", „Radio stopp", „das Radio aus" | Stops the radio. |

### Timer

| You say (German) | Timer |
|---|---|
| „Timer zehn Minuten", „zehn Minuten" | 10 min |
| „stell einen Timer auf fünf Minuten" | 5 min |
| „Timer fünfundzwanzig Minuten", „Timer zwo Minuten" | 25 min, 2 min |
| „Timer neunzig Sekunden", „Timer eineinhalb Minuten" | 1 min 30 s |
| „Timer halbe Stunde", „Timer Viertelstunde" | 30 min, 15 min |
| „Timer anderthalb Stunden", „Timer eineinhalb Stunden" | 1 h 30 min |
| „Timer eine Stunde und fünf Minuten" | 1 h 5 min |
| „in zwei Stunden" | 2 h |
| „wie lange noch", „wie lange läuft der Timer noch" | Says the time left. |
| „Timer aus", „Timer abbrechen", „Timer stopp", „Timer stoppen", „Timer löschen", „lösche den Timer", „stoppe den Timer", „brich den Timer ab" | Cancels the running timer. |

The parser also accepts the words „Countdown", „Eieruhr", „Stoppuhr" and „Kurzzeitwecker". The longest timer is 24 hours.

### Alarm (Wecker)

| You say (German) | Alarm |
|---|---|
| „Wecker um sieben Uhr", „Wecker um 7 Uhr", „Wecker um sieben" | 07:00 |
| „Wecker um sieben Uhr dreißig", „Wecker um sieben dreißig" | 07:30 |
| „weck mich um halb sieben" | 06:30 |
| „Wecker Viertel nach acht" | 08:15 |
| „Wecker Viertel vor acht" | 07:45 |
| „Wecker um fünf vor halb acht" | 07:25 |
| „Wecker auf sechs" | 06:00 |
| „Wecker um neunzehn Uhr", „Wecker um sieben Uhr abends" | 19:00 |
| „weck mich werktags um halb sieben" | 06:30, Monday to Friday |
| „Wecker jeden Tag um acht Uhr" | 08:00, every day |
| „Wecker am Wochenende um neun Uhr" | 09:00, Saturday and Sunday |
| „weck mich montags um acht", „Wecker montags und mittwochs um sieben" | 08:00 / 07:00 on those days |
| „wann klingelt mein Wecker" | Says when it rings next. |
| „schlummern", „schlummern fünf Minuten", „noch fünf Minuten" | Snoozes a ringing alarm or timer (9 minutes, or as many as you say). |
| „Wecker aus", „Wecker ausschalten", „Wecker abbrechen", „lösche den Wecker" | Cancels the alarm. During a snooze it only ends the snooze. |

Note the German convention: „halb sieben" is **6:30** (half *to* seven), while English "half past seven" is 7:30. German times are 24-hour: for the evening say „neunzehn Uhr", or add „abends" („sieben Uhr abends" is 19:00). As in English, „am Montag um sieben" (one day without „jeden" or the plural „montags") rings at the next 07:00, not only on Monday.

### Time, date and weather (Uhrzeit, Datum, Wetter)

| You say (German) | The Spot says |
|---|---|
| „wie spät ist es", „wie viel Uhr ist es" | the time |
| „welcher Tag ist heute", „der Wievielte ist heute", „welcher Tag ist morgen" | the date of today or tomorrow |
| „wie wird das Wetter", „wie wird das Wetter morgen", „regnet es morgen", „wie warm ist es draußen" | the weather of today or tomorrow at your weather place |

### Sleep timer, help, never mind

| You say (German) | What happens |
|---|---|
| „Schlaftimer dreißig Minuten", „Schlaftimer eine Stunde" | Stops the music after that time (at most 24 hours). |
| „Schlaftimer aus" | Cancels it. |
| „Hilfe", „was kannst du" | A short spoken help. |
| „vergiss es", „schon gut" | Nothing; paused music continues. |

---

## Internet radio: how stations are found

Stations come from [radio-browser.info](https://www.radio-browser.info/), a free, open directory of internet radio stations (no account, no key). Only the spoken station name is sent there. The directory has several servers; if one does not answer quickly, the Spot asks the next one.

1. **Spoken words become a search text.** Number words become digits, and single spoken letters are joined:

   | You say | Search text |
   |---|---|
   | "s w r drei" | `swr3` |
   | "Bayern drei" | `bayern 3` |
   | "Eins Live" | `1 live` |
   | "b b c radio one" | `bbc radio 1` |
   | "k e x p" | `kexp` |

   The Spot searches with and without spaces (`swr 3` and `swr3`).
2. **One worldwide search, your country first.** The Spot asks the directory once, worldwide, for the 40 most popular stations whose name contains the search text. In each rule below, stations from your country come first: German stations for German commands; for English commands, the country of the Spot's language setting (for `en-US`: the USA).
3. **Picking the station.**
   - "**radio** …" (or „Radio …"): a station whose name matches exactly, ignoring case, spaces and punctuation. Otherwise the most popular station whose name starts with your words. Otherwise the most popular search result. If there is nothing at all, the Spot says "Sorry, I couldn't find that station." If no server of the directory answers, it says "I'm not connected to the internet right now."
   - "**play** …" (or „spiel …"): the Spot decides from the name alone, without asking the directory:
     - A name with a station word or a broadcaster in it ("radio", "FM", "Welle", "Antenne", "Sender", SWR, WDR, NDR, BBC, bigFM, 1LIVE and the like, or a code such as `swr3`) is searched like "radio …". It never goes to Spotify; if no station is found, the Spot says "Sorry, I couldn't find that station."
     - A name with digits but no station word: a station only if its name matches **exactly** and at least **20** radio-browser.info users voted for it. Otherwise the request goes to Spotify.
     - Everything else goes straight to Spotify. So „spiel SWR3" plays the station, while "play Queen" and also "play Fritz" (a station without a station word) go to Spotify. When you want the radio, say "radio …".

     A station you played before plays right away. An artist whose name is exactly in the artist list (see [Spotify](#spotify)) goes to Spotify even with a station word in it. "play music by …" and "play the album / song / playlist …" always go to Spotify.

The Spot remembers the last 12 stations you played (only on the Spot). A station it knows starts without asking the directory again, "radio on" plays the last one, and "next station" switches through them. Without any known station both answer "Sorry, I couldn't find that station."

The radio plays inside Spot Voice. "pause", "resume" and the volume commands work as for any player. With notification access (chapter 7), the clock shows the station name and logo. Starting Spotify stops the radio, and the radio stops when another app starts playing music.

> [!TIP]
> Abbreviations are recognised best letter by letter: "s w r drei", "b b c radio one", "n d r zwei". If you want a specific station, start with "radio": that search is more forgiving than "play".

---

## Spotify

Requirements:

1. Spotify is installed. The installer asks during `./install.sh apps`. To add it later:

   ```bash
   ./install.sh apps --spotify
   ```

2. You have opened Spotify on the Spot once and **logged in** there (tap the clock, then Spotify). It was measured with Spotify 9.2 and a Premium account; a free account was not tested.
3. Spot Voice's accessibility service is on (chapter 5). For Spotify it also taps inside the Spotify app, see below.

**How "play …" starts Spotify.** Spotify ignores play requests from other apps: on the Spot, the standard "play from search" request, the play commands of its media session and the `:play` link all did nothing (measured with Spotify 9.2). So Spot Voice does what you would do by hand:

1. It opens Spotify's own search for your words.
2. It opens the best hit. A result whose name matches exactly comes first (the artist "Queen" before the album "Queen: Greatest Hits"); if nothing fits after 3.5 seconds, the top hit.
3. Its accessibility service presses play on that page: the "Play" button ("Wiedergeben" or "Playlist wiedergeben" in the German app), the green play button in the row with "Follow", or the first track after scrolling.
4. As soon as Spotify's media session plays new music, the Spot goes back to the clock. Success is silent: the music is the answer.

Measured on the Spot: artists, albums, songs and playlists start in 6 to 13 seconds. If that fails and you asked for an artist (a name from the artist list, or "play music by …"), a fallback looks the artist up on [MusicBrainz](https://musicbrainz.org/), opens the artist page in Spotify and presses play there. Only the artist name is sent, and only when this fallback actually runs; songs, albums, playlists and other words never go to MusicBrainz. MusicBrainz often answers "busy" (HTTP 503). After 22 seconds without music the Spot says "I couldn't play that on Spotify." What exactly Spotify finds for your words is decided by the Spotify app.

**Artist names.** The small Vosk models often mishear names. Before the search, Spot Voice compares what it heard with about 1500 well-known artists (a list from [Wikidata](https://www.wikidata.org/), CC0, built into the app), with the artists it has seen playing on the Spot (stored only on the Spot) and with your favourites, by sound. A close match replaces the heard words, and the log shows it as `Artist: '<heard>' -> '<name>' (0.93)`. A name that the speech model does not know at all can still come out wrong; then say it the way the Spot understands it, or add the album or song ("play the album …").

Pause, resume, next, previous and volume work through the normal media controls, for Spotify as well as for the radio.

**Without the taps in Spotify.** In the Spot Voice app, under **Advanced**, switch off **Start Spotify automatically**, or send:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y false
```

Then the accessibility service taps nothing in Spotify, and because Spotify ignores remote play requests, "play …" usually ends with "I couldn't play that on Spotify." `--ez spotify_a11y true` switches the taps on again. The order of the start methods is set with `--es spotify_strategies "S3,S4"` (S3 = Spotify's search with taps, S4 = the MusicBrainz fallback, only for artists; see [chapter 10](10-architecture.md#media-spotify-and-radio)).

If Spotify is not installed, the Spot says "I couldn't play that on Spotify." as well.

---

## Timers and alarms on the clock

Timers and alarms live in Spot Clock. As soon as one is set, the clock shows it:

<p align="center">
  <img src="../images/shot-timer.png" alt="Clock face with an orange timer arc along the rim and a capsule with a timer icon and 9:58 remaining at the top (German UI)" width="300">
</p>
<p align="center"><sub>A timer with 9:58 left (arc along the rim, time at the top). An alarm shows at the bottom, for example 06:30 · ALARM.</sub></p>

- **One timer and one alarm** at a time. A new timer replaces the old one, and the same goes for the alarm. A repeating alarm shows its days, for example **06:30 · MON–FRI**.
- They work even when the clock is not on screen, for example during a conversation, because Android's alarm service wakes the Spot. They survive a restart of the Spot, an app update and a change of the clock time.
- When a timer or alarm goes off, the ringing face comes to the front: **TIMER** with its length or **ALARM**, a big orange **Stop** button between pulsing rings and, for alarms, **Snooze · 9 min** ([chapter 7](07-clock.md#timer-and-alarm-on-the-face)). Music pauses and comes back afterwards. The alarm sound starts quietly and gets louder, and it turns down while the Spot listens to a command. An alarm rings for at most 10 minutes, a timer for at most 3 minutes.

**Stopping a ringing timer or alarm:**

- **Tap Stop** (or anywhere outside Snooze), or
- say the wake word and **"stop"** (English) or **„stopp"** (German), for example "Alexa … stop" (in mode `assistant`: "Hey Claude … stop"). The clock shows a hint for it, for example `Say “Alexa, stop”`, or
- press the **middle button** (after `./install.sh button`).

"Snooze" or "five more minutes" snoozes it instead (9 minutes by default). "Timer off" or „Timer aus" cancels a timer that is still counting down. To silence one that is already ringing, use "stop", the middle button or the screen.

Chapter 7 explains the [timer arc and alarm line](07-clock.md#timer-and-alarm-on-the-face) and the adb commands for timers and alarms.

---

## Tips for good recognition

- **Wait for the chime**, then speak. Words said before the chime can be cut off.
- **Use the phrases from the tables.** The parser understands many variants, but not free sentences.
- **Speak towards the Spot** at a normal volume. The Spot pauses its own music while it listens, but a loud TV next to it still makes recognition harder.
- **Spell abbreviations** letter by letter (radio stations).
- **Misheard command words are caught once more.** If the first reading is no command, Spot Voice decodes the same recording again with a closed list of command words (552 German and 324 English words). The recording stays in memory only and is never written. The second reading is only taken if it re-reads the first one, for example „Heimat fünf Minuten" → „Timer fünf Minuten", "shop" → "stop", „schon an" → „Ton an". Names of artists, songs and stations never come from this second pass. The log shows `Grammar pass: '…' -> '…' (accepted: …)`.
- The Vosk models are small and fast, but their vocabulary is limited. Unusual artist names can be misheard; [Spotify](#spotify) explains the name correction. Check what the Spot heard in the log:

  ```bash
  adb logcat -s HeyClaude
  ```

  ```text
  Command heard: 'set a timer for five minutes'
  Voice command 'set a timer for five minutes' -> Timer(300s)
  ```

- **Test without speaking:** the `COMMAND` broadcast runs a text as if it had been spoken:

  ```bash
  adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "set a timer for five minutes"
  # with German as the command language:
  adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer fünf minuten"
  ```

  The text is parsed in the current command language, and the command really runs (the timer above starts) and is answered. The log shows the result, for example `Test command 'set a timer for five minutes' (en) -> Timer(300s)`. Cancel the test timer with `--es text "cancel the timer"`. `HEARD` (same `--es text`) goes the whole way instead, as if Vosk had heard the text after "Alexa": music pause, decision, answer and music resume.

---

## What the installer does for you

The voice commands are set up by the `voice` phase (chapter 5). For commands it:

1. Downloads the small Vosk model of your language: `vosk-model-small-en-us-0.15` or `vosk-model-small-de-0.15`.
2. Checks its SHA-256 checksum, unpacks it and copies the folder to the Spot as `vosk-en` or `vosk-de` (about 50 MB). If the model is already there, it skips this step; `--force` copies it again.
3. Sends `SET_LANG` so Spot Voice loads the model.

The spoken answers need no installer step: the clips are part of the app. Spotify is installed by the `apps` phase if you said yes (or with `--spotify`). The dry-run shows the Vosk steps (`…` stands for the project folder, which the installer prints in full):

```text
==> Offline speech model for voice commands (Vosk, en)
[..] Downloading vosk-model-small-en-us-0.15.zip ...
+ curl -fL --retry 3 -o downloads/vosk-model-small-en-us-0.15.zip https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip
+ shasum -a 256 downloads/vosk-model-small-en-us-0.15.zip
+ unzip -q -o …/downloads/vosk-model-small-en-us-0.15.zip -d …/downloads
[..] Copying the model to the Spot (about 50 MB) ...
+ adb shell rm -rf /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-en
+ adb push …/downloads/vosk-model-small-en-us-0.15 /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-en
[ok] downloads/vosk-model-small-en-us-0.15/ -> /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-en/
```

---

## Check

1. Run the checks:

   ```bash
   ./install.sh verify
   ```

   The line `Vosk speech model on the Spot (vosk-en)` (or `vosk-de`) must show ✓.
2. In the Spot Voice app, **Advanced** → **Diagnostics** shows `present` for **Voice commands (vosk-en)**.
3. Say "Alexa" (in mode `assistant`: "Hey Claude"), wait for the chime, and say "set a timer for one minute". You hear "Okay, timer for one minute.", the card `Timer · 1:00` appears, and an orange arc runs along the clock's rim. After a minute it rings; tap Stop.
4. Without speaking, use the `COMMAND` broadcast from the tips above and read the log.

**Tested on a real Spot** (2026-11-29, with [`scripts/test-voice.sh`](10-architecture.md#testing-on-the-spot), Spotify 9.2):

- **Text cases** (they skip the microphone and the speech recognition): German 90 of 90, English 76 of 76. The German timer and alarm cases 32 of 32, every kind of spoken answer 34 of 34.
- **Synthetic speech** (the German cases spoken by the macOS voice "Anna", through the small German Vosk model, once without and once with the wake word "Alexa" in front): 170 of 178 together. The remaining misses come from the small German Vosk model, for example "Queen" → "wen" and "Ed Sheeran" → "engagieren".
- **Spotify** started artists, albums, songs and playlists in 6–13 s.

---

## If something goes wrong

| Symptom | See |
|---|---|
| No chime after the wake word, or commands are never recognised | [Voice commands are not recognised](09-troubleshooting.md#voice-commands-are-not-recognised) |
| The answers are too quiet, too loud or silent | [Spoken answers are too quiet or missing](09-troubleshooting.md#spoken-answers-are-too-quiet-or-missing) |
| A station is not found or the wrong one plays | [Radio station not found](09-troubleshooting.md#radio-station-not-found) |
| "Play …" does nothing or Spotify does not start | [Spotify does not play](09-troubleshooting.md#spotify-does-not-play) |
| The wake word itself does not react | [The wake word does not react](09-troubleshooting.md#the-wake-word-does-not-react) |
| Another Echo in the room answers "Alexa" too | [Other Echo devices answer "Alexa" too](09-troubleshooting.md#other-echo-devices-answer-alexa-too) |

---
[← 5 · Voice assistant: Claude or ChatGPT](05-voice-assistant.md) · [Overview](../../README.md) · [7 · The clock →](07-clock.md)
