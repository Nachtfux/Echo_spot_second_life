<sub>[English](../en/09-troubleshooting.md) · **Deutsch**</sub>

# 9 · Fehlerbehebung und FAQ

> **Ziel:** ein Problem schnell finden und beheben, sortiert nach Installer-Phase und nach Anzeichen · **Zeit:** 5–30 min pro Problem · **Installer:** `./install.sh verify`

Dieses Kapitel ist so sortiert wie die Installation: Computer, Entsperren, LineageOS, Android einrichten, Apps,
Sprachassistent, Sprachbefehle, Uhr. Jedes Problem hat eine eigene Überschrift, auf die du verlinken kannst. Am Ende
findest du die FAQ, wie du eine Sicherung zurückspielst und wie du alles wieder entfernst.

| Bereich | Probleme |
|---|---|
| [Schnelle Prüfungen](#schnelle-prüfungen) · [Logs sammeln](#logs-sammeln) · [Was verify meldet](#was-verify-meldet) | hier anfangen |
| [Computer und USB](#computer-und-usb) | [doctor meldet fehlende Werkzeuge](#doctor-meldet-fehlende-werkzeuge) · [USB-Hubs und Kabel](#usb-hubs-und-kabel) · [Linux: adb oder fastboot meldet „no permissions“](#linux-adb-oder-fastboot-meldet-no-permissions) |
| [Entsperren](#entsperren) | [fastboot sieht den Spot nicht](#fastboot-sieht-den-spot-nicht) · [Die Sicherheitsprüfungen stoppen das Entsperren](#die-sicherheitsprüfungen-stoppen-das-entsperren) · [Timeout beim Exploit](#timeout-beim-exploit) · [TWRP erscheint nicht](#twrp-erscheint-nicht) |
| [Sicherung und LineageOS](#sicherung-und-lineageos) | [sha256 stimmt nicht](#sha256-stimmt-nicht) · [TWRP wird nicht gefunden](#twrp-wird-nicht-gefunden) · [Bootschleife beim ersten Start](#bootschleife-beim-ersten-start) |
| [Android einrichten](#android-einrichten) | [adb meldet unauthorized](#adb-meldet-unauthorized) · [Debugging als Root ist aus](#debugging-als-root-ist-aus) · [adb per WLAN nach einem Neustart weg](#adb-per-wlan-nach-einem-neustart-weg) · [Mehr als ein Gerät](#mehr-als-ein-gerät) |
| [Apps und Anmeldung](#apps-und-anmeldung) | [Aurora-Installation hängt](#aurora-installation-hängt) · [Probleme bei der Anmeldung](#probleme-bei-der-anmeldung) · [Das App-Release lässt sich nicht laden](#das-app-release-lässt-sich-nicht-laden) |
| [Sprachassistent](#sprachassistent) | [Android hat die Bedienungshilfe abgeschaltet](#android-hat-die-bedienungshilfe-abgeschaltet) · [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden) · [Der Spot wacht von selbst auf](#der-spot-wacht-von-selbst-auf) · [Wake-Word wird nicht erkannt](#wake-word-wird-nicht-erkannt) · [Der Spot piept, aber nichts öffnet sich](#der-spot-piept-aber-nichts-öffnet-sich) · [Der Assistent unterbricht sich selbst](#der-assistent-unterbricht-sich-selbst) · [Das Gespräch endet nicht](#das-gespräch-endet-nicht) · [Claude antwortet, obwohl niemand mit ihm redet](#claude-antwortet-obwohl-niemand-mit-ihm-redet) · [„Stopp Claude“ wird ignoriert](#stopp-claude-wird-ignoriert) · [Spot Voice hört nicht mehr zu](#spot-voice-hört-nicht-mehr-zu) · [Die mittlere Taste arbeitet wieder als Ein/Aus-Taste](#die-mittlere-taste-arbeitet-wieder-als-einaus-taste) · [Andere Echo-Geräte antworten auch auf „Alexa“](#andere-echo-geräte-antworten-auch-auf-alexa) |
| [Sprachbefehle](#sprachbefehle) | [Sprachbefehle werden falsch verstanden](#sprachbefehle-werden-falsch-verstanden) · [Spot Voice läuft in zwei Prozessen](#spot-voice-läuft-in-zwei-prozessen) · [Radiosender wird nicht gefunden](#radiosender-wird-nicht-gefunden) · [Spotify spielt nicht](#spotify-spielt-nicht) · [Gesprochene Antworten zu leise oder stumm](#gesprochene-antworten-zu-leise-oder-stumm) |
| [Die Uhr](#die-uhr) | [Kein Wetter](#kein-wetter) · [Nach dem Aufwachen fehlt die Uhr](#nach-dem-aufwachen-fehlt-die-uhr) · [Die Musik-Anzeige erscheint nicht](#die-musik-anzeige-erscheint-nicht) |
| [Wake-Word-Training](#wake-word-training) · [FAQ](#faq) · [Aus der Sicherung wiederherstellen](#aus-der-sicherung-wiederherstellen) · [Deinstallieren und zurück zu Fire OS](#deinstallieren-und-zurück-zu-fire-os) | |

<a id="quick-checks"></a>

## Schnelle Prüfungen

1. Einstellungen, erledigte Phasen und verbundene Geräte anzeigen:

   ```bash
   ./install.sh status
   ```

2. Die ganze Installation prüfen (dafür muss LineageOS auf dem Spot laufen und der Spot per adb erreichbar sein):

   ```bash
   ./install.sh verify
   ```

3. Ist eine Phase fehlgeschlagen, behebe die Ursache, die über der Fehlermeldung steht, und starte die Phase noch
   einmal, zum Beispiel `./install.sh voice`. Jede Phase darfst du gefahrlos wiederholen. `./install.sh` allein macht
   mit der ersten Phase weiter, die noch nicht erledigt ist.
4. Hört Spot Voice zu? Öffne **Spot Voice** auf dem Spot (auf die Uhr tippen, dann die App). Die große Zeile der
   Startseite sagt, was los ist, zum Beispiel **Hört auf „Alexa“** mit einem orange atmenden Ring. Ist der Ring rot
   oder steht dort **Zuhören ist aus**, tipp auf den Status. Einzelheiten zeigt **Erweitert** → **Diagnose**. Sagst du
   dann das Wake-Word, atmet der Lichtring am Rand der Uhr orange.

<a id="collect-logs"></a>

## Logs sammeln

Spot Voice schreibt ins Log mit dem Tag `HeyClaude`, seine Wake-Word-Erkennung mit `OpenWakeWord` und Spot Clock mit `SpotClock`.
Die Logzeilen sind englisch.

1. Das Log live mitlesen (beenden mit Strg+C):

   ```bash
   adb logcat -s HeyClaude OpenWakeWord SpotClock
   ```

2. Oder einen Versuch in eine Datei schreiben: Log leeren, das Problem nachstellen, dann speichern.

   ```bash
   adb logcat -c
   # jetzt das Problem auf dem Spot nachstellen
   adb logcat -d -s HeyClaude OpenWakeWord SpotClock > spot-log.txt
   ```

Diese Befehle sprechen über `adb` mit dem Spot. Zeigt `adb devices` nichts an, verbinde dich zuerst mit
`adb connect 192.168.x.y:5555` (die Adresse zeigt `./install.sh status` unter „Gerät“). Steht der Spot dort zweimal
(über USB und über WLAN), setz `-s 192.168.x.y:5555` direkt hinter `adb`, siehe [Mehr als ein Gerät](#mehr-als-ein-gerät).

Nützliche Zeilen:

| Logzeile | Bedeutung |
|---|---|
| `State -> LISTENING` | Spot Voice wartet auf das Wake-Word. |
| `Thresholds: wake=0.6 stop=0.5 frames=4 … wakeMode=alexa cmdWake=0.5/3` | Die Einstellungen nach einem `SET_THRESHOLD`-Broadcast. `wakeMode` ist der [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste), `cmdWake` Schwelle und Fenster des Befehlsworts („Alexa“, „Hey Jarvis“). |
| `Detector ready for claude, model=hey_claude (external)` | Das Wake-Word-Modell ist geladen. `alexa_v0.1 (fallback)` = kein eigenes Modell gefunden; im Modus `assistant` ist das Wake-Word dann „Alexa“. |
| `Wake word detected (word=alexa, score=0.83, threshold=0.5, frames=3)` | Das Wake-Word hat ausgelöst. `word=` nennt das Wort: in den Modi `alexa` und `hey_jarvis` das Befehlswort, sonst das Modell des Assistenten. |
| `Wake word off: mic closed, waiting for the button` | Wake-Modus `off`: Das Mikrofon bleibt zu, bis die mittlere Taste ein Gespräch startet. |
| `Center button -> start conversation` / `Center button -> end conversation` / `Center button held -> screen off` | Die mittlere Taste (nach `./install.sh button`). Auf einen Start folgt `Manual trigger`. |
| `Center button -> stop the ringing timer (ok=true)` | Die mittlere Taste hat einen klingelnden Timer (oder `alarm`, einen Wecker) gestoppt; es beginnt kein Gespräch. |
| `Command heard: '…'` | Was die Offline-Spracherkennung nach dem Wake-Word verstanden hat. |
| `Grammar pass: '…' -> '…' (accepted: …)` | Der zweite Erkennungsdurchgang mit den Befehlswörtern hat einen verhörten Befehl richtig gelesen (`rejected: …` = die erste Lesart bleibt). |
| `Grammar helper crashed (…) after … ms -> first pass kept` / `Grammar helper unavailable (…) -> first pass kept` | Der Hilfsprozess für den zweiten Durchgang ist abgestürzt oder lädt noch; der Befehl wird mit der ersten Lesart ausgewertet. Siehe [Spot Voice läuft in zwei Prozessen](#spot-voice-läuft-in-zwei-prozessen). |
| `Word without a command -> nothing to do` | Modi `alexa` und `hey_jarvis`: Das Wort hat ausgelöst, aber danach wurde nichts gesagt (oder es fehlt das Vosk-Modell). Kein Ton, nichts öffnet sich. |
| `No command in '…' -> probably a false alarm, ignored` | Gerede im Raum nach dem Wake-Word: ignoriert, kein Ton. |
| `'…' sounds like a command, but none matched -> not understood` | Die Wörter klangen wie ein Befehl, ergaben aber keinen: Der Spot sagt „Das habe ich leider nicht verstanden.“ |
| `Voice command '…' -> Timer(300s)` | Der Befehl, der ausgeführt wird. |
| `Play '…' -> SPOTIFY (12 ms)` / `Artist: '…' -> '…' (0.93)` | Wohin „spiel …“ geht (`RADIO`, `RADIO_OR_SPOTIFY`, `SPOTIFY`, `RADIO_RESUME`), und ein korrigierter Künstlername. |
| `EVT {"t":"spotify","strategy":"S3","result":"playing","ms":…}` | Wie Spotify gestartet wurde und ob es spielt (`result` = `playing`, `timeout`, `no_button`, `disabled` …). |
| `Speech: on=true mode=assistant …` | Die Einstellungen der gesprochenen Antworten nach einem `SET_SPEECH`-Broadcast. |
| `Launcher: started com.anthropic.claude (autoTap=true, a11y=true)` | Die Assistenten-App wurde geöffnet. `a11y=false` = die Bedienungshilfe läuft nicht. |
| `A11y: voice-mode button tapped` | Das automatische Antippen hat geklappt. |
| `EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)` | Der Echo-Schutz begleitet das Gespräch. `duplex=full` = Echounterdrückung an, du kannst dem Assistenten ins Wort fallen. `duplex=half` = Halbduplex. |
| `EchoGuard: Claude speaks -> mic muted` / `EchoGuard: Claude done -> mic open` | Der Halbduplex bei der Arbeit. |
| `EchoGuard: parked (idle) -> mic muted` | 10 s hat niemand mit dem Assistenten geredet: Pause, zwei fallende Töne. `(not_addressed)` = der Assistent hat gesagt, dass er nicht gemeint war. |
| `Wake word during conversation (score=…) -> listen` | „Hey Claude“ während eines Gesprächs. `-> end it` nur mit `wake_in_session end`. |
| `EchoGuard: wake word -> continue (unparked)` / `EchoGuard: wake word -> barge-in, mic open` | „Hey Claude“ hat ein Gespräch aus der Pause geholt oder im Halbduplex den Assistenten unterbrochen. |
| `EchoGuard: late answer -> unparked` / `EchoGuard: mic unmuted by hand -> unparked` | Ein Gespräch ging nach der Pause weiter: Der Assistent hat doch noch geantwortet, oder du hast auf seinen Mikrofon-Button getippt. |
| `Stop word during conversation (score=…) -> end it` | Das Stoppwort-Modell hat „Danke Claude“ (oder ein anderes Stoppwort) gehört. |
| `EchoGuard: end conversation (stop word) -> end button` | Warum ein Gespräch endete: `stop word`, `stop phrase`, `wake word`, `no answer in 10 s`, `parked 60 s`, `30 min cap`, `timeout`. |
| `A11y: sending RESUME (…)` | Das Gespräch ist vorbei, Spot Voice hört wieder zu. |
| `Voice commands off: no Vosk model in …` | Das Sprachmodell für die Sprachbefehle fehlt. |
| `room light 12 lux -> level 1` (Tag `SpotClock`) | Die Uhr passt ihre Helligkeit an. |

> [!WARNING]
> Logs können private Texte enthalten. `Command heard`, `Grammar pass` und `Voice command` zeigen, was du nach dem Wake-Word gesagt hast, und `DUMP_NODES`
> (siehe [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden)) listet Texte vom Bildschirm auf,
> darunter Teile deines Chats oder dein Kontoname. Lies ein Log durch, bevor du es irgendwo veröffentlichst, und entferne Privates.

<a id="verify-output-explained"></a>

## Was verify meldet

`./install.sh verify` schreibt eine Zeile pro Prüfung. `✓` = in Ordnung, `✗` = fehlgeschlagen (mit einer Lösung nach `->`),
`?` = nicht sicher feststellbar (zählt nie als Fehler), `·` = nicht geprüft (Probelauf). Gibt es mindestens ein `✗`,
bricht verify mit `N Prüfung(en) fehlgeschlagen - siehe Hinweise (->) oben.` ab und lässt den Live-Test aus. Eine
fehlgeschlagene Zeile sieht so aus:

```
==> Prüfungen
   ✓ Spot Voice installiert (ai.pocket.heyclaude)
   ✓ Spot Clock installiert (ai.pocket.spotclock)
   ✓ Claude installiert (com.anthropic.claude)
   ✗ Bedienungshilfe aktiviert
       -> ./install.sh voice, oder auf dem Spot: Einstellungen > Bedienungshilfen > Spot Voice
```

| Zeile | Was geprüft wird | Wenn sie fehlschlägt |
|---|---|---|
| Spot Voice installiert (ai.pocket.heyclaude) | das Paket ist da | `./install.sh voice` |
| Spot Clock installiert (ai.pocket.spotclock) | das Paket ist da | `./install.sh clock` |
| Claude installiert (com.anthropic.claude) oder ChatGPT installiert (com.openai.chatgpt) | die Assistenten-App ist da | `./install.sh apps`, siehe [Aurora-Installation hängt](#aurora-installation-hängt) |
| Spotify installiert | nur, wenn du Spotify gewählt hast | `./install.sh apps --spotify` |
| Bedienungshilfe aktiviert | die Bedienungshilfe von Spot Voice steht in der Liste der aktiven Bedienungshilfen, und Bedienungshilfen sind eingeschaltet | `./install.sh voice`, siehe [Android hat die Bedienungshilfe abgeschaltet](#android-hat-die-bedienungshilfe-abgeschaltet) |
| Benachrichtigungszugriff für Spot Clock | die Uhr darf Mediensitzungen lesen | `./install.sh clock`. Nur für die Musik-Anzeige nötig. |
| Spot Clock ist Startbildschirm | die Home-Taste öffnet die Uhr | `./install.sh clock` |
| Spot Clock ist Bildschirmschoner | der Bildschirmschoner ist die Uhr | `./install.sh clock` |
| Wake-Word-Modelle auf dem Spot (hey_claude.onnx, danke_claude.onnx) | das Wake-Word-Modell liegt im Dateiordner der App | `./install.sh voice`. Zeigt `?` mit `Kein trainiertes hey_chatgpt.onnx - das Wake-Word ist "Alexa"`, wenn `models/` kein Modell für deinen Assistenten enthält: [Kapitel 8](08-wakeword-training.md). |
| Vosk-Sprachmodell auf dem Spot (vosk-de oder vosk-en) | das Sprachmodell für die Sprachbefehle ist da | `./install.sh voice --force` |
| Echounterdrückung an (du kannst dem Assistenten ins Wort fallen) | der Audiodienst hat den Echofilter geladen (`dumpsys media.audio_flinger` nennt „Acoustic Echo Canceler“) | Schlägt nie fehl. `?` mit `Echounterdrückung aus - "Hey Claude" unterbricht den Assistenten`: `./install.sh voice` starten und mit `j` antworten (braucht „Debugging als Root“), siehe [Kapitel 5](05-voice-assistant.md#die-echounterdrückung-dem-assistenten-ins-wort-fallen). |
| WakeWordService läuft | der Zuhör-Dienst läuft | `./install.sh voice`, oder Spot Voice öffnen (es hört dann von selbst zu; sonst auf den Status tippen), siehe [Spot Voice hört nicht mehr zu](#spot-voice-hört-nicht-mehr-zu) |
| Tastenbelegung der mittleren Taste aktiv | `dumpsys input` zeigt für `mtk-kpd` die Zeile `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl` | Schlägt nie fehl. `?` mit `Tastenbelegung der mittleren Taste nicht aktiv (optional)` = die Phase `button` ist nicht gelaufen, oder die Datei ist weg: `./install.sh button`, siehe [Die mittlere Taste arbeitet wieder als Ein/Aus-Taste](#die-mittlere-taste-arbeitet-wieder-als-einaus-taste). |
| Wake-Modus, zum Beispiel `Wake-Modus alexa: Alexa → Sprachbefehle · Claude: mittlere Taste` | der [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste), gelesen aus der Einstellungsdatei der App oder ihrer Logzeile `wakeMode=` | Schlägt nie fehl. `?` mit `aber die mittlere Taste ist nicht eingerichtet, Claude startet nur aus der App`: `./install.sh button` oder `./install.sh voice --wake assistant`. `?` mit `(Installer-Einstellung: assistant)` = der Modus wurde in der App geändert; damit spätere Installer-Läufe ihn behalten: `./install.sh voice --wake <Modus>`. `Wake-Modus unbekannt`: Spot Voice auf dem Spot öffnen, oder mit `./install.sh voice --wake <Modus>` setzen. |
| Claude angemeldet (Schätzung) | die App hält mindestens 10 MB Daten (braucht „Debugging als Root“) | Schlägt nie fehl. `?` = die App auf dem Spot öffnen und nachsehen. Claude: `./install.sh open-link`. |
| Live-Test: Sprachmodus-Button getippt | öffnet den Sprachmodus, als hättest du das Wake-Word gesagt (mit aktiver Tastenbelegung: als hättest du die mittlere Taste gedrückt), und wartet bis zu 25 s auf `voice-mode button tapped` im Log | Ist der Assistent angemeldet? Ist die Bedienungshilfe an? Siehe [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden). |

Ist alles in Ordnung, endet verify mit `Alle Prüfungen bestanden.` (14 Zeilen ohne Spotify, dazu der Live-Test).

<a id="computer-and-usb"></a>

## Computer und USB

<a id="doctor-reports-missing-tools"></a>

### doctor meldet fehlende Werkzeuge

`./install.sh doctor` prüft deinen Computer und schreibt `[xx] <werkzeug> nicht gefunden` für alles, was fehlt.
adb und fastboot kann es dir gleich installieren (mit Homebrew auf macOS, mit apt auf Linux).

| Werkzeug | Gebraucht für | Installieren |
|---|---|---|
| `adb`, `fastboot` | alles, was mit dem Spot spricht | macOS: `brew install android-platform-tools` (braucht [Homebrew](https://brew.sh)). Linux: `sudo apt install adb fastboot` |
| `curl`, `unzip` | Downloads | `brew install curl unzip` oder `sudo apt install curl unzip` |
| `python3` | um das Ergebnis der Wetter-Ortssuche (JSON) zu lesen | macOS: `xcode-select --install`. Linux: `sudo apt install python3` |
| `shasum` oder `sha256sum` | Prüfsummen | gehört zu macOS und den meisten Linux-Systemen |
| `gtimeout` (optional) | Zeitlimits | `brew install coreutils`; ohne nutzt der Installer ein eigenes |
| `apksigner` (optional) | Signaturprüfung von Aurora Store und des [Aurora-Notwegs](#aurora-installation-hängt) | Android SDK build-tools |
| `scrcpy` (optional) | zeigt das Display des Spot auf deinem Computer | `brew install scrcpy` |

doctor warnt außerdem, wenn weniger als etwa 5 GB Speicher frei sind (LineageOS, Sicherung, Sprachmodell).
Nach dem Installieren startest du `./install.sh doctor` so lange neu, bis `Dieser Computer ist bereit.` erscheint.

<a id="usb-hubs-and-cables"></a>

### USB-Hubs und Kabel

Die meisten Verbindungsprobleme liegen am Kabel oder an einem Hub.

1. Steck das Kabel **direkt** in den Computer. Kein USB-Hub, kein Dock, kein Anschluss am Monitor.
2. Nimm ein Micro-USB-**Daten**kabel. Viele billige Kabel können nur laden. Reagiert der Computer überhaupt nicht,
   wenn du den Spot einsteckst, probier ein anderes Kabel.
3. Lass das Original-Netzteil des Spot die ganze Zeit eingesteckt. Über USB bekommt der Spot keinen Strom.
4. Starte `./install.sh doctor`. Es prüft die Werkzeuge und zeigt diese Hinweise ebenfalls.

<p align="center">
  <img src="../images/wiring.de.svg" alt="Computer per Datenkabel am versteckten Micro-USB-Anschluss; das Original-Netzteil bleibt eingesteckt" width="800">
</p>

<a id="linux-adb-or-fastboot-says-no-permissions"></a>

### Linux: adb oder fastboot meldet „no permissions“

Linux ist ungetestet. Zeigt `adb devices` oder `fastboot devices` die Meldung `no permissions`, installier die
udev-Regeln und steck den Spot neu ein, zum Beispiel so:

```bash
sudo apt install android-sdk-platform-tools-common
```

<a id="unlock"></a>

## Entsperren

<a id="fastboot-does-not-see-the-spot"></a>

### fastboot sieht den Spot nicht

Die Phase `unlock` wartet bis zu 10 Minuten und meldet `Kein Fastboot-Gerät gefunden.`, wenn nichts auftaucht.

1. Zieh das Netzteil des Spot ab. Der Spot muss ganz aus sein.
2. Halte **alle drei** Tasten oben gedrückt (Leiser, die mittlere Taste, Lauter).
3. Halte sie weiter und steck das Netzteil wieder ein. Lass los, sobald auf dem Display **„fastboot mode“** steht.
4. Prüf am Computer:

   ```bash
   fastboot devices
   ```

   Du solltest eine Zeile mit einer Seriennummer und `fastboot` sehen.
5. Immer noch leer? Prüf [USB-Hubs und Kabel](#usb-hubs-und-kabel). Auf dem Mac installierst oder aktualisierst du die
   Platform Tools: `brew install android-platform-tools` (oder `brew upgrade android-platform-tools`). Dann `./install.sh unlock` noch einmal starten.

<p align="center">
  <img src="../images/fastboot-buttons.de.svg" alt="Alle drei Tasten oben gedrückt halten und dabei das Netzteil einstecken, um in den Fastboot-Modus zu kommen" width="800">
</p>

<a id="the-safety-checks-stop-the-unlock"></a>

### Die Sicherheitsprüfungen stoppen das Entsperren

Bevor irgendetwas geschrieben wird, liest der Installer vier Werte aus. Passt einer nicht, bricht er ab, und **nichts wird verändert**.

| Meldung | Bedeutung und Lösung |
|---|---|
| `Genau 1 Fastboot-Gerät erwartet, gefunden: N` | Andere Handys und Tablets abstecken. |
| `product='…' (erwartet ROOK) - das ist kein Echo Spot 1. Generation` | Nur der Echo Spot der 1. Generation (2017/2018, „rook“) wird unterstützt. |
| `unlock_status = true: dieser Spot ist schon entsperrt - das Payload wird NICHT erneut gesendet.` | Gute Nachricht. Antworte `J`, um das Entsperren als erledigt zu markieren. TWRP startest du so: Netzteil abziehen, Lauter gedrückt halten und wieder einstecken. |
| `Unerwartete Bootloader-Version lk_build_desc='…'` | Getestet wurde nur Fire OS 5.5.6.9 (Bootloader `c1c79aa-20220824_171625`). Frag im [XDA-Thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/) nach, bevor du etwas anderes versuchst. |

<a id="exploit-timeout"></a>

### Timeout beim Exploit

Ein Timeout ist **gewollt**. So sah ein erfolgreiches Entsperren auf dem getesteten Spot aus:

1. Versuch 1 meldet `restricted on locked hw`. Das ist normal.
2. Versuch 2 hängt und bricht nach 8 Sekunden ab (`exit=124`). Das heißt: Der Exploit läuft.
   Der Installer meldet `Timeout beim Senden -> der Exploit läuft vermutlich. Keine weiteren Versuche.` und sendet nichts mehr.
3. Etwa 30 Sekunden später erscheint TWRP. Der Installer wartet bis zu 6 Minuten darauf.

> [!WARNING]
> Ab dem Moment, in dem du `JA` tippst, bis TWRP erscheint: Kabel und Netzteil **nicht** abziehen.

Andere Meldungen:

| Meldung | Was du tun kannst |
|---|---|
| `eMMC-RO` … `dauerhaft schreibgeschützt (Hardwaredefekt)` | Der Speicher des Spot ist defekt. Das Gerät ist unverändert, das Entsperren kann darauf nicht klappen. |
| `Device mismatch - falsches Payload für dieses Gerät.` | Das Payload passt nicht zu diesem Gerät. Hör auf und frag im XDA-Thread nach. |
| `fastboot lehnt das Image ab (-S wirkt nicht)` | Dein fastboot ist zu alt: `brew upgrade android-platform-tools`, dann `./install.sh unlock` noch einmal starten. |
| `Nach 15 Versuchen kein Erfolg. Strom NICHT trennen - erst aufs Display schauen.` | Schau auf den Spot. Steht dort noch „fastboot mode“, läuft nichts: Netzteil abziehen, wieder in den Fastboot-Modus gehen und `./install.sh unlock` noch einmal starten. Zeigt er etwas anderes, warte ein paar Minuten, bevor du ihn anfasst. |

<a id="twrp-does-not-appear"></a><a id="the-unlock-stops-or-twrp-does-not-appear"></a><a id="das-entsperren-bricht-ab-oder-twrp-erscheint-nicht"></a>

### TWRP erscheint nicht

Nach dem Timeout wartet der Installer bis zu 6 Minuten auf TWRP (`adb get-state` = `recovery`).

1. Warte die vollen 6 Minuten ab. Steck nichts ab.
2. TWRP ist auf dem Display, aber der Installer sieht es nicht? Prüf das Kabel und starte `adb devices`.
   Dann `./install.sh unlock` noch einmal starten: Es merkt `TWRP läuft bereits - der Spot ist entsperrt.`
3. Nach 6 Minuten bleibt das Display schwarz oder zeigt etwas anderes: Netzteil abziehen, **Lauter** gedrückt halten und
   wieder einstecken. Hat das Entsperren geklappt, startet TWRP.
4. Unsicher, ob das Entsperren geklappt hat? Geh in den Fastboot-Modus (drei Tasten) und starte `./install.sh unlock` noch einmal.
   Die rein lesenden Prüfungen melden `unlock_status = true`, wenn der Spot entsperrt ist; das Payload wird dann **nicht** erneut gesendet.
5. Startet weder fastboot noch TWRP: Im [XDA-Thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/)
   zu amonet steht, wie du einen Spot wiederbelebst (Unbrick).

<a id="backup-and-lineageos"></a>

## Sicherung und LineageOS

<a id="sha256-mismatch"></a>

### sha256 stimmt nicht

Jeder Download und jede Kopie wird per sha256 geprüft.

| Wo | Meldung | Was du tun kannst |
|---|---|---|
| Ein Download (LineageOS, Aurora, Vosk, App-Release) | `Prüfsumme falsch bei …` mit `erwartet` / `erhalten` | Die Datei wurde in `….bad` umbenannt. Starte denselben Befehl noch einmal; er lädt die Datei neu. |
| amonet-ZIP | `Das ist nicht die getestete amonet-rook-v2.0.0-ZIP.` | `amonet-rook-v2.0.0.zip` noch einmal aus dem XDA-Thread laden. Andere Versionen unterstützt der Installer nicht. |
| LineageOS auf dem Spot (flash) | `sha256 auf dem Spot falsch (…) - die Kopie ist beschädigt.` | Noch ist nichts installiert. Kabel prüfen, dann `./install.sh flash`. |
| Sicherung | `Größe stimmt nicht` oder `sha256 stimmt nicht`, danach `… Partition(en) nicht korrekt` | `./install.sh backup` noch einmal starten, **bevor** du irgendetwas flashst. |
| App-Release | `… fehlt in SHA256SUMS des Releases` | Später noch einmal versuchen oder die Apps selbst bauen: `./install.sh voice clock --from-source`. |

Eine Sicherung kannst du jederzeit nachprüfen:

```bash
(cd backups/<datum> && shasum -a 256 -c MANIFEST.sha256)
```

<a id="twrp-is-not-found"></a>

### TWRP wird nicht gefunden

Sicherung und Flashen brauchen TWRP. Meldet der Installer `TWRP nicht gefunden.`:

1. Zieh das Netzteil des Spot ab. Das USB-Kabel bleibt dran.
2. Halte **Lauter** gedrückt und steck das Netzteil wieder ein.
3. Lass los, sobald der blaue TWRP-Bildschirm erscheint, und starte die Phase noch einmal.

<a id="first-boot-loops"></a><a id="lineageos-does-not-start"></a><a id="lineageos-startet-nicht"></a>

### Bootschleife beim ersten Start

Der erste Start von LineageOS dauert **etwa 5 Minuten**. Die Startanimation kann lange laufen. Das ist normal.

Zeigt der Spot nach etwa 15 Minuten immer noch die Startanimation oder startet er immer wieder neu:

1. Netzteil abziehen, **Lauter** gedrückt halten und wieder einstecken, um TWRP zu starten.
2. Die Phase `flash` noch einmal starten. Sie löscht Cache, Daten und System, kopiert und prüft LineageOS erneut und installiert es:

   ```bash
   ./install.sh flash
   ```

3. Meldet die Installation in TWRP einen Fehler, sagt der Installer das, und der Spot bleibt in TWRP.
   Starte ihn nicht neu; kopier die TWRP-Ausgabe und frag nach Hilfe (siehe [Wenn etwas schiefgeht](#wenn-etwas-schiefgeht)).

<a id="android-setup"></a>

## Android einrichten

<a id="adb-unauthorized"></a><a id="adb-shows-unauthorized-or-no-device"></a>

### adb meldet unauthorized

`adb devices` zeigt `unauthorized`, oder der Installer meldet
`Der Spot fragt nach Erlaubnis: im Dialog "USB-Debugging zulassen?" auf dem Display "Zulassen" tippen ("Immer zulassen" anhaken).`

1. Schau auf das Display des Spot. Im Dialog **„USB-Debugging zulassen?“** hakst du
   **„Von diesem Computer immer zulassen“** an und tippst auf **„Zulassen“**.
2. Kein Dialog? Zieh das USB-Kabel ab und steck es wieder ein.
3. Immer noch nichts? Öffne auf dem Spot Einstellungen > System > Erweitert > Entwickleroptionen und tippe auf
   **„USB-Debugging-Autorisierungen aufheben“**. Dann adb am Computer neu starten und das Kabel neu einstecken:

   ```bash
   adb kill-server
   adb devices
   ```

Nach jeder neuen LineageOS-Installation musst du den Computer noch einmal zulassen.

**Gar kein Gerät** (`adb devices` listet nichts, oder die Phase `setup` endet nach bis zu 30 Minuten Warten mit
`Der Spot ist nicht mit USB-Debugging aufgetaucht.`):

1. LineageOS muss laufen (nicht TWRP, nicht die Startanimation).
2. Die Entwickleroptionen müssen an sein: Einstellungen > Über das Tablet, 7-mal auf **„Build-Nummer“** tippen.
3. Unter Einstellungen > System > Erweitert > Entwickleroptionen **„USB-Debugging“** einschalten (bei LineageOS evtl.
   „Android-Debugging“) und **„Debugging als Root“** (englisch „Rooted debugging“).
4. Kabel und Anschluss prüfen: [USB-Hubs und Kabel](#usb-hubs-und-kabel). Dann `./install.sh setup` noch einmal starten.

<a id="rooted-debugging-is-off"></a>

### Debugging als Root ist aus

Meldung: `adb konnte nicht auf root umschalten`. Mehrere Schritte brauchen adb als root: Sprache und Zeitzone, der Start
des Zuhör-Dienstes, der Aurora-Notweg und die Anmelde-Prüfung.

1. Auf dem Spot: Einstellungen > System > Erweitert > Entwickleroptionen.
2. **„Debugging als Root“** einschalten.
3. Die Phase noch einmal starten.

<a id="adb-over-wi-fi-lost-after-reboot"></a><a id="adb-over-wi-fi-is-gone-after-a-reboot"></a>

### adb per WLAN nach einem Neustart weg

`adb tcpip 5555` hält nur bis zum nächsten Neustart des Spot, außer du hast adb über WLAN dauerhaft eingeschaltet
(siehe unten). Außerdem kann sich die IP-Adresse des Spot ändern.
Der Installer merkt das: `Der Spot antwortet nicht unter 192.168.x.y:5555.`

1. Das USB-Kabel anschließen (versteckter Anschluss auf der Rückseite).
2. Warten, bis der Spot seine Uhr zeigt.
3. Die Frage `adb über WLAN wieder einschalten (danach kann das Kabel ab)?` mit `J` beantworten. Die neue Adresse wird gespeichert.

Von Hand:

```bash
adb tcpip 5555
adb connect 192.168.x.y:5555
```

> [!TIP]
> Gib dem Spot in deinem Router eine feste IP-Adresse (DHCP-Reservierung), dann bleibt die gespeicherte Adresse gültig.
> LineageOS 18.1 hat **keinen** Schalter „ADB über Netzwerk“. Damit adb über WLAN Neustarts übersteht, beantworte die
> Frage `adb über WLAN dauerhaft einschalten, auch nach Neustarts?` mit `J`, oder setz es von Hand (als root):
> `adb root`, dann `adb shell setprop persist.adb.tcp.port 5555`. Rückgängig mit `adb shell setprop persist.adb.tcp.port ""`.

**Nach `./install.sh button` oder `button-off`.** Beide starten den Spot neu, danach ist adb über WLAN aus, wie nach
jedem Neustart. Der Installer sagt das vor dem Neustart und wartet dann auf den Spot. Kommt er über USB zurück, wartet
der Installer, bis Android fertig hochgefahren ist und das WLAN des Spot eine Adresse hat (bis zu 30 s), und fragt erst
dann einmal `adb über WLAN wieder einschalten (danach kann das Kabel ab)?`. Steck dafür das USB-Kabel an. Ist adb
über WLAN dauerhaft eingeschaltet, brauchst du kein Kabel: Der Spot ist nach dem Hochfahren von selbst wieder unter
`192.168.x.y:5555` erreichbar, und der Installer verbindet sich.

<a id="more-than-one-device"></a>

### Mehr als ein Gerät

Meldung: `Mehr als ein Android-Gerät ist verbunden.` Steck die anderen ab oder wähl den Spot mit
`--device <seriennummer>` (USB) oder `--device 192.168.x.y:5555` (WLAN). `adb devices -l` zeigt, was verbunden ist.

Das passiert auch mit **einem** Spot: Nach der Phase `setup` kann er doppelt verbunden sein, über USB und über WLAN.
`adb devices` zeigt dann zwei Zeilen, eine Seriennummer mit `device` und `192.168.x.y:5555` mit `device`. Deine eigenen
`adb shell …`-Befehle brechen dann mit `adb: more than one device/emulator` ab, und Phasen, die über USB beginnen (etwa
`setup`), warten mit der Meldung oben. Eins davon hilft:

1. Zieh das USB-Kabel ab (das Netzteil bleibt drin). Alles nach `setup` läuft über WLAN.
2. Oder trenn die WLAN-Verbindung vorerst: `adb disconnect 192.168.x.y:5555`.
3. Oder nenn das Gerät in deinen eigenen Befehlen: `adb -s 192.168.x.y:5555 shell …`.

<a id="apps-and-login"></a>

## Apps und Anmeldung

<a id="aurora-install-hangs"></a><a id="aurora-store-hangs-while-installing"></a>

### Aurora-Installation hängt

Auf diesem ROM hängt die Installationsbestätigung von Aurora Store manchmal. Der Installer wartet bis zu 10 Minuten auf
die App und bietet dann einen Notweg an: Er nimmt die Dateien, die Aurora schon heruntergeladen hat, und installiert sie direkt per adb.

1. Die Frage `Notweg jetzt versuchen?` mit `J` beantworten.
2. Der Notweg braucht **„Debugging als Root“** ([siehe oben](#debugging-als-root-ist-aus)) und `apksigner` aus den
   Android SDK build-tools. Damit prüft er, dass alle Teile der App dieselbe gültige Signatur haben.

| Meldung | Was du tun kannst |
|---|---|
| `Aurora hat <pkg> noch nicht heruntergeladen.` | In Aurora „Installieren“ tippen, warten, bis der Download fertig ist, dann `./install.sh apps` noch einmal starten. |
| `Der Notweg braucht apksigner (Android SDK build-tools)` | `apksigner` wie unten beschrieben installieren, dann `./install.sh apps` noch einmal starten. |
| `Kein armeabi-v7a-Split gefunden` | Diese App-Version läuft evtl. nicht auf dem Spot (32-Bit-ARM). Versuch es später noch einmal, eine neuere Version hat ihn vielleicht. |
| `Die Split-APKs haben nicht alle dieselbe gültige Signatur - keine Installation.` | Den Dateien ist nicht zu trauen, deshalb wurde nichts installiert. Versuch es später noch einmal; passiert es wieder, frag nach Hilfe. |

Zum ersten Mal in Aurora: Geh durch die Startbildschirme und wähl den **„Anonym“**-Login. Ein Google-Konto brauchst du nicht.

**So kommst du an `apksigner`.** Der Installer sucht `apksigner` in deinem Suchpfad oder im neuesten Ordner
`build-tools/<version>/` eines Android SDK in `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `~/Library/Android/sdk` (macOS) oder
`~/Android/Sdk` (Linux). Dieser SDK-Ordner muss auch einen Ordner `platforms/` enthalten. `apksigner` ist ein
Java-Programm, du brauchst also auch JDK 17 oder neuer. Zwei Wege auf dem Mac (keiner wurde für diese Anleitung auf
einem frischen Mac ausprobiert):

1. **Mit Android Studio** (am einfachsten): [Android Studio](https://developer.android.com/studio) installieren,
   einmal starten und den Einrichtungsassistenten das SDK laden lassen. Es landet in `~/Library/Android/sdk`, mit
   build-tools und einer Plattform. Dann Java installieren: `brew install openjdk@17`.
2. **Ohne Android Studio**, alles in einem Terminal-Fenster:

   ```bash
   brew install openjdk@17
   brew install --cask android-commandlinetools
   export JAVA_HOME="$(brew --prefix openjdk@17)"
   export ANDROID_HOME="$(brew --prefix)/share/android-commandlinetools"
   sdkmanager "build-tools;36.0.0" "platforms;android-30"
   ./install.sh apps
   ```

   `ANDROID_HOME` gilt nur für dieses Terminal-Fenster. In einem neuen Fenster setzt du es vor dem Installer noch einmal.

`./install.sh doctor` zeigt `[ok] apksigner: …`, sobald er gefunden wird.

<a id="login-problems"></a><a id="the-login-link-does-not-open"></a>

### Probleme bei der Anmeldung

**Claude** meldet dich mit einem Link aus einer E-Mail an („Magic Link“). Der Link muss **auf dem Spot** geöffnet werden:

1. Auf dem Spot in der Claude-App „mit E-Mail fortfahren“ wählen und deine Adresse eintippen.
2. Am Computer die E-Mail öffnen. Rechtsklick auf den Anmelde-Button und den Link kopieren. Nicht anklicken.
3. Starten:

   ```bash
   ./install.sh open-link
   ```

4. Den Link einfügen und Enter drücken. Du siehst den Text nicht. Der Link wird nirgends gespeichert.
5. Schau auf den Spot: Die App öffnet sich und schließt die Anmeldung ab.

| Problem | Was du tun kannst |
|---|---|
| `Das sieht nicht nach einem Link aus (muss mit https:// beginnen).` | Den ganzen Link kopieren, ab `https://`. |
| Die App meldet, der Link sei ungültig oder abgelaufen | Eine neue E-Mail anfordern und den neuen Link sofort benutzen. |

**ChatGPT** meldet dich mit E-Mail und einem Code an, den du auf dem Spot eintippst. „Mit Google fortfahren“ braucht die
Google-Dienste und klappt nicht. Tippen auf dem kleinen runden Display ist mühsam; `scrcpy` zeigt den Spot auf deinem
Computer, dann nimmst du deine Tastatur:

```bash
brew install scrcpy
scrcpy                          # über WLAN: scrcpy -s 192.168.x.y:5555
```

**Mikrofon:** Fragt die Assistenten-App nach dem Mikrofon, erlaube es. Die Phase `apps` kann es dir auch gleich freigeben.

<a id="the-app-release-cannot-be-downloaded"></a>

### Das App-Release lässt sich nicht laden

Die Phasen `voice` und `clock` laden `spot-voice.apk`, `spot-clock.apk` und `SHA256SUMS` aus dem neuesten
[GitHub-Release](https://github.com/Nachtfux/Echo_spot_second_life/releases) dieses Projekts. Klappt das nicht,
hält der Installer an mit:

```
[xx] Konnte das App-Release nicht von GitHub laden: https://github.com/Nachtfux/Echo_spot_second_life/releases/latest/download
     Kein Internet oder noch kein Release veröffentlicht. Die Apps lassen sich selbst bauen: --from-source anhängen
```

1. Prüf die Internetverbindung deines Computers und starte dieselbe Phase noch einmal.
2. Öffne die Release-Seite im Browser. Steht dort noch kein Release, bau die Apps selbst. Das braucht JDK 17 und das
   Android SDK; `./install.sh build` sagt dir, was fehlt und wie du es bekommst:

   ```bash
   ./install.sh voice clock --from-source
   ```

3. Hast du die Apps schon einmal gebaut (`dist/spot-voice.apk`), bietet der Installer an, sie zu nehmen:
   `Stattdessen das lokal gebaute dist/spot-voice.apk nehmen? [J/n]`.

<a id="voice-assistant"></a>

## Sprachassistent

<a id="accessibility-service-turned-off-by-android"></a>

### Android hat die Bedienungshilfe abgeschaltet

Spot Voice braucht seine Bedienungshilfe (in den Einstellungen heißt sie **„Spot Voice Auto-Tap“**). Damit tippt es den
Sprachmodus-Button an, schaltet das Mikrofon des Assistenten stumm (in der Pause, und im Halbduplex, solange er spricht)
und merkt, wann ein Gespräch vorbei ist.

**Anzeichen:** Der Assistent öffnet sich, aber der Sprachmodus startet nicht; der Spot kehrt nicht zur Uhr zurück;
die mittlere Taste tut nichts; „spiel …“ startet Spotify nicht (Log `"result":"disabled"`);
verify zeigt `✗ Bedienungshilfe aktiviert`; die App Spot Voice zeigt „Bedienungshilfe: nein“; im Log steht `a11y=false`.

**Warum Android sie abschaltet:**

- Spot Voice wurde **zwangsweise beendet** (Einstellungen > Apps & Benachrichtigungen > Spot Voice > Beenden erzwingen, oder `am force-stop`).
- Spot Voice wurde **deinstalliert und neu installiert**, zum Beispiel nachdem der Installer
  `Ein älteres ai.pocket.heyclaude mit anderer Signatur ist installiert.` gemeldet und du
  `Deinstallieren (seine Einstellungen gehen verloren) und neu installieren?` mit `J` beantwortet hast (das passiert, wenn
  du zwischen der Release-APK und einer selbst gebauten wechselst). Auch das Installieren von Spot Clock mit einer anderen
  Signatur kann es entfernen: Der Installer fragt dann
  `ai.pocket.heyclaude deinstallieren (seine Einstellungen gehen verloren) und ai.pocket.spotclock installieren?`.
- Die Bedienungshilfe ist **abgestürzt**. Die Einstellungen markieren sie dann als nicht funktionsfähig.

**Lösung:**

1. Die Phase `voice` starten. Sie merkt, dass die Bedienungshilfe fehlt, und fragt `Bedienungshilfe für Spot Voice jetzt per adb aktivieren? [j/N]`:

   ```bash
   ./install.sh voice
   ```

2. Oder auf dem Spot: Einstellungen > Bedienungshilfen > **Spot Voice Auto-Tap**, einschalten und mit „Zulassen“ bestätigen.
3. Prüfen:

   ```bash
   adb shell settings get secure enabled_accessibility_services
   ```

   Die Ausgabe muss `ai.pocket.heyclaude/ai.pocket.heyclaude.launch.VoiceModeA11yService` enthalten.

<a id="voice-button-not-found"></a><a id="voice-mode-does-not-start"></a><a id="chatgpt-buttons-are-not-found"></a>

### Sprachmodus-Button wird nicht gefunden

Der Assistent öffnet sich, aber der Sprachmodus startet nicht. Im Log stehen Zeilen wie diese:

```
A11y: try 1/8: no node matches (?i)voice|sprach|stimm|sound ?wave|audio
A11y: 42 candidate nodes (of 180):
  cand[0] ImageView desc="…" [click] [0,0][48,48]
A11y: giving up auto-tap after 8 tries; set claude_voice_button_pattern to a label above
```

Spot Voice sucht den Sprachmodus-Button über seine Beschriftung. Wurde die App aktualisiert und die Beschriftung hat
sich geändert, oder verdeckt ein Dialog (Update-Hinweis, Anmeldung) den Chat, schlägt die Suche fehl.

1. Öffne den Assistenten auf dem Spot und prüf, dass sein normaler Chat-Bildschirm zu sehen ist (kein Dialog, angemeldet).
2. Lass dir die Beschriftungen von allem auf dem Bildschirm ausgeben:

   ```bash
   adb logcat -c
   adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude
   adb logcat -d -s HeyClaude > nodes.txt
   ```

3. Such in `nodes.txt` den Sprachmodus-Button und sein `desc="…"`.
4. Mach dasselbe noch einmal bei geöffnetem Sprachmodus, um die Beschriftungen der Buttons für Stummschalten, Stummschaltung aufheben und Beenden zu sehen.

> [!NOTE]
> **Die ChatGPT-Unterstützung ist neu und weniger getestet als Claude.** Die ChatGPT-Beschriftungen in `Assistant.kt` werden
> gerade noch auf dem Gerät abgestimmt. Klappen Sprachmodus, Stummschalten oder Beenden mit ChatGPT nicht, eröffne bitte
> ein Issue mit den passenden `desc="…"`-Zeilen aus der Ausgabe (vorher Privates entfernen).

**Schnelltest mit einer eigenen Beschriftung (für Fortgeschrittene, braucht „Debugging als Root“).** Spot Voice liest drei
Überschreibungen aus seiner Einstellungsdatei `shared_prefs/hey_claude.xml`: `<id>_voice_button_pattern`,
`<id>_new_chat_pattern` und `<id>_package`. `<id>` ist dabei `claude` oder `chatgpt`. Der Wert ist ein regulärer Ausdruck.

1. Die App beenden und ihre Einstellungsdatei auf den Computer kopieren:

   ```bash
   adb root
   adb shell am force-stop ai.pocket.heyclaude
   adb pull /data/data/ai.pocket.heyclaude/shared_prefs/hey_claude.xml
   ```

2. `hey_claude.xml` öffnen und vor `</map>` eine Zeile mit der gefundenen Beschriftung einfügen:

   ```xml
   <string name="chatgpt_voice_button_pattern">(?i)sprachmodus|voice mode</string>
   ```

   In XML schreibst du `&` als `&amp;` und `<` als `&lt;`.
3. Die Datei in die vorhandene Datei zurückschreiben (so bleiben Besitzer und Sicherheitslabel erhalten), dann die Phase `voice` starten:

   ```bash
   adb push hey_claude.xml /data/local/tmp/hey_claude.xml
   adb shell 'cat /data/local/tmp/hey_claude.xml > /data/data/ai.pocket.heyclaude/shared_prefs/hey_claude.xml && rm /data/local/tmp/hey_claude.xml'
   ./install.sh voice
   ```

   Das zwangsweise Beenden hat die Bedienungshilfe abgeschaltet; antworte `j`, wenn die Phase `voice` fragt, ob sie sie aktivieren soll.
4. Ohne Sprechen testen:

   ```bash
   adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW
   ```

Grenzen der Überschreibung: Die eingebaute Ausschlussliste (Diktat, Vorlesen, Stummschalten, Beenden …) gilt weiter, und die
Beschriftungen für Stummschalten, Stummschaltung aufheben und Beenden lassen sich nicht überschreiben. Dafür änderst du das
Profil in `apps/voice/app/src/main/java/ai/pocket/heyclaude/Assistant.kt` und baust die App selbst
(`./install.sh voice --from-source`), siehe [Kapitel 10](10-architecture.md#einen-weiteren-assistenten-hinzufügen).

<a id="the-spot-wakes-up-by-itself"></a>

### Der Spot wacht von selbst auf

Das Display geht an und der Assistent öffnet sich, obwohl niemand das Wake-Word gesagt hat. Meist kam im Fernsehen, im
Radio oder in einem Gespräch im Raum etwas vor, das ähnlich klang. Das passiert im Wake-Modus `assistant`, in dem das
Wake-Word den Assistenten öffnet.

**Was dich schon schützt:**

- In den Wake-Modi `alexa` und `hey_jarvis` kann kein Wort den Assistenten öffnen; das tut nur die mittlere Taste. Eine
  falsche „Alexa“ kostet einen Signalton; ein Gespräch im Raum danach bekommt keine Antwort. Das ist die zuverlässigste Lösung:
  [Alexa für Befehle, Claude per Taste](05-voice-assistant.md#alexa-für-befehle-claude-per-taste).
- Der Wert muss **4 Fenster hintereinander** über der Schwelle bleiben (320 ms, Stufe „normal“).
- Nach dem Wake-Word hört die Offline-Spracherkennung kurz zu. Hört sie **mehr als zwei Wörter, die kein Befehl sind**,
  hält Spot Voice das für Gerede im Raum: Es bleibt still, und der Assistent öffnet sich **nicht**.
  Dafür braucht es das Vosk-Sprachmodell ([prüfen](#was-verify-meldet)).
- Öffnet sich der Assistent trotzdem und redet niemand mit ihm, endet die Sitzung nach 10 s von selbst, weil der
  Assistent nie geantwortet hat. Antwortet er auf Gerede im Raum, geht das Gespräch nach 10 s ohne Ansprache in die
  Pause (zwei fallende Töne) und endet 60 s später. Jede Sitzung beginnt in einem neuen Chat, es bleibt also nichts hängen.
  Siehe auch [Claude antwortet, obwohl niemand mit ihm redet](#claude-antwortet-obwohl-niemand-mit-ihm-redet).

**Was du tun kannst:**

1. Herausfinden, was passiert ist. Such nach diesen Zeilen:

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Wake word detected|Command heard|false alarm|without a command"
   ```

   `word=` in `Wake word detected (word=…)` zeigt, welches Wort ausgelöst hat.
2. Lass „Alexa“ die Befehle starten und starte den Assistenten mit der mittleren Taste (braucht „Debugging als Root“
   und startet den Spot einmal neu):

   ```bash
   ./install.sh button
   ./install.sh voice --wake alexa
   ```

3. Oder das Wake-Word unempfindlicher machen. Damit läuft die Phase `voice` noch einmal, und der Installer merkt sich die Einstellung für spätere Läufe:

   ```bash
   ./install.sh voice --sensitivity low
   ```

   Oder sofort ohne Installer ändern: in Spot Voice unter **Erweitert** die Empfindlichkeit **Niedrig** wählen, oder per
   Broadcast (der Zuhör-Dienst muss laufen):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 5
   ```

   `--sensitivity low` macht auch „Alexa“ strenger (0,5 / 4 Fenster). Per Broadcast: `--ef cmd_wake 0.5 --ei cmd_frames 4`.
4. Stell den Spot weiter weg vom Fernseher oder Lautsprecher. Von dort kommen die meisten Fehlauslösungen.
5. Spot Voice zeigt im Modus `assistant` `alexa_v0.1 (fallback)`? Dann ist das Wake-Word des Assistenten **„Alexa“**, und
   das fällt im Fernsehen oft. Starte `./install.sh voice` noch einmal, damit die trainierten Modelle auf den Spot kommen;
   siehe [Kapitel 8](08-wakeword-training.md). (`alexa_v0.1 (commands)` ist das Befehlswort des Modus `alexa` und öffnet nichts.)
6. Ein bestimmtes Wort bei dir zu Hause löst immer wieder aus? Trag es als Negativphrase ein und trainiere dein eigenes Modell
   ([Kapitel 8](08-wakeword-training.md#negativphrasen)).
7. Zuhören für eine Weile abschalten: In Spot Voice unter **Erweitert** → **Diagnose** den Schalter **Zuhören** ausschalten,
   oder in der Benachrichtigung von Spot Voice auf **„Ausschalten“** tippen. Wieder ein: derselbe Schalter, oder auf der
   Startseite auf **Zuhören ist aus** tippen. Ist die mittlere Taste eingerichtet,
   hält der Wake-Modus `off` das Mikrofon außerhalb von Gesprächen geschlossen: `--es wake_mode off`.

Gemessen für „Hey Claude“ und „Hey ChatGPT“ (Fehlauslösungen in 10,7 Stunden echter Audioaufnahmen; Trefferquote an künstlichen Clips):

| `--sensitivity` | Schwelle / Fenster | Hey Claude: Trefferquote | Fehlauslösungen/h | Hey ChatGPT: Trefferquote | Fehlauslösungen/h |
|---|---|---|---|---|---|
| `high` | 0,6 / 3 | 63 % | 0,93 | 79 % | 0,65 |
| `normal` (Standard) | 0,6 / 4 | 55 % | 0,28 (etwa alle 3,5 Stunden einmal) | 73 % | 0,19 (etwa alle 5 Stunden einmal) |
| `low` | 0,6 / 5 | 45 % | 0 in 10,7 Stunden | 67 % | 0,09 |

Mehr zu diesen Zahlen: [Kapitel 8](08-wakeword-training.md#empfindlichkeit-was-die-zahlen-auf-dem-spot-bedeuten).
Die Zahlen für „Alexa“ und „Hey Jarvis“ stehen in [Kapitel 5](05-voice-assistant.md#fehlauslösungen).

<a id="wake-word-not-recognised"></a><a id="the-wake-word-does-not-react"></a>

### Wake-Word wird nicht erkannt

1. Hört Spot Voice zu? Öffne Spot Voice: Die Startseite zeigt **Hört auf „Alexa“** (oder „Hey Claude“) mit einem
   orange atmenden Ring, und die Benachrichtigung von Spot Voice zeigt dasselbe, zum Beispiel
   `Hört auf „Alexa“ · Claude: mittlere Taste`. Steht dort **Zuhören ist aus**, oder ist der Ring rot, siehe
   [Spot Voice hört nicht mehr zu](#spot-voice-hört-nicht-mehr-zu). Kommt das Wort an, atmet der Lichtring am Rand der
   Uhr orange; bleibt er aus, hat Spot Voice das Wort nicht erkannt.
2. Auf welches Wort wartet Spot Voice? Das hängt vom [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste) ab.
   Die Startseite von Spot Voice zeigt ihn: **Hört auf „Alexa“** (Modi `alexa` und `hey_jarvis`), **Hört auf „Hey Claude“**
   (Modus `assistant`) oder **Aktivierungswort aus** (Modus `off`: Das Mikrofon ist zu, nur die mittlere Taste wirkt).
   Das geladene Modell steht unter **Erweitert** → **Diagnose** → **Modell**: `alexa_v0.1 (commands)` im Modus `alexa`,
   `hey_claude (external)` im Modus `assistant`. Steht im Modus `assistant` `alexa_v0.1 (fallback)`, ist das Wake-Word
   „Alexa“: `./install.sh voice` starten (und für ChatGPT siehe [Kapitel 8](08-wakeword-training.md)).
3. Sprich in Richtung Spot, aus normalem Abstand, und mach nach dem Wort eine kurze Pause. Am besten klappt „Alexa“
   allein; „Hey Alexa“ wird öfter überhört. Wie gut „Alexa“ dich auf einem echten Spot hört, wird noch getestet.
4. Empfindlicher stellen (mehr Fehlauslösungen, siehe Tabelle oben). Das senkt auch das Befehlswort auf 0,5 / 2 Fenster:

   ```bash
   ./install.sh voice --sensitivity high
   ```

   Oder in Spot Voice unter **Erweitert** die Empfindlichkeit **Hoch** wählen. Nur „Alexa“, per Broadcast:
   `--ef cmd_wake 0.5 --ei cmd_frames 2`.

5. Das Mikrofon testen: In Spot Voice **Erweitert** → **Mikrofon testen** öffnen. Hört Spot Voice gerade zu, tipp auf
   **Pausieren und testen**; danach startet das Zuhören von selbst wieder. Der Ring zeigt, wie laut es ist, und
   **Erkannt** erscheint, wenn das Wort ankommt. Die genauen Werte (Erkennung jetzt, bisher höchste) stehen in der **Diagnose**.
6. Die Startseite zeigt **Das Mikrofon hört nur Stille** (in der Diagnose: „hört nur Stille – start das Zuhören neu“):
   Tipp auf den Status, das startet das Zuhören neu.
7. Mit deiner Stimme immer noch schlecht? Trainiere dein eigenes Modell und teste es mit Aufnahmen deiner Stimme
   ([Kapitel 8](08-wakeword-training.md#mit-deiner-eigenen-stimme-testen)).

<a id="the-spot-beeps-but-nothing-opens"></a>

### Der Spot piept, aber nichts öffnet sich

Nach dem Wake-Word hört Spot Voice etwa zwei Sekunden auf einen Offline-Sprachbefehl. Die Karte auf der Uhr zeigt, was es gehört hat ([Kapitel 7](07-clock.md#die-infokarte-was-spot-voice-gehört-hat)). Was danach passiert:

| Du hörst | Bedeutung |
|---|---|
| zwei kurze, steigende Töne, dann öffnet sich der Assistent | Modus `assistant`: Es wurde nichts oder nur eine kurze Antwort gesagt, also startet der Sprachmodus. |
| nur den Signalton, dann nichts | Modi `alexa` und `hey_jarvis`: Nach dem Wort wurde nichts gesagt. „Alexa“ öffnet nie den Assistenten; dafür drückst du die mittlere Taste. |
| nach „Alexa“ gar nichts | Modi `alexa` und `hey_jarvis` ohne das Vosk-Sprachmodell: Das Wort hat ausgelöst (Log `Word without a command -> nothing to do`), aber es kann kein Sprachbefehl folgen, deshalb bleibt Spot Voice still. `./install.sh voice --force` kopiert das Modell (Zeile `Vosk-Sprachmodell auf dem Spot` in [verify](#was-verify-meldet)). |
| den Signalton, du sprichst, dann Stille | Wörter ohne Befehl (Modi `alexa` und `hey_jarvis`: beliebige Wörter; Modus `assistant`: mehr als zwei), die als Gerede im Raum gelten und ignoriert werden. |
| einen kurzen Satz („Okay, Timer für fünf Minuten.“) oder einen kurzen Ton nach oben | Ein Sprachbefehl wurde verstanden und ausgeführt. |
| „Das habe ich leider nicht verstanden.“ | Die Wörter klangen wie ein Befehl, ergaben aber keinen. Nimm eine Formulierung aus [Kapitel 6](06-voice-commands.md). |
| einen Fehlersatz („Diesen Sender habe ich leider nicht gefunden.“) oder einen leisen Ton nach unten | Ein Befehl ist gescheitert (Sender nicht gefunden, Spotify fehlt, kein Internet). Sind die gesprochenen Antworten aus, hörst du nur den Ton. |

Also: Im Modus `alexa` startest du den Assistenten mit der mittleren Taste. Im Modus `assistant` sag **„Hey Claude“**, warte auf den Sprachmodus und sprich dann mit Claude. Sagst du „Hey Claude, wie weit ist der
Mond entfernt?“ in einem Atemzug, hört Spot Voice einen Satz, der kein Befehl ist, und ignoriert ihn. Einen Satz, der
zufällig ein Sprachbefehl ist („Hey Claude, wie wird das Wetter morgen?“), beantwortet der Spot selbst, und Claude
öffnet sich nicht.
`Command heard: '…'` im [Log](#logs-sammeln) zeigt, was Spot Voice verstanden hat.

<a id="assistant-interrupts-itself"></a><a id="the-assistant-hears-itself"></a>

### Der Assistent unterbricht sich selbst

Ohne Echounterdrückung hört der Assistent seine eigene Stimme aus dem Lautsprecher und unterbricht sich selbst. Dagegen
gibt es zwei Wege:

- **Echounterdrückung** (Vollduplex): `./install.sh voice` schaltet den Echofilter des Audiotreibers ein, den LineageOS
  abgeschaltet ausliefert ([Kapitel 5](05-voice-assistant.md#die-echounterdrückung-dem-assistenten-ins-wort-fallen)).
  Dann hört der Assistent sich nicht selbst, und du kannst ihm ins Wort fallen.
- **EchoGuard im Halbduplex**: Er beobachtet, was der Lautsprecher ausgibt, tippt den Stummschalt-Button des Assistenten an,
  solange der spricht, und hebt die Stummschaltung danach wieder auf.

1. Such nach diesen Logzeilen:

   ```bash
   adb logcat -s HeyClaude | grep EchoGuard
   ```

   - `EchoGuard on (claude, visualizer=true, duplex=full, …)` oder `duplex=half` am Anfang eines Gesprächs.
   - Im Halbduplex: `EchoGuard: Claude speaks -> mic muted` und `EchoGuard: Claude done -> mic open`, während er arbeitet.
2. Kein `EchoGuard on`? Dann ist die Bedienungshilfe aus, siehe [oben](#android-hat-die-bedienungshilfe-abgeschaltet).
3. `duplex=full`, aber der Assistent unterbricht sich trotzdem? Prüf, ob der Echofilter läuft:

   ```bash
   adb shell dumpsys media.audio_flinger | grep "Acoustic Echo Canceler"
   ```

   Keine Ausgabe: Der Echofilter ist aus. Starte `./install.sh voice` noch einmal und antworte `j`. Bis dahin stellst du
   auf Halbduplex:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ez duplex false
   ```

4. `duplex=half`, `EchoGuard on`, aber nie `mic muted`? Die Beschriftung des Stummschalt-Buttons wurde nicht gefunden. Für
   ChatGPT werden die Beschriftungen noch abgestimmt; lass sie dir wie unter
   [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden) bei geöffnetem Sprachmodus ausgeben.
5. `visualizer=false`: Spot Voice kann den Pegel des Lautsprechers nicht lesen und nimmt ein gröberes Signal. Dreh die Lautstärke etwas herunter.
6. Du hast das Mikrofon in der App selbst stummgeschaltet: Das macht EchoGuard nie rückgängig. Hebe die Stummschaltung selbst auf.

> [!NOTE]
> Ohne Echounterdrückung arbeitet EchoGuard halbduplex: Solange der Assistent spricht, hört er dich nicht. Sag „Hey Claude“,
> um ihn zu unterbrechen. Siehe auch [Kann ich den Assistenten unterbrechen?](#kann-ich-den-assistenten-unterbrechen)

<a id="conversation-does-not-end"></a>

### Das Gespräch endet nicht

Ein Gespräch endet, wenn eins davon passiert:

| Weg | Details |
|---|---|
| Stoppwort-Modell | „Danke Claude“, „Claude stopp“, „Stopp Claude“, „Tschüss Claude“, „Sei still Claude“ („Danke ChatGPT“, „ChatGPT stopp“, „thanks ChatGPT“). Läuft auf dem eigenen Mikrofon des Spot und wirkt immer, auch während der Assistent spricht und in der Pause. |
| Transkript | eine Verabschiedung mit Namen („Thank you Claude“, „Bye ChatGPT“), ein ganzer Satz, der nur „Stopp.“ oder „Sei still!“ sagt, oder der Assistent sagt „Okay, ich bin still.“ oder „Tschüss!“. Klappt nur, solange der Assistent dich hört: mit Echounterdrückung immer, im Halbduplex nur, solange er gerade nicht spricht. |
| 60 s Pause | Redet 10 s niemand mit dem Assistenten, geht das Gespräch in die Pause (zwei fallende Töne) und endet 60 s später. „Niemand redet mit ihm“ heißt: Der Assistent spricht nicht, im Transkript erscheint kein neuer Text, niemand sagt „Hey Claude“. Es heißt nicht: Stille im Raum. Hat der Assistent nie geantwortet, endet es nach 10 s. |
| Mittlere Taste | nach `./install.sh button`: Ein kurzer Druck beendet das Gespräch (drei fallende Töne), 1 s gedrückt halten schaltet das Display aus. Ohne die Phase `button` ist sie die Ein/Aus-Taste: Das Display geht aus, und das Gespräch endet. |
| Der eigene Beenden-Button des Assistenten, oder zum Startbildschirm gehen | der Spot kehrt zur Uhr zurück. |
| 30 Minuten | die Obergrenze für eine Sitzung. |

„Hey Claude“ beendet ein Gespräch nicht mehr: Es heißt „hör mir zu“ (weiter nach der Pause, den Assistenten unterbrechen).
Das alte Verhalten bekommst du, wenn du `--es wake_in_session end` mit `SET_THRESHOLD` schickst
([Kapitel 5](05-voice-assistant.md#das-gespräch-einstellen)).

Endet es nicht:

1. Drück die **mittlere Taste oben** (nach der Phase `button` kurz, sonst ist sie die Ein/Aus-Taste) oder sag
   „Danke Claude“. `Center button -> end conversation` im [Log](#logs-sammeln) zeigt, dass der Druck angekommen ist.
2. Geräusche im Raum allein halten ein Gespräch nicht offen. Transkribiert der Assistent aber, was im Raum gesagt wird, und
   antwortet darauf, erscheint immer wieder neuer Text, und das zählt als Ansprache. Siehe
   [Claude antwortet, obwohl niemand mit ihm redet](#claude-antwortet-obwohl-niemand-mit-ihm-redet).
3. **Der Assistent sagt, er melde sich „in 9 Minuten wieder“ (oder Ähnliches).** Dann hat Claude seine eingebaute
   Pausenfunktion benutzt: Auf ein bloßes „Stopp“ oder „Sei still“ schaltet Claude sein eigenes Mikrofon stumm und pausiert,
   statt den Sprachmodus zu schließen. Spot Voice erkennt das bloße „Stopp.“ und Claudes „ich bin still“ und beendet das
   Gespräch. Erscheint keins von beiden, geht das Gespräch nach 10 s in die Pause und endet 60 s später. Jede Sitzung beginnt
   in einem neuen Chat, die Pause taucht im nächsten Gespräch also nicht mehr auf.
4. Such im [Log](#logs-sammeln) nach `EchoGuard: end conversation (…) -> end button`. Steht die Zeile da, aber der
   Sprachmodus bleibt offen, wurde die Beschriftung des Beenden-Buttons nicht gefunden (wahrscheinlich bei ChatGPT): siehe
   [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden).
5. Sicherheitsnetz: Erfährt Spot Voice 31 Minuten lang nicht, dass die Sitzung vorbei ist, beendet es den Sprachmodus selbst
   und hört wieder auf das Wake-Word. Der Sprachmodus wird dabei wirklich beendet und bleibt nicht im Hintergrund offen.

<a id="claude-answers-although-nobody-talks-to-it"></a>

### Claude antwortet, obwohl niemand mit ihm redet

Claude reagiert auf den Fernseher, das Radio oder auf Leute im Raum, die miteinander reden. Der freihändige Sprachmodus
hört alles, solange Claudes Mikrofon offen ist, genau wie am Handy.

**Was der Spot schon tut:**

- Redet 10 s niemand mit Claude, geht das Gespräch in die Pause: zwei fallende Töne, Claudes Mikrofon ist stumm. Geräusche im Raum
  allein halten es nicht offen.
- Sagt Claude, dass es nicht gemeint war („Klingt, als würdest du gerade mit … reden“, „Sounds like you're talking to …“),
  geht das Gespräch sofort in die Pause. Im Log steht `EchoGuard: parked (not_addressed) -> mic muted`.
- Nach 60 s Pause endet das Gespräch.

**Was du tun kannst:**

1. Trag den [Tipp für Claudes persönliche Präferenzen](05-voice-assistant.md#tipp-claude-auf-den-lautsprecher-einstellen) ein.
   Dann antwortet Claude auf Gerede, das nicht ihm gilt, mit „Klingt, als würdest du mit jemandem reden.“, und der Spot
   geht sofort in die Pause.
2. Beende das Gespräch, wenn du fertig bist: „Danke Claude“.
3. Früher in die Pause gehen, zum Beispiel nach 5 s:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ei idle_sec 5
   ```

   Oder beenden statt pausieren: `--ei park_sec 0`.
4. Das Gespräch hat von selbst angefangen? Siehe [Der Spot wacht von selbst auf](#der-spot-wacht-von-selbst-auf).

<a id="stop-claude-is-ignored"></a>

### „Stopp Claude“ wird ignoriert

Zwei Dinge können ein Gespräch beenden: das Stoppwort-Modell auf dem Spot und die Prüfung des Transkripts
([Kapitel 5](05-voice-assistant.md#wake-words-und-stoppwörter)).

1. Schau ins [Log](#logs-sammeln):

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Stop word|end conversation|No stop word model"
   ```

   - `Stop word during conversation (score=…) -> end it` und `EchoGuard: end conversation (stop word) -> end button`,
     aber der Sprachmodus bleibt offen: Der Beenden-Button wurde nicht gefunden, siehe
     [Sprachmodus-Button wird nicht gefunden](#sprachmodus-button-wird-nicht-gefunden).
   - `No stop word model (danke_claude.onnx); …`: Das Stoppwort-Modell fehlt auf dem Spot. Starte `./install.sh voice`; es
     kopiert die Modelle aus `models/`. `./install.sh verify` prüft sie.
   - Gar keine Zeile: Das Stoppwort-Modell hat dich nicht gehört.
2. „Stopp Claude“, „Tschüss Claude“ und „Sei still Claude“ kennt das aktuelle Stoppwort-Modell in `models/`. Liegt ein älteres
   auf dem Spot, kopiert `./install.sh voice` das neue hin.
3. Sag den Satz in einem Zug, mit Namen, in Richtung Spot. Ein bloßes „Stopp“ findet nur die Prüfung des Transkripts. Es klappt
   also nur, solange Claude dich hört (mit Echounterdrückung immer, im Halbduplex nur, solange Claude gerade nicht spricht).
4. Immer noch überhört? Stell das Stoppwort etwas empfindlicher (es beendet ein Gespräch dann öfter versehentlich):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef stop 0.4
   ```

   Am besten hilft ein Stoppwort, das mit deiner eigenen Stimme trainiert ist: [Kapitel 8](08-wakeword-training.md).
5. Bis dahin beendet die mittlere Taste oben das Gespräch immer (nach der Phase `button` mit einem kurzen Druck, sonst
   als Ein/Aus-Taste).

<a id="spot-voice-stopped-listening"></a>

### Spot Voice hört nicht mehr zu

Die Startseite von Spot Voice zeigt **Zuhören ist aus** oder einen roten Ring, auf das Wake-Word erscheint kein
Lichtring auf der Uhr, oder verify zeigt `✗ WakeWordService läuft`.

1. Öffne **Spot Voice** auf dem Spot (auf die Uhr tippen, dann die App). Soll das Zuhören an sein, startet die App es
   beim Öffnen von selbst. Sonst tipp auf den Status: Bei **Zuhören ist aus** schaltet das Tippen es ein, bei einem Fehler
   („Tipp hier für einen Neustart“) startet es das Zuhören neu, und **Mikrofon nicht erlaubt** öffnet die Einrichtung.
2. Oder vom Computer aus (braucht „Debugging als Root“):

   ```bash
   adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
   ```

3. Nach einem Neustart startet Spot Voice von selbst, **außer** du hast es mit „Ausschalten“ in seiner Benachrichtigung
   oder mit dem Schalter **Zuhören** in der Diagnose ausgeschaltet. Diese Entscheidung merkt sich die App; tipp einmal auf
   **Zuhören ist aus**, oder schalte **Zuhören** wieder ein.
4. Was genau fehlt, zeigt **Erweitert** → **Diagnose**: **Zustand**, **Mikrofon**, **Bedienungshilfe**,
   **Über anderen Apps anzeigen** und **Letzter Fehler**. Fehlt ein Recht, führt dich die Einrichtung hin
   ([Kapitel 5](05-voice-assistant.md#die-app-spot-voice)).

<a id="the-middle-button-acts-as-the-power-button-again"></a>

### Die mittlere Taste arbeitet wieder als Ein/Aus-Taste

Ein kurzer Druck auf die mittlere Taste schaltet das Display aus, statt ein Gespräch zu starten, und verify zeigt
`? Tastenbelegung der mittleren Taste nicht aktiv (optional)`. Die Datei `/data/system/devices/keylayout/mtk-kpd.kl` fehlt:

- Die Phase `button` ist noch nicht gelaufen, du hast ihre Frage mit Nein beantwortet (dann gilt sie nicht als erledigt,
  und der nächste `./install.sh`-Lauf bietet sie wieder an), oder du hast `./install.sh button-off` gestartet,
- oder `/data` wurde gelöscht, zum Beispiel durch ein Zurücksetzen auf Werkseinstellungen oder ein neues Flashen von
  LineageOS. Dort liegt die Datei.

**Lösung:**

1. Die Phase noch einmal starten. Sie braucht „Debugging als Root“ und startet den Spot neu
   ([danach ist adb über WLAN aus](#adb-per-wlan-nach-einem-neustart-weg)):

   ```bash
   ./install.sh button
   ```

2. Prüfen:

   ```bash
   adb shell dumpsys input | grep KeyLayoutFile
   ```

   Eine der Zeilen muss `/data/system/devices/keylayout/mtk-kpd.kl` zeigen.

**Die Taste tut gar nichts** (weder Display noch Gespräch)? Die Tastenbelegung wirkt, aber die Bedienungshilfe, die die
Taste abfängt, ist aus: siehe [Android hat die Bedienungshilfe abgeschaltet](#android-hat-die-bedienungshilfe-abgeschaltet).
Die Zeilen `Center button -> …` im Log gibt es nur, solange sie läuft.

Solange die Taste nicht funktioniert, lassen dir die Wake-Modi `alexa`, `hey_jarvis` und `off` nur die App Spot Voice, um
den Assistenten zu starten. Stell bei Bedarf zurück: `./install.sh voice --wake assistant`.

<a id="other-echo-devices-answer-alexa-too"></a>

### Andere Echo-Geräte antworten auch auf „Alexa“

Im Wake-Modus `alexa` hört ein Amazon Echo im selben Raum „Alexa“ ebenfalls und antwortet oder führt den Befehl selbst
aus. Nimm das andere vortrainierte Wort, „Hey Jarvis“:

```bash
./install.sh voice --wake hey_jarvis
```

Oder in der App Spot Voice: **„Wake-Word“** → Hey Jarvis. Oder per Broadcast:
`adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode hey_jarvis`.
Dann sagst du „Hey Jarvis … stell einen Timer auf fünf Minuten“. „Hey Jarvis“ arbeitet wie „Alexa“: Es startet nur
Sprachbefehle. Auf dem Validierungsaudio von openWakeWord hat es beim Standard 0,5 / 3 0,19-mal pro Stunde fälschlich
ausgelöst ([Kapitel 5](05-voice-assistant.md#fehlauslösungen)). Wie „Alexa“ ist es ein vortrainiertes englisches Modell;
wie oft es dich auf einem echten Spot überhört, wurde noch nicht gemessen.

<a id="voice-commands"></a>

## Sprachbefehle

<a id="voice-commands-misunderstood"></a><a id="voice-commands-are-not-recognised"></a>

### Sprachbefehle werden falsch verstanden

Sprachbefehle erkennt der Spot offline mit einem kleinen Vosk-Modell (deutsch oder englisch). Sie sind kurz: Warte nach
dem Wake-Word auf den Signalton, fang innerhalb von etwa 2 Sekunden an und bleib unter etwa 8 Sekunden.
Alle Befehle: [Kapitel 6](06-voice-commands.md).

1. Nachsehen, was verstanden wurde:

   ```bash
   adb logcat -s HeyClaude | grep -E "Command heard|Grammar pass|Voice command|sounds like a command"
   ```

   `Grammar pass: … (accepted: …)` heißt: Der zweite Durchgang mit den Befehlswörtern hat einen verhörten Befehl
   korrigiert; `rejected` heißt: Er hat nichts Besseres gefunden. Namen von Künstlern, Liedern und Sendern kommen nie
   aus diesem Durchgang.

2. Die Befehlssprache prüfen. Die Startseite von Spot Voice zeigt die **Sprache**, und unter **Erweitert** → **Diagnose**
   steht bei **Sprachbefehle (vosk-de)** `vorhanden`. So stellst du den Spot und die Befehle auf Englisch um:

   ```bash
   ./install.sh setup voice --lang en
   ```

   Nur die Befehlssprache, ohne Installer:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang en
   ```

   Das Vosk-Modell dieser Sprache muss auf dem Spot liegen (`./install.sh voice` bringt es hin).
3. `Voice commands off: no Vosk model in …`: `./install.sh voice --force` starten. Ohne das Modell geben „Alexa“ und
   „Hey Jarvis“ gar keinen Signalton, weil kein Befehl folgen könnte.
4. Den Textparser ohne Sprechen testen. Der Befehl wird dabei wirklich ausgeführt (hier: ein Timer über 5 Minuten):

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer fünf minuten"
   ```

   Das Log zeigt `Test command 'timer fünf minuten' (de) -> Timer(300s)`. `HEARD` mit demselben `--es text` geht
   den ganzen Weg nach „Alexa“, einschließlich der Entscheidung „nicht verstanden“ oder „Fehlalarm“.
5. Sprich deutlich und einfach. Einzeln gesprochene Buchstaben werden zusammengezogen: Aus „s w r drei“ wird „swr3“.
6. Ein unvollständiger Satz („spiel …“, „stell einen Timer auf …“) wartet bis zu 4 Sekunden länger auf den Rest. Sag
   ihn in einem Zug, oder sprich ihn in diesen Sekunden zu Ende.

<a id="spot-voice-runs-as-two-processes"></a>

### Spot Voice läuft in zwei Prozessen

`adb shell ps -A | grep heyclaude` zeigt zwei Einträge: `ai.pocket.heyclaude` und `ai.pocket.heyclaude:grammar`. Das ist
normal. Der zweite ist ein Hilfsprozess für den zweiten Erkennungsdurchgang mit den Befehlswörtern
([oben](#sprachbefehle-werden-falsch-verstanden)). Die Vosk-Bibliothek stürzt dabei auf dem Spot gelegentlich ab (in
Tests ein- bis dreimal in rund 40 Durchgängen). Im eigenen Prozess beendet so ein Absturz nur den Helfer, nicht das
Zuhören, und der Befehl geht trotzdem nicht verloren.

- Im Log steht dann `Grammar helper crashed (…) after … ms -> first pass kept`: Der Befehl wurde mit der ersten Lesart
  ausgewertet, und der Helfer startet nach etwa einer Sekunde von selbst neu. Bis er sein Modell wieder geladen hat
  (etwa 5 Sekunden), steht bei einem Befehl, der den zweiten Durchgang bräuchte, `Grammar helper unavailable (…) -> first pass kept`.
- Der Helfer hält eine zweite Kopie des Sprachmodells im Speicher (etwa 100 MB). Nach 30 Minuten ohne Anfrage gibt er
  sie frei und darf sich beenden; dann siehst du nur einen Prozess. Braucht der nächste Befehl den zweiten Durchgang,
  startet der Helfer wieder; für diesen einen Befehl bleibt es bei der ersten Lesart.
- Du musst nichts tun. Die Aufnahme geht nur im Arbeitsspeicher an den Helfer und wird nie gespeichert.

<a id="radio-station-not-found"></a>

### Radiosender wird nicht gefunden

Der Spot sagt „Diesen Sender habe ich leider nicht gefunden.“, und im Log steht `No station for '…' (…)`. Sender werden
über ihren Namen bei [radio-browser.info](https://www.radio-browser.info) in einer weltweiten Suche gefunden; unter den
Treffern kommen Sender aus dem Land der Befehlssprache zuerst (deutsche Befehle: Deutschland; englische Befehle: das
Land der Spracheinstellung des Spot).

1. Sag „Radio“ vor dem Namen („spiel Radio SWR drei“, „radio BBC one“). Mit nur „spiel <name>“ fragt der Spot das
   Verzeichnis nur, wenn der Name nach einem Sender aussieht (ein Senderwort wie „Radio“, „FM“ oder „Antenne“ oder eine
   Rundfunkanstalt wie SWR oder BBC) oder Ziffern enthält; sonst sucht Spotify danach. Die Log-Zeile
   `Play '…' -> RADIO|RADIO_OR_SPOTIFY|SPOTIFY` zeigt die Wahl.
2. Eine Band mit einem Senderwort im Namen („spiel Welle Erdball“) kann als Sender gesucht werden und hier enden. Sag
   „spiel Musik von …“ („play music by …“): Das geht immer an Spotify.
3. Nimm den Namen so, wie er bei radio-browser.info steht. Buchstabiere bei Bedarf („s w r drei“).
4. Mit Text testen und ins Log schauen:

   ```bash
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "radio s w r drei"   # deutsche Befehle
   adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "radio bbc one"      # englische Befehle
   adb logcat -d -s HeyClaude | grep -i radio
   ```

   Ein gefundener Sender spielt sofort; `Radio: <name> <stream>` im Log zeigt, welcher es ist.

5. Der Spot sagt „Ich habe gerade keine Verbindung zum Internet.“, und das Log zeigt `radio-browser <Server> failed: …`
   für jeden Server: Der Spot hat kein Internet, oder das Verzeichnis ist nicht erreichbar.
6. „Radio an“ oder „nächster Sender“ antworten „Diesen Sender habe ich leider nicht gefunden.“? Sie nehmen nur Sender,
   die du schon einmal gehört hast. Frag einmal nach einem Sender mit Namen („Radio SWR drei“).

<a id="spotify-does-not-play"></a>

### Spotify spielt nicht

1. Spotify muss installiert und angemeldet sein: `./install.sh apps --spotify`, dann Spotify einmal auf dem Spot öffnen und anmelden.
2. „spiel <etwas>“ öffnet die Suche von Spotify, öffnet den besten Treffer und drückt dort mit der Bedienungshilfe auf
   Abspielen; die Uhr kommt zurück, sobald die Musik läuft (gemessen: 6–13 s). Spotify ignoriert Wiedergabe-Anfragen
   anderer Apps, deshalb braucht das die Bedienungshilfe ([Kapitel 6](06-voice-commands.md#spotify)).
3. Der Spot sagt „Das konnte ich auf Spotify nicht abspielen.“? Schau ins Log:

   ```bash
   adb logcat -d -s HeyClaude | grep -E "Play '|Artist:|\"t\":\"spotify\"|Spotify is not installed"
   ```

   | Log | Bedeutung und Lösung |
   |---|---|
   | `Spotify is not installed` | `./install.sh apps --spotify` |
   | `"result":"disabled"` | Das Tippen in Spotify ist aus, oder die Bedienungshilfe läuft nicht. Schalte in der App Spot Voice unter **Erweitert** **Spotify automatisch starten** ein, oder `adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y true`; die Bedienungshilfe prüft `./install.sh verify`. |
   | `"result":"no_button"` oder `"timeout"` | Der Abspiel-Button wurde nicht gefunden, oder Spotify hat nicht rechtzeitig gestartet (der ganze Versuch hat 22 s). Vielleicht verdeckt ein Spotify-Dialog (Anmeldung, Update, Angebot) die Seite: Öffne Spotify einmal auf dem Spot und schließ ihn. |
   | `"strategy":"S4"` mit `"result":"no_artist"` | Der Ersatzweg hat bei MusicBrainz keinen Künstler gefunden (es antwortet oft mit 503 = ausgelastet). Versuch es später noch einmal, oder nenn das Album oder das Lied („spiel das Album …“). |
   | `"strategy":"S4"` mit `"result":"not_artist"` | Der Ersatzweg läuft nur für einen Künstler: einen Namen aus der Künstlerliste oder „spiel Musik von …“. Bei einem Lied, einem Album oder anderen Wörtern wird er übersprungen, und nichts geht an MusicBrainz. Meintest du einen Künstler, sag „spiel Musik von …“. |

4. Es spielt der falsche Künstler? `Artist: '<gehört>' -> '<Name>'` zeigt eine Namenskorrektur. Sag den Namen
   deutlicher, oder nenn das Album oder das Lied; dann ist die Korrektur aus ([Kapitel 6](06-voice-commands.md#spotify)).

<a id="spoken-answers-are-too-quiet-or-missing"></a>

### Gesprochene Antworten zu leise oder stumm

Der Spot beantwortet Sprachbefehle mit kurzen gesprochenen Sätzen ([Kapitel 6](06-voice-commands.md#gesprochene-antworten)).

1. **Zu leise oder stumm?** Die Antworten folgen der Musiklautstärke. Sag „Alexa … Lautstärke fünf“ oder drück oben auf
   lauter. Nach „Ton aus“ sind auch die Antworten stumm: Sag „Ton an“.
2. **Auch bei Musiklautstärke 0 hörbar:** Stell in der App Spot Voice unter **Erweitert** **Antworten bei Lautstärke 0** auf **An**, oder
   `adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --es mode alarm`.
3. **Nur Töne, keine Sätze:** **Gesprochene Antworten** ist in der App Spot Voice aus. Schalte es ein, oder schick
   `SET_SPEECH --ez on true`. Prüfen mit `adb logcat -d -s HeyClaude | grep "Speech:"`.
4. **Zu laut im Vergleich zur Musik:** `SET_SPEECH --ef gain 0.6` (0 bis 2, Standard 1.0).
5. **Die Musik bleibt nach einer Antwort pausiert:** Das ist so gewollt nach „Pause“, „stopp“, „Radio aus“ und einem
   gescheiterten „spiel …“. Nach anderen Befehlen kommt die Musik etwa 0,3 s nach der Antwort zurück.

<a id="clock"></a>

## Die Uhr

<a id="weather-missing"></a><a id="no-weather-on-the-clock"></a>

### Kein Wetter

| Auf der Uhr | Bedeutung | Was du tun kannst |
|---|---|---|
| `—` und **ORT FEHLT** | Es ist kein Wetter-Ort eingestellt. | `./install.sh clock --place "Berlin"` |
| lange **LÄDT …** | Open-Meteo hat noch nicht geantwortet. | Das WLAN des Spot prüfen. Die Uhr versucht es nach einer Minute erneut und aktualisiert alle 15 Minuten. |
| Das Wetter eines falschen Orts | Ein anderer Ort mit demselben Namen. | `./install.sh clock --place "Neustadt, Holstein"` (Name plus Region) und den richtigen Eintrag wählen. |

Open-Meteo findet Orte über den **Namen**, nicht über die Postleitzahl. Der Installer listet mehrere gleichnamige Orte auf
und lässt dich wählen. Du kannst die Koordinaten auch direkt setzen:

```bash
adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
```

Logs: `adb logcat -s SpotClock`.

<a id="clock-not-shown-after-wake"></a><a id="the-clock-is-not-the-home-screen"></a>

### Nach dem Aufwachen fehlt die Uhr

Nach einem Gespräch oder wenn das Display angeht, sollte der Spot die Uhr zeigen. Zeigt er stattdessen den
Startbildschirm von LineageOS, die Assistenten-App oder ein schwarzes Display:

1. `./install.sh verify` starten. Die Zeilen `Spot Clock ist Startbildschirm` und `Spot Clock ist Bildschirmschoner` müssen `✓` zeigen.
2. Falls nicht:

   ```bash
   ./install.sh clock
   ```

   Von Hand: `adb shell cmd package set-home-activity ai.pocket.spotclock/.ClockActivity`. Fragt Android, welche
   Startbildschirm-App es nehmen soll, wähl „Spot-Uhr“ („Immer“).
3. Erscheint zuerst ein Sperrbildschirm? Stell Einstellungen > Sicherheit > Displaysperre auf **„Keine“** (empfohlen in
   [Kapitel 4](04-setup.md)).
4. Bleibt der Assistent nach einem Gespräch im Vordergrund? Schalte das Display mit der mittleren Taste oben aus (nach
   der Phase `button` 1 s gedrückt halten, ohne diese Phase kurz drücken, dann ist sie die Ein/Aus-Taste): Das Gespräch endet,
   und die Uhr kommt zurück. Passiert das oft, siehe [Das Gespräch endet nicht](#das-gespräch-endet-nicht).

<a id="now-playing-is-not-shown"></a><a id="the-now-playing-face-does-not-appear"></a>

### Die Musik-Anzeige erscheint nicht

Für die Musik-Anzeige („Läuft gerade“) braucht Spot Clock den Benachrichtigungszugriff. Die Uhr liest damit nur Mediensitzungen, nicht deine Benachrichtigungen.

1. `./install.sh clock` starten und mit `j` antworten, oder auf dem Spot den Benachrichtigungszugriff für „Spot-Uhr“ erlauben.
2. Die Anzeige erscheint, solange Musik läuft, und bleibt nach einer Pause noch 20 Sekunden stehen.

## Wake-Word-Training

Probleme beim Training auf deinem Computer (`uv`, Pfadlänge, Aussprache, Speicherplatz) stehen in
[Kapitel 8: Wenn etwas schiefgeht](08-wakeword-training.md#wenn-etwas-schiefgeht).

## FAQ

<a id="why-does-the-camera-not-work"></a>

### Warum funktioniert die Kamera nicht?

Der Spot hat eine Frontkamera (Sensor GC0312), und der Kernel von LineageOS hat sogar ihren Treiber. LineageOS 18.1 für
den Spot hat aber **keine Kamera-HAL**, also das Stück Software, das Android braucht, um eine Kamera zu nutzen. Android sieht
deshalb 0 Kameras. Die passenden Kamera-Bibliotheken von MediaTek gibt es nur für Fire OS 5 (Android 5.1), und mit Android 11
funktionieren sie nicht. Das lässt sich in diesem Projekt nicht beheben. Videoanrufe und Kamerafunktionen in Claude oder ChatGPT gehen deshalb nicht.

<a id="can-i-interrupt-the-assistant"></a>

### Kann ich den Assistenten unterbrechen?

Ja. Mit Echounterdrückung (ein Schritt von `./install.sh voice`) sprichst du einfach dazwischen; der Assistent hört dich und
hört auf. Ohne Echounterdrückung (Halbduplex) sag „Hey Claude“: Du hörst zwei steigende Töne, das Mikrofon geht für 2,5 s auf,
der Assistent hört dich und hört auf. Um das Gespräch ganz zu beenden, sag „Danke Claude“ oder drück die mittlere Taste oben.
Mehr dazu: [Kapitel 5](05-voice-assistant.md#dazwischenreden-und-unterbrechen).

<a id="who-can-talk-to-the-assistant"></a>

### Wer kann mit dem Assistenten sprechen?

Jeder im Raum. Der freihändige Sprachmodus antwortet jeder Stimme, die er hört, und jeder kann das Wake-Word sagen.
Das Gespräch läuft in **deinem** Claude- oder ChatGPT-Konto. Redet 10 s niemand mit dem Assistenten, geht das Gespräch in die
Pause, und Spot Voice schaltet sein Mikrofon stumm ([Kapitel 5](05-voice-assistant.md#pause-wenn-niemand-mit-claude-redet)).

<a id="what-runs-offline-what-goes-to-the-internet"></a>

### Was läuft offline, was geht ins Internet?

| Teil | Wo |
|---|---|
| Wake-Word, Stoppwort | offline auf dem Spot |
| Sprachbefehle (Spracherkennung) | offline auf dem Spot (Vosk) |
| Gesprochene Antworten | offline auf dem Spot (aufgenommene Clips in der App) |
| Echounterdrückung | offline auf dem Spot (Audiotreiber) |
| Suche nach Radiosendern | nur der Sendername geht an radio-browser.info |
| Ersatzweg für Spotify | nur der Name des Künstlers geht an MusicBrainz |
| Wetter | nur die Koordinaten gehen an Open-Meteo |
| Das Gespräch selbst | die App von Claude oder ChatGPT, in der Cloud, nach dem Wake-Word |

Spot Voice selbst speichert und verschickt keine Audioaufnahmen.

<a id="does-it-work-on-windows"></a>

### Läuft das unter Windows?

`install.sh` läuft auf macOS (getestet) und Linux (sollte gehen, ungetestet). Windows wird nicht unterstützt. amonet selbst
bringt Windows-Skripte für das Entsperren mit, aber die übrigen Phasen brauchen den Installer.

<a id="which-wake-word-do-i-have-without-trained-models"></a>

### Welches Wake-Word habe ich ohne trainierte Modelle?

Das hängt vom [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste) ab. Die Befehlswörter der Modi
`alexa` und `hey_jarvis` sind die vortrainierten Modelle „Alexa“ und „Hey Jarvis“ von openWakeWord. Sie stecken in der
App und brauchen kein trainiertes Modell; sie starten nur Sprachbefehle, und die mittlere Taste startet den Assistenten.
Im Modus `assistant` nimmt Spot Voice das eingebaute „Alexa“-Modell, wenn `hey_<assistent>.onnx` fehlt; dann öffnet
„Alexa“ den Assistenten. Im Repository liegen die Modelle für Claude und ChatGPT; wie du eigene trainierst, steht in
[Kapitel 8](08-wakeword-training.md).

<a id="restore-from-backup"></a><a id="restore-a-backup"></a>

## Aus der Sicherung wiederherstellen

Die Phase `backup` hat jede Partition des Spot in `backups/<datum>/` gesichert: eine Datei pro Partition
(`mmcblk0p<N>_<name>.img`, dazu `mmcblk0boot0.img` und `mmcblk0boot1.img`), `PARTITIONS.txt` (welche Nummer welche
Partition ist) und `MANIFEST.sha256`.

> [!WARNING]
> Das Zurückspielen ist **nicht automatisiert** und wurde in diesem Projekt **nicht getestet**. Schreibst du das falsche
> Image auf die falsche Partition, kann der Spot dauerhaft unbrauchbar werden. Der Installer schreibt selbst nie Images auf
> Partitionen: Seine Schutzsperre verweigert jedes `dd` auf ein Blockgerät und jeden Befehl, der die Bootkette flashen oder löschen würde.

Grob, falls du es brauchst:

1. Bewahr eine Kopie des Sicherungsordners an einem sicheren Ort auf. Er enthält gerätespezifische Daten: nie hochladen, nie weitergeben.
2. Prüf, ob sie vollständig ist: `(cd backups/<datum> && shasum -a 256 -c MANIFEST.sha256)`.
3. TWRP starten (**Lauter** gedrückt halten und dabei das Netzteil einstecken).
4. Lies die Anleitung und die neuesten Beiträge im [XDA-Thread](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-spot-2017-rook.4754878/)
   zu amonet, bevor du irgendetwas schreibst. Dort steht, welche Partitionen auf einem entsperrten Spot gefahrlos beschrieben werden können und wie du ihn wiederbelebst.
5. Schreib nie `preloader`, `lk`, `tee` oder `boot0`/`boot1`, außer diese Anleitung sagt es ausdrücklich.

<a id="uninstall-and-back-to-stock"></a>

## Deinstallieren und zurück zu Fire OS

**Spot Voice und Spot Clock entfernen, LineageOS behalten:**

```bash
adb uninstall ai.pocket.heyclaude
adb uninstall ai.pocket.spotclock
```

Android nimmt dann wieder den Startbildschirm von LineageOS; eventuell fragt es, welche Startbildschirm-App es nehmen soll.
Unter Einstellungen > Display > Bildschirmschoner wählst du einen anderen Bildschirmschoner (oder keinen). Die Assistenten-Apps
entfernst du unter Einstellungen > Apps & Benachrichtigungen.

**Zurück zu Fire OS:** Grundsätzlich geht das, indem du die Fire-OS-Partitionen aus deiner Sicherung in TWRP zurückschreibst
(siehe [Aus der Sicherung wiederherstellen](#aus-der-sicherung-wiederherstellen)). Das ist **nicht automatisiert** und wurde in
diesem Projekt nicht getestet. Der Bootloader bleibt so oder so entsperrt.

<a id="what-the-installer-does-for-you"></a>

## Was der Installer für dich erledigt

- `./install.sh verify` führt alle Prüfungen von oben aus, zeigt zu jedem `✗` eine Lösung und macht einen Live-Test, der den Sprachmodus öffnet.
- `./install.sh status` zeigt die Einstellungen (`.state/config.env`), die erledigten Phasen, die neueste Sicherung und die verbundenen Geräte.
- Scheitert eine Phase, hält der Installer an, sagt dir, mit welchem Befehl du sie wiederholst, und verweist auf dieses Kapitel.
- Einiges löst er von selbst: Er schaltet adb über WLAN nach einem Neustart wieder ein (nach deinem OK), bietet für
  Auroras hängende Installation einen Notweg an, benennt einen beschädigten Download in `….bad` um, damit der nächste Lauf
  ihn neu lädt, und ersetzt nach Rückfrage eine App mit anderer Signatur.

<a id="check"></a>

## Prüfen

Nach einer Reparatur:

```bash
./install.sh verify
```

Am Ende steht `Alle Prüfungen bestanden.`, und der Live-Test meldet `Sprachmodus-Button getippt`.

<a id="if-something-goes-wrong"></a>

## Wenn etwas schiefgeht

Kommst du nicht weiter, eröffne ein Issue auf [GitHub](https://github.com/Nachtfux/Echo_spot_second_life/issues) mit:

1. welcher Phase oder welchem Kapitel und dem genauen Befehl, den du gestartet hast,
2. der Ausgabe des Installers rund um den Fehler,
3. einem Log ([Logs sammeln](#logs-sammeln)), aus dem du Privates entfernt hast,
4. deinem Computer (macOS oder Linux) und dem Assistenten (Claude oder ChatGPT).

Häng nie deine Sicherung, Login-Links, WLAN-Daten oder Seriennummern an.

---
[← 8 · Eigenes Wake-Word trainieren](08-wakeword-training.md) · [Übersicht](../../README.de.md) · [10 · So funktioniert es →](10-architecture.md)
