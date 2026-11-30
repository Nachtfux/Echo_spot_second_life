<sub>[English](README.md) · **Deutsch**</sub>

<p align="center">
  <img src="docs/images/hero.de.svg" alt="Echo Spot mit dem Zifferblatt von Spot Clock, daneben der Titel Echo Spot Second Life" width="900">
</p>

# Echo Spot Second Life

Echo Spot Second Life macht aus einem Amazon Echo Spot der **ersten Generation (2017/2018)** ein offenes Gerät.
Statt Fire OS läuft darauf LineageOS 18.1 (Android 11). Du sagst ein Wake-Word, und der Spot öffnet den
**Sprachmodus von Claude oder ChatGPT**. Danach sprichst du einfach los, ohne etwas anzufassen. Kurze
**Offline-Sprachbefehle** steuern Musik, Internetradio, Timer und Wecker und sagen dir Uhrzeit und Wetter, mit kurzen
gesprochenen Antworten wie bei einem smarten Lautsprecher. Wenn niemand spricht, zeigt der Spot eine ruhige **runde Uhr**. Ein einziges Skript, `./install.sh`, führt dich durch alle Schritte: vom Entsperren des
Bootloaders bis zur abschließenden Prüfung. Du brauchst einen freien Nachmittag, ein USB-Datenkabel und einen Mac
oder Linux-Rechner.

<p align="center">
  <b><a href="#schnellstart">Schnellstart</a></b> · <a href="#was-du-brauchst">Was du brauchst</a> · <a href="#die-anleitung">Die Anleitung</a> · <a href="#stand-was-getestet-wurde">Was getestet wurde</a> · <a href="docs/de/09-troubleshooting.md">Fehlerbehebung</a>
</p>

## Was du bekommst

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/shot-clock-day.png" alt="Rundes Zifferblatt mit Sonnenaufgang, Wetter, Regenwahrscheinlichkeit und Datum (deutsche Oberfläche)" width="240"><br>
      <sub><b>Uhr</b>: Sonnenauf- oder -untergang, Wetter, Regenwahrscheinlichkeit, Datum</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/shot-timer.png" alt="Zifferblatt mit orangem Timer-Bogen am Rand und oben einer Kapsel mit noch 9:58 Restzeit (deutsche Oberfläche)" width="240"><br>
      <sub><b>Timer und Wecker</b>: Der Bogen zählt herunter, ein Wecker steht unten</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/shot-apps.png" alt="Runde App-Übersicht mit Claude, Spotify, Spot Voice, ChatGPT, Aurora Store, Einstellungen und weiteren Apps, dazu ein Button zurück zur Uhr (deutsche Oberfläche)" width="240"><br>
      <sub><b>App-Übersicht</b>: Ein Tipp auf die Uhr bringt dich zu deinen Apps</sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="docs/images/shot-voice-app.png" alt="Startseite der App Spot Voice mit dem Status Hört auf „Alexa“ und Claude auf der mittleren Taste, darunter die Zeilen Aktivierungswort, Gesprochene Antworten, Sprache und Assistent (deutsche Oberfläche)" width="240"><br>
      <sub><b>Spot Voice</b>: Status, Aktivierungswort, Sprache, Claude oder ChatGPT</sub>
    </td>
    <td align="center">
      <img src="docs/images/shot-claude-voice.png" alt="Der Sprachmodus von Claude auf dem runden Display des Echo Spot; der Gesprächstext ist unkenntlich gemacht" width="240"><br>
      <sub><b>Claude-Sprachmodus</b>: vom Wake-Word geöffnet (Text unkenntlich gemacht)</sub>
    </td>
    <td align="center">
      <sub>Die Screenshots zeigen die deutsche Oberfläche, so wie mit <code>--lang de</code>.<br>Mit <code>--lang en</code> sind Spot, Uhr und Installer englisch.</sub>
    </td>
  </tr>
</table>

- **Wake-Word, dann freihändiger Sprachmodus.** Sag „Hey Claude“. Der Spot wacht auf, öffnet die Claude-App und
  tippt für dich auf den Button für den Sprachmodus. Dann sprichst du einfach. Mit ChatGPT klappt das genauso (neu,
  siehe [Stand](#stand-was-getestet-wurde)).
- **„Alexa“ für Befehle, die mittlere Taste für Claude.** Optional: `./install.sh button` macht die mittlere Taste
  oben zur Sprechtaste (ein kurzer Druck startet oder beendet ein Gespräch, gedrückt halten schaltet das Display aus).
  Das vortrainierte Wort „Alexa“ startet dann nur Sprachbefehle, eine Fehlauslösung bringt Claude also nie ungefragt
  zum Reden. Für Wohnungen mit anderen Echo-Geräten gibt es „Hey Jarvis“. Siehe
  [Kapitel 5](docs/de/05-voice-assistant.md#alexa-für-befehle-claude-per-taste).
- **Dazwischenreden.** Der Audiotreiber des Spot kann das Echo herausrechnen, LineageOS liefert das nur abgeschaltet
  aus. Der Installer schaltet es ein, dann kannst du dem Assistenten jederzeit ins Wort fallen, wie am Handy. Ohne
  Echounterdrückung schaltet Spot Voice das Mikrofon des Assistenten stumm, solange er spricht, und „Hey Claude“
  unterbricht ihn.
- **Jedes Mal ein neuer Chat, leicht zu beenden.** Jede Sitzung beginnt in einem neuen Chat. Redet 10 Sekunden niemand
  mit dem Assistenten, geht das Gespräch in die Pause (zwei fallende Töne); „Hey Claude“ macht weiter. Sag „Danke Claude“
  oder „Stopp Claude“, warte eine Minute in der Pause oder drück die mittlere Taste oben. Der Spot kehrt zur Uhr
  zurück und hört wieder zu.
- **Offline-Sprachbefehle auf Deutsch oder Englisch, mit gesprochenen Antworten.** Sag „Alexa“ (oder das Wake-Word)
  und dann einen kurzen Befehl: „Stell einen Timer auf fünf Minuten“, „Weck mich werktags um halb sieben“, „Spiel
  Radio SWR3“, „Spiel das Album Thriller von Michael Jackson“, „Wie wird das Wetter morgen“, „Lautstärke fünf“,
  „Nächstes Lied“. Die Sprache wird auf dem Spot selbst erkannt (Vosk), und der Spot antwortet mit kurzen
  aufgenommenen Sätzen („Okay, Timer für fünf Minuten.“); nichts davon wird in der Cloud erzeugt. Nur die Radiosuche,
  Spotify und das Wetter brauchen das Internet.
- **Eine Uhr für das runde Display.** Wetter und Regenwahrscheinlichkeit (Open-Meteo, ohne Konto), Sonnenauf- und
  -untergang und Datum, ein Lichtring und eine Karte, die zeigen, was der Assistent gehört und getan hat, der laufende
  Titel mit Cover und Bedienung per Tippen, Timer, wiederholte Wecker und Schlummern. Ein gedimmtes
  Nachtzifferblatt und die Displayhelligkeit richten sich nach dem Licht im Raum (Lichtsensor). Die Uhr ist
  Startbildschirm und Bildschirmschoner zugleich.
- **Ein Installationsskript.** `./install.sh` prüft deinen Computer, entsperrt, sichert, flasht und richtet den Spot
  ein. Für jeden Handgriff zeigt es eine nummerierte Anleitung, prüft jeden Download per SHA-256, hat einen
  Probelauf und macht dort weiter, wo es aufgehört hat.

## Was du brauchst

| Du brauchst | Wofür |
|---|---|
| **Einen Amazon Echo Spot der 1. Generation (2017/2018)** | Nur dieses Modell (Codename `rook`) funktioniert. Wie du es vom Modell von 2024 unterscheidest, steht unten. |
| **Sein Original-Netzteil** | Der Spot hängt die ganze Zeit an seinem eigenen Netzteil. Das USB-Kabel ersetzt es nicht. |
| **Ein Micro-USB-Datenkabel** | Es kommt in einen versteckten Anschluss auf der Rückseite. Viele billige Kabel können nur laden. Damit klappt es nicht. |
| **Einen Mac oder Linux-Rechner** | macOS ist getestet. Linux sollte funktionieren, ist aber ungetestet. Windows unterstützt `install.sh` nicht. |
| **WLAN** | Für den Assistenten, das Wetter, das Radio und die App-Downloads. |
| **Ein Konto bei Claude oder ChatGPT** | Für den Assistenten, dessen Sprachmodus du nutzen willst. Ein Spotify-Konto ist optional. |

**Erste oder zweite Generation?** Der Echo Spot der 1. Generation (2017/2018) ist der kugelförmige mit einem ganz
**runden Display und einer Kamera** darüber. Der Echo Spot der 2. Generation (2024) hat ein **halbrundes Display und
keine Kamera**. Das ist ein anderes Gerät, und es funktioniert hier nicht. Der Installer prüft das Modell, bevor er
irgendetwas verändert, und bricht ab, wenn es kein Spot der 1. Generation ist.

Details, Bilder vom versteckten Anschluss und die Vorbereitung des Computers: [1 · Hardware und was du brauchst](docs/de/01-hardware.md).

## Schnellstart

Öffne ein Terminal (auf dem Mac: Programme → Dienstprogramme → Terminal) und tippe diese Zeilen ein. Neu bei `git`,
Homebrew oder `adb`? [Kapitel 1](docs/de/01-hardware.md#dein-computer) zeigt, wie du sie vorher installierst.

```bash
cd ~
git clone https://github.com/Nachtfux/Echo_spot_second_life.git
cd Echo_spot_second_life
./install.sh
```

Beim ersten Start stellt der Installer drei Fragen: die Sprache (`de` oder `en`), den Assistenten (`claude` oder
`chatgpt`) und einen Ort für das Wetter. Tippe einen Ortsnamen wie `Berlin` ein (nur Namen, keine Postleitzahl;
`<Ort>, <Region>` grenzt ein) oder drücke Enter für kein Wetter. Danach arbeitet er zehn Phasen der Reihe
nach ab. Vor jeder fragt er `Phase "unlock" jetzt ausführen? [J/n/skip]`: Enter führt die Phase aus, `n` hört hier auf
und du machst später weiter, `skip` überspringt sie. Mit Strg+C kannst du jederzeit abbrechen, nur nicht während des
Entsperrens. Startest du `./install.sh` noch einmal, überspringt er erledigte Phasen und macht weiter. Drei Phasen
brauchen deine Hände: **unlock** (Datei herunterladen, Tasten drücken), **setup** (auf dem Spot tippen) und
**apps** (installieren und anmelden). Die Phase **voice** fragt, auf welches Wort der Spot hört (`--wake alexa`,
`hey_jarvis`, `assistant` oder `off`). Die Phase **button** ist optional: Sie macht die mittlere Taste zur Sprechtaste
und startet den Spot neu, deshalb fragt sie vorher (Standard Nein). Sagst du Nein, gilt sie nicht als erledigt, und
der nächste `./install.sh`-Lauf bietet sie wieder an.

> [!TIP]
> Erst einmal nur zuschauen? `./install.sh --dry-run --yes` zeigt jeden Befehl an, statt ihn auszuführen.
> Dafür brauchst du kein Gerät, es wird nichts heruntergeladen und nichts gespeichert. Der echte Lauf stellt
> seine Fragen deshalb noch einmal.

<p align="center">
  <img src="docs/images/install-flow.de.svg" alt="Die zehn Phasen von ./install.sh: doctor; unlock, backup und flash einmalig mit dem USB-Kabel; setup und apps am Display des Spot; voice, clock, button (optional) und verify wiederholbar über WLAN" width="900">
</p>

Nützliche Befehle für später:

| Befehl | Was er macht |
|---|---|
| `./install.sh status` | Zeigt Einstellungen, erledigte Phasen und das verbundene Gerät |
| `./install.sh help` | Listet alle Phasen, Befehle und Optionen auf |
| `./install.sh verify` | Prüft alles und bietet einen Live-Test des Wake-Words an |
| `./install.sh open-link` | Öffnet den Claude-Anmeldelink aus deiner E-Mail auf dem Spot (unsichtbare Eingabe, wird nie gespeichert) |
| `./install.sh apps voice --assistant chatgpt` | Stellt das Wake-Word auf ChatGPT um (`claude` stellt es zurück) |
| `./install.sh clock --place "Hamburg"` | Ändert den Wetter-Ort |
| `./install.sh voice --sensitivity low` | Weniger Fehlauslösungen (`high` = hört dich besser) |
| `./install.sh button` | Macht die mittlere Taste zur Sprechtaste (startet den Spot neu; `button-off` macht es rückgängig) |
| `./install.sh voice --wake alexa` | „Alexa“ für Sprachbefehle, Claude über die mittlere Taste (`hey_jarvis`, `assistant`, `off`) |

## Die Anleitung

| Kapitel | Worum es geht | Installer-Phase |
|---|---|---|
| [1 · Hardware und was du brauchst](docs/de/01-hardware.md) | Einen Spot der 1. Generation erkennen, den versteckten USB-Anschluss öffnen, den Computer vorbereiten | `doctor` |
| [2 · Den Spot entsperren](docs/de/02-unlock.md) | Der amonet-Exploit, der Drei-Tasten-Trick für Fastboot, TWRP | `unlock` |
| [3 · LineageOS: Sicherung und Installation](docs/de/03-lineageos.md) | Vollständige Sicherung aller Partitionen, dann LineageOS 18.1 | `backup`, `flash` |
| [4 · Android einrichten](docs/de/04-setup.md) | Einrichtungsassistent, Entwickleroptionen, Sprache, Aurora Store, adb über WLAN | `setup` |
| [5 · Sprachassistent: Claude oder ChatGPT](docs/de/05-voice-assistant.md) | Installieren und anmelden, Wake-Word, Echounterdrückung und Dazwischenreden, Pause und Gespräch beenden, Feinabstimmung | `apps`, `voice` |
| [6 · Sprachbefehle](docs/de/06-voice-commands.md) | Alle Offline-Befehle auf Deutsch und Englisch, die gesprochenen Antworten, Radio und Spotify | `voice` |
| [7 · Die Uhr](docs/de/07-clock.md) | Zifferblätter, Wetter, laufender Titel, Timer und Wecker | `clock` |
| [8 · Eigenes Wake-Word trainieren](docs/de/08-wakeword-training.md) | Ein Wake-Word oder Stoppwort auf dem eigenen Rechner trainieren | `train` |
| [9 · Fehlerbehebung und FAQ](docs/de/09-troubleshooting.md) | Prüfungen, häufige Probleme, Sicherung zurückspielen | `verify` |
| [10 · So funktioniert es](docs/de/10-architecture.md) | Architektur, für Entwickler | — |

## Stand: was getestet wurde

| Teil | Stand |
|---|---|
| Entsperren (amonet-rook v2.0.0), Sicherung, LineageOS 18.1 v0.3 | Einmal an einem echten Echo Spot durchgeführt, am 23.11.2026, von macOS auf Apple Silicon aus, ausgehend von Fire OS 5.5.6.9. Diese Schritte werden **nicht** für jedes Release wiederholt. |
| Phasen `voice`, `clock`, `verify` | Am 24.11.2026 vollständig gegen einen echten Spot gelaufen: alle Prüfungen grün, und der Live-Test hat den Sprachmodus von Claude geöffnet. Die Schritte hinter `setup` und `apps` wurden am selben Spot durchgeführt und geprüft. |
| Sprachmodus von Claude | Funktioniert freihändig: Wake-Word, automatischer Tipp auf den Sprachmodus-Button, ein neuer Chat pro Sitzung, Pause, wenn niemand mit ihm redet, Beenden per Stoppwort. Echounterdrückung am 24.11.2026 an einem echten Spot getestet: Claude hat seine Antworten zu Ende gesprochen, ohne sich selbst zu unterbrechen, und ließ sich unterbrechen. |
| Sprachmodus von ChatGPT | **Neu, weniger getestet als Claude.** Die ChatGPT-App lässt sich auf dem Spot installieren und läuft. Die Beschriftungen ihrer Sprachmodus-Buttons werden noch kalibriert; Pause und Unterbrechen im Halbduplex hängen an den Beschriftungen ihres Mikrofon-Buttons. Trainierte Modelle für „Hey ChatGPT“ und „Danke ChatGPT“ liegen in `models/`. |
| Sprachbefehle | Deutsch und Englisch am 29.11.2026 an einem echten Spot mit `scripts/test-voice.sh` getestet: die deutschen Textfälle 90 von 90, die englischen 76 von 76, die deutschen Timer- und Wecker-Fälle 32 von 32, jede Art gesprochener Antwort 34 von 34. Die Textfälle umgehen Mikrofon und Spracherkennung. Mit synthetischer deutscher Sprache durch die Spracherkennung, einmal ohne und einmal mit „Alexa“ davor: zusammen 170 von 178; die Fehlschläge liegen am kleinen deutschen Modell, meist bei englischen Künstler- und Liednamen. Details: [Kapitel 6](docs/de/06-voice-commands.md#prüfen). |
| Spotify per Stimme | Gemessen mit Spotify 9.2 und einem Premium-Konto: Spotify ignoriert Wiedergabe-Anfragen anderer Apps, deshalb öffnet Spot Voice die Suche von Spotify und drückt mit seiner Bedienungshilfe auf Abspielen. Künstler, Alben, Lieder und Playlists starteten in 6–13 s. Ein kostenloses Konto wurde nicht getestet. |
| Wake-Word „Hey Claude“ | Bei der Standardempfindlichkeit hat es 55 % von 400 synthetischen Testaufnahmen erkannt und auf 10,7 Stunden echter Alltagsaufnahmen 0,28-mal pro Stunde fälschlich ausgelöst. Echte Räume sind schwieriger als die Testaufnahmen. Details und Feinabstimmung: [Kapitel 5](docs/de/05-voice-assistant.md). |
| „Alexa“ für Befehle, mittlere Taste für Claude | **Neu, wird noch an einem echten Spot getestet**, vor allem, wie gut „Alexa“ dich dort hört. Auf dem Validierungsaudio von openWakeWord hat „Alexa“ mit der Standardregel (0,5 / 3 Fenster) 0,56-mal pro Stunde fälschlich ausgelöst; dieser Datensatz wurde wahrscheinlich beim Abstimmen des Modells benutzt, in echten Räumen kann es also schlechter aussehen. Details: [Kapitel 5](docs/de/05-voice-assistant.md#fehlauslösungen). |
| Computer | macOS getestet. Linux sollte funktionieren, ist aber ungetestet. Windows unterstützt `install.sh` nicht (amonet selbst bringt Windows-Skripte für das Entsperren mit). |

## Grenzen

- **Die Kamera funktioniert nicht.** LineageOS 18.1 für den Spot hat keine Treiberschicht für die Kamera (HAL).
  Android sieht keine Kamera.
- **Dazwischenreden braucht den Schritt Echounterdrückung.** Er braucht „Debugging als Root“ und ändert eine
  Systemdatei (das Original bleibt erhalten). Ohne ihn läuft das Gespräch im Wechsel (halbduplex): Solange der
  Assistent spricht, hört er dich nicht; „Hey Claude“ unterbricht ihn.
- **Der Sprachmodus antwortet jedem im Raum**, genau wie am Handy. Spot Voice schickt das Gespräch in die Pause,
  wenn 10 Sekunden niemand mit dem Assistenten redet.
- **Das Wake-Word ist nicht perfekt.** Manchmal überhört es dich, und ein Fernseher oder Radio kann es versehentlich
  auslösen. Du kannst es feiner einstellen oder [auf deine eigene Stimme trainieren](docs/de/08-wakeword-training.md),
  oder du überlässt den Assistenten der mittleren Taste und lässt „Alexa“ nur die Sprachbefehle starten.
- **Die mittlere Taste braucht die Phase `button`.** Sie braucht „Debugging als Root“, legt eine Datei mit einer
  Tastenbelegung an und startet den Spot neu. Bis dahin, und nach einem Zurücksetzen auf Werkseinstellungen, ist die
  mittlere Taste die Ein/Aus-Taste.
- **Die Sprachbefehle nutzen kleine Offline-Modelle** für Deutsch oder Englisch. Sie kennen eine feste Auswahl an
  Befehlen, und Künstlernamen, die die kleinen Modelle nicht kennen, können falsch herauskommen.
- **Spotify wird per Tippen gestartet.** Spotify ignoriert Wiedergabe-Anfragen anderer Apps, deshalb braucht „spiel …“
  die Bedienungshilfe, die in Spotify auf Abspielen drückt. Gemessen wurde das mit Spotify 9.2; eine andere
  Spotify-Version kann ihre Buttons ändern. Das Tippen lässt sich in der App Spot Voice abschalten.
- **Keine Google-Dienste.** Apps kommen über Aurora Store aus Google Play. „Mit Google anmelden“ funktioniert nicht.
- **adb über WLAN schaltet sich bei jedem Neustart des Spot ab**, auch nach `./install.sh button`. Der Installer merkt
  das und bittet dich einmal ums Kabel. Beantworte seine Frage nach „dauerhaft“ mit `J`, dann übersteht adb über WLAN
  auch Neustarts.

Mehr dazu: [9 · Fehlerbehebung und FAQ](docs/de/09-troubleshooting.md).

## Datenschutz und Sicherheit

- Wake-Word und Sprachbefehle werden **auf dem Spot** verarbeitet, und die gesprochenen Antworten sind Aufnahmen in
  der App. Die Aufnahme eines Befehls bleibt im Arbeitsspeicher und wird nie gespeichert. Ton geht nur dann an
  Anthropic oder OpenAI, wenn deren Sprachmodus offen ist, genau wie bei ihren Handy-Apps.
- Die Wetterabfrage enthält nur die Koordinaten deines Orts. Die Radiosuche schickt nur den Sendernamen, der
  Ersatzweg für Spotify nur den Namen des Künstlers (MusicBrainz).
- Anmeldedaten tauchen nie auf der Kommandozeile auf. `./install.sh open-link` liest den Link unsichtbar ein und
  speichert ihn nicht.
- Die Partitionssicherung bleibt auf deinem Computer in `backups/` (von git ignoriert). Sie enthält
  gerätespezifische Daten: Gib sie nie weiter.
- Jeder Download wird per SHA-256 geprüft. Bei Aurora Store prüft der Installer zusätzlich das Signaturzertifikat,
  wenn `apksigner` installiert ist.
- Schritte, die löschen oder entsperren, verlangen ein getipptes `JA` (oder `YES`). Bedienungshilfe und
  Benachrichtigungszugriff werden erst eingeschaltet, wenn du mit `j` antwortest.
- Die Release-APKs (`spot-voice.apk`, `spot-clock.apk`, dazu `SHA256SUMS`) sind mit diesem Zertifikat signiert:
  `48:04:B0:EB:D0:63:A5:82:8A:38:32:5A:DD:A7:E8:93:C5:06:FE:19:C8:C8:E9:96:4B:46:AF:DC:DB:B4:A4:0E` (SHA-256; prüfen
  mit `apksigner verify --print-certs spot-voice.apk`). Wenn du sie lieber selbst baust, nimm `./install.sh build`
  oder häng `--from-source` an (braucht JDK 17 und das Android SDK).

## Danke

Dieses Projekt steht auf den Schultern anderer. Danke an:
[amonet](https://github.com/R0rt1z2/amonet) von R0rt1z2 und Mitwirkenden (Entsperren und TWRP für den Spot),
[TWRP](https://twrp.me),
die LineageOS-18.1-Portierung für rook von [amazon-oss](https://github.com/amazon-oss/releases/releases/tag/lineage-18.1-rook-v0.3),
[openWakeWord](https://github.com/dscripka/openWakeWord),
[Vosk](https://alphacephei.com/vosk/),
[Piper](https://github.com/rhasspy/piper-sample-generator) (synthetische Stimmen für das Training und für Testsprache),
[KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) (die Stimme der gesprochenen Antworten),
[Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore),
[Open-Meteo](https://open-meteo.com),
[radio-browser.info](https://www.radio-browser.info),
[MusicBrainz](https://musicbrainz.org) und
[Wikidata](https://www.wikidata.org) (die Künstlerliste für die Namenskorrektur).
Lizenzen und Details: [THIRD_PARTY.md](THIRD_PARTY.md).

## Lizenz

- Der Code dieses Projekts (`install.sh`, `scripts/`, `apps/`, `training/`) steht unter der MIT-Lizenz: siehe
  [LICENSE](LICENSE).
- Die trainierten Wake-Word-Modelle in `models/` stehen unter **CC BY-NC-SA 4.0** (nicht kommerziell, Weitergabe
  unter gleichen Bedingungen), weil sie mit openWakeWord-Daten unter dieser Lizenz trainiert wurden. Die
  openWakeWord-Basismodelle, die der App-Build herunterlädt, stehen ebenfalls unter CC BY-NC-SA 4.0.
- Software von Dritten behält ihre eigene Lizenz: siehe [THIRD_PARTY.md](THIRD_PARTY.md).

## Haftungsausschluss

> [!WARNING]
> Durch Entsperren und Flashen verliert dein Echo Spot die Garantie, und er kann unbrauchbar werden („gebrickt“).
> Du tust das auf eigenes Risiko. Mach die Sicherung aus [Kapitel 3](docs/de/03-lineageos.md), bevor du irgendetwas
> flashst.

Dieses Projekt steht in keiner Verbindung zu Amazon, Anthropic, OpenAI oder Spotify und wird von ihnen weder
unterstützt noch gesponsert. Amazon, Echo und Alexa sind Marken von Amazon.com, Inc. Claude ist eine Marke von
Anthropic, PBC. ChatGPT ist eine Marke von OpenAI. Spotify ist eine Marke von Spotify AB.
