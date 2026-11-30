<sub>**English** · [Deutsch](README.de.md)</sub>

<p align="center">
  <img src="docs/images/hero.en.svg" alt="Echo Spot showing the Spot Clock face, next to the title Echo Spot Second Life" width="900">
</p>

# Echo Spot Second Life

Echo Spot Second Life turns an Amazon Echo Spot of the **first generation (2017/2018)** into an open device.
Fire OS is replaced by LineageOS 18.1 (Android 11). Say a wake word, and the Spot opens the **voice mode of
Claude or ChatGPT**, so you can talk to it hands-free. Short **offline voice commands** handle music, internet radio,
timers and alarms and tell you the time and the weather, with short spoken answers like a smart speaker. When nobody is
talking, the Spot shows a calm **round clock**. One script, `./install.sh`,
guides you through every step, from unlocking the bootloader to a final check. You need a free afternoon, a USB data
cable and a Mac or Linux computer.

<p align="center">
  <b><a href="#quick-start">Quick start</a></b> · <a href="#what-you-need">What you need</a> · <a href="#the-guide">The guide</a> · <a href="#status-what-was-tested">What was tested</a> · <a href="docs/en/09-troubleshooting.md">Troubleshooting</a>
</p>

## What you get

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/shot-clock-day.png" alt="Round clock face with sunrise time, weather, chance of rain and date (German UI)" width="240"><br>
      <sub><b>Clock</b>: sunrise or sunset, weather, rain chance, date</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/shot-timer.png" alt="Clock face with an orange timer arc along the rim and 9:58 left in a capsule at the top (German UI)" width="240"><br>
      <sub><b>Timer and alarm</b>: the arc counts down, an alarm sits at the bottom</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/shot-apps.png" alt="Round apps screen with Claude, Spotify, Spot Voice, ChatGPT, Aurora Store, Settings and more apps, plus a button back to the clock (German UI)" width="240"><br>
      <sub><b>Apps screen</b>: tap the clock to reach your apps</sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="docs/images/shot-voice-app.png" alt="Spot Voice start page with its status, listening for Alexa with Claude on the middle button, and the rows activation word, spoken answers, language and assistant (German UI)" width="240"><br>
      <sub><b>Spot Voice</b>: status, activation word, language, Claude or ChatGPT</sub>
    </td>
    <td align="center">
      <img src="docs/images/shot-claude-voice.png" alt="Claude voice mode running on the round screen of the Echo Spot; the conversation text is blurred" width="240"><br>
      <sub><b>Claude voice mode</b>: opened by the wake word (text blurred)</sub>
    </td>
    <td align="center">
      <sub>The screenshots show the German user interface.<br>With <code>--lang en</code> the Spot, the clock and the installer are in English.</sub>
    </td>
  </tr>
</table>

- **Wake word, then hands-free voice mode.** Say "Hey Claude". The Spot wakes up, opens the Claude app and taps
  its voice-mode button for you. Then you just talk. ChatGPT works the same way (new, see [Status](#status-what-was-tested)).
- **"Alexa" for commands, the middle button for Claude.** Optional: `./install.sh button` turns the middle button
  on top into a talk button (a short press starts or ends a conversation, holding it turns the screen off). The
  pre-trained word "Alexa" then only runs voice commands, so a false wake never makes Claude start talking unasked.
  "Hey Jarvis" is there for homes with other Echo devices. See [chapter 5](docs/en/05-voice-assistant.md#alexa-for-commands-claude-via-the-button).
- **Talk over the assistant.** The Spot's audio driver can cancel the echo; LineageOS just ships it switched off.
  The installer switches it on, and then you can interrupt the assistant at any time, as on a phone. Without it,
  Spot Voice mutes the assistant's microphone while it speaks, and "Hey Claude" interrupts it.
- **A new chat every time, and easy to end.** Every session starts in a new chat. When nobody talks to the
  assistant for 10 seconds, it is parked (two falling notes); "Hey Claude" continues. Say "Danke Claude" or "Stopp Claude",
  wait a minute while parked, or press the middle button on top. The Spot goes back to the clock and listens again.
- **Offline voice commands in German or English, with spoken answers.** Say "Alexa" (or the wake word), then a short
  command: "set a timer for 5 minutes", "wake me up on weekdays at half past six", "play radio SWR3", "play the album
  Thriller by Michael Jackson", "what's the weather tomorrow", "volume five", "next". The speech is recognised on the
  Spot itself (Vosk), and the Spot answers with short recorded sentences ("Okay, timer for five minutes."); nothing is
  synthesized in the cloud. Only the radio search, Spotify and the weather use the internet.
- **A clock made for the round screen.** Weather and rain chance (Open-Meteo, no account needed), sunrise and
  sunset and date, a light ring and a card that show what the assistant heard and did, now playing with cover art and
  touch controls, timers, repeating alarms and snooze. A dim night face and the screen
  brightness follow the room light (light sensor). The clock is the home screen and the screensaver.
- **One install script.** `./install.sh` checks your computer, unlocks, backs up, flashes and sets up the Spot.
  It shows numbered instructions for every step you do by hand, checks every download with SHA-256, has a dry-run
  mode, and continues where it stopped.

## What you need

| You need | Why |
|---|---|
| **An Amazon Echo Spot, 1st generation (2017/2018)** | Only this model (codename `rook`) works. See below how to tell it apart from the 2024 model. |
| **Its original power supply** | The Spot runs on its own power supply the whole time. The USB cable does not replace it. |
| **A micro-USB data cable** | It goes into a hidden port on the back. Many cheap cables can only charge. They will not work. |
| **A Mac or a Linux computer** | macOS is tested. Linux should work but is untested. Windows is not supported by `install.sh`. |
| **Wi-Fi** | For the assistant, the weather, the radio and the app downloads. |
| **A Claude or ChatGPT account** | The one whose voice mode you want to use. A Spotify account is optional. |

**First or second generation?** The 1st-generation Echo Spot (2017/2018) is the ball-shaped one with a fully
**round screen and a camera** above it. The 2nd-generation Echo Spot (2024) has a **half-round screen and no
camera**. It is a different device and cannot be used here. The installer checks the model before it changes
anything and stops if it is not a 1st-generation Spot.

Details, photos of the hidden port and computer preparation: [1 · Hardware and what you need](docs/en/01-hardware.md).

## Quick start

Open a terminal (on a Mac: Applications → Utilities → Terminal) and type these lines. New to `git`, Homebrew or
`adb`? [Chapter 1](docs/en/01-hardware.md#your-computer) shows how to install them first.

```bash
cd ~
git clone https://github.com/Nachtfux/Echo_spot_second_life.git
cd Echo_spot_second_life
./install.sh
```

On the first run the installer asks three questions: the language (`de` or `en`), the assistant (`claude` or
`chatgpt`) and a place for the weather. Type a town name such as `Berlin` (names only, no postal codes;
`<town>, <region>` narrows it down), or press Enter for no weather. Then it runs ten phases in order. Before
each one it asks `Run phase "unlock" now? [Y/n/skip]`: Enter runs the phase, `n` stops here so you can continue later,
`skip` skips it. You can stop with Ctrl+C at any time, except during the unlock. When you run `./install.sh` again, it
skips finished phases and continues. Three phases need your hands: **unlock** (download a file, press buttons),
**setup** (taps on the Spot) and **apps** (install and log in). The **voice** phase asks which word the Spot listens
for (`--wake alexa`, `hey_jarvis`, `assistant` or `off`). The **button** phase is optional: it makes the middle button
the talk button and restarts the Spot, so it asks first (default No). If you say No, it is not marked done, and the
next `./install.sh` offers it again.

> [!TIP]
> Want to see everything first? `./install.sh --dry-run --yes` prints every command instead of running it.
> It needs no device, downloads nothing and saves nothing, so the real run asks its questions again.

<p align="center">
  <img src="docs/images/install-flow.en.svg" alt="The ten phases of ./install.sh: doctor; unlock, backup and flash once with the USB cable; setup and apps on the Spot's screen; voice, clock, button (optional) and verify repeatable over Wi-Fi" width="900">
</p>

Useful commands later on:

| Command | What it does |
|---|---|
| `./install.sh status` | Shows settings, finished phases and the connected device |
| `./install.sh help` | Lists all phases, commands and options |
| `./install.sh verify` | Checks everything and offers a live wake-word test |
| `./install.sh open-link` | Opens the Claude login link from your e-mail on the Spot (hidden input, never stored) |
| `./install.sh apps voice --assistant chatgpt` | Switches the wake word to ChatGPT (`claude` switches back) |
| `./install.sh clock --place "Hamburg"` | Changes the weather place |
| `./install.sh voice --sensitivity low` | Fewer false wakes (`high` = hears you better) |
| `./install.sh button` | Makes the middle button the talk button (restarts the Spot; `button-off` undoes it) |
| `./install.sh voice --wake alexa` | "Alexa" for voice commands, Claude via the middle button (`hey_jarvis`, `assistant`, `off`) |

## The guide

| Chapter | What it covers | Installer phase |
|---|---|---|
| [1 · Hardware and what you need](docs/en/01-hardware.md) | Identify a 1st-gen Spot, open the hidden USB port, prepare your computer | `doctor` |
| [2 · Unlocking the Spot](docs/en/02-unlock.md) | The amonet exploit, the three-button fastboot trick, TWRP | `unlock` |
| [3 · LineageOS: backup and install](docs/en/03-lineageos.md) | Full partition backup, then LineageOS 18.1 | `backup`, `flash` |
| [4 · Android setup](docs/en/04-setup.md) | Setup wizard, developer options, language, Aurora Store, adb over Wi-Fi | `setup` |
| [5 · Voice assistant: Claude or ChatGPT](docs/en/05-voice-assistant.md) | Install and log in, wake word, echo cancellation and interrupting, parking and ending a conversation, tuning | `apps`, `voice` |
| [6 · Voice commands](docs/en/06-voice-commands.md) | All offline commands in German and English, the spoken answers, radio and Spotify | `voice` |
| [7 · The clock](docs/en/07-clock.md) | Faces, weather, now playing, timers and alarms | `clock` |
| [8 · Train your own wake word](docs/en/08-wakeword-training.md) | Train a wake word or stop word on your own computer | `train` |
| [9 · Troubleshooting and FAQ](docs/en/09-troubleshooting.md) | Checks, common problems, restoring the backup | `verify` |
| [10 · How it works](docs/en/10-architecture.md) | Architecture, for developers | — |

## Status: what was tested

| Part | Status |
|---|---|
| Unlock (amonet-rook v2.0.0), backup, LineageOS 18.1 v0.3 | Done once on a real Echo Spot on 2026-11-23, from macOS on Apple Silicon, starting from Fire OS 5.5.6.9. These steps are **not** repeated for every release. |
| Phases `voice`, `clock`, `verify` | Run end to end against a real Spot on 2026-11-24: all checks green, and the live test opened Claude voice mode. The steps behind `setup` and `apps` were done and checked on the same Spot. |
| Claude voice mode | Works hands-free: wake word, automatic tap on the voice button, a new chat per session, parking when nobody talks to it, ending by stop word. Echo cancellation tested on a real Spot on 2026-11-24: Claude finished its answers without interrupting itself, and it could be interrupted. |
| ChatGPT voice mode | **New, tested less than Claude.** The ChatGPT app installs and runs on the Spot. The labels of its voice-mode buttons are still being calibrated; parking and interrupting in half duplex depend on its mic-button labels. Trained "Hey ChatGPT" and "Danke ChatGPT" models ship in `models/`. |
| Voice commands | German and English tested on a real Spot on 2026-11-29 with `scripts/test-voice.sh`: the German text cases 90 of 90, the English ones 76 of 76, the German timer and alarm cases 32 of 32, every kind of spoken answer 34 of 34. The text cases skip the microphone and the speech recognition. With synthetic German speech through the speech recognition, once without and once with "Alexa" in front: 170 of 178 together; the misses come from the small German model, mostly English artist and song names. Details: [chapter 6](docs/en/06-voice-commands.md#check). |
| Spotify by voice | Measured with Spotify 9.2 and a Premium account: Spotify ignores play requests from other apps, so Spot Voice opens Spotify's search and presses play with its accessibility service. Artists, albums, songs and playlists started in 6–13 s. A free account was not tested. |
| Wake word "Hey Claude" | At the default sensitivity it recognised 55 % of 400 synthetic test clips and woke up falsely 0.28 times per hour on 10.7 hours of real-world audio. Real rooms are harder than the test clips. Details and tuning: [chapter 5](docs/en/05-voice-assistant.md). |
| "Alexa" for commands, middle button for Claude | **New, still being tested on a real Spot**, in particular how well "Alexa" hears you there. On openWakeWord's validation audio "Alexa" fired falsely 0.56 times per hour at the default rule (0.5 / 3 frames); that set was probably used to tune the model, so real rooms can be worse. Details: [chapter 5](docs/en/05-voice-assistant.md#false-alarms). |
| Computers | macOS tested. Linux should work but is untested. Windows is not supported by `install.sh` (amonet itself ships Windows scripts for the unlock). |

## Limitations

- **The camera does not work.** LineageOS 18.1 for the Spot has no camera driver layer (HAL). Android sees no camera.
- **Talking over the assistant needs the echo-cancellation step.** It needs "Rooted debugging" and changes one
  system file (the original is kept). Without it the conversation is half duplex: while the assistant speaks, it
  cannot hear you; say "Hey Claude" to interrupt it.
- **Voice mode answers anyone in the room**, just like on a phone. Spot Voice parks the conversation when nobody
  talks to the assistant for 10 seconds.
- **The wake word is not perfect.** It sometimes misses you, and a TV or radio can wake it up by mistake.
  You can tune it or [train it on your own voice](docs/en/08-wakeword-training.md), or leave the assistant to the
  middle button and let "Alexa" run only the voice commands.
- **The middle button needs the `button` phase.** It needs "Rooted debugging", adds a key layout file and restarts
  the Spot. Until then, and after a factory reset, the middle button is the power button.
- **Voice commands use small offline models** for German or English. They know a fixed set of commands, and artist
  names the small models do not know can come out wrong.
- **Spotify is started by taps.** Spotify ignores play requests from other apps, so "play …" needs the accessibility
  service, which presses play inside Spotify. This was measured with Spotify 9.2; another Spotify version can change
  its buttons. The taps can be switched off in the Spot Voice app.
- **No Google services.** Apps come from Google Play through Aurora Store. "Sign in with Google" does not work.
- **adb over Wi-Fi switches off when the Spot restarts**, also after `./install.sh button`. The installer notices
  and asks for the cable once. Answer `Y` to its question to keep adb over Wi-Fi on permanently, then it survives
  restarts.

More: [9 · Troubleshooting and FAQ](docs/en/09-troubleshooting.md).

## Privacy and safety

- Wake word and voice commands are processed **on the Spot**, and the spoken answers are recordings inside the app.
  The audio of a command stays in memory and is never written. Audio only goes to Anthropic or OpenAI while their
  voice mode is open, as with their phone apps.
- The weather request contains only the coordinates of your place. The radio search sends only the station name,
  the Spotify fallback only the artist name (MusicBrainz).
- Login data never appears on the command line. `./install.sh open-link` reads the link hidden and does not store it.
- The partition backup stays on your computer in `backups/` (ignored by git). It contains device-unique data:
  never share it.
- Every download is checked with SHA-256. Aurora Store is also checked against its signing certificate when
  `apksigner` is installed.
- Steps that erase or unlock need you to type `YES`. Accessibility and notification access are only switched on
  after you answer `y`.
- The release APKs (`spot-voice.apk`, `spot-clock.apk`, with `SHA256SUMS`) are signed with the certificate
  `48:04:B0:EB:D0:63:A5:82:8A:38:32:5A:DD:A7:E8:93:C5:06:FE:19:C8:C8:E9:96:4B:46:AF:DC:DB:B4:A4:0E` (SHA-256; check it with
  `apksigner verify --print-certs spot-voice.apk`). If you prefer to build them yourself, use `./install.sh build`
  or add `--from-source` (needs JDK 17 and the Android SDK).

## Credits

This project stands on the work of others. Thank you to:
[amonet](https://github.com/R0rt1z2/amonet) by R0rt1z2 and contributors (unlock and TWRP for the Spot),
[TWRP](https://twrp.me),
the [amazon-oss](https://github.com/amazon-oss/releases/releases/tag/lineage-18.1-rook-v0.3) LineageOS 18.1 port for rook,
[openWakeWord](https://github.com/dscripka/openWakeWord),
[Vosk](https://alphacephei.com/vosk/),
[Piper](https://github.com/rhasspy/piper-sample-generator) (synthetic voices for training and for test speech),
[KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) (the voice of the spoken answers),
[Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore),
[Open-Meteo](https://open-meteo.com),
[radio-browser.info](https://www.radio-browser.info),
[MusicBrainz](https://musicbrainz.org) and
[Wikidata](https://www.wikidata.org) (the artist list for the name correction).
Licences and details: [THIRD_PARTY.md](THIRD_PARTY.md).

## Licence

- The code of this project (`install.sh`, `scripts/`, `apps/`, `training/`) is MIT-licensed: see [LICENSE](LICENSE).
- The trained wake-word models in `models/` are licensed **CC BY-NC-SA 4.0** (non-commercial, share alike),
  because they were trained with openWakeWord data under that licence. The openWakeWord base models that the
  app build downloads are CC BY-NC-SA 4.0 as well.
- Third-party software keeps its own licence: see [THIRD_PARTY.md](THIRD_PARTY.md).

## Disclaimer

> [!WARNING]
> Unlocking and flashing your Echo Spot voids its warranty and can make it unusable ("brick" it). You do this at
> your own risk. Make the backup in [chapter 3](docs/en/03-lineageos.md) before you flash anything.

This project is not affiliated with, endorsed or sponsored by Amazon, Anthropic, OpenAI or Spotify. Amazon, Echo and
Alexa are trademarks of Amazon.com, Inc. Claude is a trademark of Anthropic, PBC. ChatGPT is a trademark of OpenAI.
Spotify is a trademark of Spotify AB.
