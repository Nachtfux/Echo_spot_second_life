<sub>[English](../en/07-clock.md) · **Deutsch**</sub>

# 7 · Die Uhr

> **Ziel:** Alles verstehen, was die runde Uhr anzeigt, und den Ort für das Wetter einstellen. · **Zeit:** etwa 5 Minuten · **Installer:** `./install.sh clock`

**Spot Clock** macht aus dem runden 480 × 480 Pixel großen Bildschirm eine ruhige analoge Uhr mit Wetter, Sonnenzeiten und Datum. Sie ist der **Startbildschirm** und der **Bildschirmschoner** des Spot. Du siehst sie also immer, wenn keine App offen ist. In einem dunklen Raum wechselt sie zur Nachtansicht, sie zeigt das Cover der laufenden Musik und deine Timer und Wecker. Ein Lichtring am Rand und eine Karte unten zeigen, was der Sprachassistent gerade tut.

Auf einem deutschen Spot heißt die App in Android **„Spot-Uhr“**, zum Beispiel in den Einstellungen. Der Installer und diese Anleitung nennen sie Spot Clock.

---

## Das Zifferblatt am Tag

<p align="center">
  <img src="../images/shot-clock-day.png" alt="Zifferblatt von Spot Clock am Tag auf dem runden Display, deutsche Oberfläche: dunkler Grund, oben Aufgang 07:54, links das Wetter mit 1 Grad, Höchstwert 3 und Tiefstwert minus 1 Grad, bedeckt, rechts der Regenring mit 78 Prozent, unten das Datum So 29 Nov, helle Zeiger und ein dünner oranger Sekundenzeiger" width="300">
</p>
<p align="center"><sub>Das Zifferblatt am Tag.</sub></p>

Um die Mitte herum sitzen vier runde Anzeigen:

| Position | Zeigt | Details |
|---|---|---|
| Oben | **Sonne** | Ein Sonnensymbol über der Uhrzeit des nächsten Sonnenereignisses: vor Sonnenaufgang **AUFGANG** mit der heutigen Uhrzeit, tagsüber **UNTERGANG**, nach Sonnenuntergang der **AUFGANG** von morgen. Ohne Wetterdaten steht dort **SONNE**. |
| Links | **Wetter jetzt** | Die aktuelle Temperatur, darunter die Höchst- und Tiefstwerte von heute (`↑3°  ↓−1°`, mit echtem Minuszeichen) und eine kurze Beschreibung: KLAR, HEITER, WOLKIG, BEDECKT, NEBEL, NIESELREGEN, REGEN, SCHNEE, SCHAUER, SCHNEESCHAUER, GEWITTER. |
| Rechts | **Regen** | Die höchste Regenwahrscheinlichkeit von heute, als Zahl und als heller Ring, der sich füllt (0 % = kein Ring, 100 % = voller Kreis). |
| Unten | **Datum** | Wochentag (kurz), Tag und Monat. |

Die Zeiger: helle, schlanke Stunden- und Minutenzeiger, ein dünner oranger **Sekundenzeiger**, der einmal pro Sekunde springt, und ein heller Ring in der Mitte. Orange erscheint nur, wo der Spot gerade etwas tut (Sekundenzeiger, Lichtring, laufender Timer, Klingeln), Rot nur bei Fehlern. Uhrzeiten stehen immer im 24-Stunden-Format da.

Ohne Wetterdaten zeigen die Anzeigen `—`. Die Wetterzeile lautet dann **ORT FEHLT** (noch kein Wetter-Ort gesetzt) oder **LÄDT …** (wartet auf die erste Antwort). Siehe [Der Wetter-Ort](#der-wetter-ort).

---

## Der Lichtring: was der Assistent gerade tut

Was Spot Voice (Kapitel 5 und 6) gerade tut, zeigt ein Lichtring am Rand der Uhr. Er leuchtet nach innen, auf jeder Ansicht, in der Nachtansicht gedämpft. Solange nichts passiert, ist er aus.

| Lichtring | Bedeutung |
|---|---|
| **Orange, atmet langsam** | Spot Voice hört nach dem Befehlswort (oder dem Wake-Word) auf deinen Befehl. Dazu erscheint die Karte „Ich höre zu“. |
| **Ein oranges Lichtsegment kreist** | Spot Voice hat etwas gehört und arbeitet daran. |
| **Das Segment läuft ein Stück und verblasst** | Erledigt: Die Antwort steht auf der Karte (auch bei Musik und Infos). Bei der Lautstärke bleibt der Ring aus; dort zeigt die Skala die Stufe. |
| **Pulsiert einmal rot** | Nicht verstanden oder ein Fehler; die Karte sagt, was. Auch, wenn ein Tippen auf die Musik-Buttons keinen Player erreicht. |
| **Pulsiert langsam orange** | Ein Gespräch mit Claude (oder ChatGPT) läuft. |
| **Aus** | Nichts zu tun. Ob Spot Voice zuhört, zeigt die App Spot Voice ([Kapitel 5](05-voice-assistant.md#die-app-spot-voice)). |

Bilder dazu stehen in [Kapitel 5](05-voice-assistant.md#die-uhr-zeigt-was-passiert).

---

## Die Infokarte: was Spot Voice gehört hat

Nach dem Befehlswort und nach einem Sprachbefehl (Kapitel 6) legt sich für ein paar Sekunden (standardmäßig 3,5 Sekunden) eine Karte über das abgedunkelte Zifferblatt. Sie blendet weich ein und aus, und eine neue Karte ersetzt die alte sofort.

- **Während Spot Voice zuhört:** die Karte **Ich höre zu** mit drei atmenden Punkten.
- **Danach:** unten eine Infokarte mit einem Symbol. Die erste Zeile sagt, was der Spot getan hat, zum Beispiel `Timer · 10:00`. Die zweite Zeile zeigt in Anführungszeichen, was er gehört hat, zum Beispiel „Timer auf zehn Minuten“.
- **Nicht verstanden oder Fehler:** dieselbe Karte mit rotem Rand und rotem Symbol, zum Beispiel `Nicht verstanden`, `Sender nicht gefunden` oder `Kein Internet`.
- **Lautstärke:** statt der Karte eine runde Skala mit Lautsprechersymbol und der Stufe, zum Beispiel **6 VON 10**. Ein heller Bogen zeigt die Stufe.

<p align="center">
  <img src="../images/shot-volume.png" alt="Lautstärke-Anzeige über dem abgedunkelten Zifferblatt, deutsche Oberfläche: eine runde Scheibe mit Lautsprechersymbol, der Zahl 6 und VON 10, dazu ein heller Bogen für die Stufe" width="300">
</p>
<p align="center"><sub>Die Lautstärke-Anzeige: Stufe 6 von 10.</sub></p>

In der Nachtansicht sind Karte und Lichtring gedämpft. Über der Klingel-Ansicht erscheint nie eine Karte. Der Text der Karte landet nie im Log.

---

## Nachtansicht und Helligkeit

Der Spot hat einen **Lichtsensor**. Spot Clock liest ihn aus und stellt die Bildschirmhelligkeit in vier Stufen ein:

| Raumlicht | Ansicht | Bildschirmhelligkeit |
|---|---|---|
| Dunkel (unter etwa 4 Lux: ein dunkles Schlafzimmer) | **Nachtansicht** | 5 % |
| Gedämpft (etwa 4–30 Lux) | Tagesansicht | 25 % |
| Normal (etwa 30–250 Lux) | Tagesansicht | 60 % |
| Hell (über etwa 250 Lux) | Tagesansicht | deine Helligkeitseinstellung in Android |

Damit nichts flackert, wechselt die Stufe erst, wenn das Licht deutlich über eine Grenze hinausgeht (um etwa 40 %) und 4 Sekunden so bleibt. Eine Hand, die am Sensor vorbeistreicht, ändert nichts.

<p align="center">
  <img src="../images/shot-night.png" alt="Nachtansicht von Spot Clock auf schwarzem Grund: orange Stundenpunkte und orange Zeiger, oben die Temperatur 1 Grad, kein Sekundenzeiger" width="300">
</p>
<p align="center"><sub>Die Nachtansicht.</sub></p>

Die **Nachtansicht** ist für ein dunkles Schlafzimmer gemacht: alles in Orange auf Schwarz. Du siehst Stundenpunkte und Zeiger, oben die aktuelle Temperatur und unten den nächsten Wecker (`Wecker 06:30`, `Schlummern bis 07:09` oder `Wecker 06:30 verpasst`). Es gibt keinen Sekundenzeiger, und die Ansicht aktualisiert sich nur einmal pro Minute. Ein **Tippen** zeigt die Uhrzeit 3 Sekunden lang groß in Ziffern. Die helle App-Liste öffnet sich nachts nicht.

Meldet ein Spot keinen Lichtsensor, zeigt die Uhr stattdessen von 22:00 bis 07:00 die Nachtansicht. Ein klingelnder Timer oder Wecker nutzt immer die helle Klingel-Ansicht mit deiner normalen Android-Helligkeit, damit du ihn auch siehst.

---

## Musik-Anzeige

Läuft auf dem Spot Musik, wechselt die Uhr zur **Musik-Anzeige** (der Installer nennt sie „Läuft gerade“). Das klappt mit jeder App, die die üblichen Mediensteuerungen anbietet: mit Spotify und mit dem Internetradio von Spot Voice (Kapitel 6).

<p align="center">
  <img src="../images/shot-music.png" alt="Musik-Anzeige von Spot Clock: das Cover als Kreis, oben die Uhrzeit 21:54 und ein heller Fortschrittsbogen am Rand, in der Mitte die Buttons vorheriger Titel, Pause und nächster Titel, unten der Beispieltitel und darunter Interpret und App in Großbuchstaben" width="300">
</p>
<p align="center"><sub>Die Musik-Anzeige mit den drei Buttons nach einem Tippen.</sub></p>

- Das **Cover** (oder das Senderlogo) füllt den Kreis, nach unten dunkler, damit die Schrift lesbar bleibt.
- Oben steht die aktuelle Uhrzeit (läuft ein Timer, seine Restzeit), unten der **Titel** und darunter **Interpret · App** in Großbuchstaben.
- Ein heller **Fortschrittsbogen** läuft am Rand entlang, bei Titeln mit bekannter Länge. Liveradio hat keine Länge, also gibt es dort keinen Fortschritt.
- **Pausiert:** Das Cover wird dunkler, in der Mitte erscheint ein Abspielsymbol, und unter dem Interpreten steht **Pausiert**. 20 Sekunden nach einer Pause kehrt die Uhr zur normalen Ansicht zurück.
- **Bedienung per Tippen:** Ein Tippen zeigt 4 Sekunden lang drei Buttons: **vorheriger Titel**, **Pause/Weiter** und **nächster Titel**. Tipp dann auf einen davon; ein Tippen daneben blendet sie wieder aus. Ein Wischen zählt nicht als Tippen. Ein Tippen auf die Uhrzeit oben öffnet die App-Liste.
- Erreicht ein Tippen keinen Player, pulsiert der Lichtring rot, und die Karte **Musik reagiert nicht** erscheint.

Diese Ansicht braucht **Benachrichtigungszugriff** für Spot Clock. Android lässt eine App nur über den Benachrichtigungszugriff die Mediensitzungen anderer Apps sehen (Titel, Interpret, Cover, Position). Technisch könnte der Benachrichtigungszugriff alle Benachrichtigungen lesen. Spot Clock ignoriert sie und liest nur die Mediensitzung. Der Code ist offen: `apps/clock/src/ai/pocket/spotclock/NowPlayingService.java`. Der Installer fragt, bevor er den Zugriff erlaubt ([Was der Installer für dich erledigt](#was-der-installer-für-dich-erledigt)). Ohne ihn funktioniert die Uhr ganz normal, nur die Musik-Anzeige bleibt aus.

---

## Timer und Wecker auf dem Zifferblatt

Timer und Wecker stellst du per Stimme (Kapitel 6). Sie wohnen in Spot Clock.

<p align="center">
  <img src="../images/shot-timer.png" alt="Zifferblatt mit einem orangen Timer-Bogen am Rand und oben einer Kapsel mit Timer-Symbol und 9:58 Restzeit (deutsche Oberfläche)" width="300">
</p>
<p align="center"><sub>Ein Timer mit 9:58 Restzeit.</sub></p>

- **Timer:** ein oranger **Bogen am Rand**, der mit der Zeit schrumpft, und oben eine Kapsel mit Timer-Symbol und der **Restzeit** (`9:58`, bei längeren Timern `1:05:00`).
- **Wecker:** unten eine Kapsel mit Wecker-Symbol, **22:17 · WECKER**. Ein Wecker, der sich wiederholt, zeigt stattdessen seine Tage: **06:30 · MO–FR**, **06:30 · MO, MI, FR** oder **08:00 · TÄGLICH**.
- **Schlummern:** **07:09 · SCHLUMMERN** steht unten, solange ein Wecker oder Timer schlummert.
- **Verpasster Wecker:** Ein Wecker, der nicht klingeln konnte, weil der Spot aus war, oder der 10 Minuten geklingelt hat, ohne dass ihn jemand gestoppt hat, zeigt 6 Stunden lang **06:30 · VERPASST**.

Läuft einer ab, holt Spot Clock die Klingel-Ansicht nach vorn:

<p align="center">
  <img src="../images/shot-ringing.png" alt="Klingelnder Timer, deutsche Oberfläche: oben TIMER · 3 SEK und 0:00, in der Mitte ein großer oranger Button Stopp zwischen pulsierenden Ringen, darunter Sag „Alexa, stopp“ und oder drück die mittlere Taste" width="300">
  <img src="../images/shot-alarm.png" alt="Klingelnder Wecker, deutsche Oberfläche: oben WECKER und 20:30, darunter Guten Abend · 1° bedeckt, ein großer oranger Button Stopp, darunter der Button Schlummern · 9 Min und der Hinweis „Alexa, stopp“ · „Alexa, schlummern“" width="300">
</p>
<p align="center"><sub>Links ein klingelnder Timer, rechts ein klingelnder Wecker.</sub></p>

- **Timer:** oben **TIMER** mit seiner Länge (`TIMER · 3 SEK`, `TIMER · 1 MIN 30 SEK`, `TIMER · 10 MIN`) und `0:00`, in der Mitte ein großer oranger Button **Stopp** zwischen pulsierenden Ringen. Darunter steht `Sag „Alexa, stopp“` mit dem Befehlswort von Spot Voice (im Modus `hey_jarvis` „Hey Jarvis“) und `oder drück die mittlere Taste`. Ohne Befehlswort steht dort `Tipp auf Stopp`.
- **Wecker:** oben **WECKER** (bei einem Wecker mit Tagen zum Beispiel `WECKER · MO–FR`), die Uhrzeit und ein Gruß mit dem Wetter (`Guten Morgen · 3° wolkig`), dann der Button **Stopp** und darunter **Schlummern · 9 Min**. Ganz unten steht `„Alexa, stopp“ · „Alexa, schlummern“`, ohne Befehlswort `Die mittlere Taste stoppt auch`.
- Der Standard-Alarmton des Spot spielt in Schleife. Er beginnt mit einem Viertel der Lautstärke und wird innerhalb von 30 Sekunden lauter. Musik, die lief, pausiert und spielt danach weiter. Während Spot Voice auf einen Befehl hört, wird der Ton höchstens 15 Sekunden lang leiser, damit dein „stopp“ verstanden wird.
- Ein Wecker klingelt höchstens **10 Minuten** (danach gilt er als verpasst), ein Timer höchstens **3 Minuten**.
- In der Benachrichtigungsleiste steht „Timer abgelaufen“ bzw. „Wecker“, mit den Buttons Stopp (und Schlummern) und dem Hinweis `Tipp auf die Uhr oder sag „Alexa, stopp“`. Solange die Klingel-Ansicht vorn ist, schiebt sich die Benachrichtigung nicht darüber. Ist gerade eine andere App offen, holt sie die Klingel-Ansicht nach vorn.

**So stoppst du es:** Tippe auf Stopp (oder irgendwo außerhalb von Schlummern; in der ersten Sekunde zählt ein Tippen daneben nicht, damit nichts aus Versehen stoppt), sag das Wake-Word und „stopp“ (auf Englisch „stop“), oder drück die mittlere Taste (nach `./install.sh button`). Zum Schlummern: Tippe auf Schlummern, oder sag „schlummern“ oder „noch fünf Minuten“ (ein klingelnder Timer hat keinen Button Schlummern; lass ihn per Stimme schlummern).

Es gibt immer einen Timer und einen Wecker. Beide laufen weiter, auch wenn die Uhr gerade nicht zu sehen ist, und sie überstehen einen Neustart des Spot, ein App-Update und das Umstellen von Uhrzeit oder Zeitzone.

---

## Die App-Liste

<p align="center">
  <img src="../images/shot-apps.png" alt="App-Liste von Spot Clock auf dem runden Display, deutsche Oberfläche: oben Claude und Spotify, darunter Spot Voice, ChatGPT und Aurora Store, dann Einstellungen, AudioFX und Browser, eine halb ausgeblendete Reihe weiterer Apps und unten der Button Zur Uhr" width="300">
</p>
<p align="center"><sub>Die App-Liste mit dem Button „Zur Uhr“.</sub></p>

Der Spot hat keine eigene App-Übersicht. Spot Clock bringt eine im selben Look mit:

1. **Tippe auf die Uhr.** Die App-Liste öffnet sich, so hell wie die Uhr gerade ist (nie heller).
2. Die wichtigsten Apps stehen vorn: **Claude, Spotify, Spot Voice, ChatGPT, Aurora Store, Einstellungen** (jeweils nur, wenn installiert), oben zwei, darunter drei pro Reihe. Alle anderen Apps folgen alphabetisch. Wisch nach oben für mehr. Zum Rand hin werden die Reihen kleiner und blenden aus, damit sie in den Kreis passen.
3. **Tippe auf eine App**, um sie zu öffnen. Verlässt du sie (Startbildschirm), bist du wieder bei der Uhr.
4. **„Zur Uhr“** unten führt zurück zur Uhr.

Was ein Tippen auf die Uhr bewirkt:

| Situation | Ein Tippen … |
|---|---|
| Die Uhr ist der Startbildschirm (der Normalfall) | öffnet die App-Liste |
| Ein Timer oder Wecker klingelt | stoppt ihn (außer ein Tippen auf Schlummern; in der ersten Sekunde nur der Button Stopp) |
| Die Musik-Anzeige ist zu sehen | zeigt die drei Buttons; dann vorheriger Titel, Pause oder Weiter, nächster Titel. Ein Tippen auf die Uhrzeit oben öffnet die App-Liste. |
| Die Nachtansicht ist zu sehen | zeigt 3 Sekunden lang die Uhrzeit groß |
| Du hast Spot Clock als normale App aus der App-Liste geöffnet | schließt sie |

---

## Startbildschirm und Bildschirmschoner

Der Installer macht Spot Clock zu beidem:

- **Startbildschirm.** Nach einem Gespräch, nach dem Drücken auf „Startbildschirm“ und nach einem Neustart landest du bei der Uhr. Der Bildschirm bleibt an, solange die Uhr vorn ist. Als Startbildschirm tut „Zurück“ nichts, denn dahinter gibt es nichts mehr. Beim ersten Start als Startbildschirm setzt sie außerdem ein schlichtes dunkles Hintergrundbild (zu sehen hinter dem Sperrbildschirm), damit alles zusammenpasst.
- **Bildschirmschoner.** Ist der Spot untätig, zeigt der Bildschirmschoner von Android dasselbe Zifferblatt, mit derselben automatischen Helligkeit. Stopp, Schlummern, die Buttons der Musik-Anzeige und die große Uhrzeit der Nachtansicht klappen dort auch; jedes andere Tippen beendet den Bildschirmschoner.

---

## Animationen und Screenreader

- Ist in Android **„Animationen entfernen“** eingeschaltet (Einstellungen > Bedienungshilfen), stehen die Bewegungen still: Der Lichtring atmet, kreist und pulsiert nicht, sondern leuchtet ruhig, die drei Punkte von „Ich höre zu“ bleiben stehen, und die Klingel-Ansicht zeigt einen ruhigen Ring statt der Pulse.
- Mit **TalkBack** liest die Uhr die Uhrzeit vor („Es ist 21:17“), beim Klingeln „Es klingelt – doppeltippen zum Stoppen“. Ein Doppeltippen stoppt dann das Klingeln.

---

## Der Wetter-Ort

Wetter und Sonnenzeiten kommen von [Open-Meteo](https://open-meteo.com/), einem freien Wetterdienst ohne Konto und ohne API-Schlüssel. Die Uhr fragt höchstens alle 15 Minuten neue Daten ab, solange ein Zifferblatt zu sehen ist, und wenn du Spot Voice nach dem Wetter fragst („wie wird das Wetter morgen“, Kapitel 6). Sie behält die letzte Antwort, damit sie direkt nach einem Neustart Daten hat. Die Anfrage enthält nur die Koordinaten deines Wetter-Orts.

Es gibt **keinen voreingestellten Ort**. Bis du einen setzt, zeigt die Uhr kein Wetter.

### Mit dem Installer setzen oder ändern

1. Starte die Phase `clock` mit deinem Ort:

   ```bash
   ./install.sh clock --place "Berlin"
   ```

2. Der Installer sucht den Namen bei Open-Meteo. Gibt es mehrere Orte mit diesem Namen, listet er sie auf:

   ```text
   [..] Suche "Berlin" (Open-Meteo) ...
   Es gibt mehrere Orte namens "Berlin":
       1) Berlin, Berlin, Stadt, Land Berlin, Deutschland
       2) Berlin, City of Berlin, Coös County, New Hampshire, Vereinigte Staaten
       3) Berlin, Borough of Berlin, Camden County, New Jersey, Vereinigte Staaten
      ...
   ?? Welcher? Nummer 1-10 (0 = keiner davon) [1]:
   ```

3. Tippe die Nummer deines Orts ein und drück Enter.
4. Bestätige Ort und Koordinaten mit `J`, zum Beispiel bei `?? Wetter-Ort: Berlin, Berlin, Stadt, Land Berlin, Deutschland (52.5244, 13.4105). Richtig? [J/n]`.
5. Der Installer schickt den Ort an die Uhr auf dem Spot. Das Wetter erscheint ein paar Sekunden später.

**Tipps für den Namen:**

- Nimm den **Ortsnamen, keine Postleitzahl**. Open-Meteo findet Orte über den Namen. Tippst du Ziffern ein, sagt der Installer: `Open-Meteo findet Orte über den Namen, nicht über die Postleitzahl. Bitte den Ortsnamen eingeben, z. B. "Neustadt, Holstein".`
- Hänge nach einem Komma die Region an, um die Liste einzugrenzen: `"<Ort>, <Region>"`, zum Beispiel `--place "Neustadt, Holstein"` oder `--place "Hamburg, Deutschland"`. Der Teil nach dem Komma wird mit Bundesland, Kreis und Land abgeglichen.
- Passt nichts, antworte `0`. Dann lässt dich der Installer einen anderen Namen probieren (bis zu 5 Versuche). Eine leere Antwort heißt: kein Wetter. Die Uhr läuft dann einfach ohne.

### Von Hand setzen

Kennst du die Koordinaten (Breite und Länge als Dezimalzahlen mit Punkt), schick sie direkt:

```bash
adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
```

Sowohl `lat` als auch `lon` sind nötig. `place` ist optional und wird nur zur Info gespeichert. Ein neuer Ort löscht das zwischengespeicherte Wetter.

Um den Ort ganz zu vergessen, lösch die Daten der App. Dabei verschwinden auch ein gestellter Timer und Wecker:

```bash
adb shell pm clear ai.pocket.spotclock
```

---

## Sprachen

Spot Clock spricht **Deutsch** oder **Englisch**. Sie folgt der Systemsprache des Spot, die der Installer mit `--lang` während `setup` einstellt (Kapitel 4). Beschriftungen, Wetterbeschreibungen und die Namen von Wochentagen und Monaten wechseln mit:

| Englisch | Deutsch |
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
| Spot Clock (Name der App) | Spot-Uhr |

Uhrzeiten stehen in beiden Sprachen immer im 24-Stunden-Format da. Die Screenshots in dieser Anleitung zeigen die deutsche Oberfläche.

---

## Broadcasts, die die Uhr versteht

Für Tests und Automatisierung von deinem Computer aus. Zeigt `adb devices` nichts an, verbinde dich zuerst mit `adb connect 192.168.x.y:5555` (Adresse aus `./install.sh status`). Listet es mehr als ein Gerät, schreib `-s 192.168.x.y:5555` direkt hinter `adb`.

| Aktion | Befehl | Wirkung |
|---|---|---|
| Timer stellen | `adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600` | Startet einen 10-Minuten-Timer und ersetzt einen laufenden. `seconds` muss ein **long** sein (`--el`); `0` bricht ab. |
| Timer abbrechen | `adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 0` | Bricht den Countdown ab. |
| Wecker stellen | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30` | Wecker beim nächsten 06:30, heute oder morgen. |
| Wiederholten Wecker stellen | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour 6 --ei minute 30 --ei repeat 31` | `repeat` = die Tage als Bitmaske: Montag 1, Dienstag 2, Mittwoch 4, Donnerstag 8, Freitag 16, Samstag 32, Sonntag 64, zusammengezählt. `31` = montags bis freitags, `96` = Wochenende, `127` = jeden Tag, `0` = einmal. |
| Wecker abbrechen | `adb shell am broadcast -a ai.pocket.spotclock.ALARM -p ai.pocket.spotclock --ei hour -1` | Bricht den Wecker ab. |
| Klingeln stoppen | `adb shell am broadcast -a ai.pocket.spotclock.STOP_RINGING -p ai.pocket.spotclock` | Bringt einen klingelnden Timer oder Wecker zum Schweigen. |
| Schlummern | `adb shell am broadcast -a ai.pocket.spotclock.SNOOZE -p ai.pocket.spotclock --ei minutes 5` | Lässt schlummern, was gerade klingelt (Standard 9 Minuten). |
| Zustand des Assistenten anzeigen | `adb shell am broadcast -a ai.pocket.heyclaude.STATE -p ai.pocket.spotclock --es state active --es wake Alexa` | `state` = `off`, `listening` oder `active`. Normalerweise schickt Spot Voice das selbst. `active` lässt den Lichtring langsam pulsieren (wie während eines Gesprächs). `wake` ist das Befehlswort im Hinweis beim Klingeln (leer = „Tipp auf Stopp“). |
| Nachtansicht testen | `adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux 0` | Tut so, als wäre der Raum dunkel (0 Lux), und zeigt sofort die Nachtansicht. `--ef lux -1` gibt den Lichtsensor zurück (ein Neustart der App auch). Wirkt nur aus `adb shell` und nur auf einem Spot mit Lichtsensor. |
| Wetter-Ort setzen | `adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin` | Siehe [Von Hand setzen](#von-hand-setzen). |

> [!IMPORTANT]
> Häng immer `-p ai.pocket.spotclock` an. Ohne das stellt Android diese Broadcasts der App nicht zu. Achte auch auf den Typ: `--ei seconds 600` (ein int statt eines long) wird als „kein Wert“ gelesen und **bricht den Timer ab**.

Die Broadcasts für Timer und Wecker wirken nur aus `adb shell` (sie brauchen die Berechtigung `android.permission.DUMP`, die adb hat und andere Apps nicht) und von Spot Voice (über die gemeinsame Berechtigung `ai.pocket.permission.SPOT`).

**Die Uhr-API.** Spot Voice spricht mit der Uhr über einen kleinen Content Provider, `content://ai.pocket.spotclock.api`. Du kannst ihn auch über adb aufrufen, zum Beispiel um den Zustand zu lesen (Timer, Wecker, Klingeln, Wetter, laufende Musik) oder einen Timer zu stellen:

```bash
adb shell content call --uri content://ai.pocket.spotclock.api --method state
adb shell content call --uri content://ai.pocket.spotclock.api --method timer_set --arg 600
adb shell content call --uri content://ai.pocket.spotclock.api --method alarm_set --arg 06:30,31
adb shell content call --uri content://ai.pocket.spotclock.api --method overlay --arg "Hallo" --extra kind:s:INFO
```

Der Text einer Karte (`overlay`) hat bis zu zwei Zeilen, getrennt durch einen Zeilenumbruch, und die erste Zeile darf mit einem Symbol beginnen, zum Beispiel `:timer: Timer · 10:00`. Emoji zeigt die Uhr nicht. Alle Methoden, Felder und Symbole stehen in [apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider) (englisch).

Die Uhr schreibt ins Log unter `adb logcat -s SpotClock`.

---

## Was der Installer für dich erledigt

Die Phase `clock`:

1. Lädt `spot-clock.apk` aus dem neuesten GitHub-Release, prüft die SHA-256-Prüfsumme und installiert die App. Mit `--from-source` baut er sie stattdessen selbst.
2. Erlaubt den Benachrichtigungszugriff für die Musik-Anzeige, **nachdem er mit `[j/N]` gefragt hat**. Antwortest du Nein, öffnet er stattdessen die Einstellungen auf dem Spot. Tippe auf **„Spot-Uhr“** (der Installer schreibt „Spot Clock“), schalte **„Benachrichtigungszugriff erlauben“** ein und bestätige mit **„Zulassen“**. Der Installer wartet bis zu 5 Minuten auf das Einschalten.
3. Macht Spot Clock zum Startbildschirm und zum Bildschirmschoner.
4. Sucht deinen Wetter-Ort bei Open-Meteo, lässt dich auswählen und bestätigen und speichert ihn in `.state/config.env`.
5. Startet die Uhr mit den Koordinaten.

`./install.sh --dry-run clock` zeigt die Befehle:

```text
==> Startbildschirm und Bildschirmschoner
+ adb shell cmd package set-home-activity ai.pocket.spotclock/.ClockActivity
+ adb shell settings put secure screensaver_components ai.pocket.spotclock/ai.pocket.spotclock.ClockDream
+ adb shell settings put secure screensaver_enabled 1
+ adb shell settings put secure screensaver_activate_on_sleep 1
+ adb shell settings put secure screensaver_activate_on_dock 1
[ok] Spot Clock ist Startbildschirm und Bildschirmschoner
     Auf dem Spot: Tippen auf die Uhr öffnet die App-Liste; "Zur Uhr" führt zurück.
```

---

## Prüfen

1. Starte die Prüfungen:

   ```bash
   ./install.sh verify
   ```

   Diese Zeilen müssen ein ✓ zeigen: `Spot Clock installiert`, `Spot Clock ist Startbildschirm`, `Spot Clock ist Bildschirmschoner`. `Benachrichtigungszugriff für Spot Clock` brauchst du nur für die Musik-Anzeige.
2. Drück auf dem Spot auf „Startbildschirm“: Die Uhr erscheint.
3. Die Wetteranzeige zeigt eine Temperatur und eine Beschreibung, nicht `—` und ORT FEHLT. Direkt nach dem Setzen des Orts wartest du ein paar Sekunden.
4. Sag dein Befehlswort („Alexa“, im Modus `assistant` „Hey Claude“): Der Lichtring am Rand atmet orange, und die Karte „Ich höre zu“ erscheint.
5. Tippe auf die Uhr: Die App-Liste öffnet sich. Tippe auf „Zur Uhr“.
6. Spiel Musik ab: Die Musik-Anzeige erscheint mit Cover und Titel. Ein Tippen zeigt die drei Buttons.
7. Optional die Nachtansicht, ohne den Raum abzudunkeln: `adb shell am broadcast -a ai.pocket.spotclock.DEBUG_LUX -p ai.pocket.spotclock --ef lux 0`, danach `--ef lux -1`.

---

## Wenn etwas schiefgeht

| Problem | Siehe |
|---|---|
| Das Wetter zeigt `—` / ORT FEHLT | [Wetter fehlt](09-troubleshooting.md#no-weather-on-the-clock) |
| `Konnte das App-Release nicht von GitHub laden` | [Das App-Release lässt sich nicht laden](09-troubleshooting.md#the-app-release-cannot-be-downloaded) |
| Kein Cover und kein Titel, während Musik läuft | [Musik-Anzeige erscheint nicht](09-troubleshooting.md#the-now-playing-face-does-not-appear) |
| „Startbildschirm“ zeigt einen anderen Launcher, oder die Uhr kommt nicht zurück | [Uhr ist nicht der Startbildschirm](09-troubleshooting.md#the-clock-is-not-the-home-screen) |
| Auf das Wake-Word erscheint kein Lichtring | [Wake-Word wird nicht erkannt](09-troubleshooting.md#the-wake-word-does-not-react) |

---
[← 6 · Sprachbefehle](06-voice-commands.md) · [Übersicht](../../README.de.md) · [8 · Eigenes Wake-Word trainieren →](08-wakeword-training.md)
