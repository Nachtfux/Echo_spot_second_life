<sub>[English](../en/06-voice-commands.md) · **Deutsch**</sub>

# 6 · Sprachbefehle

> **Ziel:** Musik, Internetradio, Timer und Wecker per Stimme steuern und nach Uhrzeit, Datum und Wetter fragen, offline auf dem Spot erkannt, ohne den Assistenten zu öffnen. · **Zeit:** 10 Minuten zum Lesen · **Installer:** `./install.sh voice`

Nicht jede Bitte braucht Claude oder ChatGPT. „Stell einen Timer auf zehn Minuten“ oder „spiel Radio SWR drei“ soll einfach passieren, schnell und ohne Cloud. Dafür gibt es die Offline-Sprachbefehle. Die Spracherkennung läuft auf dem Spot selbst, mit einem kleinen [Vosk](https://alphacephei.com/vosk/)-Modell, auf Deutsch oder Englisch. Der Spot antwortet wie ein smarter Lautsprecher, mit einem kurzen gesprochenen Satz in der Sprache der Sprachbefehle („Okay, Timer für fünf Minuten.“).

---

## So funktioniert ein Befehl

1. Sag das Wake-Word. Welches, hängt vom [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste) ab: „Alexa“ im Modus `alexa`, „Hey Jarvis“ im Modus `hey_jarvis`, „Hey Claude“ (oder „Hey ChatGPT“) im Modus `assistant`.
2. Du hörst einen kurzen **Signalton** (zwei steigende Töne). Läuft auf dem Spot gerade Musik, hält er sie an (sein eigenes Internetradio wird nur leiser). Der Lichtring am Rand der Uhr atmet orange, und die Karte „Ich höre zu“ erscheint.
3. Sag deinen Befehl innerhalb von etwa **2 Sekunden**, zum Beispiel „stell einen Timer auf fünf Minuten“. Der Spot hört zu, bis du aufhörst zu sprechen, insgesamt aber höchstens etwa 8 Sekunden. Hörst du nach einem unvollständigen Satz wie „spiel …“ oder „stell einen Timer auf …“ auf, wartet er bis zu 4 Sekunden länger auf den Rest.
4. Vosk macht aus dem Gesagten Text, und zwar **auf dem Spot**, mit bis zu drei Lesarten. Der Befehls-Parser gleicht sie mit den Tabellen unten ab. Ist keine davon ein Befehl, hört der Spot dieselbe Aufnahme noch einmal an, diesmal nur auf Befehlswörter (siehe [Tipps für gute Erkennung](#tipps-für-gute-erkennung)).
5. Der Spot **antwortet**: mit einem kurzen gesprochenen Satz, bei Musik und Lautstärke mit einem Ton oder mit der Musik selbst ([Gesprochene Antworten](#gesprochene-antworten)). Eine Karte unten auf der Uhr zeigt, was er getan und was er gehört hat ([Kapitel 7](07-clock.md#die-infokarte-was-spot-voice-gehört-hat)). Danach spielt angehaltene Musik weiter.

Zum Beispiel: „Alexa … stell einen Timer auf fünf Minuten“, „Alexa … Radio SWR drei“, „Alexa … lauter“, „Alexa … weck mich um halb sieben“, „Alexa … wie wird das Wetter morgen“. Mach nach „Alexa“ eine kurze Pause und warte auf den Signalton.

Was danach passiert, hängt davon ab, was der Spot gehört hat, und vom Wake-Modus:

| Der Spot hat gehört | „Alexa“ oder „Hey Jarvis“ (Modi `alexa`, `hey_jarvis`) | „Hey Claude“ (Modus `assistant`) |
|---|---|---|
| einen Befehl | Er wird ausgeführt, und der Spot bestätigt ihn mit einem kurzen Satz oder einem Ton ([Gesprochene Antworten](#gesprochene-antworten)). Bei „spiel …“ und „Radio …“ ist die startende Musik die Bestätigung. Der Assistent öffnet sich **nicht**. | genauso |
| nichts innerhalb von 2 Sekunden | **Nichts zu tun:** kein Ton, nichts öffnet sich, und angehaltene Musik spielt weiter. | Der Assistent öffnet sich im Sprachmodus (Kapitel 5). |
| ein oder zwei Wörter, die kein Befehl sind | **Nicht verstanden**, wenn die Wörter wie ein Befehl klingen („Timer auf blau“): Der Spot sagt „Das habe ich leider nicht verstanden.“ Alle anderen Wörter sind ein **Fehlalarm**: Der Spot bleibt still, nichts öffnet sich, und Musik, die lief, spielt weiter. | Der Assistent öffnet sich. Die Wörter selbst werden nicht weitergegeben. |
| mehr als zwei Wörter, die kein Befehl sind | **Nicht verstanden** oder **Fehlalarm**, wie oben. | Wie in der linken Spalte: Nach einem echten Wake-Word kommt eine Pause. Wird einfach weitergeredet, hat das Wake-Word auf ein Gespräch im Raum reagiert. Nichts öffnet sich. |

Die Ergebnisse ohne Befehl unterscheiden sich mit Absicht. **Nichts zu tun** heißt: Das Wort hat ausgelöst, aber danach hat niemand etwas gesagt, zum Beispiel bei einer Fehlauslösung durch den Fernseher oder einem versehentlichen „Alexa“. Es gibt nichts zu melden, also kommt kein Ton; im Log steht `Word without a command -> nothing to do`. **Fehlalarm** heißt: Jemand hat weitergeredet, ohne einen Befehl zu sagen, meist ein Gespräch im Raum nach einem falschen „Alexa“. Der Spot bleibt still, damit er niemanden unterbricht; im Log steht `No command in '…' -> probably a false alarm, ignored`. **Nicht verstanden** heißt: Die Wörter waren als Befehl gemeint (sie beginnen mit einem Befehlswort wie „stell“ oder „spiel“ oder nennen etwas wie Timer, Wecker, Radio, Lautstärke oder Wetter), ergeben aber keinen. Im Log steht `'…' sounds like a command, but none matched -> not understood`. Die Regel „mehr als zwei Wörter“ gilt nur im Modus `assistant`, denn dort soll eine kurze Antwort nach „Hey Claude“ den Assistenten trotzdem öffnen. „Alexa“ und „Hey Jarvis“ öffnen ihn nie.

Musik nach einem Befehl: Angehaltene Musik spielt nach der Antwort weiter, nach jedem Befehl außer „Pause“, „stopp“, „Radio aus“ und Befehlen, die neue Musik starten. Scheitert „spiel …“, bleibt die Musik pausiert.

> [!TIP]
> Warte auf den Signalton und sag den Befehl dann in einem Zug. Nimm die Formulierungen aus den Tabellen unten. Der Parser versteht viele Varianten, aber keine freien Sätze.

> [!NOTE]
> Ohne Vosk-Modell auf dem Spot sind die Sprachbefehle aus. Im Modus `assistant` öffnet das Wake-Word den Assistenten dann sofort, nach den zwei steigenden Tönen. In den Modi `alexa` und `hey_jarvis` tut das Wort dann gar nichts, nicht einmal ein Signalton kommt (das Log zeigt `Word without a command -> nothing to do`). Diese Modi brauchen also das Vosk-Modell.

---

## Gesprochene Antworten

Der Spot antwortet in der Sprache der Sprachbefehle, in kurzen Sätzen wie ein smarter Lautsprecher:

| Du fragst nach | Der Spot sagt (Beispiele) |
|---|---|
| einem Timer | „Okay, Timer für fünf Minuten.“ |
| der Restzeit | „Noch drei Minuten.“ |
| dem Löschen des Timers | „Okay, Timer gelöscht.“ oder „Gerade läuft kein Timer.“ |
| einem Wecker | „Ich wecke dich morgen um sieben Uhr.“, „Ich wecke dich montags bis freitags um sechs Uhr dreißig.“ |
| dem nächsten Wecker | „Dein Wecker klingelt morgen um sieben Uhr.“ |
| dem Löschen des Weckers | „Okay, Wecker gelöscht.“ oder „Es ist kein Wecker gestellt.“ |
| Schlummern | „Okay, ich wecke dich wieder in neun Minuten.“ |
| einem Schlaftimer | „Okay, ich stoppe die Musik in dreißig Minuten.“, „Okay, der Einschlaf-Timer ist aus.“ |
| der Uhrzeit | „Es ist neunzehn Uhr dreißig.“ |
| dem Datum | „Heute ist Sonntag, der neunundzwanzigste November.“ |
| dem Wetter | heute mit der aktuellen Temperatur, oder morgen: „Morgen bewölkt, bis zu neun Grad. Regen ist wahrscheinlich.“ |
| Hilfe | „Sag zum Beispiel: Timer für zehn Minuten. Spiel Radio. Oder frag: Wie wird das Wetter morgen?“ |
| etwas, das nicht geklappt hat | „Das konnte ich auf Spotify nicht abspielen.“, „Diesen Sender habe ich leider nicht gefunden.“, „Ich habe gerade keine Verbindung zum Internet.“, „Ich habe gerade keine Wetterdaten.“ |
| Wörtern, die wie ein Befehl klingen, aber keiner sind | „Das habe ich leider nicht verstanden.“ |

Musik, Radio, Lautstärke, „Pause“ und „stopp“ bekommen keinen Satz: Ein kurzer Ton oder die Musik selbst ist die Antwort. „Was läuft gerade“ zeigt Titel und Interpret (oder den Sender) auf einer Karte auf der Uhr. Ein Gespräch im Raum nach einem falschen „Alexa“ bekommt gar keine Antwort.

**Die Stimme.** Die Antworten sind kurze Aufnahmen, die in der App mitkommen: etwa 610 deutsche und 660 englische Clips, rund 2 MB pro Sprache (Ogg Opus). Auf dem Spot wird nichts synthetisiert, und dafür wird nichts irgendwohin geschickt. Spot Voice setzt jede Antwort aus diesen Clips zusammen („Es ist“ + „neunzehn Uhr“ + „dreißig.“). Der erste Ton kommt etwa 160–220 ms, nachdem es eine Antwort beginnt (auf dem Spot gemessen). Die Stimme ist eine Frauenstimme, erzeugt mit [KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) (`kugelaudio-0-open`, MIT-Lizenz; Stimme „clear“ für Deutsch, „english_female“ für Englisch). Sie wurde einmal beim Bauen der App auf einem Mac gerendert, mit einer Klangeinstellung „smarter Lautsprecher“ (weniger Bass, klarere Höhen, leichte Kompression, 7 % schneller). KugelAudio versieht seine Ausgabe mit einem unhörbaren AudioSeal-Wasserzeichen. Wie die Clips entstehen: [Kapitel 10](10-architecture.md#spoken-answers-speech).

**Wie laut.** Die Antworten folgen der Musiklautstärke, wie bei einem Echo: „Lautstärke fünf“, „lauter“ oder die Lautstärketasten ändern beides. Die Lautstärketasten oben verstellen die Musiklautstärke (0 bis 15), und das Lautstärkefenster zeigt den Musik-Regler. Ist die Musik stumm („Ton aus“), hörst du auch die Antworten nicht. In der App Spot Voice legt **Erweitert** → **Antworten bei Lautstärke 0** den Audiokanal fest:

| Antworten bei Lautstärke 0 | `mode` | Lautstärke |
|---|---|---|
| Aus (Standard) | `assistant` | folgt der Musiklautstärke |
| An | `alarm` | die Weckerlautstärke, mit der Musiklautstärke skaliert, aber nie unter 30 %; so bleiben Antworten auch bei Musiklautstärke 0 hörbar |
| nur per Broadcast | `a11y` | der Kanal der Bedienungshilfen; auf diesem ROM folgt er ebenfalls der Musiklautstärke |

**Abschalten.** Schalte in der App Spot Voice **Gesprochene Antworten** aus. Dann hörst du nur noch die Töne (einen kurzen Ton nach oben für „erledigt“, einen leisen Ton nach unten bei einem Fehler). Per adb (der Zuhör-Dienst muss laufen):

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --ez on false
adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --es mode alarm --ef gain 1.0
```

`--ez on true` schaltet die Antworten wieder ein. `--ef gain` (0 bis 2, Standard 1.0) macht Stimme und Töne lauter oder leiser als die Lautstärke des Kanals.

**Unterbrechen.** Sag „Alexa“, während der Spot spricht: Er hört sofort auf und hört zu. Solange er spricht, braucht das Wake-Word einen etwas höheren Wert, damit sich der Spot nicht selbst weckt. Keiner der Clips enthält „Alexa“, „Jarvis“, „Claude“ oder „ChatGPT“.

---

## Sprache der Sprachbefehle

Sprachbefehle funktionieren auf **Deutsch** oder **Englisch**, immer in einer Sprache. Standard ist die Systemsprache des Spot. Die Sprache der Befehle hat nichts mit dem Assistenten zu tun: Claude kann in jeder Sprache mit dir reden, aber die Offline-Befehle brauchen die Sprache, die du hier gewählt hast. Auch die gesprochenen Antworten kommen in dieser Sprache.

Jede Sprache braucht ihr eigenes Vosk-Modell auf dem Spot (`vosk-de` oder `vosk-en`). Der Installer kopiert nur das Modell deiner Sprache. So wechselst du:

| Weg | Befehl oder Schritt | Hinweise |
|---|---|---|
| Installer (empfohlen) | `./install.sh voice --lang de` (oder `--lang en`) | Lädt das Modell der Sprache, kopiert es auf den Spot und schaltet um. `--lang` wird gespeichert und legt auch die Sprache des Installers fest und, beim nächsten Lauf von `setup`, die Systemsprache des Spot. |
| App Spot Voice | **Sprache** → Deutsch / English | Klappt nur, wenn das Modell dieser Sprache schon auf dem Spot liegt. Das verrät dir **Erweitert** → **Diagnose**: **Sprachbefehle (vosk-de)** zeigt `vorhanden`. |
| Broadcast | `adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de` | Wie die Auswahl in der App. |

---

## Englische Befehle (English)

Stell die Sprache der Sprachbefehle dafür erst auf Englisch. Wörter wie „please“, „can you“, „could you“, „just“, „for me“, „on Spotify“ und ein „hey Claude“ oder „ok ChatGPT“ am Anfang werden ignoriert. „can you play Queen on Spotify please“ wirkt also wie „play Queen“. Zahlen dürfen Wörter oder Ziffern sein.

### Musik

| Du sagst (englisch) | Was passiert |
|---|---|
| „play Queen“, „play Queen on Spotify“, „play some jazz“, „play songs by Adele“, „play music by the Rolling Stones“, „put on …“, „listen to …“ | Spotify ([Spotify](#spotify)). Nur ein Name, der nach einem Sender aussieht („play SWR3“, „play BBC Radio 1“), oder ein Sender, den du schon gehört hast, geht ans Radio (siehe [Internetradio](#internetradio-so-werden-sender-gefunden)). |
| „play the album Thriller by Michael Jackson“, „play the song Bohemian Rhapsody“, „play the playlist chill vibes“ | Spotify: dieses Album, dieses Lied oder diese Playlist. |
| „pause“, „stop“, „stop the music“, „pause the music“, „be quiet“, „stop playing“ | Pause (in jedem Player). Stoppt auch einen klingelnden Timer oder Wecker. |
| „resume“, „continue“, „play“, „play some music“, „keep playing“, „unpause“, „music on“ | Abspielen / weiter. |
| „next“, „skip“, „next song“, „skip this song“, „play the next song“ | Nächster Titel (beim Radio: der nächste Sender). |
| „previous“, „go back“, „previous song“, „last song“, „play the previous song“ | Vorheriger Titel. |
| „what's playing“, „what song is this“, „who is singing“ | Titel und Interpret erscheinen auf der Uhr. |

### Lautstärke

| Du sagst (englisch) | Was passiert |
|---|---|
| „louder“, „volume up“, „turn it up“, „increase the volume“ | Medienlautstärke 2 Stufen lauter. |
| „much louder“, „a lot louder“ | 4 Stufen lauter. |
| „quieter“, „softer“, „volume down“, „turn it down“, „lower the volume“ | 2 Stufen leiser. |
| „much quieter“ | 4 Stufen leiser. |
| „volume five“, „set the volume to three“, „volume seven“ | Lautstärke 0 bis 10 (hier 5, 3, 7). |
| „mute“, „sound off“ / „unmute“, „sound on“ | Musiklautstärke auf 0 / wieder wie vorher. |

### Radio

| Du sagst (englisch) | Was passiert |
|---|---|
| „radio BBC one“, „play radio KEXP“, „turn on radio Antenne Bayern“, „turn on the radio station KEXP“, „start radio …“, „listen to radio …“ | Sucht den Sender und spielt ihn. |
| „radio on“, „turn on the radio“ | Wieder der letzte Sender. |
| „next station“, „another station“ | Der nächste der Sender, die du schon gehört hast. |
| „radio off“, „turn off the radio“, „stop the radio“, „turn the radio off“ | Stoppt das Radio. |

### Timer

| Du sagst (englisch) | Timer |
|---|---|
| „set a timer for 5 minutes“, „set a timer for five minutes“ | 5 min |
| „timer ten minutes“, „timer 10 minutes“, „ten minutes“ | 10 min |
| „timer twenty five minutes“ | 25 min |
| „timer for 90 seconds“, „set a timer for one and a half minutes“ | 1 min 30 s |
| „set a timer for half an hour“, „half an hour“ | 30 min |
| „a quarter of an hour“, „three quarters of an hour“ | 15 min, 45 min |
| „timer for one and a half hours“, „set a timer for an hour and a half“ | 1 h 30 min |
| „1 hour 30 minutes“, „set a timer for an hour and fifteen minutes“ | 1 h 30 min, 1 h 15 min |
| „wake me up in twenty minutes“ | 20 min (ein Timer, wegen „in“) |
| „how much time is left“, „how much time is left on the timer“, „how long“ | Sagt die Restzeit. |
| „cancel the timer“, „stop the timer“, „timer off“, „delete the timer“ | Bricht den laufenden Timer ab. |

Einheiten: Stunden, Minuten und Sekunden („hours“, „minutes“, „seconds“, auch „hrs“, „mins“, „secs“). Der längste Timer dauert 24 Stunden.

### Wecker

| Du sagst (englisch) | Wecker |
|---|---|
| „wake me up at 7“, „wake me up at seven“, „wake me up at seven in the morning“ | 07:00 |
| „set an alarm for 6:30“, „set an alarm for 6.30“, „alarm at six thirty“, „wake me up at seven thirty“ | 06:30, 07:30 |
| „alarm at seven oh five“ | 07:05 |
| „set an alarm for half past seven“ | 07:30 |
| „alarm at quarter past eight“ | 08:15 |
| „wake me at quarter to eight“ | 07:45 |
| „wake me up at ten past six“, „alarm at twenty to seven“ | 06:10, 06:40 |
| „alarm at 6 am“, „wake me up at 6 a.m.“, „set an alarm for seven a m“ | 06:00, 06:00, 07:00 |
| „alarm at 6 pm“, „set an alarm for 7pm“, „set an alarm for six thirty p m“, „alarm at seven in the evening“ | 18:00, 19:00, 18:30, 19:00 |
| „alarm at noon“, „alarm at midnight“ | 12:00, 00:00 |
| „wake me up on weekdays at six“ | 06:00, montags bis freitags |
| „set an alarm every day at eight“ | 08:00, jeden Tag |
| „alarm at nine on weekends“ | 09:00, samstags und sonntags |
| „wake me up every monday at eight“, „set an alarm for eight on mondays and fridays“ | 08:00 an diesen Tagen |
| „when is my alarm“ | Sagt, wann er als Nächstes klingelt. |
| „snooze“, „snooze for five minutes“, „five more minutes“ | Lässt einen klingelnden Wecker oder Timer schlummern (9 Minuten oder so viele, wie du sagst). |
| „cancel the alarm“, „turn off the alarm“, „alarm off“, „don't wake me“ | Bricht den Wecker ab. Während des Schlummerns beendet es nur das Schlummern. |

Ohne „am“, „pm“, „in the morning“ oder „in the evening“ zählt die Stunde so, wie sie im 24-Stunden-Format dasteht: „alarm at seven“ ist 07:00, „alarm at nineteen“ ist 19:00. Ohne Tage klingelt der Wecker einmal, beim nächsten Mal, wenn diese Uhrzeit kommt, also heute oder morgen. Mit Tagen („on weekdays“, „every day“, „on weekends“, „on mondays“) wiederholt er sich. Ein einzelner Tag ohne „every“ („on Monday at seven“) ergibt keinen einmaligen Wecker für diesen Tag: Der Wecker klingelt beim nächsten 07:00. Es gibt immer einen Wecker; ein neuer ersetzt den alten.

### Uhrzeit, Datum und Wetter

| Du sagst (englisch) | Der Spot sagt |
|---|---|
| „what time is it“, „what's the time“ | die Uhrzeit |
| „what day is it today“, „what's the date tomorrow“ | das Datum von heute oder morgen |
| „what's the weather“, „what's the weather tomorrow“, „will it rain tomorrow“ | das Wetter von heute oder morgen an deinem Wetter-Ort ([Kapitel 7](07-clock.md#der-wetter-ort)) |

### Schlaftimer, Hilfe, vergiss es

| Du sagst (englisch) | Was passiert |
|---|---|
| „sleep timer thirty minutes“, „sleep timer one hour“ | Stoppt die Musik nach dieser Zeit (höchstens 24 Stunden). |
| „cancel the sleep timer“ | Bricht ihn ab. |
| „help“, „what can you do“ | Eine kurze gesprochene Hilfe. |
| „never mind“, „forget it“ | Nichts; angehaltene Musik spielt weiter. |

---

## Deutsche Befehle

Stell die Sprache der Sprachbefehle dafür auf Deutsch. Füllwörter wie „bitte“, „mal“, „doch“, „auf Spotify“ und der Name des Assistenten werden ignoriert. Zahlen dürfen Wörter oder Ziffern sein. „fünf und zwanzig“, „fünfundzwanzig“ und „zwo“ klappen alle.

### Musik

| Du sagst | Was passiert |
|---|---|
| „spiel Queen“, „spiel Queen auf Spotify“, „spiele Musik von Queen“, „spiel bitte die Beatles“, „spiel Kings of Leon“ | Spotify. Nur ein Name, der nach einem Sender aussieht („spiel SWR3“, „spiel Antenne Bayern“), oder ein Sender, den du schon gehört hast, geht ans Radio. |
| „spiel das Album Thriller von Michael Jackson“, „spiel das Lied Yellow von Coldplay“, „spiel die Playlist entspannen“ | Spotify: dieses Album, dieses Lied oder diese Playlist. |
| „Pause“, „stopp“, „stop“, „anhalten“, „halt“, „Ruhe“, „aus“, „Musik aus“ | Pause. Stoppt auch einen klingelnden Timer oder Wecker. |
| „weiter“, „weiterspielen“, „fortsetzen“, „Musik“, „Musik an“, „spiel Musik“, „spiel weiter“ | Abspielen / weiter. |
| „nächstes Lied“, „nächster Song“, „überspringen“, „skip“ | Nächster Titel (beim Radio: der nächste Sender). |
| „vorheriges Lied“, „zurück“, „nochmal“, „das letzte Lied“ | Vorheriger Titel. |
| „was läuft gerade“, „wer singt das“ | Titel und Interpret erscheinen auf der Uhr. |

Ein Satz, der mit „spiel“ beginnt, ist immer Musik: „spiel Zurück zum Glück“ sucht dieses Lied und springt nicht einen Titel zurück.

### Lautstärke

| Du sagst | Was passiert |
|---|---|
| „lauter“ / „viel lauter“ | 2 / 4 Stufen lauter. |
| „leiser“ / „viel leiser“ | 2 / 4 Stufen leiser. |
| „Lautstärke fünf“, „Lautstärke auf drei“, „Lautstärke zwo“ | Lautstärke 0 bis 10 (hier 5, 3, 2). |
| „stumm“, „Ton aus“ / „Ton an“, „nicht mehr stumm“ | Musiklautstärke auf 0 / wieder wie vorher. |

### Radio

| Du sagst | Was passiert |
|---|---|
| „Radio SWR drei“, „spiel Radio Bayern drei“, „Sender Eins Live“, „schalte das Radio an Antenne Bayern“, „mach Radio …“, „starte Radio …“ | Sucht den Sender und spielt ihn. |
| „Radio an“, „Radio“ | Wieder der letzte Sender. |
| „nächster Sender“, „anderer Sender“ | Der nächste der Sender, die du schon gehört hast. |
| „Radio aus“, „Radio stopp“, „das Radio aus“ | Stoppt das Radio. |

### Timer

| Du sagst | Timer |
|---|---|
| „Timer zehn Minuten“, „zehn Minuten“ | 10 min |
| „stell einen Timer auf fünf Minuten“ | 5 min |
| „Timer fünfundzwanzig Minuten“, „Timer zwo Minuten“ | 25 min, 2 min |
| „Timer neunzig Sekunden“, „Timer eineinhalb Minuten“ | 1 min 30 s |
| „Timer halbe Stunde“, „Timer Viertelstunde“ | 30 min, 15 min |
| „Timer anderthalb Stunden“, „Timer eineinhalb Stunden“ | 1 h 30 min |
| „Timer eine Stunde und fünf Minuten“ | 1 h 5 min |
| „in zwei Stunden“ | 2 h |
| „wie lange noch“, „wie lange läuft der Timer noch“ | Sagt die Restzeit. |
| „Timer aus“, „Timer abbrechen“, „Timer stopp“, „Timer stoppen“, „Timer löschen“, „lösche den Timer“, „stoppe den Timer“, „brich den Timer ab“ | Bricht den laufenden Timer ab. |

Statt „Timer“ versteht der Parser auch „Countdown“, „Eieruhr“, „Stoppuhr“ und „Kurzzeitwecker“. Der längste Timer dauert 24 Stunden.

### Wecker

| Du sagst | Wecker |
|---|---|
| „Wecker um sieben Uhr“, „Wecker um 7 Uhr“, „Wecker um sieben“ | 07:00 |
| „Wecker um sieben Uhr dreißig“, „Wecker um sieben dreißig“ | 07:30 |
| „weck mich um halb sieben“ | 06:30 |
| „Wecker Viertel nach acht“ | 08:15 |
| „Wecker Viertel vor acht“ | 07:45 |
| „Wecker um fünf vor halb acht“ | 07:25 |
| „Wecker auf sechs“ | 06:00 |
| „Wecker um neunzehn Uhr“, „Wecker um sieben Uhr abends“ | 19:00 |
| „weck mich werktags um halb sieben“ | 06:30, montags bis freitags |
| „Wecker jeden Tag um acht Uhr“ | 08:00, jeden Tag |
| „Wecker am Wochenende um neun Uhr“ | 09:00, samstags und sonntags |
| „weck mich montags um acht“, „Wecker montags und mittwochs um sieben“ | 08:00 / 07:00 an diesen Tagen |
| „wann klingelt mein Wecker“ | Sagt, wann er als Nächstes klingelt. |
| „schlummern“, „schlummern fünf Minuten“, „noch fünf Minuten“ | Lässt einen klingelnden Wecker oder Timer schlummern (9 Minuten oder so viele, wie du sagst). |
| „Wecker aus“, „Wecker ausschalten“, „Wecker abbrechen“, „lösche den Wecker“ | Bricht den Wecker ab. Während des Schlummerns beendet es nur das Schlummern. |

Achtung, Unterschied zum Englischen: „halb sieben“ ist **6:30**, das englische „half past seven“ dagegen 7:30. Deutsche Uhrzeiten zählen im 24-Stunden-Format: Für abends sagst du „neunzehn Uhr“ oder hängst „abends“ an („sieben Uhr abends“ ist 19:00). Wie im Englischen klingelt „am Montag um sieben“ (ein einzelner Tag ohne „jeden“ oder die Mehrzahl „montags“) beim nächsten 07:00, nicht nur am Montag.

### Uhrzeit, Datum und Wetter

| Du sagst | Der Spot sagt |
|---|---|
| „wie spät ist es“, „wie viel Uhr ist es“ | die Uhrzeit |
| „welcher Tag ist heute“, „der Wievielte ist heute“, „welcher Tag ist morgen“ | das Datum von heute oder morgen |
| „wie wird das Wetter“, „wie wird das Wetter morgen“, „regnet es morgen“, „wie warm ist es draußen“ | das Wetter von heute oder morgen an deinem Wetter-Ort |

### Schlaftimer, Hilfe, vergiss es

| Du sagst | Was passiert |
|---|---|
| „Schlaftimer dreißig Minuten“, „Schlaftimer eine Stunde“ | Stoppt die Musik nach dieser Zeit (höchstens 24 Stunden). |
| „Schlaftimer aus“ | Bricht ihn ab. |
| „Hilfe“, „was kannst du“ | Eine kurze gesprochene Hilfe. |
| „vergiss es“, „schon gut“ | Nichts; angehaltene Musik spielt weiter. |

---

## Internetradio: so werden Sender gefunden

Die Sender kommen von [radio-browser.info](https://www.radio-browser.info/), einem freien, offenen Verzeichnis von Internetradios (kein Konto, kein Schlüssel). Dorthin geht nur der gesprochene Sendername. Das Verzeichnis hat mehrere Server; antwortet einer nicht schnell, fragt der Spot den nächsten.

1. **Aus den gesprochenen Wörtern wird ein Suchtext.** Zahlwörter werden zu Ziffern, und einzeln gesprochene Buchstaben werden zusammengezogen:

   | Du sagst | Suchtext |
   |---|---|
   | „s w r drei“ | `swr3` |
   | „Bayern drei“ | `bayern 3` |
   | „Eins Live“ | `1 live` |
   | „b b c radio one“ | `bbc radio 1` |
   | „k e x p“ | `kexp` |

   Der Spot sucht mit und ohne Leerzeichen (`swr 3` und `swr3`).
2. **Eine weltweite Suche, das eigene Land zuerst.** Der Spot fragt das Verzeichnis einmal weltweit nach den 40 beliebtesten Sendern, deren Name den Suchtext enthält. Bei jeder Regel unten kommen Sender aus deinem Land zuerst: bei deutschen Befehlen deutsche Sender, bei englischen Befehlen das Land der Spracheinstellung des Spot (bei `en-US`: die USA).
3. **Den Sender auswählen.**
   - „**Radio** …“ (oder englisch „radio …“): ein Sender, dessen Name genau passt, ohne Rücksicht auf Groß- und Kleinschreibung, Leerzeichen und Satzzeichen. Sonst der beliebteste Sender, dessen Name mit deinen Wörtern beginnt. Sonst das beliebteste Suchergebnis. Gibt es gar nichts, sagt der Spot „Diesen Sender habe ich leider nicht gefunden.“ Antwortet kein Server des Verzeichnisses, sagt er „Ich habe gerade keine Verbindung zum Internet.“
   - „**spiel** …“ (oder englisch „play …“): Der Spot entscheidet allein anhand des Namens, ohne das Verzeichnis zu fragen:
     - Ein Name mit einem Senderwort oder einer Rundfunkanstalt darin („Radio“, „FM“, „Welle“, „Antenne“, „Sender“, SWR, WDR, NDR, BBC, bigFM, 1LIVE und ähnliche, oder ein Kürzel wie `swr3`) wird gesucht wie bei „Radio …“. Er geht nie an Spotify; findet sich kein Sender, sagt der Spot „Diesen Sender habe ich leider nicht gefunden.“
     - Ein Name mit Ziffern, aber ohne Senderwort: ein Sender nur, wenn sein Name **genau** passt und mindestens **20** Nutzer von radio-browser.info für ihn gestimmt haben. Sonst geht die Bitte an Spotify.
     - Alles andere geht gleich an Spotify. So spielt „spiel SWR3“ den Sender, während „spiel Queen“ und auch „spiel Fritz“ (ein Sender ohne Senderwort) bei Spotify landen. Willst du Radio, sag „Radio …“.

     Ein Sender, den du schon gehört hast, spielt sofort. Ein Künstler, dessen Name genau so in der Künstlerliste steht (siehe [Spotify](#spotify)), geht auch mit einem Senderwort darin an Spotify. „spiel Musik von …“ und „spiel das Album / das Lied / die Playlist …“ gehen immer an Spotify.

Der Spot merkt sich die letzten 12 Sender, die du gehört hast (nur auf dem Spot). Einen bekannten Sender startet er, ohne das Verzeichnis noch einmal zu fragen, „Radio an“ spielt den letzten, und „nächster Sender“ schaltet durch sie hindurch. Kennt er noch keinen Sender, antworten beide mit „Diesen Sender habe ich leider nicht gefunden.“

Das Radio spielt in Spot Voice. „Pause“, „weiter“ und die Lautstärke-Befehle wirken wie bei jedem Player. Mit Benachrichtigungszugriff (Kapitel 7) zeigt die Uhr Sendername und Logo. Startet Spotify, stoppt das Radio, und das Radio stoppt auch, wenn eine andere App Musik abspielt.

> [!TIP]
> Abkürzungen werden am besten Buchstabe für Buchstabe erkannt: „s w r drei“, „n d r zwei“, „b b c radio one“. Willst du einen bestimmten Sender, fang mit „Radio“ an: Diese Suche ist großzügiger als „spiel“.

---

## Spotify

Voraussetzungen:

1. Spotify ist installiert. Der Installer fragt danach bei `./install.sh apps`. Nachholen kannst du das so:

   ```bash
   ./install.sh apps --spotify
   ```

2. Du hast Spotify auf dem Spot einmal geöffnet und dich dort **angemeldet** (auf die Uhr tippen, dann Spotify). Gemessen wurde mit Spotify 9.2 und einem Premium-Konto; ein kostenloses Konto wurde nicht getestet.
3. Die Bedienungshilfe von Spot Voice ist an (Kapitel 5). Für Spotify tippt sie auch in der Spotify-App, siehe unten.

**Wie „spiel …“ Spotify startet.** Spotify ignoriert Wiedergabe-Anfragen anderer Apps: Auf dem Spot taten die übliche „play from search“-Anfrage, die Wiedergabe-Befehle seiner Mediensitzung und der `:play`-Link alle nichts (gemessen mit Spotify 9.2). Deshalb macht Spot Voice, was du von Hand tun würdest:

1. Es öffnet die Suche von Spotify mit deinen Wörtern.
2. Es öffnet den besten Treffer. Ein Ergebnis, dessen Name genau passt, kommt zuerst (der Künstler „Queen“ vor dem Album „Queen: Greatest Hits“). Passt nach 3,5 Sekunden nichts, nimmt es den obersten Treffer.
3. Seine Bedienungshilfe drückt auf dieser Seite auf Abspielen: den Button „Wiedergeben“ oder „Playlist wiedergeben“ (in der englischen App „Play“), den grünen Abspiel-Button in der Zeile mit „Folgen“ oder, nach dem Scrollen, den ersten Titel.
4. Sobald die Mediensitzung von Spotify neue Musik spielt, kehrt der Spot zur Uhr zurück. Ein Erfolg ist still: Die Musik ist die Antwort.

Gemessen auf dem Spot: Künstler, Alben, Lieder und Playlists starten in 6 bis 13 Sekunden. Klappt das nicht und hast du nach einem Künstler gefragt (ein Name aus der Künstlerliste oder „spiel Musik von …“), sucht ein Ersatzweg den Künstler bei [MusicBrainz](https://musicbrainz.org/), öffnet die Künstlerseite in Spotify und drückt dort auf Abspielen. Dorthin geht nur der Name des Künstlers, und nur, wenn dieser Ersatzweg wirklich läuft; Lieder, Alben, Playlists und andere Wörter gehen nie an MusicBrainz. MusicBrainz antwortet oft mit „ausgelastet“ (HTTP 503). Läuft nach 22 Sekunden keine Musik, sagt der Spot „Das konnte ich auf Spotify nicht abspielen.“ Was Spotify zu deinen Wörtern genau findet, entscheidet die Spotify-App.

**Künstlernamen.** Die kleinen Vosk-Modelle verhören Namen oft. Vor der Suche vergleicht Spot Voice das Gehörte nach dem Klang mit etwa 1500 bekannten Künstlern (eine Liste aus [Wikidata](https://www.wikidata.org/), CC0, in der App), mit den Künstlern, die es auf dem Spot schon spielen gesehen hat (nur auf dem Spot gespeichert), und mit deinen Favoriten. Ein naher Treffer ersetzt die gehörten Wörter, und das Log zeigt das als `Artist: '<gehört>' -> '<Name>' (0.93)`. Einen Namen, den das Sprachmodell gar nicht kennt, kann der Spot trotzdem falsch verstehen. Dann sag ihn so, wie der Spot ihn versteht, oder nenn das Album oder das Lied („spiel das Album …“).

Pause, weiter, nächster und vorheriger Titel und die Lautstärke laufen über die normale Mediensteuerung, für Spotify genauso wie fürs Radio.

**Ohne das Tippen in Spotify.** Schalte in der App Spot Voice unter **Erweitert** **Spotify automatisch starten** aus, oder schick:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y false
```

Dann tippt die Bedienungshilfe in Spotify nichts an. Weil Spotify Wiedergabe-Anfragen von außen ignoriert, endet „spiel …“ dann meist mit „Das konnte ich auf Spotify nicht abspielen.“ `--ez spotify_a11y true` schaltet das Tippen wieder ein. Die Reihenfolge der Startwege legt `--es spotify_strategies "S3,S4"` fest (S3 = die Suche von Spotify mit Tippen, S4 = der Ersatzweg über MusicBrainz, nur für Künstler; siehe [Kapitel 10](10-architecture.md#media-spotify-and-radio)).

Ist Spotify nicht installiert, sagt der Spot ebenfalls „Das konnte ich auf Spotify nicht abspielen.“

---

## Timer und Wecker auf der Uhr

Timer und Wecker wohnen in Spot Clock. Sobald einer gestellt ist, zeigt ihn die Uhr:

<p align="center">
  <img src="../images/shot-timer.png" alt="Zifferblatt mit einem orangen Timer-Bogen am Rand und oben einer Kapsel mit Timer-Symbol und 9:58 Restzeit (deutsche Oberfläche)" width="300">
</p>
<p align="center"><sub>Ein Timer mit 9:58 Restzeit (Bogen am Rand, Zeit oben). Ein Wecker steht unten, zum Beispiel 06:30 · WECKER.</sub></p>

- Es gibt immer **einen Timer und einen Wecker**. Ein neuer Timer ersetzt den alten, und genauso ist es beim Wecker. Ein Wecker, der sich wiederholt, zeigt seine Tage, zum Beispiel **06:30 · MO–FR**.
- Beide funktionieren auch, wenn die Uhr gerade nicht zu sehen ist, zum Beispiel während eines Gesprächs. Der Alarmdienst von Android weckt den Spot. Sie überstehen einen Neustart des Spot, ein App-Update und das Umstellen der Uhrzeit.
- Läuft ein Timer oder Wecker ab, kommt die Klingel-Ansicht nach vorn: **TIMER** mit seiner Länge oder **WECKER**, ein großer oranger Button **Stopp** zwischen pulsierenden Ringen und bei Weckern **Schlummern · 9 Min** ([Kapitel 7](07-clock.md#timer-und-wecker-auf-dem-zifferblatt)). Musik pausiert und spielt danach weiter. Der Weckton beginnt leise und wird lauter, und er wird leiser, während der Spot auf einen Befehl hört. Ein Wecker klingelt höchstens 10 Minuten, ein Timer höchstens 3 Minuten.

**Einen klingelnden Timer oder Wecker stoppen:**

- **Tippe auf Stopp** (oder irgendwo außerhalb von Schlummern), oder
- sag das Wake-Word und **„stopp“** (deutsch) bzw. **„stop“** (englisch), zum Beispiel „Alexa … stopp“ (im Modus `assistant`: „Hey Claude … stopp“). Die Uhr zeigt dazu einen Hinweis, zum Beispiel `Sag: „Alexa, stopp“`, oder
- drück die **mittlere Taste** (nach `./install.sh button`).

„Schlummern“ oder „noch fünf Minuten“ lässt ihn stattdessen schlummern (standardmäßig 9 Minuten). „Timer aus“ bzw. „timer off“ bricht einen Timer ab, der noch herunterzählt. Einen, der schon klingelt, bringst du mit „stopp“, der mittleren Taste oder einem Tippen auf den Bildschirm zum Schweigen.

Kapitel 7 erklärt den [Timer-Bogen und die Weckerzeile](07-clock.md#timer-und-wecker-auf-dem-zifferblatt) und die adb-Befehle für Timer und Wecker.

---

## Tipps für gute Erkennung

- **Warte auf den Signalton**, dann sprich. Was du vor dem Signalton sagst, kann abgeschnitten werden.
- **Nimm die Formulierungen aus den Tabellen.** Der Parser versteht viele Varianten, aber keine freien Sätze.
- **Sprich in normaler Lautstärke in Richtung Spot.** Der Spot hält seine eigene Musik an, während er zuhört. Ein lauter Fernseher daneben erschwert die Erkennung trotzdem.
- **Buchstabiere Abkürzungen** (bei Radiosendern).
- **Verhörte Befehlswörter bekommen eine zweite Chance.** Ist die erste Lesart kein Befehl, wertet Spot Voice dieselbe Aufnahme noch einmal aus, mit einer festen Liste von Befehlswörtern (552 deutsche und 324 englische Wörter). Die Aufnahme bleibt dabei nur im Arbeitsspeicher und wird nie gespeichert. Die zweite Lesart zählt nur, wenn sie die erste wiedererkennt, zum Beispiel „Heimat fünf Minuten“ → „Timer fünf Minuten“, „shop“ → „stopp“, „schon an“ → „Ton an“. Namen von Künstlern, Liedern und Sendern kommen nie aus diesem zweiten Durchgang. Das Log zeigt `Grammar pass: '…' -> '…' (accepted: …)`.
- Die Vosk-Modelle sind klein und schnell, aber ihr Wortschatz ist begrenzt. Ungewöhnliche Künstlernamen werden leicht falsch verstanden; [Spotify](#spotify) erklärt die Namenskorrektur. Was der Spot gehört hat, siehst du im Log:

  ```bash
  adb logcat -s HeyClaude
  ```

  ```text
  Command heard: 'timer fünf minuten'
  Voice command 'timer fünf minuten' -> Timer(300s)
  ```

- **Testen ohne Sprechen:** Der Broadcast `COMMAND` führt einen Text so aus, als wäre er gesprochen worden:

  ```bash
  adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer fünf minuten"
  # mit Englisch als Sprache der Sprachbefehle:
  adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "set a timer for five minutes"
  ```

  Der Text wird in der aktuell eingestellten Sprache der Sprachbefehle ausgewertet, und der Befehl läuft wirklich (der Timer oben startet) und wird beantwortet. Das Log zeigt das Ergebnis, zum Beispiel `Test command 'timer fünf minuten' (de) -> Timer(300s)`. Den Test-Timer brichst du mit `--es text "timer aus"` wieder ab. `HEARD` (ebenfalls mit `--es text`) geht dagegen den ganzen Weg, als hätte Vosk den Text nach „Alexa“ gehört: Musik anhalten, Entscheidung, Antwort und Musik weiter.

---

## Was der Installer für dich erledigt

Die Sprachbefehle richtet die Phase `voice` ein (Kapitel 5). Für die Befehle:

1. Lädt er das kleine Vosk-Modell deiner Sprache: `vosk-model-small-de-0.15` oder `vosk-model-small-en-us-0.15`.
2. Prüft er die SHA-256-Prüfsumme, entpackt das Modell und kopiert den Ordner als `vosk-de` oder `vosk-en` auf den Spot (etwa 50 MB). Liegt das Modell schon dort, überspringt er diesen Schritt. `--force` kopiert es neu.
3. Schickt er `SET_LANG`, damit Spot Voice das Modell lädt.

Die gesprochenen Antworten brauchen keinen eigenen Schritt: Die Clips gehören zur App. Spotify installiert die Phase `apps`, wenn du Ja gesagt hast (oder mit `--spotify`). Der Probelauf zeigt die Vosk-Schritte (`…` steht für den Projektordner, den der Installer vollständig ausgibt):

```text
==> Offline-Sprachmodell für Sprachbefehle (Vosk, de)
[..] Lade vosk-model-small-de-0.15.zip ...
+ curl -fL --retry 3 -o downloads/vosk-model-small-de-0.15.zip https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip
+ shasum -a 256 downloads/vosk-model-small-de-0.15.zip
+ unzip -q -o …/downloads/vosk-model-small-de-0.15.zip -d …/downloads
[..] Kopiere das Modell auf den Spot (ca. 50 MB) ...
+ adb shell rm -rf /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-de
+ adb push …/downloads/vosk-model-small-de-0.15 /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-de
[ok] downloads/vosk-model-small-de-0.15/ -> /sdcard/Android/data/ai.pocket.heyclaude/files/vosk-de/
```

---

## Prüfen

1. Starte die Prüfungen:

   ```bash
   ./install.sh verify
   ```

   Die Zeile `Vosk-Sprachmodell auf dem Spot (vosk-de)` (oder `vosk-en`) muss ein ✓ zeigen.
2. In der App Spot Voice zeigt **Erweitert** → **Diagnose** bei **Sprachbefehle (vosk-de)** `vorhanden`.
3. Sag „Alexa“ (im Modus `assistant`: „Hey Claude“), warte auf den Signalton und sag „Timer eine Minute“. Du hörst „Okay, Timer für eine Minute.“, die Karte `Timer · 1:00` erscheint, und am Rand der Uhr läuft ein oranger Bogen. Nach einer Minute klingelt es. Tippe auf Stopp.
4. Ohne Sprechen: Nimm den Broadcast `COMMAND` aus den Tipps oben und lies das Log.

**Auf einem echten Spot getestet** (29.11.2026, mit [`scripts/test-voice.sh`](10-architecture.md#testing-on-the-spot), Spotify 9.2):

- **Textfälle** (sie umgehen Mikrofon und Spracherkennung): Deutsch 90 von 90, Englisch 76 von 76. Die deutschen Timer- und Wecker-Fälle 32 von 32, jede Art gesprochener Antwort 34 von 34.
- **Synthetische Sprache** (die deutschen Fälle, gesprochen von der macOS-Stimme „Anna“, durch das kleine deutsche Vosk-Modell, einmal ohne und einmal mit dem Wake-Word „Alexa“ davor): zusammen 170 von 178. Die restlichen Fehlschläge liegen am kleinen deutschen Vosk-Modell, zum Beispiel „Queen“ → „wen“ und „Ed Sheeran“ → „engagieren“.
- **Spotify** startete Künstler, Alben, Lieder und Playlists in 6–13 s.

---

## Wenn etwas schiefgeht

| Problem | Siehe |
|---|---|
| Kein Signalton nach dem Wake-Word, oder Befehle werden nie erkannt | [Sprachbefehle werden falsch verstanden](09-troubleshooting.md#voice-commands-are-not-recognised) |
| Die Antworten sind zu leise, zu laut oder fehlen | [Gesprochene Antworten zu leise oder stumm](09-troubleshooting.md#spoken-answers-are-too-quiet-or-missing) |
| Ein Sender wird nicht gefunden, oder der falsche spielt | [Radiosender nicht gefunden](09-troubleshooting.md#radio-station-not-found) |
| „spiel …“ tut nichts, oder Spotify startet nicht | [Spotify spielt nicht](09-troubleshooting.md#spotify-does-not-play) |
| Das Wake-Word selbst reagiert nicht | [Wake-Word wird nicht erkannt](09-troubleshooting.md#the-wake-word-does-not-react) |
| Ein anderer Echo im Raum antwortet auch auf „Alexa“ | [Andere Echo-Geräte antworten auch auf „Alexa“](09-troubleshooting.md#other-echo-devices-answer-alexa-too) |

---
[← 5 · Sprachassistent: Claude oder ChatGPT](05-voice-assistant.md) · [Übersicht](../../README.de.md) · [7 · Die Uhr →](07-clock.md)
