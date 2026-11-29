<sub>**English** · [Deutsch](../de/05-voice-assistant.md)</sub>

# 5 · Voice assistant: Claude or ChatGPT

> **Goal:** Say "Hey Claude" and talk to Claude (or ChatGPT) hands-free, in the assistant's own voice mode. · **Time:** about 20–30 minutes · **Installer:** `./install.sh apps voice`

This is the heart of the project. After this chapter your Spot works like this:

1. You say the wake word. The Spot recognises it on the device itself, without the internet, and answers with two short rising notes: "I hear you."
2. The Spot turns its screen on, opens a new chat in the Claude app (or ChatGPT) and taps the voice-mode button for you.
3. You talk to the assistant, and it talks back with its own voice, speech to speech, exactly as on a phone. You need no wake word between two questions. With echo cancellation you can talk over it at any time.
4. When nobody talks to Claude for 10 seconds, the conversation is parked (two falling notes). "Hey Claude" continues it.
5. The conversation ends with "Danke Claude" (three falling notes), after 60 seconds parked, or in one of the other ways. The Spot goes back to the clock and waits for the next wake word.

> [!TIP]
> Once the middle button is set up (`./install.sh button`), a different split is recommended: "Alexa" only runs voice commands, and the middle button starts and ends Claude. See [Alexa for commands, Claude via the button](#alexa-for-commands-claude-via-the-button).

> [!WARNING]
> Hands-free voice mode answers **anyone** who speaks in the room, not only you. While Claude's microphone is open, Claude hears and transcribes everything that is said near the Spot, the TV too. This is what the Spot does about it: when nobody talks to Claude for 10 seconds, it mutes Claude's microphone ([parking](#parking-when-nobody-talks-to-claude)). Sound in the room does not keep the conversation open. When Claude says it was not addressed ("Sounds like you're talking to …"), the conversation is parked at once. A [tip for Claude's settings](#tip-set-claude-up-for-the-speaker) helps as well.

Two small Android apps from this project make that happen. **Spot Voice** listens for the wake word, starts voice mode and keeps the conversation running smoothly. **Spot Clock** is the round clock face (chapter 7). The conversation itself happens in the official Claude or ChatGPT app. This project does not replace or imitate them.

<p align="center">
  <img src="../images/voice-session.en.svg" alt="Timeline of one voice conversation: you say Hey Claude, the Spot opens voice mode in a new chat within about 3 seconds, Claude speaks, you speak, and so on, without the wake word between questions. When nobody talks to Claude for 10 seconds, the conversation is parked. It ends with Danke Claude, after 60 seconds parked or with the middle button, then the Spot returns to the clock. Below: the light ring at the clock's rim shows the state" width="880">
</p>

---

## Claude or ChatGPT?

Both are supported, and you can switch at any time (see [Switching between Claude and ChatGPT](#switching-between-claude-and-chatgpt)). Pick the one you have an account for.

| | Claude | ChatGPT |
|---|---|---|
| App | Claude by Anthropic (`com.anthropic.claude`) | ChatGPT by OpenAI (`com.openai.chatgpt`) |
| Installed through | Aurora Store (no Google account needed) | Aurora Store (no Google account needed) |
| Log in with | e-mail magic link, opened on the Spot with `./install.sh open-link` | e-mail address plus the code from the e-mail, typed on the Spot |
| Wake word | "Hey Claude" | "Hey ChatGPT" |
| Stop word (on the Spot) | "Danke Claude", "Claude stopp", "Stopp Claude", "Tschüss Claude", "Sei still Claude" | "Danke ChatGPT", "ChatGPT stopp", "thanks ChatGPT" |
| Status | tested on a real Spot | new, tested less than Claude |

You need your own account with Anthropic or OpenAI. What the app's voice mode offers on your plan is what you get on the Spot.

> [!NOTE]
> **ChatGPT support is new and tested less than Claude.** The ChatGPT app installs and runs on the Spot. Spot Voice finds the buttons inside an assistant app by their on-screen labels: the voice-mode button, the mute button and the end button. The Claude labels were calibrated on a real Spot. The ChatGPT labels are still being calibrated on the device. [Parking](#parking-when-nobody-talks-to-claude) and [interrupting without echo cancellation](#talking-over-claude-and-interrupting) rely on the labels of the mic button, so they are not proven with ChatGPT yet. If the voice button or the mute button is not found, see [Calibrating the ChatGPT labels](#calibrating-the-chatgpt-labels-dump_nodes) and please report what you see.

---

## Step 1 · Install the assistant app

The installer opens the app's page in **Aurora Store**, an open-source client for the Play Store that works without a Google account. Aurora was installed in chapter 4.

1. On your computer, in the project folder, run:

   ```bash
   ./install.sh apps
   ```

   To choose ChatGPT, add `--assistant chatgpt`. Without the option the installer asks you on the first run, and the default is Claude.
2. The first time, the installer asks: `Also install Spotify (for voice commands like "play ..."; needs a Spotify account)? [y/N]`. Answer `y` if you want music by voice (chapter 6). You can add it later with `./install.sh apps --spotify`. That run shows the login steps of your assistant again. If you are already logged in, just press Enter at `Press Enter when you are logged in ...` (with Claude, first answer `n` to `Paste the login link now?`).
3. Look at the Spot. Aurora Store opens on the app's page. If this is your first time in Aurora, go through its welcome screens and choose the **"Anonymous"** login.
4. Tap **"Install"**, then confirm the Android dialog with **"Install"**.
5. Wait. The installer notices the finished installation by itself (it waits up to 10 minutes) and prints `[ok] Claude installed`.
6. The installer asks whether it should allow the microphone for the app now. Answer `Y`. Otherwise the app asks you on first use.

> [!TIP]
> If Aurora does not show the app by itself after its welcome screens, just run `./install.sh apps` again.

**If Aurora's installer hangs.** On this ROM, Aurora's install confirmation sometimes never finishes. The installer then offers a verified fallback. It copies the files Aurora has already downloaded from the Spot, checks with `apksigner` that every part (split APK) has the same valid signature, and installs them with `adb install-multiple`. This fallback needs "Rooted debugging" (chapter 4) and `apksigner` from the Android SDK build-tools on your computer. The installer tells you if one of them is missing. How to get `apksigner`: [Aurora install hangs](09-troubleshooting.md#aurora-install-hangs).

## Step 2 · Log in

At the end of the `apps` phase the installer opens the assistant app on the Spot and shows the login steps. Login data never goes through the command line, and the installer stores none of it.

### Claude: the magic link

Claude logs you in with a link sent by e-mail. That link must be opened **on the Spot**, the device you log in on. Typing a long link on the small round screen is not practical, so the installer passes it over for you.

1. On the Spot, choose to continue with e-mail and type your e-mail address. (Typing is easier with `scrcpy`, see the tip below.)
2. On your computer, open the e-mail from Anthropic. Right-click the sign-in button and copy the link.
3. The installer asks `Paste the login link now? [Y/n]`. Press Enter. If you want to do it later, run:

   ```bash
   ./install.sh open-link
   ```

4. Paste the link and press Enter. **You will not see the text.** That is on purpose. The link is not stored, not logged, and does not appear in your computer's process list.
5. Look at the Spot. The Claude app opens the link and finishes the sign-in.
6. Allow the microphone if Claude asks for it.
7. Back on the computer, press Enter at `Press Enter when you are logged in ...`.

### ChatGPT: e-mail and code

1. On the Spot, the ChatGPT app is open. Log in with your e-mail address.
2. Type the code from the e-mail on the Spot.
3. Allow the microphone if ChatGPT asks for it.
4. Back on the computer, press Enter.

"Continue with Google" needs Google services, which this ROM does not have, so it will not work. Sign-in with Apple may not work either. Use e-mail.

> [!TIP]
> Typing on a 2.5-inch round screen is fiddly. `scrcpy` mirrors the Spot to a window on your computer, and then your keyboard and mouse work:
>
> ```bash
> brew install scrcpy
> scrcpy                       # over Wi-Fi: scrcpy -s 192.168.x.y:5555
> ```

## Step 3 · Install Spot Voice

```bash
./install.sh voice
```

This phase runs on its own. It asks you two questions: first about echo cancellation, then about the accessibility service. The first time, it also asks which word Spot Voice should listen for (the [wake mode](#alexa-for-commands-claude-via-the-button)). [What the installer does for you](#what-the-installer-does-for-you) lists every step it takes.

### Echo cancellation: talking over the assistant

Without echo cancellation the assistant hears its own voice from the speaker and interrupts itself. The Spot's original audio driver (by Amazon and MediaTek) can cancel the echo: it supports Android's software echo canceller (`libaudiopreprocessing.so`) and uses the speaker output as the reference. LineageOS just ships it switched off. The installer can switch it on:

```text
==> Echo cancellation (talk over the assistant)
Without echo cancellation the assistant hears its own voice from the speaker, so Spot Voice has to mute it while it talks and you must wait until it has finished. The Spot's audio driver can cancel the echo; LineageOS just ships it switched off. This changes one system file (/vendor/etc/audio_effects.xml); the original is kept on the Spot and in backups/.
?? Switch on echo cancellation now? [y/N]
[..] Restarting the audio service ...
[ok] Echo cancellation on
```

- If you answer `y`, the installer changes the file `/vendor/etc/audio_effects.xml` on the Spot. This needs "Rooted debugging" (chapter 4). Without root it skips the step with a warning.
- The original is kept twice: on the Spot as `/vendor/etc/audio_effects.xml.orig-esl` and on your computer as `backups/audio_effects.xml.orig`.
- Then the installer restarts the Spot's audio service. The Spot does not need a reboot. If the echo canceller does not load, the installer puts the original file back right away.
- With echo cancellation Spot Voice works **full duplex**: you can talk over Claude at any time, and Claude stops as soon as it hears you. Tested on a real Spot on 2026-11-24: Claude finished its answers without interrupting itself, and it could be interrupted.
- If you answer `N` (or root is missing), Spot Voice works **half duplex** as before: while Claude speaks, its microphone is muted. "Hey Claude" interrupts it (see [Talking over Claude and interrupting](#talking-over-claude-and-interrupting)).

`./install.sh verify` shows whether the echo canceller runs (row `Echo cancellation on` or `off`; "off" is only a hint, not a failure).

**Back to the original.** To undo the change, copy the original file back, restart the audio service and switch Spot Voice to half duplex:

```bash
adb root
adb shell mount -o rw,remount /
adb shell cp /vendor/etc/audio_effects.xml.orig-esl /vendor/etc/audio_effects.xml
adb shell mount -o ro,remount /
adb shell killall audioserver
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ez duplex false
```

### The accessibility service: why it is needed

The Claude and ChatGPT apps have no official way for another app to start voice mode. There is no link, intent or setting for it. The only way to press the voice-mode button for you is an Android **accessibility service**, the same mechanism screen readers use. Spot Voice brings one, called "Spot Voice Auto-Tap". It also catches the middle button (after the `button` phase), and it presses play in Spotify for the voice command "play …", because Spotify ignores play requests from other apps ([chapter 6](06-voice-commands.md#spotify)).

An accessibility service is powerful. It can read what is on the screen and tap anywhere. That is why the installer asks first, and the default answer is **No**:

```text
==> Accessibility service
Spot Voice needs its accessibility service to tap the voice-mode button inside the Claude app for you, and to press play in Spotify for "play ...".
     An accessibility service can read the screen and tap. Spot Voice only acts inside the assistant app and Spotify; the Spotify taps can be switched off in the Spot Voice app (Advanced: "Start Spotify automatically"). The code is open (apps/voice/.../launch/VoiceModeA11yService.kt).
?? Enable the accessibility service for Spot Voice now via adb? [y/N]
```

- Answer `y` and the installer switches it on with adb.
- Answer `N` (or just press Enter) and the installer opens the accessibility settings on the Spot. Then:
  1. Tap **"Spot Voice Auto-Tap"** (under downloaded apps or services). The installer calls it just "Spot Voice".
  2. Switch on **"Use Spot Voice Auto-Tap"** and confirm with **"Allow"**.

  The installer waits up to 5 minutes and notices the switch by itself.

**What the service does.** It acts only inside the selected assistant app and, for "play …", inside Spotify:

- After the wake word every session starts in a **fresh chat**, so old context does not carry over. For Claude, Spot Voice opens the link `https://claude.ai/new`, which the Claude app handles itself. For ChatGPT it taps a "New chat" button if one is visible. Then the service taps the voice-mode button.
- It taps the app's own mute button when the conversation is [parked](#parking-when-nobody-talks-to-claude), and without echo cancellation also while the assistant speaks. Afterwards it taps unmute (see [Talking over Claude and interrupting](#talking-over-claude-and-interrupting)).
- It reads the transcript text on the screen. That way it notices a spoken goodbye such as "Danke Claude", and when Claude says it was not addressed.
- It taps "End" when the conversation is over.
- It notices when you leave the app or when the screen goes off, and then lets Spot Voice listen again.
- It receives the middle button (after `./install.sh button`, see [The middle button](#the-middle-button)).
- For the voice command "play …" it opens the best hit in Spotify's search and presses play there, then goes back to the clock ([chapter 6](06-voice-commands.md#spotify)). Switch this off in the Spot Voice app under **Advanced** → **Start Spotify automatically**; without it "play …" usually cannot start Spotify.

**What it does not do.** It taps nothing in other apps than the assistant app and Spotify. It sends nothing anywhere and stores no transcripts. To notice that the assistant app was left, it receives window-change events from all apps, but it only acts in those two. For troubleshooting, the on-screen labels it looked at end up in the Spot's local system log (logcat). The code is open: `apps/voice/app/src/main/java/ai/pocket/heyclaude/launch/VoiceModeA11yService.kt`.

Without the accessibility service, the wake word still opens the assistant app, but nobody taps the voice-mode button, EchoGuard cannot work, the middle button does nothing and "play …" cannot start Spotify.

---

## Alexa for commands, Claude via the button

The trained "Hey Claude" model is not perfect: in a real room it sometimes misses your voice, and now and then it fires by itself. Then Claude opens and starts talking although nobody asked. That is why Spot Voice can split the two jobs:

- A short pre-trained word, **"Alexa"**, runs only the [offline voice commands](06-voice-commands.md): music, radio, timer, alarm, volume. It never opens the assistant.
- The assistant starts and ends with the **middle button** on top.

This needs the installer's `button` phase, which turns the middle button into a talk button (see [below](#the-middle-button)). Which word Spot Voice listens for is the **wake mode**:

| Wake mode | Listens for, outside a conversation | After the word | Starting the assistant |
|---|---|---|---|
| `alexa` | "Alexa" (`alexa_v0.1.onnx`, openWakeWord's pre-trained model, built into the app) | a voice command runs; it never opens the assistant | middle button |
| `hey_jarvis` | "Hey Jarvis" (`hey_jarvis_v0.1.onnx`, also pre-trained and built in) | like `alexa`; for homes with other Echo devices that would answer "Alexa" too | middle button |
| `assistant` | the assistant's wake word, "Hey Claude" or "Hey ChatGPT" | as before: a command runs, otherwise the assistant opens (see [A conversation, step by step](#a-conversation-step-by-step)) | wake word or middle button |
| `off` | nothing: the microphone stays closed outside conversations | – | middle button |

Spot Voice's own default is `assistant`, so the wake word still reaches Claude on a Spot without the `button` phase. The installer asks for the mode. It recommends `alexa` when the middle button's key layout is active on the Spot (or you have just said yes to the `button` phase), otherwise `assistant`.

> [!WARNING]
> With `alexa`, `hey_jarvis` or `off` but without the `button` phase, the middle button is still the power button. Then the assistant can only be started from the Spot Voice app (**Advanced** → **Diagnostics** → **Open Claude now**).

**Setting it up:**

```bash
./install.sh button                 # middle button as talk button; restarts the Spot
./install.sh voice --wake alexa     # or hey_jarvis, assistant, off
```

Without the installer: in the Spot Voice app choose **Activation word** → Alexa, Hey Jarvis, Hey Claude or Off, or send `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode alexa`. Spot Voice switches within about 2 seconds.

### The middle button

`./install.sh button` puts a small key layout file on the Spot (`/data/system/devices/keylayout/mtk-kpd.kl`). It turns the middle button on top, which LineageOS uses as the power button, into a key that Spot Voice's accessibility service catches:

| You … | What happens |
|---|---|
| press it briefly while a timer or alarm rings | The ringing stops, and nothing opens. This comes first, before the rows below. |
| press it briefly, no conversation running | A conversation starts: two rising notes, the assistant opens in voice mode in a new chat. There is no command check: talk once the voice-mode screen is open. |
| press it briefly during a conversation | The conversation ends (three falling notes), also while it is parked. The Spot returns to the clock. |
| hold it for 1 second | The screen goes off, as with the power button before. A running conversation ends. |

When the screen is off, a short press switches it on again. The button needs the accessibility service ("Spot Voice Auto-Tap"); without it the button does nothing. [Phase `button`](#phase-button) lists what the installer does. `./install.sh button-off` deletes the file and restarts the Spot; the button is the power button again.

> [!NOTE]
> The `button` phase needs "Rooted debugging" (chapter 4) and restarts the Spot. adb over Wi-Fi switches off with the restart unless you made it permanent (chapter 4, "adb over Wi-Fi"): the installer waits until the Spot is back over USB.

### During a conversation

Nothing changes, whatever the wake mode. You can talk over the assistant (with echo cancellation), "Hey Claude" continues a parked conversation or interrupts the assistant, and "Danke Claude", "Stopp Claude" or a bare "Stop." end it, as described below. "Alexa" and "Hey Jarvis" are not active during a conversation; voice commands work again once it is over.

### After "Alexa"

Say "Alexa", wait for the short chime (two rising notes), then say the command, for example "Alexa … set a timer for five minutes" ([chapter 6](06-voice-commands.md) lists all commands). The Spot answers with a short spoken sentence, for example "Okay, timer for five minutes." If you say nothing after the chime, nothing happens: no error tone, and music that was paused plays on. Words that are no command count as a false alarm: the Spot stays silent and nothing opens. Only words that sound like a command ("set the alarm for sometime") get "Sorry, I didn't catch that." Without the Vosk speech model for voice commands, "Alexa" can do nothing, so you hear nothing at all after it: no chime, no answer. "Alexa" on its own works best. "Hey Alexa" also works but is missed more often.

### False alarms

How often each word fired by mistake on 10.7 hours of openWakeWord's validation audio (speech, music, TV). A second trigger within 2 seconds of the first is not counted.

| Rule (threshold / frames) | "Alexa" | "Hey Jarvis" | "Hey Claude" v2 |
|---|---|---|---|
| 0.5 / 2 (command word with `--sensitivity high`) | 1.31 per hour | 0.19 | 2.80 |
| 0.5 / 3 (default for the command word) | 0.56 | 0.19 | 1.12 |
| 0.6 / 3 | 0.37 | 0.09 | 0.93 |
| 0.5 / 4 (command word with `--sensitivity low`) | 0.09 | 0 | 0.37 |

Read these numbers with care. This validation set ships with openWakeWord and was probably used when the "Alexa" model was tuned, so real rooms can be worse. On real recordings with noise and reverb (Picovoice's test set), openWakeWord reports about 4 % missed "Alexa"s at about 0.5 false alarms per hour. How well "Alexa" hears you on a real Spot is still being tested. A false "Alexa" costs little, though: usually you only hear a chime, and room talk after it gets no answer. It never opens the assistant.

---

## A conversation, step by step

The example uses Claude in the wake mode `assistant`, where "Hey Claude" starts the conversation. ChatGPT works the same way. With the [middle button](#the-middle-button), a short press replaces steps 2 and 3: you hear the two rising notes, and voice mode opens without a command check.

<p align="center">
  <img src="../images/shot-claude-voice.png" alt="Claude voice mode running on the round Echo Spot screen, German UI; the transcript is blurred for privacy" width="280">
</p>
<p align="center"><sub>Claude voice mode on the Spot (German UI, transcript blurred for privacy).</sub></p>

1. **The Spot is waiting.** Spot Voice is listening for the wake word; the Spot Voice app then shows **Listening for “Hey Claude”**. On the clock the light ring is off.
2. **Say "Hey Claude"** towards the Spot, then pause. Say only the wake word.
3. **You hear two short rising notes.** They mean "I heard you." The clock's light ring breathes orange and the "Listening" card appears. For about 2 seconds the Spot now listens for an offline voice command such as "timer five minutes" (chapter 6). If you say nothing, it continues with the next step.
4. **The Spot wakes up.** The screen turns on, the Claude app opens a new chat, and Spot Voice taps the voice-mode button. This takes about 3 seconds. Every session is a new chat.
5. **Talk once Claude's voice screen is open.** Ask your question in normal sentences.
6. **Claude answers out loud.** With echo cancellation, Claude's microphone stays open: you can talk over Claude at any time, and it stops. Without echo cancellation, EchoGuard mutes Claude's microphone while Claude speaks. You can see the mute button change in the app. About 0.7 seconds after Claude stops, the microphone opens again.
7. **Your turn again.** No wake word needed, as long as you like. When nobody talks to Claude for 10 seconds, the conversation is [parked](#parking-when-nobody-talks-to-claude): two falling notes, Claude's microphone is muted, chat and screen stay. Say "Hey Claude" to continue. After 60 seconds parked, the conversation ends.
8. **End.** Say **"Danke Claude"** (or use one of the other ways in [Ending a conversation](#ending-a-conversation)). You hear three falling notes. Claude's voice mode closes, the Spot returns to the clock and listens for the wake word again.

> [!IMPORTANT]
> **Say the wake word on its own, then wait for voice mode** (wake mode `assistant`). Whatever you say right after the wake word is checked for an offline voice command. It is **not** passed on to Claude. If you say more than two words that are not a command (for example "Hey Claude, how far away is the moon"), the Spot treats it as a false alarm from room conversation. It stays silent and does not open Claude (words that sound like a command get "Sorry, I didn't catch that."). If the words happen to be a voice command ("Hey Claude, what's the weather tomorrow"), the Spot answers it itself and does not open Claude either. One or two extra words ("Hey Claude, hello") do open Claude, but those words are lost. Wait for the voice-mode screen, then ask your question.

---

## Wake words and stop words

Outside a conversation, Spot Voice listens for the word of the [wake mode](#alexa-for-commands-claude-via-the-button): "Alexa" or "Hey Jarvis" for voice commands, the assistant's wake word in mode `assistant`, nothing in mode `off`. During a conversation it always listens for the assistant's wake word and stop word, whatever the mode:

| Assistant | Wake word (mode `assistant`: starts; during a conversation: "listen to me") | Stop word (ends, detected on the Spot) |
|---|---|---|
| Claude | "Hey Claude" | "Danke Claude", "Claude stopp", "Stopp Claude", "Tschüss Claude", "Sei still Claude" |
| ChatGPT | "Hey ChatGPT" | "Danke ChatGPT", "ChatGPT stopp", "thanks ChatGPT" |

Two things listen, and they work differently:

- **The stop-word model** runs on the Spot itself, on its own microphone. It hears you **always**, also while Claude speaks and also while the conversation is parked and Claude's microphone is muted. The wake word and the stop word are small neural-network models ([openWakeWord](https://github.com/dscripka/openWakeWord)). The trained models for Claude and ChatGPT ship with this project in `models/`. They were trained on synthetic German and English voices. Chapter 8 shows how to train your own. "Alexa" and "Hey Jarvis" are openWakeWord's own pre-trained models, built into the app.
- **The transcript check.** EchoGuard reads the new lines the app writes on the screen and looks for a goodbye there. This only works **while Claude hears you**: always with echo cancellation, without it only while Claude is not speaking. While the conversation is parked, Claude's microphone is muted, and only the stop-word model works. The app must also show a transcript.

These sentences end a conversation reliably:

| Say | Recognised by | Also while Claude speaks? |
|---|---|---|
| "Danke Claude" | stop-word model and transcript | yes |
| "Stopp Claude" or "Tschüss Claude" | stop-word model and transcript | yes |
| "Thank you Claude" | transcript | only with echo cancellation |
| "Stop." or "Be quiet." as a whole sentence | transcript | only with echo cancellation |

Common mis-hearings of the name, such as "Cloud" or "Klaud", count too. All the words the check knows are listed in [chapter 10](10-architecture.md#stop-phrases-in-the-transcript).

> [!NOTE]
> **"Alexa" as fallback in mode `assistant`.** If no trained wake-word model exists for the selected assistant, Spot Voice uses openWakeWord's built-in **"Alexa"** model as the assistant's wake word. The installer then warns you: `models/hey_chatgpt.onnx or models/danke_chatgpt.onnx is missing - Spot Voice uses its built-in wake word "Alexa" for ChatGPT until a trained model exists.` Only in this case does "Alexa" open the assistant; in mode `alexa` it only runs voice commands. Without a stop-word model you end the conversation with a goodbye in the transcript, with the middle button or through parking. To make the wake word end the conversation instead, set `--es wake_in_session end` ([Conversation settings](#conversation-settings)).

---

## Parking: when nobody talks to Claude

Voice mode hears everything in the room. So that Claude does not answer the TV or conversations that are not meant for it, the Spot parks the conversation and mutes Claude's microphone.

**When the conversation is parked:**

- Nobody talks to Claude for 10 seconds: Claude is not speaking, no new text appears in the transcript, and nobody says "Hey Claude". Sound in the room does not keep the conversation open.
- While someone is talking, it is parked after 20 seconds at the latest. After a question, the Spot waits up to 30 seconds for Claude's answer.
- Or Claude says it was not addressed: "Sounds like you're talking to …", "Klingt, als würdest du gerade mit … reden", "Da redet gerade jemand" ("someone is talking"), "Sprichst du gerade mit mir?" ("are you talking to me?") or "Ich bin da, wenn du mich brauchst" ("I'm here when you need me").

**What happens then:** you hear two falling notes, and Claude's microphone is muted. Chat and screen stay as they are.

**To continue**, say "Hey Claude" (two rising notes) or tap Claude's mic button. If Claude answers your last question after all, the conversation continues as well.

**End:** after 60 seconds parked, the conversation ends. If Claude never answered during the whole session (typical for a false wake), it ends after 10 seconds already, without parking.

You can change both times: [Conversation settings](#conversation-settings).

---

## Ending a conversation

Any of these works. Afterwards the Spot returns to the clock and listens for the wake word again. When Spot Voice ends the conversation itself (stop word, transcript, parking, middle button, session limit), you hear three falling notes first.

| You do | What happens |
|---|---|
| Say **"Danke Claude"**, **"Stopp Claude"** or **"Tschüss Claude"** | The stop-word model on the Spot hears it, also while Claude speaks and while parked. EchoGuard presses the app's end button. |
| Say a goodbye such as **"Thank you Claude"**, or just **"Stop."** / **"Be quiet."** | The transcript check finds it, as long as Claude hears you. EchoGuard presses the end button. |
| Hear Claude say **"Okay, I'll be quiet."** or a goodbye such as "Bye!" | EchoGuard ends the conversation. |
| Say **"Hey Claude"** | It does **not** end any more. During a conversation it means "listen to me": continue after parking, or interrupt Claude. You get the old behaviour with `--es wake_in_session end`. |
| Leave the conversation **parked for 60 seconds** | The conversation ends. |
| Say nothing after it opens, and Claude never answers (usually a false wake) | After 10 seconds the conversation ends, without parking. |
| Tap the app's own **End** button ("Beenden" in German) | Voice mode closes normally. |
| Press the **middle button** on top briefly (after `./install.sh button`) | Spot Voice ends the conversation and presses the end button, also while parked. The log reason is `button`. |
| Hold the **middle button** for 1 second, or press it without the `button` phase (then it is the power button) | The screen goes off, the session is ended and the clock comes to the front. |
| Go **home** (leave the app) | Leaving the app ends the voice session through the app's own notification, so it does not keep talking in the background. |
| Reach **30 minutes** in one session | That is the limit for one session. Just say "Hey Claude" again afterwards, or press the middle button. |

**What does not end:** "Danke" or "thanks" alone, "okay", "wait" ("warte"), "moment", "pause", "Claude" alone and "Hey Claude".

**Safety net.** If Spot Voice hears nothing about the session ending for 31 minutes, it ends voice mode itself and listens for the wake word again. Voice mode is really ended then; it does not stay open in the background.

---

<a id="echoguard-why-you-cannot-interrupt"></a>

## Talking over Claude and interrupting

On a phone, the hardware cancels the assistant's own voice from the microphone (acoustic echo cancellation). The Spot can do that too, but LineageOS ships the echo canceller switched off. `./install.sh voice` can switch it on ([Echo cancellation](#echo-cancellation-talking-over-the-assistant)). How you interrupt Claude depends on it:

| | With echo cancellation (full duplex) | Without echo cancellation (half duplex) |
|---|---|---|
| When | default once the installer step worked | step skipped, or no root |
| While Claude speaks | Claude's microphone stays open. | EchoGuard mutes Claude's microphone. |
| Interrupting Claude | Just talk. Claude hears you and stops. | Say **"Hey Claude"**. You hear the two rising notes, the microphone is open for 2.5 seconds, Claude hears you and stops. |
| Ending while Claude speaks | stop-word model and transcript | only the stop-word model |

**How EchoGuard works in half duplex,** like a walkie-talkie:

1. It measures what comes out of the speaker (Android's Visualizer on the audio output).
2. As soon as the assistant speaks, it taps the **mute button inside the assistant's voice mode**. The Spot's system-wide mic mute is ignored by its audio driver, so the app's own button is used.
3. When the speaker has been quiet for about 0.7 seconds, it taps **unmute**.

What this means for you:

- If answers are too long for you, ask for short answers ("please keep your answers short") or use the [tip below](#tip-set-claude-up-for-the-speaker).
- If **you** mute the microphone by hand, EchoGuard leaves it muted.
- Ending always works, also while the assistant talks: the stop word goes to Spot Voice, not to the assistant.

---

## The tones

Short tones tell you what the Spot is doing, without looking at it:

| Tone | Meaning |
|---|---|
| two rising notes | "I hear you": after the wake word or command word, after a press of the middle button, when continuing after parking, when interrupting |
| two falling notes (the same, turned around) | parked: Claude's microphone is muted, "Hey Claude" continues |
| three falling notes | Spot Voice has ended the conversation. |

All of the Spot's tones belong to one family: soft, bell-like notes, a little quieter than the spoken answers. The voice commands use the same family: a short note up for "done", a soft note down for "that did not work" and a single short tick for the volume.

Switch the three conversation tones off in the Spot Voice app under **Advanced** → **Chimes**, or with `--ez earcons false` ([Conversation settings](#conversation-settings)). The two rising notes right after the wake word stay while voice commands are on, because they belong to them. Like the spoken answers, the tones follow the music volume; with **Answer at volume 0** (under **Advanced**) they stay audible at volume 0 too. The spoken answers and tones of the voice commands are explained in [chapter 6](06-voice-commands.md#spoken-answers).

---

## Tip: set Claude up for the speaker

This step is optional. In Claude's settings you can enter personal preferences that apply to every conversation. This text helps on the Spot:

> I often talk to you through a speaker in a room with other people. Keep your answers short in voice mode. If something is obviously not meant for you, just say: 'Sounds like you're talking to someone.' When I say 'Stop' or 'Be quiet', just say: 'Okay, I'll be quiet.' Never announce that you will check back later.

With it, Claude answers more briefly. When it says "Sounds like you're talking to someone", the conversation is parked at once. "Okay, I'll be quiet." ends the conversation.

The preferences apply to your whole Claude account, so also on your phone. A separate account for the Spot is ideal.

---

## The clock shows what is happening

A light ring at the rim of the clock and a card at the bottom show what Spot Voice is doing (all states in [chapter 7](07-clock.md#the-light-ring-what-the-assistant-is-doing)):

<p align="center">
  <img src="../images/shot-listening.png" alt="Clock face with an orange glowing light ring at the rim and the card Ich höre zu (Listening) with three orange dots" width="300">
  <img src="../images/shot-answer.png" alt="Clock face with a fading orange light segment and a card at the bottom with a timer icon: Timer · 10:00, below it „Timer auf zehn Minuten“ (Timer for ten minutes)" width="300">
  <img src="../images/shot-not-understood.png" alt="Clock face with a red light ring and a card at the bottom with a red outline and a question-mark icon: Nicht verstanden (Didn't catch that), below it „Timer auf blau“ (Timer to blue)" width="300">
</p>
<p align="center"><sub>Listening, done, not understood (German UI).</sub></p>

| Clock | Meaning |
|---|---|
| Light ring breathes orange, "Listening" card | Spot Voice is listening for a voice command after the wake word or command word. |
| An orange segment circles | Spot Voice heard something and is working on it. |
| Card with an icon, below it in quotes what was heard | The command is done, for example `Timer · 10:00`. |
| Light ring pulses red once, card with a red outline | Not understood, or an error, for example `Didn't catch that` or `Station not found`. |
| Light ring pulses slowly orange | A conversation with the assistant is running (also while parked). |
| No light ring | Nothing to do. Whether Spot Voice is listening is shown in the [Spot Voice app](#the-spot-voice-app). |

On the night face the ring and the card are dimmed.

---

## Sensitivity: fewer false wakes or better hearing

Every 80 milliseconds the wake-word model gives a score between 0 and 1 for "was that 'Hey Claude'?". The Spot wakes up only when the score stays above the **threshold** for several **consecutive frames** (80 ms each). The number of frames matters far more than the threshold itself.

Measured with `training/evaluate.py` on the `hey_claude` v2 and `hey_chatgpt` v1 models:

| Sensitivity (`--sensitivity`) | Threshold / frames | "Hey Claude": recall¹ | false wakes per hour² | "Hey ChatGPT": recall¹ | false wakes per hour² |
|---|---|---|---|---|---|
| `high` | 0.6 / 3 | 63 % | 0.93 | 79 % | 0.65 |
| `normal` (default) | 0.6 / 4 | 55 % | 0.28 (about once every 3.5 h) | 73 % | 0.19 (about once every 5 h) |
| `low` | 0.6 / 5 | 45 % | 0 in 10.7 h | 67 % | 0.09 (once in 10.7 h) |

¹ Share of fresh synthetic clips that woke the model: 400 "Hey Claude" clips, 2000 "Hey ChatGPT" test clips that were generated during training but never trained on. The two test sets differ, so compare settings rather than the two models. This is an upper bound: real rooms with distance, echo and noise are harder, so expect to repeat the wake word now and then.<br>
² Measured on 10.7 hours of real-world audio (the openWakeWord validation set): speech, music, TV.

Why frames? An earlier setting of 0.7 / 2 frames heard you better (70 %), but it woke up 1.9 times an hour, and the Spot "switched itself on" in a room with voices. Requiring the score to stay high for a little longer filters out most of those. The stop word only listens during a conversation, where a false trigger just ends the conversation early. Its frame count is fixed per assistant: "Danke Claude" (0.5 / 2 frames) has 0.47 false triggers per hour, "Danke ChatGPT" (0.5 / 3 frames) has 0.84 and hears 69 % of the test clips. With 2 frames "Danke ChatGPT" would end a conversation 2.8 times an hour by mistake.

The installer uses the same thresholds for both assistants.

**The command word has its own values.** "Alexa" and "Hey Jarvis" (wake modes `alexa` and `hey_jarvis`) use their own threshold and frame count, because a false "Alexa" never opens the assistant and a miss is more annoying. `--sensitivity` sets both:

| Sensitivity (`--sensitivity`) | Command word ("Alexa", "Hey Jarvis"): threshold / frames | Assistant wake word: threshold / frames |
|---|---|---|
| `high` | 0.5 / 2 | 0.6 / 3 |
| `normal` (default) | 0.5 / 3 | 0.6 / 4 |
| `low` | 0.5 / 4 | 0.6 / 5 |

The false alarms per hour of these rules are in the [false-alarm table](#false-alarms). The assistant's wake word keeps its own values in every mode, because it also listens during a conversation.

### How to change it

**With the installer** (the setting is saved and applied again on every later `./install.sh voice`):

```bash
./install.sh voice --sensitivity low      # fewer false wakes
./install.sh voice --sensitivity high     # hears you better, wakes up more often by mistake
```

**Without reinstalling**, with a broadcast. It needs `adb` and a running Spot Voice. The values are saved on the Spot:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --ef wake 0.6 --ef stop 0.5 --ei frames 4
# the command word and the wake mode:
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --es wake_mode alexa --ef cmd_wake 0.5 --ei cmd_frames 3
```

| Extra | Meaning | Allowed range |
|---|---|---|
| `--ef wake` | threshold of the assistant's wake word (mode `assistant`, and during a conversation) | 0.05–0.99 |
| `--ef stop` | threshold of the stop word | 0.05–0.99 |
| `--ei frames` | consecutive 80 ms frames the assistant's wake score must stay above the threshold | 1–10 |
| `--es wake_mode` | which word Spot Voice listens for outside a conversation ([wake mode](#alexa-for-commands-claude-via-the-button)); any other value is ignored with a warning in the log | `alexa`, `hey_jarvis`, `assistant`, `off` |
| `--ef cmd_wake` | threshold of the command word ("Alexa", "Hey Jarvis") | 0.05–0.99 |
| `--ei cmd_frames` | consecutive 80 ms frames the command word's score must stay above its threshold | 1–10 |

Each extra is optional, so you can change only one. The same broadcast also sets up the conversation (duplex, parking, tones, new chat), see [Conversation settings](#conversation-settings). Check the result with `adb logcat -d -s HeyClaude | grep Thresholds`, which shows a line like `Thresholds: wake=0.6 stop=0.5 frames=4 newChat=true duplex=true wakeInSession=interrupt idle=10s park=60s earcons=true wakeMode=alexa cmdWake=0.5/3`.

**On the Spot** in the Spot Voice app under **Advanced**: **Sensitivity for “Alexa”** (or for the active word) has three levels, **Low**, **Normal** and **High**, with a short hint below ("Rarely wakes up by mistake", "Balanced", "Reacts more easily, sometimes by mistake"). A level sets the same values as `--sensitivity low`, `normal` or `high`, for the command word and the assistant's wake word at once. If you set your own values by broadcast, it says "Own values – pick a level". **Test the microphone** shows a ring that grows with the loudness, and **Detected** as soon as the active word is heard, counted as in real listening. If Spot Voice is listening right now, tap **Pause and test**: listening pauses for the test and starts again by itself. Say the active word ("Alexa" or "Hey Jarvis" in those modes, otherwise "Hey Claude") from where you usually sit. The exact values (detection now, highest so far, trigger threshold, hits in a row) are in **Advanced** → **Diagnostics**.

> [!TIP]
> - Speak towards the Spot, and make a short pause after "Hey Claude".
> - A TV or radio near the Spot causes most false wakes. Move the Spot away from it, or use `--sensitivity low`.
> - The best fix for both problems is a wake word trained with your own voice: [chapter 8](08-wakeword-training.md).
> - Or keep false wakes away from Claude altogether: let "Alexa" run the voice commands and start Claude with the middle button ([Alexa for commands, Claude via the button](#alexa-for-commands-claude-via-the-button)).

---

## Conversation settings

How a conversation behaves is set with the same broadcast as the sensitivity. The listening service must be running, and the values are saved on the Spot. They apply from the next conversation on.

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --ei idle_sec 15 --ei park_sec 120
```

| Extra | Meaning | Default | Allowed range |
|---|---|---|---|
| `--ez duplex` | `true`: Claude's microphone stays open while Claude speaks, so you can talk over it (full duplex). Only useful with echo cancellation, otherwise Claude hears itself. `false`: half duplex. | `true` after the installer step [Echo cancellation](#echo-cancellation-talking-over-the-assistant), otherwise `false` | true / false |
| `--es wake_in_session` | What "Hey Claude" does during a conversation. `interrupt`: "listen to me" (continue after parking, interrupt Claude). `end`: end the conversation (the old behaviour). | `interrupt` | interrupt / end |
| `--ei idle_sec` | seconds nobody talks to Claude before the conversation is [parked](#parking-when-nobody-talks-to-claude) | `10` | 3–120 |
| `--ei park_sec` | seconds parked before the conversation ends. `0` = end right away instead of parking. | `60` | 0–600 |
| `--ez earcons` | the [tones](#the-tones) for "I hear you", parked and ended | `true` | true / false |
| `--ez new_chat` | `true`: every wake-word session starts a new chat (Claude: through `https://claude.ai/new`). `false`: continue the last chat. | `true` | true / false |

Each extra is optional. A later `./install.sh voice` sets `duplex` again to match the echo cancellation. The other values stay. Check them with `adb logcat -d -s HeyClaude | grep Thresholds`.

---

## Switching between Claude and ChatGPT

There are three ways to switch. The installer is the complete one.

**1. With the installer (recommended).** It installs and logs in the other app, copies its wake-word models to the Spot and switches Spot Voice over:

```bash
./install.sh apps voice --assistant chatgpt
./install.sh apps voice --assistant claude     # and back
```

**2. In the Spot Voice app.** Tap the clock to open the apps screen, then open **Spot Voice**. Tap the **Assistant** row and choose **Claude** or **ChatGPT** (an app that is missing is marked "Not installed"). The switch takes effect at once, without a reinstall. A picture of the app is under [The Spot Voice app](#the-spot-voice-app).

**3. With a broadcast** from your computer:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt
```

Ways 2 and 3 only switch. They do not install anything. The other app must already be installed and logged in, and its wake-word model must already be on the Spot, otherwise the wake word of mode `assistant` is "Alexa". The sensitivity setting and the wake mode apply to both assistants.

---

## Privacy: what stays on the Spot

| Part | Runs | What leaves the Spot |
|---|---|---|
| Wake word and stop word | on the Spot (openWakeWord) | nothing |
| Voice commands (chapter 6) | on the Spot (Vosk) | nothing, except the station name for a radio search (radio-browser.info), the search text you give Spotify and, when Spotify needs the fallback, the artist name (MusicBrainz) |
| Spoken answers | on the Spot (recorded clips inside the app) | nothing |
| Conversation | in the Claude or ChatGPT app | your voice and the conversation, exactly as when you use voice mode on a phone |
| Echo cancellation | on the Spot (audio driver) | nothing |
| Accessibility service | on the Spot | nothing |
| Weather on the clock and by voice | Spot Clock | only the coordinates of your weather place (Open-Meteo) |

Only the assistant's voice mode uses the cloud. Spot Voice itself does not record conversations and has no account or server. The audio of a voice command stays in memory, also for the second recognition pass, and is never written. The radio stations and artists Spot Voice remembers are stored only on the Spot.

---

## The Spot Voice app

Open it from the apps screen (tap the clock, then **Spot Voice**; its icon is a microphone on a dark disc with an orange ring). It is made for the round screen and has four pages: start, Advanced, Diagnostics and Setup. When you open it, it starts listening by itself if listening should be on. The app calls the wake word "activation word".

<p align="center">
  <img src="../images/shot-voice-app.png" alt="Start page of the Spot Voice app, German UI: a round status with a microphone and an orange ring at the top, below it Hört auf „Alexa“ (Listening for Alexa) and Claude: mittlere Taste (Claude: middle button), then the rows Aktivierungswort (Activation word) Alexa, Gesprochene Antworten (Spoken answers) with the switch on, Sprache (Language) Deutsch and Assistent (Assistant) Claude, and Erweitert (Advanced) at the bottom" width="300">
  <img src="../images/shot-voice-advanced.png" alt="Advanced page of the Spot Voice app, German UI: Empfindlichkeit für „Alexa“ (Sensitivity for Alexa) with the levels Niedrig, Normal (selected) and Hoch (Low, Normal, High) and the hint Ausgewogen (Balanced), below it the switches Spotify automatisch starten (Start Spotify automatically) and Signaltöne (Chimes), the rows Antworten bei Lautstärke 0 (Answer at volume 0) Aus (Off), Mikrofon testen (Test the microphone) Start and Diagnose (Diagnostics)" width="300">
  <img src="../images/shot-voice-setup.png" alt="Setup of the Spot Voice app, step 3 of 3, German UI: Über anderen Apps anzeigen (Display over other apps) with an explanation of why Spot Voice needs it, Mikrofon (Microphone) and Bedienungshilfe (Accessibility service) ticked, below it the button Einstellung öffnen (Open settings) and Später (Later)" width="300">
</p>
<p align="center"><sub>Start, Advanced and Setup (step 3 of 3), German UI.</sub></p>

### Start

At the top is a round status with a big line below it. The ring around the microphone breathes orange while Spot Voice listens, stands still during a conversation, is red when there is a problem, and is gone when nothing listens. When there is a problem, the second line says what a tap on the status does.

| Status | Meaning | Tap on the status |
|---|---|---|
| **Listening for “Alexa”** · "Claude: middle button" | Modes `alexa` and `hey_jarvis`: the command word starts voice commands, the middle button the assistant. | – |
| **Listening for “Hey Claude”** · "For Claude and voice commands" | Mode `assistant`. | – |
| **Activation word off** · "Claude: middle button" | Mode `off`: only the middle button starts anything. | – |
| **Paused – Claude's turn** · "Listening resumes afterwards" | A conversation is running. | – |
| **Starting …** | Listening is starting. | – |
| **Listening is off** · "Tap here to turn it on" | You switched listening off (in Diagnostics or in the notification). | turns it on |
| **Microphone not allowed** · "Tap here to set it up" | The microphone permission is missing. | opens Setup |
| **The microphone hears only silence**, **The microphone is not working**, **The activation word does not load** or **Listening is not working** · "Tap here to restart" | Listening hit an error. | restarts listening |

If the assistant app is missing, the second line says in red "The Claude app is not installed". Below come four rows and the way to Advanced:

| Row | What it does |
|---|---|
| **Activation word** | Alexa ("For voice commands · Claude: middle button"), Hey Jarvis ("Like Alexa, if an Echo is nearby"), Hey Claude or Hey ChatGPT ("Opens Claude, also for voice commands") or Off ("Middle button only"): the [wake mode](#alexa-for-commands-claude-via-the-button). Spot Voice switches within about 2 seconds. |
| **Spoken answers** | Switch. On: voice commands get a spoken answer. Off: tones only ([chapter 6](06-voice-commands.md#spoken-answers)). |
| **Language** | Deutsch or English, for voice commands and answers (chapter 6). |
| **Assistant** | Claude or ChatGPT, "The app you talk to". |
| **Advanced ⌄** | opens the Advanced page. |

### Advanced

| Row | What it does |
|---|---|
| **Sensitivity for “Alexa”** | **Low**, **Normal** or **High**, for the active word (in mode `assistant` it reads "Sensitivity for “Hey Claude”"). See [Sensitivity](#sensitivity-fewer-false-wakes-or-better-hearing). |
| **Start Spotify automatically** | On: for "play …" the accessibility service presses play in Spotify. Off: no taps in Spotify. |
| **Chimes** | The three conversation tones on or off ([The tones](#the-tones)). |
| **Answer at volume 0** | On: "Answers stay audible when the volume is at 0" (they play on the alarm channel). Off (default): "Answers follow the volume". |
| **Test the microphone** | A ring shows how loud it is, and **Detected** appears as soon as the active word is heard. If Spot Voice is listening right now, **Pause and test** pauses listening for the test; afterwards it starts again by itself. |
| **Diagnostics** | opens Diagnostics. |

### Diagnostics

For troubleshooting, from top to bottom: **State** (Listening, Paused (Claude active), Stopped, Starting or Error), **Detection now · highest so far** (the wake score, for example `0.02 · 0.87`), **Activation word** (the same line as in the notification, for example `Listening for “Alexa” · Claude: middle button`), **Model** (for example `hey_claude (external)`, or `alexa_v0.1 (commands)` in mode `alexa`), **Trigger threshold · hits in a row** (for example `0.50 · 3`), **Microphone**, **Accessibility service**, **Display over other apps**, the **Claude app**, **Voice commands (vosk-en)**, **Last error** and **Version**. Below them are two tools:

- **Listening** (switch): switches the wake-word listener on or off. It stays off after a reboot if you switched it off here.
- **Open Claude now**: starts voice mode as if you had pressed the middle button (without a command check).

### Setup

If a permission is missing, Setup opens instead of the start page. It asks for the three permissions in turn: **Microphone**, **Accessibility service** and **Display over other apps**. Each step says what Spot Voice needs the permission for and has a button: **Allow microphone** or **Open settings** (opens the matching page of the Android settings). Steps that are done get a tick. **Later** (or Back) skips Setup until the app restarts next time. When all permissions are there, it closes and the start page is back. The installer normally grants these permissions, so you only see Setup when something is missing.

Spot Voice starts by itself after a reboot, invisibly: nothing flashes on the screen. If Android's "Remove animations" is on, the status ring stands still.

---

## What the installer does for you

### Phase `apps`

1. Asks whether Spotify should be installed too, and saves the answer.
2. Opens `market://details?id=<app>` in Aurora Store on the Spot and waits until you have tapped Install (up to 10 minutes).
3. If Aurora's installer hangs: pulls the downloaded split APKs, checks their signatures with `apksigner`, and installs them with `adb install-multiple`.
4. Grants the app the microphone permission (after `[Y/n]`).
5. Installs Spotify the same way, if you wanted it.
6. Opens the app and shows the login steps. For Claude it runs `open-link` for the magic link.

### Phase `voice`

1. Downloads `spot-voice.apk` from the latest GitHub release, checks its SHA-256 against `SHA256SUMS` and installs it. With `--from-source` it builds the app instead.
2. Grants the microphone permission, allows "display over other apps" (so Spot Voice may bring the assistant to the front) and removes Spot Voice from battery optimisation.
3. Switches on echo cancellation, after your `[y/N]` and only with "Rooted debugging": it backs up `/vendor/etc/audio_effects.xml` (on the Spot as `audio_effects.xml.orig-esl`, on your computer as `backups/audio_effects.xml.orig`), adds the echo canceller, restarts the audio service and checks that the echo canceller runs. If that fails, it restores the original. If the echo canceller is already on, it says `already on`.
4. Starts the listening service.
5. Copies the wake-word and stop-word models of your assistant from `models/` to the Spot. If they are missing, it warns that "Alexa" is used.
6. Downloads the small offline Vosk speech model for your language (about 50 MB), checks its SHA-256 and copies it to the Spot. It skips this when the model is already there (`--force` copies it again).
7. Switches on the accessibility service, after your `[y/N]` (for the assistant app, the middle button and play in Spotify).
8. Asks for the [wake mode](#alexa-for-commands-claude-via-the-button) the first time (or takes `--wake alexa|hey_jarvis|assistant|off`) and saves it. It recommends `alexa` when the middle button's key layout is active on the Spot, otherwise `assistant`, mentions `hey_jarvis` for homes with other Echo devices, and warns when `alexa`, `hey_jarvis` or `off` would leave the assistant without a button.
9. Selects assistant, command language, sensitivity (for the assistant's wake word and the command word), wake mode and duplex by broadcast (`--ez duplex true` when echo cancellation runs, otherwise `false`), then starts listening.

`./install.sh --dry-run voice` prints every command instead of running it. The last steps look like this:

```text
==> Select assistant, language and thresholds
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant claude
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4 --ez duplex false --es wake_mode assistant --ef cmd_wake 0.5 --ei cmd_frames 3
[ok] assistant=claude, language=en, wake=0.6/4 frames (normal), stop=0.5
[ok] Wake mode assistant: Hey Claude → Claude + commands (threshold/frames 0.6/4)
     half duplex: say "Hey Claude" to interrupt the assistant
+ adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
[ok] Spot Voice is listening.
```

A dry run switches nothing on, so it shows `--ez duplex false`. When echo cancellation runs, you see `--ez duplex true` and `[ok] full duplex: you can talk over the assistant`. A dry run also sees no key layout, so the recommended wake mode is `assistant`.

### Phase `button`

`./install.sh button` makes the middle button the talk button ([The middle button](#the-middle-button)). The phase runs after `clock` and before `verify`, because it restarts the Spot.

1. Explains what changes and asks `[y/N]`. The default is No, because the Spot restarts. If the key layout is already active, it skips the question and only applies the wake mode (step 6), unless you run it with `--force`.
   If you answer No, the phase counts as skipped, not as done: it prints `Phase "button" skipped - not marked done, the next ./install.sh offers it again.` With the wake mode `alexa`, `hey_jarvis` or `off` it also warns that the assistant can then only be started from the Spot Voice app.
2. Needs "Rooted debugging". Asks for the wake mode and recommends `alexa`; a saved `assistant` is asked again, unless you chose it with `--wake` on this run.
3. Pushes `scripts/files/mtk-kpd.kl` to `/data/local/tmp/mtk-kpd.kl`, then, as root, copies it to `/data/system/devices/keylayout/mtk-kpd.kl` with owner `system:system`, mode 644 and `restorecon`.
4. Warns that adb over Wi-Fi switches off with the restart, restarts the Spot and waits until Android has booted (`sys.boot_completed`). Plug in the USB cable; if adb over Wi-Fi is permanent, the Spot comes back over Wi-Fi by itself. If the Spot came back over USB although a Wi-Fi address is saved, the installer waits up to 30 seconds for the Spot's Wi-Fi once Android has booted, and then asks once whether to switch adb over Wi-Fi on again. Then it switches adb to root again, because root does not survive the restart.
5. Checks that `dumpsys input` shows `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl` for `mtk-kpd`.
6. Sends the wake mode: the installer starts the listening service, waits up to 30 seconds until it runs and sends `SET_THRESHOLD` with `--es wake_mode`, `--ef cmd_wake` and `--ei cmd_frames`, up to 3 times. It prints `[ok] Wake mode …` only when Spot Voice's log line confirms `wakeMode=<mode>`. Otherwise it warns: set the mode in the Spot Voice app (**Activation word**) or run `./install.sh voice`. It also warns if the accessibility service is off, because that service receives the button.

If step 3, 4 or 5 fails, the installer stops with an error and puts the wake mode from before step 2 back, so a later `./install.sh voice` does not switch to a mode that needs the missing button.

The whole file:

```text
# Echo Spot (rook) top buttons, Echo Spot Second Life (./install.sh button).
# The middle button (kernel: KEY_POWER) becomes F12, which Spot Voice uses as its talk button:
# short press = start / end a conversation, hold 1 s = screen off.
# Undo: ./install.sh button-off (deletes this file and reboots).
key 114   VOLUME_DOWN
key 116   F12               WAKE
key 138   HELP
```

`./install.sh button-off` undoes it. It needs "Rooted debugging" and works in this order:

1. It reads the wake mode that Spot Voice has (from the app's settings, else from its last `wakeMode=` log line), because you may have changed it in the app. If that mode or the installer's saved one is `alexa`, `hey_jarvis` or `off`, it offers to switch back to `assistant` (default Yes), because otherwise Claude could only be started from the app.
2. If you agree, it sends `assistant` to Spot Voice right away, in the same way as step 6 above, while adb is still root and the service runs. The setting survives the restart.
3. It deletes the file and marks the `button` phase as not done. If the layout was active, it restarts the Spot and checks that the layout is gone: `[ok] The middle button is the power button again.` Otherwise no restart is needed: `[ok] The key layout was not active - no reboot needed.`

---

## Check

### Quick self-test

```bash
./install.sh verify
```

It checks everything that matters for voice. Every line should show a green ✓; a ✗ comes with a fix hint after `->`. The voice-related checks are: Spot Voice installed, your assistant installed, accessibility service enabled, wake-word models on the Spot, Vosk speech model on the Spot, `Echo cancellation on` (or `off`, which is only a hint with `?`, not a failure), WakeWordService running, the assistant probably logged in, `Middle button key layout active` (`?` without the `button` phase, not a failure) and the wake mode. Then it offers a **live test**: it opens voice mode as if you had said the wake word (or, with the middle button set up, as if you had pressed it) and waits up to 25 seconds for the button tap. On success it prints:

```text
==> Live test
Spot Voice now opens Claude voice mode as if you had said the wake word.
?? Run the live test now? [Y/n]
     Look at the Spot: Claude opens and its voice mode starts.
   ✓ voice-mode button tapped - talk to Claude now, or say the stop word to end
```

With the middle button set up, the first line reads `Spot Voice now opens Claude voice mode as if you had pressed the middle button.`

### By voice

1. Open Spot Voice: the start page shows **Listening for “Hey Claude”** with an orange breathing ring. Go back to the clock.
2. Say "Hey Claude". You hear two rising notes, and the clock's light ring breathes orange. Wait for voice mode, and ask something that Claude answers at some length.
3. While Claude answers: with echo cancellation, just say something; Claude should stop and listen to you. Without echo cancellation, look at its mute button: it should switch to muted, then back. Then say "Hey Claude"; Claude should stop.
4. Say nothing for 10 seconds. You hear the two falling notes of parking. Say "Hey Claude", and the conversation continues.
5. Say "Danke Claude". You hear three falling notes, and the Spot should return to the clock.

With the [middle button](#the-middle-button): in step 2 press it briefly instead of saying "Hey Claude", and in step 5 press it again. Then, in mode `alexa`, try the command word: say "Alexa", wait for the chime and say "set a timer for one minute". The card `Timer · 1:00` appears, the timer starts, and Claude does not open.

### In the log

```bash
adb logcat -s HeyClaude OpenWakeWord
```

Lines you should see during a conversation:

```text
Wake word detected (word=…, score=…, threshold=0.6, frames=4)
A11y: voice-mode button tapped
EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)
EchoGuard: parked (idle) -> mic muted
Wake word during conversation (score=…) -> listen
EchoGuard: wake word -> continue (unparked)
Stop word during conversation (score=…) -> end it
EchoGuard: end conversation (stop word) -> end button
```

Started with the middle button, the first lines are `Center button -> start conversation` and `Manual trigger` instead, and a press during the conversation shows `Center button -> end conversation` and `EchoGuard: end conversation (button) -> end button`. In mode `alexa`, "Alexa" shows `Wake word detected (word=alexa, score=…, threshold=0.5, frames=3)`, followed by `Command heard: '…'`.

`duplex=full` means echo cancellation is on and you can talk over Claude. With `duplex=half` you also see these lines:

```text
EchoGuard: Claude speaks -> mic muted
EchoGuard: Claude done -> mic open
EchoGuard: wake word -> barge-in, mic open
```

`parked (not_addressed)` means Claude said it was not addressed. A parked conversation continued with `wake word -> continue (unparked)`, `late answer -> unparked` (Claude answered after all) or `mic unmuted by hand -> unparked` (you tapped Claude's mic button).

The reason in brackets after `end conversation (…)` shows what ended the conversation:

| Reason | Meaning |
|---|---|
| `stop word` | the stop-word model on the Spot, for example "Danke Claude" |
| `stop phrase` | a goodbye in the transcript, also Claude's "Okay, I'll be quiet." |
| `button` | a short press of the middle button |
| `wake word` | "Hey Claude", only with `wake_in_session end` |
| `no answer in 10 s` | Claude never answered in the session, usually a false wake |
| `parked 60 s` | 60 seconds parked |
| `30 min cap` | the limit for one session |
| `timeout` | the safety net after 31 minutes |
| `10 s idle`, `not addressed` | only with `park_sec 0`: ended instead of parked |

---

## Useful adb commands

For tests and tuning from your computer. First check that `adb` sees the Spot: `adb devices`. If the list is empty (for example after your computer restarted), connect with `adb connect 192.168.x.y:5555`, using the address that `./install.sh status` shows under "Device". If it lists more than one device, add `-s 192.168.x.y:5555` after `adb`. Broadcasts reach Spot Voice only while its listening service runs. The exceptions are `SET_ASSISTANT` and `SET_LANG`, which are saved even when it is stopped, and `DUMP_NODES`, which the accessibility service handles. Since version 1.1 these broadcasts only work from `adb shell` (they need the permission `android.permission.DUMP`, which adb holds and other apps do not).

| What | Command | Effect |
|---|---|---|
| Start a conversation without speaking | `adb root` then<br>`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW` | Same as a detected wake word, without the command check. Needs "Rooted debugging" (`adb root`), because the service is not exported. |
| Listen again | `adb shell am broadcast -a ai.pocket.heyclaude.RESUME -p ai.pocket.heyclaude` | Ends the "paused" state and listens for the wake word. |
| Switch assistant | `adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt` | `claude` or `chatgpt`. Reloads the wake and stop models; send it again after copying new model files. |
| Command language | `adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en` | `de` or `en`; loads `vosk-de` or `vosk-en`. |
| Sensitivity | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4` | See [Sensitivity](#sensitivity-fewer-false-wakes-or-better-hearing). The command word: `--ef cmd_wake 0.5 --ei cmd_frames 3`. |
| Wake mode | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode alexa` | `alexa`, `hey_jarvis`, `assistant` or `off`, see [Alexa for commands, Claude via the button](#alexa-for-commands-claude-via-the-button). |
| Test a voice command | `adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "set a timer for five minutes"` | Parses and runs the text as if it had been spoken. The log shows `Test command '…' (en) -> Timer(300s)`. `HEARD` with the same extra takes the whole path after "Alexa" (music pause, decision, answer). |
| Spoken answers | `adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --ez on false` | `--ez on true\|false`, `--es mode assistant\|alarm\|a11y`, `--ef gain 1.0` (0–2); see [chapter 6](06-voice-commands.md#spoken-answers). |
| Spotify | `adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y false` | Taps in Spotify on or off; `--es spotify_strategies "S3,S4"` sets the order of the start methods ([chapter 6](06-voice-commands.md#spotify)). |
| Dump screen labels | `adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude` | Writes the accessibility tree of every window to the log. Needs the accessibility service. |
| Level log | `adb shell am broadcast -a ai.pocket.heyclaude.LEVEL_LOG -p ai.pocket.heyclaude --ez on true` | Logs the microphone level, and during a conversation the speaker level EchoGuard measures. `--ez on false` switches it off. |
| Press the assistant's mute button | `adb shell am broadcast -a ai.pocket.heyclaude.MIC_MUTE -p ai.pocket.heyclaude --ez on true` | Tests EchoGuard's mute tap (`false` = unmute). |
| Check echo cancellation | `adb shell dumpsys media.audio_flinger \| grep "Acoustic Echo Canceler"` | One line = the echo canceller runs. No output = off. |
| Conversation settings | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ei idle_sec 15` | See [Conversation settings](#conversation-settings). |

Read the results with `adb logcat -d -s HeyClaude`.

### Calibrating the ChatGPT labels (DUMP_NODES)

Spot Voice finds buttons by their accessibility labels, for example "Mikrofon stummschalten" (mute microphone) or "Beenden" (end) in the German Claude app. For ChatGPT these labels are best guesses until they are confirmed on the device. To check them:

1. Make sure the accessibility service is on (`./install.sh verify`).
2. Open ChatGPT on the Spot so that its chat screen is visible.
3. On your computer:

   ```bash
   adb logcat -c
   adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude
   adb logcat -d -s HeyClaude > chatgpt-chat.txt
   ```

4. Start voice mode in ChatGPT by hand and repeat step 3, saving to `chatgpt-voice.txt`.
5. In the files, look for the button entries with `desc="…"`: the voice-mode button, the mute and unmute buttons, and the end button.

When the auto-tap fails, the log also shows `A11y: try 1/8: no node matches …` and a list of `cand[…]` candidate buttons. Please open an issue on [GitHub](https://github.com/Nachtfux/Echo_spot_second_life/issues) with the relevant lines and the app version.

> [!WARNING]
> A node dump contains everything on the screen, including chat text. Remove personal content before you share it.

---

## If something goes wrong

| Symptom | See |
|---|---|
| Aurora's install never finishes | [Aurora Store hangs while installing](09-troubleshooting.md#aurora-store-hangs-while-installing) |
| `Could not download the app release from GitHub` | [The app release cannot be downloaded](09-troubleshooting.md#the-app-release-cannot-be-downloaded) |
| The login link does nothing on the Spot | [The login link does not open](09-troubleshooting.md#the-login-link-does-not-open) |
| `adb` cannot reach the Spot after a reboot | [adb over Wi-Fi is gone after a reboot](09-troubleshooting.md#adb-over-wi-fi-is-gone-after-a-reboot) |
| Saying the wake word does nothing | [The wake word does not react](09-troubleshooting.md#the-wake-word-does-not-react) |
| The Spot wakes up by itself | [The Spot wakes up by itself](09-troubleshooting.md#the-spot-wakes-up-by-itself) |
| The app opens but voice mode does not start | [Voice mode does not start](09-troubleshooting.md#voice-mode-does-not-start) |
| The assistant interrupts itself or hears itself | [The assistant hears itself](09-troubleshooting.md#the-assistant-hears-itself) |
| Claude answers although nobody talks to it | [Claude answers although nobody talks to it](09-troubleshooting.md#claude-answers-although-nobody-talks-to-it) |
| "Stopp Claude" is ignored | ["Stop Claude" is ignored](09-troubleshooting.md#stop-claude-is-ignored) |
| The conversation does not end | [Conversation does not end](09-troubleshooting.md#conversation-does-not-end) |
| ChatGPT buttons are not tapped | [ChatGPT buttons are not found](09-troubleshooting.md#chatgpt-buttons-are-not-found) |
| The middle button turns the screen off instead of starting Claude | [The middle button acts as the power button again](09-troubleshooting.md#the-middle-button-acts-as-the-power-button-again) |
| Another Echo in the room answers "Alexa" too | [Other Echo devices answer "Alexa" too](09-troubleshooting.md#other-echo-devices-answer-alexa-too) |

---
[← 4 · Android setup](04-setup.md) · [Overview](../../README.md) · [6 · Voice commands →](06-voice-commands.md)
