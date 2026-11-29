<sub>[English](../en/10-architecture.md) · **Deutsch**</sub>

# 10 · So funktioniert es

> **Ziel:** verstehen, wie die Teile zusammenspielen, damit du Fehler suchen, etwas erweitern oder mitmachen kannst · **Zeit:** etwa 20 Minuten Lesezeit · **Installer:** —

Dieses Kapitel ist für Neugierige und für Entwickler. Um den Spot zu benutzen, brauchst du es nicht.
Es beschreibt den Code so, wie er ist; die Verträge zwischen den Teilen stehen in [docs/SPEC.md](../SPEC.md) (englisch).

<p align="center">
  <img src="../images/architecture.de.svg" alt="So funktioniert Spot Voice: Mikrofon, SilenceGate, openWakeWord mit Mel-Spektrogramm, Embedding und zwei Klassifikatoren, danach Vosk und der Befehlsparser, entweder ein lokaler Befehl oder der Bedienungshilfe-Dienst, der den Sprachmodus von Claude oder ChatGPT öffnet; EchoGuard neben dem Sprachmodus; Spot Clock bekommt den Zustand" width="900">
</p>

<a id="the-big-picture"></a>

## Das große Ganze

| Teil | Ordner | Was es ist |
|---|---|---|
| **Spot Voice** | `apps/voice` | Android-App (Kotlin, Gradle), Paket `ai.pocket.heyclaude`. Hört auf das Wake-Word, führt Offline-Sprachbefehle aus, öffnet den Sprachmodus von Claude oder ChatGPT und begleitet das Gespräch. |
| **Spot Clock** | `apps/clock` | Android-App (Java 8, einfaches Build-Skript), Paket `ai.pocket.spotclock`. Startbildschirm, Bildschirmschoner, Timer und Wecker, Wetter, Musik-Anzeige. |
| **Installer** | `install.sh`, `scripts/` | Bash. Bringt den Spot in zehn Phasen von Fire OS zur fertigen Installation. |
| **Training** | `training/` | Trainiert die Modelle für Wake-Word und Stoppwort auf einem Computer. |
| **Modelle** | `models/` | Trainierte `hey_<assistent>.onnx` und `danke_<assistent>.onnx` (CC BY-NC-SA 4.0). |

Was wo läuft:

- Auf dem Spot, **offline**: Wake-Word, Stoppwort, die Spracherkennung für Sprachbefehle, die gesprochenen Antworten
  (aufgenommene Clips in der App), Timer und Wecker.
- **Online**, mit wenig Daten: die Suche nach Radiosendern (nur der gesprochene Name geht an radio-browser.info), das
  Wetter (nur die Koordinaten gehen an Open-Meteo), Spotify und die Künstlersuche des Spotify-Ersatzwegs (nur der Name
  des Künstlers geht an MusicBrainz).
- **In der Cloud**: nur das Gespräch selbst, in der offiziellen App von Claude oder ChatGPT, nach dem Wake-Word.

## Spot Voice (`apps/voice`)

Paket `ai.pocket.heyclaude`, Name im Launcher „Spot Voice“, minSdk 26, targetSdk 30, nur `armeabi-v7a`.

| Datei | Aufgabe |
|---|---|
| `WakeWordService.kt` | Vordergrunddienst mit der Zuhör-Schleife |
| `CommandSession.kt` | alles nach einer Auslösung bis zur Antwort: Musik leiser oder anhalten, Signalton, hören (Vosk), entscheiden, ausführen, antworten, Musik zurück |
| `WakeDecision.kt` | was nach einer Auslösung passiert (Befehl ausführen, nicht verstanden, Fehlalarm, nichts zu tun, Assistent öffnen) und wann die Musik zurückkommt (`ResumeRule`); reines Kotlin ohne Android-Importe |
| `CenterButton.kt` | die mittlere Taste als Sprechtaste: kurzer Druck stoppt einen klingelnden Timer oder Wecker, sonst startet oder beendet er ein Gespräch; 1 s halten = Display aus |
| `wake/` | Portierung von openWakeWord: `SilenceGate`, `FeatureBuffer`, `OnnxFeatureModels`, `OpenWakeWordDetector` |
| `command/` | `VoiceCommands` und `VoskRecognizer` (Vosk mit Alternativen und dem Grammatik-Durchgang, `CommandGrammar`), `GrammarClient` / `GrammarService` (der Grammatik-Durchgang im Hilfsprozess `:grammar`), `GermanParser` / `EnglishParser` → `Action`, `CommandExecutor` (führt eine Aktion über ihren Handler aus), `RadioBrowser`, `RadioService` |
| `speech/` | die gesprochenen Antworten: `Utterance` (was gesagt wird), `Composer` (Utterance → Prompt-Schlüssel), `PromptFeedback` (spielt die Clips und die Töne), `Tones` (die Tonfamilie), `SpeechPrefs` (Ausgabemodus, an/aus, Verstärkung) |
| `media/` | `MediaActions` (Musik, Radio, Lautstärke, Schlaftimer), `SpotifyPlayer` (Startwege), `ArtistMatcher` / `ArtistStore` (Namenskorrektur), `StationStore` (schon gehörte Sender), `MusicBrainz`, `Volume` |
| `clock/` | `ClockActions` und `InfoActions` (Timer, Wecker, Schlummern, Uhrzeit, Datum, Wetter), `ClockMath` (die Texte der Karten auf der Uhr), `ClockClient` (die Uhr-API), `ClockEvents` (Ereignisse von der Uhr) |
| `launch/` | `AssistantLauncher` (öffnet die App), `VoiceModeA11yService` (tippt Buttons an, merkt das Verlassen, drückt in Spotify auf Abspielen), `LaunchState` |
| `Evt.kt`, `DebugReceiver.kt` | `EVT {…}`-Logzeilen für die Testskripte; die adb-Hooks (sie brauchen `android.permission.DUMP`) |
| `EchoGuard.kt`, `MicMeter.kt` | Duplex (im Halbduplex wird der Assistent stummgeschaltet, solange er spricht), Pause, Unterbrechen und die Logik für das Gesprächsende |
| `Earcons.kt`, `speech/Tones.kt` | eine Tonfamilie aus weichen Glockentönen in D-Dur, im Code erzeugt (keine Audiodateien): zwei steigende Töne „hört zu“ (derselbe Ton wie nach dem Befehlswort), dieselben fallend „Pause“, drei fallende Töne „beendet“; für die Sprachbefehle ein Ton nach oben „erledigt“, ein leiser nach unten „Fehler“ und ein kurzer Ton für die Lautstärke |
| `Assistant.kt` | ein Profil pro Assistent: Paket, Beschriftungen, Namen, Modelldateien; `StopPhrases` (Abschiedsformeln, bloße Stopp-Zeilen, „nicht gemeint“) |
| `Prefs.kt` | Einstellungen (Assistent, Befehlssprache, Wake-Modus, Schwellen von Wake-Word und Befehlswort, die Empfindlichkeitsstufen `Sensitivity`, Duplex, Pause, Töne, Überschreibungen) in `shared_prefs/hey_claude.xml` |
| `MainActivity.kt` | Startseite: runder Status (`ui/StatusOrb`, Text aus `ui/StatusModel`), Aktivierungswort, gesprochene Antworten, Sprache, Assistent; startet beim Öffnen das Zuhören, wenn es an sein soll |
| `ui/` | die übrigen Seiten im runden Vollbild: `AdvancedActivity` (Empfindlichkeit Niedrig/Normal/Hoch, Spotify, Signaltöne, Antworten bei Lautstärke 0), `MicTestActivity` (Pegelring, Erkennung), `DiagnosisActivity` (Zustand, Werte, Rechte; Schalter Zuhören, „Claude jetzt öffnen“), `SetupActivity` (die fehlenden Rechte der Reihe nach), `BootStartActivity` (unsichtbarer Start nach dem Booten); gemeinsame Bausteine in `SpotTokens`, `SpotUi`, `Widgets`, `SpotIcons` |
| `BootReceiver.kt`, `SettingsReceiver.kt` | Start nach dem Booten oder einem Update (über die unsichtbare `BootStartActivity`, damit der Mikrofondienst im Vordergrund startet); speichern `SET_ASSISTANT` / `SET_LANG`, solange der Dienst nicht läuft |

<a id="wakewordservice-the-listening-loop"></a>

### WakeWordService: die Zuhör-Schleife

Ein Vordergrunddienst (Typ `microphone`) mit einem Partial Wake Lock. Außerhalb eines Gesprächs schaut sein Arbeits-Thread
auf den Wake-Modus (`Prefs.wakeMode`: `alexa`, `hey_jarvis`, `assistant` oder `off`; ein unbekannter Wert zählt als
`assistant`). Im Modus `off` läuft `waitForTrigger()`: Das Mikrofon bleibt zu
(Log `Wake word off: mic closed, waiting for the button`), bis die mittlere Taste oder `TRIGGER_NOW` ein Gespräch startet
oder sich der Modus ändert. In allen anderen Modi läuft `listen()`, diese Schleife:

1. Mikrofon öffnen: 16 kHz, mono, 16 Bit (`VOICE_RECOGNITION`, ersatzweise `MIC`).
2. Jeweils 1280 Samples (80 ms) lesen.
3. Das Fenster durch das `SilenceGate` schicken, dann an den Detektor, der einen Wert zwischen 0 und 1 liefert. In den
   Befehlswort-Modi `alexa` und `hey_jarvis` verarbeitet der Detektor weiter jedes Fenster (das hält die gemeinsamen
   Merkmale aktuell), es zählt aber der Wert des Zusatzmodells `<modus>_v0.1.onnx` (`extraScore`). Im Modus `assistant`
   zählt der Wert des Hauptmodells, des Wake-Words des Assistenten.
4. Nach jedem (Neu-)Start die ersten 12 Fenster (etwa 1 s) ignorieren.
5. Bleibt der Wert lange genug über der Schwelle (siehe [Auslöseregel](#auslöseregel)),
   `Wake word detected (word=…, score=…, threshold=…, frames=…)` ins Log schreiben, die Auslösequelle auf `WAKE_WORD`
   setzen, das Mikrofon offen lassen und einen möglichen Sprachbefehl aufnehmen (`CommandSession.capture`: ein kurzer
   Signalton, dann Vosk; der Lichtring der Uhr atmet so lange). Ohne Vosk-Modell gibt es nichts aufzunehmen (`cmd` = null): Im Modus
   `assistant` kommen die zwei steigenden Töne, bevor sich der Assistent öffnet, in den Befehlswort-Modi kommt gar kein Ton. Eine
   Auslösung von Hand (mittlere Taste, `TRIGGER_NOW`, „Claude jetzt öffnen“ in der Diagnose der App) setzt die Quelle auf `BUTTON` und
   überspringt die Aufnahme des Befehls.
6. Mit `WakeDecision.decide(mode, source, cmd, hasAction, looksLikeCommand)` entscheiden (`CommandSession.handle`,
   Regeln unten): den Befehl ausführen, „nicht verstanden“ sagen, einen Fehlalarm ignorieren, nichts tun oder das
   Mikrofon freigeben und den Assistenten öffnen. Nur das Öffnen des
   Assistenten setzt den Zustand auf `PAUSED` (`launchAssistant`); nach den anderen Ergebnissen geht die Schleife gleich
   zurück zu Schritt 1. Vorher schickt sie `listening` an die Uhr; damit endet der Zustand `active` der Befehlsaufnahme.
7. Während `PAUSED` den [Stopp-Hörer](#stopp-hörer-listenforstop) auf dem eigenen Mikrofon laufen lassen (das Stoppwort
   beendet das Gespräch, das Wake-Word heißt „hör mir zu“) und EchoGuard.
8. Auf den Broadcast `RESUME` warten (kommt, wenn das Gespräch vorbei ist), höchstens 31 min (die Obergrenze von 30 min pro
   Sitzung plus 60 s), dann zurück zu Schritt 1.

Alle 25 Fenster (2 s) prüft `listen()`, ob sich der Wake-Modus geändert hat, und kehrt dann zurück, damit der Thread im neuen
Modus neu beginnt. Lässt sich das Modell des Befehlsworts nicht anhängen, schreibt er einmal einen Fehler ins Log und
verhält sich wie `off`: Nur die Taste startet ein Gespräch. Die Diagnose der App zeigt das Modell dann als `alexa_v0.1 (missing)`
(oder `hey_jarvis_v0.1 (missing)`).

`WakeDecision` (`WakeDecision.kt`, für jeden Modus und jede Quelle von `WakeDecisionTest.kt` geprüft) wendet diese Regeln der Reihe nach an:

| # | Bedingung | Ergebnis |
|---|---|---|
| 1 | Quelle `BUTTON` | `LAUNCH`: den Assistenten öffnen |
| 2 | der Text ist ein Befehl (`VoiceCommands.parseHeard`: der beste Text, dann die Alternativen von Vosk) | `RUN_COMMAND` |
| 3 | Befehlswort-Modus, nichts gesagt oder kein Vosk-Modell (`cmd` leer oder null) | `QUIET`: Log `Word without a command -> nothing to do`, kein Ton, Musik, die für den Befehl angehalten wurde, läuft weiter |
| 4 | Befehlswort-Modus, der Text sieht wie ein Befehl aus (`CommandParser.looksLikeCommand`: beginnt mit einem Befehlsverb oder nennt Timer, Wecker, Radio, Lautstärke, Wetter …) | `NOT_UNDERSTOOD`: `NotUnderstood` sagen („Das habe ich leider nicht verstanden.“), Musik läuft weiter |
| 5 | Befehlswort-Modus, jeder andere Text | `FALSE_ALARM`: still, Musik läuft weiter |
| 6 | Modus `off` (sollte nicht vorkommen) | `QUIET` |
| 7 | Modus `assistant`, mehr als `FALSE_ALARM_WORDS` (2) Wörter | `NOT_UNDERSTOOD` oder `FALSE_ALARM`, wie in 4 und 5 |
| 8 | Modus `assistant`, sonst | `LAUNCH` |

Ein Befehlswort öffnet den Assistenten also nie; das tut nur die Taste. Die Test-Hooks `HEARD` und `FEED_WAV` nutzen
`decideHeard`, das die Regeln der Befehlswörter anwendet (Modus `alexa`, wenn der Modus `assistant` oder `off` ist).
Ein Test öffnet den Assistenten also nie.

Mikrofonfehler werden mit wachsender Wartezeit wiederholt, von 1 s bis 30 s. Ein Broadcast `SET_ASSISTANT` lässt den
Thread die Modelle verwerfen und für den neuen Assistenten neu laden, auch mitten in einem Gespräch.

### SilenceGate

Die neuronalen Netze kosten auf dem MT8163 Rechenzeit. `SilenceGate` berechnet für jedes Fenster nur den Pegel (RMS).
Solange es im Raum still ist, überspringt es die Netze. Beginnt ein Geräusch, spielt es die letzten 16 Fenster nach,
damit der Detektor warm ist und der Anfang des Wake-Words nicht verloren geht. Nach dem letzten Geräusch bleibt es etwa
3 s offen. Der Grundpegel passt sich an, ist aber gedeckelt: In einem lauten Raum (Fernseher, Musik) bleibt das Tor einfach offen.

<a id="openwakeword-pipeline"></a>

### Die openWakeWord-Pipeline

`FeatureBuffer` ist eine genaue Kotlin-Portierung des Streaming-Pfads von openWakeWord 0.6.0 und läuft mit ONNX Runtime:

| Schritt | Modell | Details |
|---|---|---|
| 1 | `melspectrogram.onnx` | die neuen 1280 Samples plus 480 Samples Vorlauf → Mel-Zeilen (32 Bänder), umgerechnet mit `x / 10 + 2`, angehängt an einen Puffer aus 76 Mel-Zeilen |
| 2 | `embedding_model.onnx` | die letzten 76 Mel-Zeilen → ein Embedding aus 96 Werten pro 80 ms |
| 3 | Klassifikator (`hey_claude.onnx` …) | die letzten 16 Embeddings (16 × 96) → Wert |

`OpenWakeWordDetector` hält den Hauptklassifikator (das Wake-Modell des Assistenten) und beliebig viele **Zusatz**-Klassifikatoren
in einer Tabelle, deren Schlüssel der Dateiname des Modells ist. `attachExtra(context, modelFile)` lädt einen (pro Datei nur
einmal), `extraScore(modelFile)` liefert seinen Wert (0, wenn er fehlt oder noch nicht warm ist), und `close()` schließt alle.
Zusatzmodelle sind während eines Gesprächs das Stoppmodell `danke_<assistent>.onnx` (`listenForStop` nutzt
`extraScore(stopModel)`) und außerhalb eines Gesprächs das Befehlswort `alexa_v0.1.onnx` oder `hey_jarvis_v0.1.onnx`. Alle
**teilen sich** die Schritte 1 und 2 mit dem Hauptklassifikator, es gibt also keinen zweiten Mel- oder Embedding-Durchlauf.
Ein Zusatzmodell darf nicht mehr Embeddings brauchen, als der Puffer für das Hauptmodell hält: `alexa`, `hey_jarvis`,
`hey_claude` und `danke_claude` nehmen 16 × 96; `hey_chatgpt` nimmt 26, 16 passen also.
Der Wert bleibt 0, bis das Fenster nur echte Embeddings enthält.

Für den aktiven Assistenten wird das Modell in dieser Reihenfolge gesucht:

1. `/sdcard/Android/data/ai.pocket.heyclaude/files/hey_<assistent>.onnx` (vom Installer aufgespielt),
2. `assets/models/hey_<assistent>.onnx` in der APK,
3. `assets/models/alexa_v0.1.onnx`, das vortrainierte „Alexa“ von openWakeWord (nur Wake-Word).

Zusatzmodelle nutzen nur die Schritte 1 und 2, ohne Notlösung. Die Befehlswörter `alexa_v0.1.onnx` und
`hey_jarvis_v0.1.onnx` stecken in der APK (der Build lädt sie nach `assets/models/`).
Eine Datei, die da ist, sich aber nicht laden lässt, wird ins Log geschrieben und übersprungen. `apps/voice/tools/oww_reference.py`
vergleicht die Werte der App Fenster für Fenster mit dem offiziellen openWakeWord-Paket.

<a id="trigger-rule"></a>

### Auslöseregel

| | Wake-Word | Befehlswort (`alexa`, `hey_jarvis`) | Wake-Word während eines Gesprächs | Stoppwort |
|---|---|---|---|---|
| Wann | beim Warten auf das Wake-Word (Modus `assistant`) | beim Zuhören außerhalb eines Gesprächs, Modi `alexa` und `hey_jarvis` | nur während ein Gespräch läuft | nur während ein Gespräch läuft |
| Regel | Wert > Schwelle in **N Fenstern hintereinander** | Wert des Zusatzmodells > Schwelle des Befehlsworts in **N Fenstern hintereinander** | dieselbe Regel wie das Wake-Word (gleiche Schwelle, gleiches N) | Wert > Stoppschwelle in **2 Fenstern hintereinander** (ChatGPT: 3; `stopFrames` in `Assistant.kt`) |
| Standard vom Installer | Schwelle 0,6, N = 3 / 4 / 5 für `--sensitivity high / normal / low` | Schwelle 0,5, N = 2 / 3 / 4 für `--sensitivity high / normal / low` | wie das Wake-Word | Stoppschwelle 0,5 |
| Eingebauter Standard (ohne Broadcast) | Schwelle 0,5, N = 4 | Schwelle 0,5, N = 3 (`command_word_threshold`, `command_word_frames`) | wie das Wake-Word | 0,5 |
| Nach einer Auslösung | Mikrofon für die Sitzung freigegeben | `CommandSession.capture`, dann `WakeDecision` (nie `LAUNCH`) | `EchoGuard.onWakeWord()` („hör mir zu“), oder Ende mit `wake_in_session=end`; 3 s Sperre | `EchoGuard.endFromStopWord()`; 4 s Sperre für Stoppwort und Wake-Word |

Die Zahl der Fenster wirkt viel stärker als die Schwelle. Messwerte: [Kapitel 8](08-wakeword-training.md#empfindlichkeit-was-die-zahlen-auf-dem-spot-bedeuten),
für „Alexa“ und „Hey Jarvis“ [Kapitel 5](05-voice-assistant.md#fehlauslösungen).
Im laufenden Betrieb ändern: `SET_THRESHOLD --ef wake 0.6 --ef stop 0.5 --ei frames 4`, für das Befehlswort
`SET_THRESHOLD --ef cmd_wake 0.5 --ei cmd_frames 3`.
Während Spot Voice eine Antwort spricht und 300 ms danach, steigt die Schwelle des Worts, das gerade zuhört, um 0,15
(höchstens 0,99; `WakeDecision.SPEAKING_BOOST`), damit die eigene Stimme es nicht auslöst. Eine Auslösung in dieser Zeit
klappt trotzdem („Alexa“ über die Antwort gesprochen) und bricht die Antwort ab.

<a id="stop-listener-listenforstop"></a>

### Stopp-Hörer (`listenForStop`)

Solange der Zustand `PAUSED` ist, öffnet `WakeWordService.listenForStop` ein eigenes `AudioRecord` auf dem Mikrofon des Spot,
mit einem eigenen `SilenceGate`. Der Stummschalt-Button des Assistenten schaltet nur die Aufnahme der App stumm. Der Stopp-Hörer
hört den Raum deshalb auch, während der Assistent spricht und während das Gespräch in der Pause ist.

- Der Wake-Klassifikator und der Stopp-Klassifikator (`danke_<assistent>.onnx`) bewerten dieselben Embeddings. Jeder hat seinen
  eigenen Zähler und seine eigene Sperre, deshalb kann „Hey Claude, stopp“ beides auslösen.
- Stoppwort → `EchoGuard.endFromStopWord()`. Log: `Stop word during conversation (score=…) -> end it`.
- Wake-Word → `EchoGuard.onWakeWord()`, mit `wake_in_session=end` stattdessen → `endFromStopWord("wake word")`.
  Log: `Wake word during conversation (score=…) -> listen` (oder `-> end it`).
- Ohne Stoppmodell schreibt er einmal `No stop word model (…); conversations end via the transcript, parking and the other end rules` ins Log.
- Sicherheitsnetz: Die Frist ist `max(resume_timeout_s, 30 min + 60 s)`, also standardmäßig 31 min. Ist sie um, beendet
  `EchoGuard.endFromTimeout()` den Sprachmodus wirklich (Grund `timeout`); 5 s später hört der Dienst auch ohne `RESUME`
  wieder auf das Wake-Word.
- Bei Mikrofonproblemen wartet er ersatzweise nur auf `RESUME`.

<a id="after-the-wake-word-commands-with-vosk"></a>

### Nach dem Wake-Word: Befehle mit Vosk

`CommandSession` übernimmt, solange das Mikrofon noch offen ist. Jeder Schritt schreibt eine `EVT`-Zeile mit der
Sitzungsnummer `sid` ins Log ([Testen auf dem Spot](#testing-on-the-spot)).

1. **Aufnehmen** (`capture`): Spricht Spot Voice gerade, hört es auf (Unterbrechen). Die Musik leiser machen: Das eigene
   Radio wird nur gedämpft (`Hooks.duckForCapture`), andere Musik (Spotify) mit einer Medientaste angehalten. Der Uhr
   `active` melden (ein klingelnder Wecker wird leiser), `Earcon.LISTEN` spielen, die Karte
   `LISTENING` zeigen („Ich höre zu“, der Lichtring atmet). Ohne Sprachbefehle (kein Vosk-Modell) spielt stattdessen
   `Earcons.listenOn` (derselbe Ton), das Wake-Word wird also in beiden Fällen bestätigt.
2. **Hören** (`VoskRecognizer.recognize`): Das Audio an Vosk geben (`vosk-model-small-de-0.15` oder
   `vosk-model-small-en-us-0.15`, entpackt nach `files/vosk-de/` oder `files/vosk-en/`), mit `setMaxAlternatives(3)`.
   Das Ergebnis ist `Heard(text, alternatives)`, der beste Text zuerst. Das Aufnahmefenster (`CaptureWindow` in
   `VoskResults.kt`): `""`, wenn innerhalb von 2 s niemand spricht; ein Endergebnis, das `CommandParser.isIncomplete`
   für unvollständig hält („stell einen Timer auf“, „spiel“), wartet bis zu 4 s länger und wird mit dem nächsten
   verbunden; höchstens 8 s. Ist der Text nicht leer, zeigt die Uhr ihn als Karte `HEARD` (der Lichtring kreist), während
   Spot Voice entscheidet.
3. **Grammatik-Durchgang**: Die Samples der Äußerung bleiben im Arbeitsspeicher (`PcmBuffer`, nie gespeichert). Liefert
   der erste Durchgang keinen Befehl (oder nur einen Sender aus einem Wort wie „radio shop“), wertet Vosk dieselben
   Samples noch einmal aus, mit einer Grammatik aus den Befehlswörtern (`CommandGrammar`: 552 deutsche und 324 englische
   Wörter einschließlich `[unk]`, alle gegen den Wortschatz der Modelle geprüft). `GrammarPass.judge` übernimmt den
   zweiten Text nur, wenn er kein `[unk]` enthält, eine Aktion ohne freien Namen ergibt (nie `PlaySearch` oder
   `Radio(station)`), höchstens ein Wort mehr hat und den ersten Durchgang wiedererkennt (ein Wort immer; zwei oder drei
   Wörter teilen ein Schlüsselwort; längere Texte mindestens die Hälfte der Wörter). Audio über 6 s oder ein erster
   Durchgang mit mehr als 10 Wörtern wird nicht noch einmal ausgewertet. Log:
   `Grammar pass: 'heimat fünf minuten' -> 'timer fünf minuten' (accepted: …) … ms for … ms of audio`.
   Der zweite Durchgang läuft in einem eigenen Prozess, `ai.pocket.heyclaude:grammar` (`GrammarService`, nicht
   exportiert), weil `libvosk` auf dem 32-Bit-Build des Spot dabei gelegentlich nativ abstürzt (SIGSEGV in der
   Lookahead-Komposition von openfst; vorher etwa 3 Abstürze in 40 Durchgängen, jeder beendete Spot Voice samt Befehl).
   `GrammarClient` bindet den Helfer, sobald das Hauptmodell geladen ist, gibt ihm die Samples über Binder (nur im
   Arbeitsspeicher, danach genullt) und wartet höchstens 2,5 s. Bei Zeitüberschreitung, Absturz oder solange der
   Helfer noch lädt, bleibt die erste Lesart (`Grammar helper … -> first pass kept`). Nach einem Absturz bindet er nach
   1 s neu (mit wachsender Wartezeit); ein Wachhund beendet einen Durchgang, der länger als 15 s hängt. Der Helfer hält
   seine eigene Kopie des Modells (etwa 100 MB) und gibt sie nach 30 min ohne Anfrage frei. Auf dem Spot gemessen:
   Durchgang im Median 891 ms (höchstens 1410 ms); ein echter Absturz des Helfers in 39 Durchgängen ließ den
   Hauptprozess weiterlaufen (gleiche PID), der Helfer war nach 5,5 s mit Modell zurück.
4. **Entscheiden** (`handle`): `CommandParser.parseHeard` probiert den besten Text, dann die Alternativen, und liefert
   die Aktion und den Text, der gepasst hat. Dann `WakeDecision` (Regeln oben).
5. **Ausführen**: `CommandExecutor.run` gibt die Aktion an den Handler, der für ihre Klasse angemeldet ist
   (`clock/ClockActions`, `clock/InfoActions`, `media/MediaActions`; `Help` sagt den Hilfetext, `Nevermind` bleibt
   still). Ein Handler antwortet genau einmal mit einem `CommandResult(say, earcon, resume, overlay, overlayKind, ok)`;
   eine unbekannte Aktion ergibt `Error(NOT_SUPPORTED)`, eine Exception oder keine Antwort innerhalb von 20 s
   `Error(GENERIC)`. Solange die Uhr klingelt, stoppen `Pause`, `TimerCancel`, `AlarmCancel`, `Nevermind` und
   `RadioStop` nur das Klingeln, und `Snooze` lässt schlummern.
6. **Antworten**: die Karte auf der Uhr (`ClockMath.resultOverlay`: Symbol, was getan wurde, darunter der gehörte Text in
   Anführungszeichen; Fehler und „nicht verstanden“ als `ERROR`), dann `Speech.feedback.speak(say)` oder der Ton
   ([Gesprochene Antworten](#spoken-answers-speech)).
7. **Musik zurück**: 300 ms nach der Antwort stellt `ResumeRule` wieder her, was die Aufnahme angehalten hat, nach
   `ResumePolicy`: `RESUME` (Dämpfung aufheben, Medientaste „Play“, wenn wir pausiert haben), `KEEP_PAUSED` (Pause,
   Radio aus, gescheitertes Abspielen) oder `NEW_PLAYBACK` (der Befehl hat Musik gestartet). Ein Sicherheitsnetz zählt
   die Antwort nach 20 s als fertig.

`GermanParser` und `EnglishParser` (der `CommandParser` der Befehlssprache) liefern dieselben `Action`s: Musik
(`PlaySearch(query, kind)` mit `ANY`, `ARTIST`, `ALBUM`, `SONG`, `PLAYLIST`; abspielen, Pause, nächster, vorheriger,
was läuft), Radio (Sender, weiter, nächster, stopp), Lautstärke (relativ, `VolumeSet` 0–10, stumm, Ton an), Timer
(stellen, abbrechen, Restzeit), Wecker (`Alarm(hour, minute, repeat)` mit Tagesmaske, abbrechen, abfragen, schlummern),
Info (Uhrzeit, Datum, Wetter mit Tagesversatz), Schlaftimer, Hilfe, vergiss es. Einzeln gesprochene Buchstaben und
Ziffern werden zusammengezogen („s w r drei“ → „swr3“). Die Verträge stehen in
[docs/SPEC.md §5a](../SPEC.md#5a-voice-command-architecture-v11) (englisch).

Ohne Vosk-Modell sind die Sprachbefehle aus, und der Assistent öffnet sich direkt.

<a id="spoken-answers-speech"></a>

### Gesprochene Antworten (`speech/`)

Spot Voice synthetisiert auf dem Spot keine Sprache. Es spielt kurze aufgenommene Clips, die in der APK mitkommen
(`assets/prompts/<lang>/`, Ogg Opus, mono, 24 kHz, etwa 20 kbps, unkomprimiert gespeichert wie die `.onnx`-Modelle):
etwa 610 deutsche und 660 englische Clips, rund 2 MB pro Sprache.

- `Utterance` sagt, was geantwortet wird, unabhängig von der Sprache (`TimerSet(300)`,
  `AlarmSet(6, 30, repeat, dayOffset)`, `Weather(…)`, `Error(SPOTIFY_FAILED)`, `NotUnderstood` …). `Composer` (deutsch
  oder englisch) macht daraus Prompt-Schlüssel: `TimeNow(19, 30)` → `p.time v.hour.19 e.num.30` („Es ist“ + „neunzehn
  Uhr“ + „dreißig.“). Ein Clip für den ganzen Satz (`w.timer_set.300`) wird genommen, wenn es einen gibt. `Durations.kt`
  rundet Dauern so, wie man sie sagt.
- `PromptFeedback` (eingerichtet von `Speech.init`) dekodiert die Clips mit `MediaCodec` im Thread `spot-speech` (ein
  PCM-Zwischenspeicher von etwa 3 MB, die häufigsten Clips schon beim Start dekodiert) und spielt sie, und die
  synthetisierten Töne, über einen einzigen `AudioTrack`. Auf dem Spot gemessen: Der erste Ton kommt etwa 160–220 ms
  nach der Anfrage. Ist die Sprachausgabe aus oder fehlt ein Clip, antwortet es mit Tönen (ACK, NACK bei Fehlern).
- Ausgabemodus (Prefs `speech_mode`, `speech_on`, `speech_gain`; `SET_SPEECH` oder die App, „Antworten bei Lautstärke 0“ = `alarm`): `assistant` (Standard,
  `USAGE_ASSISTANT`, folgt der Musiklautstärke wie bei einem Echo), `alarm` (`USAGE_ALARM`, mit der Musiklautstärke
  skaliert, aber mindestens 0,3) oder `a11y` (`USAGE_ASSISTANCE_ACCESSIBILITY`; folgt ebenfalls der Musiklautstärke).
  Die Töne nutzen denselben Modus. Eine frühere Version hatte `flagEnableAccessibilityVolume` gesetzt, damit die
  Antworten eine eigene Lautstärke für Bedienungshilfen bekommen. Das brachte einen zweiten Regler ins
  Lautstärkefenster, während die Tasten weiter die Musiklautstärke verstellten; das Fenster sah aus, als hinge es bei
  50 % fest. Es wurde entfernt.
- Kein Clip enthält „Alexa“, „Jarvis“, „Claude“, „ChatGPT“ oder „alles klar“ (Prüfung in `phrases.py`, `verify.sh` und
  `PromptLintTest`), damit sich der Spot nicht selbst oder einen anderen Lautsprecher weckt. `PromptCoverageTest` setzt
  jede Antwort zusammen (alle Uhrzeiten, Dauern, Wiederholungsmasken, Daten, Temperaturen, Wetterlagen und Fehler) und
  prüft, dass jeder Schlüssel existiert.

**Wie die Clips entstehen** (`tools/voice-prompts/`, auf dem Mac des Maintainers, nie auf dem Spot; weder die Modelle
noch die Werkzeuge kommen in die App): `phrases.py` enthält jeden Schlüssel mit seinem deutschen und englischen Text,
`render.py` synthetisiert, bearbeitet und kodiert die Clips (Backends `piper` und `kugel`), `verify.sh` prüft den
eingecheckten Satz, und `PROMPTS.lock` hält pro Sprache Backend, Stimme, Modell-Hash, Lizenz und Parameter fest.
Beide Sprachen: [KugelAudio](https://huggingface.co/kugelaudio/kugelaudio-0-open) `kugelaudio-0-open` (MIT), Stimme
`clear` (Deutsch) und `english_female` (Englisch), mit der Klangeinstellung „smarter Lautsprecher“ (Hochpass bei 140 Hz, −3 dB bei 250 Hz, +4 dB bei 3 kHz, +3 dB bei
9 kHz, leichte Kompression, 7 % schneller). KugelAudio versieht seine Ausgabe mit einem unhörbaren
AudioSeal-Wasserzeichen. Das Piper-Backend (Stimmen `de_DE-thorsten-medium`, `en_US-joe-medium`, CC0) hat den früheren
Entwicklungssatz erzeugt und bleibt für schnelle Test-Renderings. `render.py` nimmt nur Stimmen unter CC0, gemeinfrei, CC BY oder
MIT. Einzelheiten: [tools/voice-prompts/README.md](../../tools/voice-prompts/README.md) (englisch).

<a id="media-spotify-and-radio"></a>

### Medien: Spotify und Radio

`media/MediaActions` kümmert sich um Musik, Radio, Lautstärke und den Schlaftimer.

- **Weiterleitung** (`PlayRouter`, allein anhand des Namens, ohne Netz): „spiel Radio“ setzt das Radio fort (`RADIO_RESUME`).
  Suchen der Art `ALBUM`, `SONG`, `PLAYLIST` und `ARTIST` gehen an Spotify. Bei `ANY`: Ein gespeicherter Sender spielt
  (`RADIO`); ein genau passender Künstler (Wert ≥ 0,99) geht an Spotify; ein Name, der nach einem Sender aussieht (ein
  Senderwort wie radio, fm, welle, antenne, sender, eine Rundfunkanstalt wie swr, bbc, bigfm oder ein Kürzel wie
  `swr3`), geht mit der großzügigen Regel an radio-browser.info und nie an Spotify (`RADIO`); ein Name, dessen einziger
  Hinweis eine Ziffer ist, geht an die strenge Regel (genauer Name, mindestens 20 Stimmen) und danach an Spotify
  (`RADIO_OR_SPOTIFY`), oder an Spotify, wenn ein ungefähr passender Künstler existiert; alles andere geht an Spotify
  (`SPOTIFY`). Log: `Play '<query>' -> RADIO|RADIO_OR_SPOTIFY|SPOTIFY|RADIO_RESUME (N ms)`.
- **Künstlernamen** (`ArtistMatcher`, `Phonetics`, `ArtistStore`): Bei Suchen der Art `ANY` und `ARTIST` werden der
  gehörte Text und die Alternativen von Vosk nach dem Klang mit der Künstlerliste verglichen: etwa 1500 Künstler als
  Grundstock (`assets/artists/seed.txt`, aus Wikidata, CC0, erzeugt von `tools/artists/fetch_seed.py`), bis zu 300
  Künstler, die aus den Musik-Meldungen der Uhr gelernt wurden (nur auf dem Spot gespeichert), und die Favoriten (Pref
  `artist_favourites`). Log: `Artist: '<gehört>' -> '<Name>' (0.93)`.
- **Spotify** (`SpotifyPlayer`): eine Kette von Startwegen, Reihenfolge aus der Pref `spotify_strategies`
  (`SET_MEDIA --es spotify_strategies "S3,S4"`, Standard `S3,S4`), insgesamt 22 s Zeit. `S1` = der Mediencontroller der
  Uhr (`playFromSearch`), `S2` = `MEDIA_PLAY_FROM_SEARCH` an ein frisch gestartetes Spotify, `S3` =
  `spotify:search:<query>` öffnen und `VoiceModeA11yService.tapSpotifyPlay` den besten Treffer öffnen (genauer Name
  zuerst, nach 3,5 s der oberste Treffer) und auf Abspielen drücken lassen (ein Button „Play“ / „Wiedergeben“ /
  „Playlist wiedergeben“, der unbeschriftete grüne Button in der Zeile mit „Follow“ / „Folgen“ oder nach dem Scrollen
  der erste Titel), `S4` = Künstler-ID von MusicBrainz (nur der Name wird geschickt) → `spotify:artist:<id>` → dasselbe
  Tippen. `S4` läuft nur für `SearchKind.ARTIST` (ein Treffer von `ArtistMatcher` oder „spiel Musik von …“; sonst
  schreibt es `not_artist`), und die Anfrage an MusicBrainz beginnt erst, wenn `S4` läuft. Erfolg = eine Musik-Meldung von Spotify im Zustand `PLAYING` mit neuen Metadaten (ohne Meldungen: andere Musik
  läuft 1 s lang); danach zurück zur Uhr. Gemessen auf dem Spot mit Spotify 9.2: `S1`, `S2` und den Link
  `spotify:artist:<id>:play` ignoriert Spotify; `S3` startet Künstler, Alben, Lieder und Playlists in 6–13 s. Die Pref
  `spotify_a11y` (`SET_MEDIA --ez spotify_a11y false` oder der Schalter „Spotify automatisch starten“ unter Erweitert in der App)
  verbietet das Tippen. Jeder Versuch schreibt `EVT {"t":"spotify","strategy":"S3","result":"playing","ms":…}` ins Log.
- **Lautstärke** (`Volume`): relative Stufen auf `STREAM_MUSIC` (0–15), `VolumeSet` 0–10 darauf umgerechnet; „stumm“
  merkt sich die Lautstärke für „Ton an“.
- **Schlaftimer** (`SleepTimer`): stoppt die Musik nach bis zu 24 h.

<a id="clock-link-clock"></a>

### Verbindung zur Uhr (`clock/`)

`Clock.client` ist ein `ProviderClockClient`: Er ruft den Content Provider der Uhr auf, `content://ai.pocket.spotclock.api`
(`state`, `timer_set`, `timer_cancel`, `alarm_set` mit Wiederholungsmaske, `alarm_cancel`, `stop_ringing`, `snooze`,
`overlay`, `media`, `weather_refresh`). Fehlt der Provider, nimmt er die Broadcasts von v1.0 (`BroadcastClockClient`).
Die Uhr meldet sich mit dem Broadcast `ai.pocket.heyclaude.CLOCK_EVENT` zurück (`evt` = `now_playing`, `ringing`,
`alarm_changed`), in `ClockEvents`; die Musik-Meldungen sagen auch `SpotifyPlayer`, dass Spotify wirklich spielt.
`ClockActions` und `InfoActions` machen aus Timer, Wecker, Schlummern, Uhrzeit, Datum und Wetter Aufrufe und Antworten.
Die Texte der Karten baut `ClockMath` nach dem Overlay-Protokoll der Uhr: Zeile 1, optional `\n` und Zeile 2; Zeile 1
darf mit einem Symbol-Token wie `:timer: ` beginnen ([apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider));
Emoji kommen nicht vor.
Das Wetter kommt aus den zwischengespeicherten Open-Meteo-Daten der Uhr (heute und morgen; erst aufgefrischt, wenn sie
älter als 1 h sind, „keine Wetterdaten“, wenn sie älter als 12 h sind, die aktuelle Temperatur nur, wenn sie höchstens
3 h alt sind).

<a id="opening-the-assistant-assistantlauncher-and-voicemodea11yservice"></a>

### Den Assistenten öffnen: AssistantLauncher und VoiceModeA11yService

Einen offiziellen Direktlink in den Sprachmodus der Claude- oder ChatGPT-App gibt es nicht. Deshalb öffnet Spot Voice
die App und tippt den Button an, wie ein Mensch es tun würde, mit einer Bedienungshilfe.

1. `AssistantLauncher` weckt das Display (10 s Wake Lock), merkt sich ein ausstehendes Antippen und startet die App: Ist „neuer Chat pro Sitzung“ an und hat das Profil eine `newChatUri` (Claude: `https://claude.ai/new`), als `ACTION_VIEW` nur für dieses Paket, sonst über ihren Launch-Intent.
2. `VoiceModeA11yService` wartet auf das Fenster der App und versucht es dann alle 400 ms (bis zu 8 Versuche innerhalb von 15 s):
   - Ist der Sprachmodus schon offen (ein Button zum Stummschalten oder Aufheben ist zu sehen), übernimmt er die Sitzung und hebt die Stummschaltung bei Bedarf auf.
   - Sonst bewertet er alle Knoten gegen den Regex für den Sprachmodus-Button aus dem Profil: Eine passende
     Inhaltsbeschreibung schlägt eine View-ID, die schlägt einen kurzen Text; sichtbare und anklickbare Knoten gewinnen;
     Knoten, die zum Ausschluss-Regex passen (Diktat, Vorlesen, Stummschalten …), werden nie angetippt.
   - Er klickt den Knoten an (oder einen anklickbaren Elternknoten bis zu 6 Ebenen darüber) oder tippt per Geste auf dessen Mitte.
   - Passt nichts, versucht er einmal den Button „neuer Chat“ und bekommt 4 weitere Versuche. Die Kandidaten landen im Log.
3. Er merkt, wenn der Assistent den Vordergrund verlässt (1,5 s Entprellung) oder das Display ausgeht. Dann löst er die
   Beenden-Aktion in der laufenden Benachrichtigung des Assistenten aus, falls er eine gesehen hat, und sendet `RESUME`.
4. Er bietet EchoGuard vier Helfer: das Mikrofon des Assistenten stummschalten und wieder freigeben, melden, ob dieses
   Mikrofon stumm ist, den Beenden-Button drücken, die sichtbaren Texte lesen.

Alle Beschriftungen stammen aus dem Profil `Assistant`. `DUMP_NODES` schreibt den ganzen Bedienungshilfe-Baum ins Log.

<a id="middle-button-centerbutton"></a>

### Mittlere Taste (`CenterButton`)

Der Kernel meldet die mittlere Taste als `KEY_POWER`. Die behandelt Android selbst, Apps sehen sie nie. Die Phase `button`
legt die Tastenbelegung `/data/system/devices/keylayout/mtk-kpd.kl` für das Tastengerät `mtk-kpd` des Spot an. Sie legt
Scancode 116 auf `F12` (mit dem Kennzeichen `WAKE`) und nennt auch die anderen Tasten oben (114 → `VOLUME_DOWN`,
138 → `HELP`), weil eine Tastenbelegung die Standardbelegung ihres Geräts ersetzt. Mit `F12` macht Android nichts.
`VoiceModeA11yService` fordert Tastenereignisse an (`flagRequestFilterKeyEvents`, `canRequestFilterKeyEvents`) und gibt
jede Taste an `CenterButton.onKey`, das nur `F12` verbraucht:

- Vor 1 s losgelassen, während ein Timer oder Wecker klingelt: `Clock.client.stopRinging()` und sonst nichts
  (Log `Center button -> stop the ringing timer|alarm (ok=…)`).
- Sonst vor 1 s losgelassen: Läuft ein Gespräch (Zustand `PAUSED`), `EchoGuard.endFromStopWord("button")`
  (Log `Center button -> end conversation`); sonst die zwei steigenden Töne und `WakeWordService.triggerNow`
  (Log `Center button -> start conversation`), das beim Thread als Auslösung von Hand mit der Quelle `BUTTON` ankommt.
- 1 s oder länger gehalten: `GLOBAL_ACTION_LOCK_SCREEN` (Log `Center button held -> screen off`).

Ein Druck, während der Thread nach dem Wort noch einen Befehl aufnimmt (Zustand `LISTENING`), bleibt als wartende
Auslösung von Hand stehen. Nach einem Befehl, einem Fehlalarm oder nichts nimmt das nächste `listen()` ihn auf und
öffnet den Assistenten („Alexa“, dann die Taste). Öffnet schon das Wort den Assistenten, verwirft `launchAssistant`
den wartenden Druck. So kann er den Assistenten nach dem Ende dieses Gesprächs nicht noch einmal öffnen.

Ohne Tastenbelegung bleibt die Taste die Ein/Aus-Taste, und dieser Code sieht sie nie. Ohne Bedienungshilfe kümmert sich
niemand um `F12`, die Taste tut dann nichts. `./install.sh button-off` löscht die Datei und startet neu.

### EchoGuard

LineageOS liefert den Echofilter abgeschaltet aus, die Assistenten-Apps nehmen mit `VOICE_RECOGNITION` auf, und die Audio-HAL
des Spot ignoriert die Stummschaltung des Mikrofons durch das System. Ohne den Schritt [Echounterdrückung](#echounterdrückung-audio_effectsxml)
würde der Assistent sich selbst hören und sich unterbrechen. EchoGuard läuft, solange der Zustand `PAUSED` ist. Die Logzeile
`EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)` zeigt seine Einstellungen.

| Aufgabe | Wie |
|---|---|
| Spricht der Assistent? | `Visualizer` auf dem Ausgabe-Mix (Session 0), Peak/RMS-Modus, alle 50 ms abgefragt. Lauter als −5500 mB = spricht, mit 700 ms Nachlauf für Pausen zwischen Sätzen. Ohne Visualizer ersatzweise `isMusicActive`. |
| Duplex | `Prefs.fullDuplex` (`--ez duplex`, vom Installer nach dem Schritt Echounterdrückung gesetzt). Vollduplex: nie stummschalten, während der Assistent spricht. Halbduplex: Während er spricht, den Stummschalt-Button der App antippen („Mikrofon stummschalten“); 700 ms nachdem er aufhört, die Stummschaltung aufheben. Eine Stummschaltung, die du selbst gesetzt hast, wird nie zurückgenommen. |
| Wake-Word während der Sitzung | `onWakeWord()` („hör mir zu“, zwei steigende Töne). In der Pause → Stummschaltung aufheben (`wake word -> continue (unparked)`). Im Halbduplex und von EchoGuard stummgeschaltet → Stummschaltung aufheben und 2,5 s lang nicht wieder stummschalten, obwohl der Assistent noch spricht (`wake word -> barge-in, mic open`); der Assistent hört dich und hört auf. Sonst nur der Ton. 800 ms nach dem Wake-Word zählt unser eigener Ton nicht als Sprechen des Assistenten. |
| Spricht der Nutzer? | `MicMeter` misst den Pegel im Raum in Fenstern von 20 ms (nur Pegel, nichts wird gespeichert). Mikrofon-Aktivität zählt nur, solange sie frisch ist (1,5 s), nicht innerhalb von 600 ms nach der Stimme des Assistenten (Echo) und nicht, solange das Mikrofon des Assistenten stumm ist. Sie setzt die Wartezeit nie selbst zurück. Liefert Android dabei nur Stille, wird stattdessen das Transkript benutzt. |
| Keine Ansprache → Pause | Gezählt ab dem Spätesten von: Sitzungsbeginn, Stimme des Assistenten, neuer Transkripttext, Wake-Word. Grenze: `idle_sec` (10 s); 20 s, solange jemand spricht; 30 s, solange eine Antwort aussteht (neuer Transkripttext mehr als 1,5 s nachdem der Assistent zuletzt sprach). Über der Grenze: Hat der Assistent in dieser Sitzung nie gesprochen → Ende (`no answer in 10 s`, meist ein Fehlalarm); sonst Pause (`parked (idle)`). |
| Nicht gemeint | Eine neue Transkriptzeile passt zu `StopPhrases.isNotAddressed` (siehe [unten](#abschiedsformeln-im-transkript)) → sofort Pause (`parked (not_addressed)`). |
| Pause | Stummschalt-Button antippen, zwei fallende Töne, `EchoGuard: parked (idle\|not_addressed) -> mic muted`. Chat und Bildschirm bleiben. Weiter: Wake-Word; der Nutzer hebt die Stummschaltung von Hand auf (`mic unmuted by hand -> unparked`); oder, nach einer Pause wegen fehlender Ansprache, der Assistent spricht mehr als 1 s nach Beginn der Pause (`late answer -> unparked`, das Mikrofon geht auf, wenn er fertig ist). Nach `park_sec` (60 s) in der Pause → Ende (`parked 60 s`). Mit `park_sec 0` endet das Gespräch statt der Pause (`10 s idle` oder `not addressed`). |
| Abschiedsformel | Etwa alle 500 ms werden neue Bildschirmtexte des Assistenten mit `Assistant.isStopPhrase` verglichen ([Listen unten](#abschiedsformeln-im-transkript)) → Ende (`stop phrase`). Es zählen nur Zeilen, die neu sind, seit der Sprachmodus-Bildschirm erschienen ist. |
| Obergrenze | 30 min nachdem der Sprachmodus-Bildschirm erschienen ist → Ende (`30 min cap`). |
| Ende | `EchoGuard: end conversation (<grund>) -> end button`: Stummschaltung aufheben, falls EchoGuard sie gesetzt hat, drei fallende Töne, den Beenden-Button drücken (Regex `endButton`). Gibt es keinen, zum Startbildschirm gehen. Gründe: `stop phrase`, `stop word`, `wake word`, `no answer in 10 s`, `parked 60 s`, `30 min cap`, `timeout`. |
| Zurück zur Uhr | Ist der Sprachmodus-Bildschirm etwa 1,5 s weg → zum Startbildschirm. Die Bedienungshilfe sieht die App gehen und sendet `RESUME`. |

Die Zeiten im Log folgen den Einstellungen: Mit `--ei idle_sec 15` heißt der Grund `no answer in 15 s`, und `no answer in 20 s`
oder `30 s`, wenn eine der längeren Grenzen galt.

<p align="center">
  <img src="../images/voice-session.de.svg" alt="Zeitleiste eines Gesprächs: Hey Claude, der Sprachmodus startet nach etwa 3 Sekunden in einem neuen Chat, Claude spricht, du sprichst, und so weiter, ohne Wake-Word zwischen den Fragen. Redet 10 Sekunden niemand mit Claude, geht das Gespräch in die Pause; es endet mit Danke Claude, nach 60 Sekunden Pause oder mit der mittleren Taste. Darunter: Der Lichtring am Rand der Uhr zeigt den Zustand" width="900">
</p>

<a id="stop-phrases-in-the-transcript"></a>

### Abschiedsformeln im Transkript

`StopPhrases` in `Assistant.kt` enthält alle Formeln. Groß- und Kleinschreibung spielen keine Rolle.

| Art | Passt auf | Wirkung |
|---|---|---|
| Verabschiedung mit Namen | der Name (`nameRegex`; Claude: claude, claud, klaud, clod, cloud, klod; ChatGPT: chat gpt, chatgbt, tschatt gpt …) mit höchstens 3 Leer- oder Satzzeichen neben einem dieser Wörter. **Vor** dem Namen: danke, dankeschön, stopp, stop, tschüss, tschüs, ciao, ende, beenden, auf wiedersehen, bye, gute nacht, sei (jetzt / mal) still, ruhe, hör (jetzt) auf, das war's, thank you (very / so much), thanks (a lot), goodbye, good bye, see you, good night. **Nach** dem Namen: stopp, stop, danke, tschüss, ende, beenden, aus, sei (jetzt) still, ruhe, hör (jetzt) auf, schluss, gute nacht, das war's, bye, goodbye, good night, that's all, that is all. | Ende |
| Bloße Stopp-Zeile | eine ganze Zeile, wahlweise mit okay / ok / so / jetzt / bitte / na davor und bitte / jetzt / please / now danach: stopp, stop, halt, ruhe, schluss, aufhören, hör (jetzt / bitte) auf, beenden, beende, ende, tschüss, sei (jetzt / mal / bitte / doch) still / ruhig / leise, das war's, das wär's, danke das war's, nein danke, gute nacht, good night, stop it, be quiet, quiet, shut up, that's it, that's all, enough, bye, goodbye | Ende |
| Der Assistent wird still | irgendwo in einer Zeile: ich bin (jetzt / ab jetzt / mal / ganz) still / ruhig / leise, ich sag(e) (jetzt) nichts mehr, ich halte (jetzt) den Mund, I'll / I will be / stay / keep quiet / silent | Ende |
| Der Assistent verabschiedet sich | eine ganze Zeile: (okay) tschüss, ciao, bis bald / später / dann / zum nächsten Mal, mach's gut, bye, goodbye, see you (later / soon), take care | Ende |
| Nicht gemeint | irgendwo in einer Zeile: klingt, als (ob) würdest du (gerade) mit …; da / hier redet / spricht / unterhält sich (gerade) jemand / wer / ihr; nicht an / für mich gerichtet / gemeint; ich lass(e) euch; sprichst / redest du (gerade) mit mir; ich bin da / hier, wenn du mich brauchst; sounds like you're / you are talking / speaking to / with; are you talking to me; I'll let you (two / guys) talk / chat | Pause |

Keine Abschiedsformel: „Danke“ allein, „Okay“, „Warte“, „Moment“, „Pause“, der Name allein, „Hey Claude“. Ohne die bloßen
Stopp-Zeilen und das „ich bin still“ hat Claude ein bloßes „Stopp“ als Pause verstanden: Es hat sich selbst stummgeschaltet
und angekündigt, sich in ein paar Minuten wieder zu melden. Die Regexe sind durch JVM-Tests abgedeckt (`AssistantTest.kt`).

<a id="echo-cancellation-audio_effectsxml"></a>

### Echounterdrückung (`audio_effects.xml`)

Die Audio-HAL des Spot (Amazon/MediaTek) unterstützt die Software-Vorverarbeitung von Android, `libaudiopreprocessing.so`,
mit dem Lautsprecher-Ausgang als Echo-Bezug. LineageOS liefert `/vendor/etc/audio_effects.xml` mit auskommentierten Einträgen
dafür aus. `_voice_echo_cancel` in `scripts/voice.sh` schaltet sie ein:

1. Nennt `adb shell dumpsys media.audio_flinger` schon „Acoustic Echo Canceler“, meldet der Schritt „schon an“. Ohne Root
   (`id -u` ≠ 0) warnt er und überspringt. Sonst fragt er `[j/N]` (`--yes` antwortet Nein).
2. Er holt die Datei nach `backups/audio_effects.xml.orig` (einmalig) und passt eine Kopie mit `python3 -I` an
   (`_voice_aec_patch`). Die Anpassung darf beliebig oft laufen und prüft, dass das Ergebnis gültiges XML bleibt.
3. Er hängt `/` beschreibbar ein, bewahrt das Original auf dem Spot als `/vendor/etc/audio_effects.xml.orig-esl` auf (einmalig),
   spielt die angepasste Datei auf, setzt `chmod 644` und das SELinux-Label `u:object_r:vendor_configs_file:s0` und hängt
   wieder schreibgeschützt ein.
4. `killall audioserver` startet den Audiodienst neu (kein Neustart des Geräts). Nach 5 s prüft er `dumpsys media.audio_flinger`
   noch einmal. Fehlt der Echofilter dort, stellt er die Originaldatei wieder her.
5. Der Schritt läuft, bevor der Zuhör-Dienst startet, weil ein Neustart des Audiodienstes dessen Mikrofon abschneiden würde.
6. Das Ergebnis geht als `SET_THRESHOLD --ez duplex true|false` an Spot Voice. `./install.sh verify` zeigt die Zeile
   `Echounterdrückung an` (✓) oder `aus` (`?`, nie ein Fehler).

Die Anpassung fügt hinzu:

```xml
<libraries>
    …
    <library name="pre_processing" path="libaudiopreprocessing.so"/>
</libraries>
<effects>
    …
    <effect name="aec" library="pre_processing" uuid="bb392ec0-8d4d-11e0-a896-0002a5d5c51b"/>
    <effect name="ns" library="pre_processing" uuid="c06c8400-8e06-11e0-9cb6-0002a5d5c51b"/>
</effects>
<!-- Echo Spot Second Life: echo cancellation -->
<preprocess>
    <stream type="voice_recognition">
        <apply effect="aec"/>
    </stream>
    <stream type="voice_communication">
        <apply effect="aec"/>
    </stream>
    <stream type="mic">
        <apply effect="aec"/>
    </stream>
</preprocess>
```

Angewendet wird nur `aec`; `ns` (Rauschunterdrückung) ist angemeldet, wird aber nicht benutzt. Auf einem echten Spot getestet
am 24.11.2026 im Vollduplex: Claude hat seine Antworten zu Ende gesprochen, ohne sich selbst zu unterbrechen, und ließ sich
unterbrechen. Wie du die Änderung von Hand zurücknimmst, steht in [Kapitel 5](05-voice-assistant.md#die-echounterdrückung-dem-assistenten-ins-wort-fallen).

### RadioService

Ein Vordergrunddienst (Typ `mediaPlayback`) mit einem `MediaPlayer` und einer `MediaSession`. Weil er eine Mediensitzung hat,
funktionieren die Medientasten (Pause, weiter) wie bei Spotify, und Spot Clock zeigt Sendername und Logo in ihrer
Musik-Anzeige. `RadioBrowser` sucht bei radio-browser.info nach dem Namen, in einer weltweiten Anfrage (die 40 Treffer mit
den meisten Stimmen); innerhalb jeder Regel kommen Sender aus dem Land der Befehlssprache zuerst, dann die meisten Stimmen.
Dabei fragt es mehrere Server des Verzeichnisses nacheinander (`de1`, `de2`, `fi1`, `at1`, `all.api.radio-browser.info`),
mit kurzen Zeitlimits und höchstens 7,5 s pro Suche; antwortet keiner, sagt der Spot „keine Verbindung zum Internet“.
Welche „spiel X“-Bitten beim Verzeichnis ankommen und mit welcher Regel, entscheidet `PlayRouter` (siehe
[Medien](#media-spotify-and-radio)). `StationStore` hält die letzten 12 Sender in den Prefs der App: Ein bekannter Name
spielt ohne Suche, „Radio an“ (`RadioResume`) spielt den letzten, „nächster Sender“ (`RadioNext`) schaltet durch sie
hindurch. Während ein Befehl aufgenommen wird, wird das Radio nur gedämpft. Ein kurzer Verlust des Audiofokus schaltet es
stumm, ein dauerhafter (eine andere Musik-App) beendet es.

### Broadcasts

Alle Broadcasts nennen das Zielpaket. Von Spot Voice gesendet:

| Broadcast | An | Extras | Bedeutung |
|---|---|---|---|
| `ai.pocket.heyclaude.STATE` | `ai.pocket.spotclock` | `state` = `off` / `listening` / `active`, `assistant` = Anzeigename, `wake` = Befehlswort für den Hinweis beim Klingeln („Alexa“, „Hey Jarvis“, leer) | `active` ohne Karte lässt den Lichtring der Uhr langsam pulsieren (Gespräch läuft) und dämpft einen klingelnden Timer oder Wecker, höchstens 15 s nach dem letzten `STATE` |
| `ai.pocket.spotclock.TIMER` | `ai.pocket.spotclock` | `seconds` (long, 0 = abbrechen) | Timer (Ersatz, wenn die Uhr-API fehlt) |
| `ai.pocket.spotclock.ALARM` | `ai.pocket.spotclock` | `hour`, `minute`, `repeat` (int, `hour -1` = abbrechen) | Wecker (Ersatz) |
| `ai.pocket.spotclock.STOP_RINGING` | `ai.pocket.spotclock` | keine | klingelnden Timer oder Wecker stoppen (Ersatz) |
| `ai.pocket.spotclock.SNOOZE` | `ai.pocket.spotclock` | `minutes` (int, Standard 9) | schlummern (Ersatz) |

Von Spot Clock an Spot Voice gesendet, nur an Inhaber von `ai.pocket.permission.SPOT`: `ai.pocket.heyclaude.CLOCK_EVENT`
(`evt` = `now_playing` mit `pkg`, `state`, `title`, `artist`, `album`; `ringing` mit `kind`; `alarm_changed`) und
`ai.pocket.heyclaude.QUERY_STATE` (wenn ein Zifferblatt erscheint).

**Empfänger und Berechtigungen.** Beide Apps deklarieren und nutzen die Signatur-Berechtigung `ai.pocket.permission.SPOT`.
Nur Apps, die mit demselben Schlüssel signiert sind, können also die Broadcasts zwischen den Apps und die schreibenden
Methoden der Uhr-API nutzen (`scripts/build-apps.sh` prüft, dass beide APKs dasselbe Zertifikat tragen). Jeder Debug- und
Einstellungs-Broadcast braucht `android.permission.DUMP`: `adb shell` hat sie, andere Apps nicht, deshalb funktionieren
der Installer und die adb-Befehle in dieser Anleitung weiter. `QUERY_STATE`, `RESUME` von der Bedienungshilfe und
`CLOCK_EVENT` laufen über den SPOT-Empfänger; `RESUME` klappt auch aus adb. Spot Clock nimmt `STATE` nur von Apps mit
`ai.pocket.permission.SPOT` (Spot Voice) oder `android.permission.DUMP` (adb) an, damit keine andere App einen
klingelnden Wecker leise halten kann.

Von Spot Voice empfangen (`adb shell am broadcast -p ai.pocket.heyclaude -a ai.pocket.heyclaude.<ACTION> …`):

| Action | Extras | Wirkung |
|---|---|---|
| `SET_ASSISTANT` | `--es assistant claude\|chatgpt` | Assistent wechseln, Wake- und Stoppmodell neu laden |
| `SET_LANG` | `--es lang de\|en` | Befehlssprache wechseln, `vosk-<lang>` laden |
| `SET_THRESHOLD` | `--ef wake 0.6 --ef stop 0.5 --ei frames 4` | Erkennungsschwellen und Zahl der Fenster für das Wake-Word des Assistenten und das Stoppwort |
| `SET_THRESHOLD` | `--es wake_mode alexa\|hey_jarvis\|assistant\|off`, `--ef cmd_wake 0.5` (0.05–0.99), `--ei cmd_frames 3` (1–10) | [Wake-Modus](05-voice-assistant.md#alexa-für-befehle-claude-per-taste) (ein ungültiger Wert wird als Warnung ins Log geschrieben und ignoriert) sowie Schwelle und Fenster des Befehlsworts |
| `SET_THRESHOLD` | `--ez duplex true\|false`, `--es wake_in_session interrupt\|end`, `--ei idle_sec 10` (3–120), `--ei park_sec 60` (0–600, 0 = beenden statt Pause), `--ez earcons true\|false`, `--ez new_chat true\|false` | Gesprächs-Einstellungen ([Kapitel 5](05-voice-assistant.md#das-gespräch-einstellen)); jedes Extra ist optional, der Dienst schreibt `Thresholds: wake=… stop=… frames=… newChat=… duplex=… wakeInSession=… idle=…s park=…s earcons=… wakeMode=… cmdWake=…/…` ins Log |
| `SET_THRESHOLD` | `--ez speech true\|false`, `--es speech_mode assistant\|alarm\|a11y`, `--ez spotify_a11y true\|false` | dieselben Schalter wie in der App; im Log in einer eigenen Zeile `Speech: on=… mode=… spotifyA11y=…` |
| `SET_SPEECH` | `--ez on true\|false`, `--es mode assistant\|alarm\|a11y`, `--ef gain 1.0` (0–2) | gesprochene Antworten ([Kapitel 6](06-voice-commands.md#gesprochene-antworten)); Log `Speech: on=… mode=… gain=…` |
| `SET_MEDIA` | `--es spotify_strategies "S3,S4"`, `--ez spotify_a11y true\|false`, `--es artist_favourites "A; B"` | Reihenfolge der Spotify-Startwege, Tippen in Spotify, Lieblingskünstler für die Namenskorrektur; Log `Media: spotify_strategies=… spotify_a11y=… favourites=…` |
| `COMMAND` | `--es text "…"` | einen Sprachbefehl auswerten und ausführen, als wäre er gesprochen (nur Ausführen und Antwort, die Musik bleibt unberührt) |
| `HEARD` | `--es text "…"` | der ganze Weg, als hätte Vosk den Text nach dem Befehlswort gehört: Musik anhalten, Entscheidung, Antwort, Musik zurück; öffnet nie den Assistenten |
| `FEED_WAV` | `--es file <name>.wav --ez wake false\|true` | eine WAV-Datei (16 kHz, mono, 16 Bit) aus `files/test/` ersetzt das Mikrofon: `false` = nach dem Befehlswort (nur Vosk), `true` = mit dem Wake-Word, in Echtzeit |
| `SAY` | `--es utter "TimerSet:300"` oder `--es keys "p.time,v.hour.19,e.num.30"`, optional `--es lang de\|en` | eine Antwort oder rohe Prompt-Schlüssel sprechen; Log `EVT speak` und `EVT speak_done` mit `ms` und `first_ms` (Zeit bis zum ersten Ton) |
| `DUMP_STATE` | – | eine Zeile `EVT {"t":"state",…}`: Wake-Modus, Sprache, zuletzt gehörter Text und Ergebnis, spricht gerade, Musik, Lautstärke, Uhr |
| `RESUME` | – | wieder auf das Wake-Word hören |
| `MIC_MUTE` | `--ez on true\|false` | den Stummschalt-Button des Assistenten drücken (Test für EchoGuard) |
| `LEVEL_LOG` | `--ez on true\|false` | Pegel von Mikrofon und Lautsprecher ins Log schreiben |
| `DUMP_NODES` | – | den Bedienungshilfe-Baum aller Fenster ins Log schreiben |

`QUERY_STATE` nimmt Spot Voice nicht mehr von adb an (nur noch von Spot Clock). Seit Version 1.1 brauchen alle
Actions oben `android.permission.DUMP` und wirken deshalb nur aus `adb shell`.

Eine Sitzung ohne Sprechen starten:
`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW`.
Die mittlere Taste nimmt denselben Weg (`WakeWordService.triggerNow`).

## Spot Clock (`apps/clock`)

Paket `ai.pocket.spotclock`, Name „Spot Clock“ (auf Deutsch „Spot-Uhr“). Sie ist Startbildschirm und Bildschirmschoner.

| Klasse | Aufgabe |
|---|---|
| `ClockView` | wählt das Zifferblatt und legt die Ebenen übereinander, in einem Koordinatenraum von 480 Einheiten: Zifferblatt, Timer, Lichtring, Karte. Tickt einmal pro Sekunde (Tag), einmal pro Minute (Nacht) und mit 30 Bildern pro Sekunde nur, solange sich etwas bewegt; nicht sichtbar steht er still. Liest den Lichtsensor und die Tippzonen (Stopp, Schlummern, Musik-Buttons, große Uhrzeit der Nacht, App-Liste; ein Wischen ist kein Tippen). Für TalkBack beschreibt er sich als „Es ist 21:17“ bzw. „Es klingelt – doppeltippen zum Stoppen“. |
| `Theme` | die Design-Tokens: Farben (Slate, Ivory, Gray, Clay nur für Aktivität, Rot nur für Fehler), Deckkraftstufen, Schrift (Noto Serif für große Zahlen, Roboto sonst, nie unter 13 px), rundes Raster, Bewegung; `Theme.motion()` ist falsch, wenn „Animationen entfernen“ an ist. |
| `FacePainter`, `NightPainter`, `MusicPainter`, `RingingPainter` | Tagesansicht (vier Anzeigen: Sonne, Wetter, Regenring, Datum; Ebene mit Strichen und Anzeigen einmal pro Minute zwischengespeichert), Nachtansicht (alles in Clay auf Schwarz, Tippen = Uhrzeit 3 s groß), Musik-Anzeige (rundes Cover, Fortschritt am Rand, Tippen zeigt vorheriger / Pause-Weiter / nächster für 4 s, pausiert = Cover gedimmt, Abspielsymbol, „Pausiert“), Klingel-Ansicht (großer Stopp-Button, Hinweise, Schlummern bei Weckern). |
| `TimerLayer`, `RingPainter`, `CardPainter` | Timer-Bogen und die Kapseln oben (Restzeit) und unten (Wecker, Schlummern, verpasst); der Lichtring am Rand (`LISTENING` atmet, `HEARD` kreist, `OK`/`MUSIC`/`INFO` laufen kurz und verblassen, `ERROR` ein roter Puls, Zustand `active` ohne Karte langsamer Puls, bei `VOLUME` kein Ring); Infokarte, Karte „Ich höre zu“ und die Lautstärke-Skala. |
| `OverlayText`, `UiText`, `RoundLayout` | reines Java ohne Android: Overlay-Text zerlegen (Symbol-Token, zwei Zeilen, Lautstärke), berechnete Texte (Timerlänge mit Einheiten, Gruß), Reihen der App-Liste. Geprüft von `UiLogicTest` in `test.sh`. |
| `Overlay`, `Changes` | die aktuelle Karte (eine neue ersetzt die alte sofort); Änderungsmeldungen an Zifferblätter und Klingeldienst. |
| `VoiceLink` | empfängt `STATE` (Zustand und das `wake`-Wort für den Hinweis beim Klingeln) und sendet `QUERY_STATE`, wenn ein Zifferblatt erscheint; schickt `CLOCK_EVENT` an Spot Voice. Empfängt außerdem den Test-Hook `DEBUG_LUX` (nur mit `android.permission.DUMP`, also aus `adb shell`): `--ef lux 0` ersetzt den Lichtsensor und zeigt die Nachtansicht, `--ef lux -1` gibt ihn zurück. |
| `ClockApi` | der Content Provider `content://ai.pocket.spotclock.api` für Spot Voice und adb (Methoden in [apps/clock/README.md](../../apps/clock/README.md#clock-api-clockapi-content-provider)); Aufrufer brauchen `ai.pocket.permission.SPOT` oder `android.permission.DUMP`. |
| Lichtsensor (in `ClockView`) | Raumlicht in vier Stufen (Grenzen 4, 30, 250 Lux) → Display-Helligkeit 5 %, 25 %, 60 % oder die Systemeinstellung. Die dunkelste Stufe zeigt die Nachtansicht. Ohne Lichtsensor: Nachtansicht von 22:00 bis 07:00. |
| `Weather` | Vorhersage von Open-Meteo (ohne Schlüssel) für die gespeicherten Koordinaten; höchstens alle 15 Minuten, neuer Versuch nach 60 s, zwischengespeichert für Neustarts. WMO-Wettercode → Text und Symbol. Kein voreingestellter Ort. |
| `NowPlayingService`, `NowPlaying` | ein Benachrichtigungs-Listener, weil Android das verlangt, um Mediensitzungen anderer Apps zu lesen. Liest nur Titel, Interpret, Cover und Position; Benachrichtigungen werden ignoriert. Die Anzeige bleibt nach einer Pause 20 s stehen. |
| `Timers`, `AlarmFire`, `BootReceiver`, `RingService` | ein Timer, ein Wecker (mit Tagesmaske für Wiederholungen) und ein Schlummern, gesetzt über `ClockApi` oder Broadcast, ausgelöst über `AlarmManager` (exakt, auch im Ruhezustand erlaubt). Nach dem Booten, einem App-Update oder dem Umstellen von Uhrzeit oder Zeitzone werden sie neu geplant; ein einmaliger Wecker, der verstrichen ist, während der Spot aus war, gilt als verpasst. `RingService` holt sich kurz den Audiofokus (Musik pausiert und kommt zurück), zieht den Weckton in 30 s von 25 % auf 100 % hoch, dämpft ihn auf 15 %, solange Spot Voice zuhört (`STATE active`, höchstens 15 s nach dem letzten `STATE`), klingelt höchstens 10 min (Wecker) oder 3 min (Timer) und holt die Uhr nach vorn. Solange die Klingel-Ansicht vorn ist, liegt die Benachrichtigung in einem Kanal mit niedriger Wichtigkeit, damit sich nichts über den Stopp-Button schiebt. |
| `ClockDream` | dasselbe Zifferblatt als `DreamService` (Bildschirmschoner). |
| `ClockActivity` | die Uhr als Activity (Startbildschirm oder App), übernimmt den Ort (`--es lat --es lon --es place`), setzt die Helligkeit. Ein Tippen stoppt das Klingeln, öffnet die App-Liste (als Startbildschirm) oder schließt die Uhr (als App). |
| `AppsActivity` | App-Liste im Stil der Uhr: oben zwei, darunter drei Apps pro Reihe, in den Kreis eingepasst und zum Rand hin kleiner und ausgeblendet; Favoriten zuerst (Claude, Spotify, Spot Voice, ChatGPT, Aurora, Einstellungen); öffnet höchstens so hell wie die Uhr; die Liste endet über der Kapsel „Zur Uhr“. |

Die Texte stehen in `res/values` (englisch) und `res/values-de` (deutsch) und folgen der Systemsprache; Uhrzeiten sind immer im 24-Stunden-Format. Alle Klassen mit ihrer Aufgabe: [apps/clock/README.md](../../apps/clock/README.md#code-map) (englisch).

<a id="the-installer-installsh"></a>

## Der Installer (`install.sh`)

<p align="center">
  <img src="../images/install-flow.de.svg" alt="Die zehn Phasen von ./install.sh: doctor, dann unlock, backup, flash (einmalig, mit USB-Kabel), setup und apps (Android einrichten, hier bist du gefragt), voice, clock, button (optional), verify (wiederholbar, über WLAN)" width="900">
</p>

```
install.sh                  Einstieg: Optionen, Phasentabelle, Reihenfolge, Befehle
scripts/lib.sh              gemeinsame Helfer (Ausgabe, Fragen, adb-/fastboot-Wrapper, Downloads, Zustand)
scripts/doctor.sh           phase_doctor     ┐
scripts/unlock.sh           phase_unlock     │
scripts/backup.sh           phase_backup     │
scripts/flash.sh            phase_flash      │ eine Datei pro Phase,
scripts/setup.sh            phase_setup      │ jede definiert phase_<name>
scripts/apps.sh             phase_apps       │
scripts/voice.sh            phase_voice      │ (und phase_button)
scripts/clock.sh            phase_clock      │
scripts/verify.sh           phase_verify     ┘
scripts/build-apps.sh       build_apps (./install.sh build, --from-source)
scripts/files/mtk-kpd.kl    Tastenbelegung für die mittlere Taste (./install.sh button)
scripts/reference/          unlock-rook-tested.sh, das auf dem Gerät getestete Entsperr-Skript
```

So läuft ein Durchgang ab:

1. `install.sh` findet das Repository über seinen eigenen Pfad (es funktioniert aus jedem Ordner) und lädt `lib.sh` und alle Phasendateien.
   Startest du eine Phasendatei direkt (`bash scripts/voice.sh`), läuft `./install.sh voice`.
2. Es liest `.state/config.env`, wendet die Optionen an und fragt nach fehlenden Werten (Sprache, Assistent, Wetter-Ort).
3. Die Phasen laufen in ihrer festen Reihenfolge. Ohne Phasen auf der Befehlszeile werden erledigte Phasen übersprungen, und
   vor jeder fragt der Installer `Phase "X" jetzt ausführen? [J/n/skip]`. Phasen, die du ausdrücklich nennst, laufen immer, ohne diese Frage.
4. Eine erfolgreiche Phase wird in `.state/done/<phase>` vermerkt. Eine fehlgeschlagene Phase hält den Durchgang an und zeigt,
   wie du sie noch einmal startest. Eine Phase, die du in ihr selbst abgelehnt hast, gibt `PHASE_SKIPPED` zurück (10,
   `lib.sh`): Sie wird nicht als erledigt vermerkt, der Durchgang läuft weiter, und der nächste `./install.sh`-Lauf
   bietet sie wieder an (`Phase "button" übersprungen - nicht als erledigt markiert, …`). Das tut nur die Phase
   `button`, wenn du ihre Frage nach dem Neustart mit Nein beantwortest.

| Thema | Wie es gelöst ist |
|---|---|
| Zustand | `.state/config.env` enthält `ASSISTANT`, `LANG`, `PLACE`, `LAT`, `LON`, `DEVICE`, `SPOTIFY`, `TZ`, `SENSITIVITY`, `WAKE` (der Wake-Modus, `--wake`) als `KEY="value"`. Die Datei wird Zeile für Zeile in `CFG_*`-Variablen gelesen, nie per `source` (so überschreiben `LANG` und `TZ` nie die Umgebung). `ESL_STATE_DIR` verlegt den Ordner. |
| Probelauf | Jede Aktion an Gerät, Netzwerk oder Build läuft über wenige Wrapper (`adbx`, `adb_q`, `adb_t`, `fb_t`, `run`, `download`). Mit `--dry-run` schreiben sie `+ befehl` und liefern Platzhalter zurück. Ein Probelauf berührt kein Gerät, lädt nichts herunter und schreibt keinen Zustand. |
| Sprachen | Jede Meldung gibt es auf Englisch und Deutsch: `L "English" "Deutsch"`. `--lang` wählt aus. |
| Sicherheit | Entsperren und Flashen verlangen ein getipptes `YES`/`JA` (`--yes` allein bestätigt sie nie). Rein lesende Vorprüfungen vor dem Entsperren und dem Flashen. `guard_write` verweigert jedes Schreiben auf ein Blockgerät und jedes flash, erase, format oder wipe, das `preloader`, `lk`, `tee` oder `boot0`/`boot1` nennt. Bedienungshilfe und Benachrichtigungszugriff erst nach `[j/N]`. `open-link` liest den Link verdeckt ein, gibt ihn per stdin an den Spot und speichert ihn nie. |
| Downloads | nach `downloads/`, per sha256 geprüft, wiederverwendet, wenn schon vorhanden, bei falscher Prüfsumme in `.bad` umbenannt. |
| Portabilität | bash 3.2 (Standard auf macOS): keine assoziativen Arrays, kein `mapfile`, kein `${var,,}`, `"${arr[@]+…}"` für leere Arrays. Ein eingebauter Ersatz, wenn GNU `timeout` fehlt. |

Ausschnitt aus einem echten Probelauf (`./install.sh --dry-run --yes --lang de --assistant claude --place Berlin --sensitivity low voice`):

```
==> Assistent, Sprache und Schwellen einstellen
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant claude
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 5 --ez duplex false --es wake_mode assistant --ef cmd_wake 0.5 --ei cmd_frames 4
[ok] Assistent=claude, Sprache=de, wake=0.6/5 Fenster (low), stop=0.5
[ok] Wake-Modus assistant: Hey Claude → Claude + Sprachbefehle (Schwelle/Fenster 0.6/5)
     Halbduplex: "Hey Claude" unterbricht den Assistenten
+ adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
[ok] Spot Voice hört zu.
```

<a id="training-pipeline-training"></a>

## Trainings-Pipeline (`training/`)

`train.sh` erledigt alles mit einem Befehl; wie du es benutzt, steht in [Kapitel 8](08-wakeword-training.md).

| Teil | Aufgabe |
|---|---|
| `setup.sh` | uv-Umgebung mit Python 3.11 und genau den getesteten Versionen (`constraints.txt`); klont openWakeWord und piper-sample-generator auf festen Commits; spielt `patches/` ein; lädt Stimmen und Merkmalsmodelle (sha256). Darf beliebig oft laufen. |
| `patches/` | openWakeWord `data.py`: kein DeepPhonemizer (dessen Download gibt es nicht mehr), Aussprache aus der Wortdatei. `train.py`: DataLoader ohne Worker-Prozesse (macOS), kein versehentlicher TFLite-Export. |
| `piper_shim/` | lässt `train.py` von openWakeWord piper-sample-generator v3 mit einer englischen (904 Sprecher) und einer deutschen Stimme (236 Sprecher) benutzen; `german_words` entscheidet, welche Stimme einen Ausdruck liest. |
| `fetch_features.py`, `prep_data.py` | zwei je 4 GB große Teile der ACAV100M-Negativmerkmale per HTTP-Range-Requests; Raumimpulsantworten und Musik zum Verfremden. |
| `make_configs.py` | eine Konfiguration pro Modell aus der Wortdatei; löscht veraltete Clips und Merkmale. |
| `evaluate.py` | rechnet Mel → Embedding → Klassifikator genau wie die App und meldet Trefferquote, Verwechsler und Fehlalarme pro Stunde. |

<a id="build-and-signing"></a>

## Bauen und Signieren

| | Spot Voice | Spot Clock |
|---|---|---|
| Build | Gradle 8.10.2, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17 | `apps/clock/build.sh`: aapt2 → javac → d8 → zipalign → apksigner, ohne Gradle |
| Befehl | `cd apps/voice && ./gradlew testDebugUnitTest assembleRelease` | `cd apps/clock && VERSION_CODE=11 VERSION_NAME=1.1.0 bash build.sh` |
| Ergebnis | `app/build/outputs/apk/release/app-release.apk` | `build/spot-clock.apk` |
| Hinweise | Der erste Build lädt `melspectrogram.onnx`, `embedding_model.onnx`, `hey_jarvis_v0.1.onnx` und `alexa_v0.1.onnx` von openWakeWord nach `assets/models/` (CC BY-NC-SA 4.0, nicht eingecheckt). Abhängigkeiten: ONNX Runtime Android 1.20.0, Vosk Android 0.3.75. | Java-8-Syntax und **keine Lambdas oder Methodenreferenzen**: kompiliert mit javac gegen `android.jar`, dem mit dieser Toolchain `LambdaMetafactory` fehlt. Nimm anonyme Klassen. |

`./install.sh build` (oder `scripts/build-apps.sh`) baut beide nach `dist/spot-voice.apk`, `dist/spot-clock.apk` und
`dist/SHA256SUMS`. `--from-source` nimmt diese statt des Release-Downloads. Die reine Java-Logik der Uhr prüft
`cd apps/clock && ./test.sh` ohne Gerät (`AlarmMathTest` und `UiLogicTest`). Du brauchst JDK 17 oder neuer und das Android SDK
mit den Plattformen android-34 und android-30 sowie den build-tools.

**Signieren.** Sind alle vier Variablen `ESL_KEYSTORE`, `ESL_KEYSTORE_PASS`, `ESL_KEY_ALIAS` und `ESL_KEY_PASS` gesetzt,
signieren beide Builds mit diesem Schlüssel, sonst mit dem lokalen Debug-Schlüssel. Die Release-APKs auf GitHub
(`spot-voice.apk`, `spot-clock.apk`, `SHA256SUMS`) sind mit dem Release-Schlüssel des Projekts signiert. So prüfst du einen Download:

```bash
apksigner verify --print-certs spot-voice.apk
```

Die Zeile `Signer #1 certificate SHA-256 digest` muss
`4804b0ebd063a5828a38325adda7e893c506fe19c8c8e9964b46afdcdbb4a40e` lauten
(dasselbe wie `48:04:B0:EB:D0:63:A5:82:8A:38:32:5A:DD:A7:E8:93:C5:06:FE:19:C8:C8:E9:96:4B:46:AF:DC:DB:B4:A4:0E`).

> [!NOTE]
> Android aktualisiert eine App nur mit derselben Signatur. Wechselst du zwischen der Release-APK und einer selbst gebauten
> (Debug-Schlüssel), muss die App vorher deinstalliert werden. Der Installer bietet das an, aber die Einstellungen der App und
> ihre Bedienungshilfe-Freigabe gehen verloren und müssen neu gesetzt werden (`./install.sh voice` erledigt das).
>
> Beide Apps melden außerdem die Signatur-Berechtigung `ai.pocket.permission.SPOT` an, deshalb brauchen Spot Voice und
> Spot Clock dieselbe Signatur: beide aus dem Release oder beide mit `--from-source`. Weichen sie ab, lehnt Android die
> zweite ab (`INSTALL_FAILED_DUPLICATE_PERMISSION`); diese App zu deinstallieren hilft nicht, weil die andere die
> Berechtigung hält. Der Installer erklärt das und bietet an, die andere App zu deinstallieren (Standard: nein); danach
> installierst du sie auf dieselbe Art neu (`./install.sh clock` oder `./install.sh voice`, mit `--from-source`, wenn du
> selbst baust).

<a id="android-11-constraints-and-how-we-deal-with-them"></a>

## Grenzen von Android 11 und wie wir damit umgehen

| Grenze | Was sie hier bedeutet | Was der Code tut |
|---|---|---|
| Sichtbarkeit von Paketen (Android 11) | Eine App kann andere Apps, die sie nicht angemeldet hat, weder sehen noch starten. | Spot Voice meldet `com.anthropic.claude`, `com.openai.chatgpt`, `ai.pocket.spotclock` und `com.spotify.music` in `<queries>` an. Spot Clock meldet den Launcher-Intent an, damit ihre App-Liste alle Apps zeigen kann. |
| Exportierte Empfänger | Jede App könnte Broadcasts an einen exportierten Empfänger schicken. | Debug- und Einstellungs-Broadcasts brauchen `android.permission.DUMP` (die hat nur `adb shell`); der Verkehr zwischen den beiden Apps nutzt die Signatur-Berechtigung `ai.pocket.permission.SPOT`. |
| Activity-Starts aus dem Hintergrund (ab Android 10) | Ein Dienst kann nicht einfach eine App nach vorn holen. | Erlaubt, weil Spot Voice eine gebundene Bedienungshilfe hat. Der Installer erteilt außerdem „Über anderen Apps einblenden“ (`appops set … SYSTEM_ALERT_WINDOW allow`). |
| Gerät mit wenig RAM (`ro.config.low_ram=true`) | Auf solchen Geräten bietet Android den Schalter „Über anderen Apps einblenden“ in den Einstellungen nicht an. | Der Installer setzt ihn per `appops` über adb; der Start per Wake-Word hängt nicht davon ab. |
| Mikrofon im Hintergrund (Android 11, „nur während der Nutzung“) | Ein aus dem Hintergrund gestarteter Mikrofondienst bekommt unter Umständen nur Stille. | Vordergrunddienst vom Typ `microphone`. Nach dem Booten startet `BootReceiver` den Dienst über die unsichtbare `BootStartActivity`, wenn er Activities starten darf (nichts blitzt auf dem Bildschirm auf), sonst direkt. Öffnest du die App, startet sie das Zuhören aus dem Vordergrund. Die App zeigt „Das Mikrofon hört nur Stille“. |
| Implizite Broadcasts (ab Android 8) | Empfänger aus dem Manifest bekommen keine Broadcasts ohne Paketangabe. | Jeder Broadcast nennt sein Paket (`-p` auf der Befehlszeile, `setPackage` im Code). |
| Doze | Arbeit im Hintergrund wird gedrosselt. | Der Installer setzt Spot Voice auf die `deviceidle`-Ausnahmeliste; der Dienst hält einen Partial Wake Lock. |
| Nur 32 Bit (`armeabi-v7a`) | Apps, die es nur in 64 Bit gibt, laufen nicht. | Spot Voice gibt es nur als `armeabi-v7a`; der Aurora-Notweg warnt, wenn eine App keinen `armeabi-v7a`-Split hat. |
| Echofilter in LineageOS abgeschaltet; System-Stummschaltung des Mikrofons wird ignoriert | Der Assistent hört sich selbst. | Der Installer schaltet den Software-Echofilter in `audio_effects.xml` ein (Vollduplex). Ohne ihn tippt EchoGuard den eigenen Stummschalt-Button der App an (Halbduplex). |

<a id="add-another-assistant"></a>

## Einen weiteren Assistenten hinzufügen

1. Die App auf dem Spot installieren und ihre Beschriftungen herausfinden: `DUMP_NODES` einmal im Chat-Bildschirm und einmal
   im Sprachmodus ausführen (siehe [Sprachmodus-Button wird nicht gefunden](09-troubleshooting.md#sprachmodus-button-wird-nicht-gefunden)).
2. Einen Eintrag im Enum `Assistant` in `apps/voice/app/src/main/java/ai/pocket/heyclaude/Assistant.kt` anlegen:
   `id` (kleingeschrieben; wird in Einstellungen, Broadcasts und Modelldateinamen benutzt), `displayName`, `packageName` und die Regexe
   `voiceButton`, `voiceButtonExclude`, `newChatButton`, `micMuteLabel`, `micUnmuteLabel`, `endButton`,
   `endNotificationAction` und `nameRegex` (wie das Transkript der App den Namen schreibt, für die Abschiedsformeln).
3. Das Paket in `<queries>` in `apps/voice/app/src/main/AndroidManifest.xml` eintragen.
4. JVM-Tests in `AssistantTest.kt` ergänzen: Beschriftungen, die passen müssen, und solche, die nicht passen dürfen (Diktat darf
   nie zum Sprachmodus-Button passen). `./gradlew testDebugUnitTest` ausführen.
5. Die Modelle trainieren: eine Wortdatei mit den Modellen `hey_<id>` und `danke_<id>`
   ([Kapitel 8](08-wakeword-training.md#so-funktioniert-eine-wortdatei)); die Ergebnisse nach `models/` legen.
6. Dem Installer die neue ID beibringen: `assistant_label`, `assistant_pkg`, `assistant_wake_model` und
   `assistant_stop_model` in `scripts/lib.sh`, außerdem die Prüfungen auf `claude|chatgpt` und die Hilfetexte in `install.sh`.
7. Optional: das Paket zu den Favoriten in `apps/clock/src/ai/pocket/spotclock/AppsActivity.java` hinzufügen.
8. Auf einem echten Spot bauen und testen: `./install.sh apps voice --assistant <id> --from-source`, dann `./install.sh verify`.

Die Auswahl des Assistenten in der App Spot Voice und der Broadcast `SET_ASSISTANT` nutzen das Enum, dort ist also nichts zu ändern.

<a id="testing-on-the-spot"></a>

## Testen auf dem Spot

`scripts/test-voice.sh` testet Spot Voice über adb auf einem angeschlossenen Spot. Es schickt die Test-Hooks (`HEARD`,
`FEED_WAV`, `SAY`, `DUMP_STATE`) und prüft die `EVT`-Logzeilen mit `scripts/test/assert.py` gegen die Fälle in
`scripts/test/cases.de.tsv` und `cases.en.tsv` (Text so, wie Vosk ihn schreibt, erwartete Aktion, erwartete Antwort,
weitere Prüfungen wie die Lautstärke, der Timer der Uhr oder die Mediensitzung von Spotify).

```bash
scripts/test-voice.sh heard --lang de          # jeder Fall, als wäre er nach „Alexa“ gehört worden
scripts/test-voice.sh clock prompts            # Timer- und Wecker-Fälle; jede Art gesprochener Antwort einmal
scripts/test/render-utterances.sh --lang en    # die Fälle als WAV-Dateien sprechen (auf diesem Computer)
scripts/test-voice.sh wav wav_wake --lang en   # die WAVs durch Vosk, mit und ohne „Alexa“
scripts/test-voice.sh unit                     # die JVM-Unit-Tests, ohne Spot
```

| Suite | Was sie tut |
|---|---|
| `unit` | die JVM-Unit-Tests von `apps/voice` (nur auf diesem Computer) |
| `heard` | jeder Fall, als hätte Vosk ihn nach „Alexa“ gehört (`HEARD`) |
| `wav` | gerenderte Sprache durch Vosk (`FEED_WAV --ez wake false`) |
| `wav_wake` | „Alexa, <Befehl>“ ersetzt das Mikrofon: Wake-Word plus Vosk (`FEED_WAV --ez wake true`) |
| `spotify` | die Musik- und Radio-Fälle, mit Prüfung der Mediensitzung (spielt, Künstler oder Sender) |
| `clock` | die Timer- und Wecker-Fälle, mit Prüfung des Zustands von Spot Clock über ihre API |
| `prompts` | jede Art gesprochener Antwort einmal (`SAY`) |
| `all` | alle zusammen |

Auf dem Spot spielen die Suiten Ton ab und stellen Timer und Wecker, deshalb fragt das Skript vorher (`[j/N]`, `--yes`
antwortet mit Ja), und `--dry-run` gibt nur die Befehle aus. Es stellt den Wake-Modus auf `alexa` und die
Musiklautstärke auf Stufe 1 (`--loud`: 40 % des Maximums), und direkt nach jedem Lautstärke-Fall wieder darauf zurück.
Die Prüfungen lesen die `EVT`-Logzeilen und den Zustand des Systems (Lautstärke, Mediensitzung, die API der Uhr), nicht
den Ton; die leise Lautstärke ändert die Ergebnisse also nicht. Am Ende stellt es Lautstärke, Wake-Modus,
Befehlssprache, Wiedergabe, Timer und Wecker wieder her und löscht seinen Testordner auf dem Spot. Logs landen in `.state/test-logs/` (lokal, nie eingecheckt).
`scripts/test/render-utterances.sh` spricht die Testsätze mit macOS `say` (Standard) oder Piper (`--engine piper`) in
16-kHz-WAV-Dateien unter `.state/test-audio/`; dabei wird keine echte Stimme aufgenommen, und nichts geht an den Spot,
bis eine `wav`-Suite die Dateien hinüberschiebt.

`scripts/spike-spotify.sh` misst, wie zuverlässig und wie schnell jeder Startweg von Spotify auf dem Spot klappt, je
nach Zustand von Spotify (läuft nicht, ruht, spielt), und schlägt die Reihenfolge für `SET_MEDIA` vor. Es spielt Musik
ab und schickt nur Künstlernamen an MusicBrainz.

Ergebnisse auf einem echten Spot (29.11.2026): `heard` deutsch 90 von 90, englisch 76 von 76; `clock` (deutsch) 32 von
32; `prompts` 34 von 34; `wav` und `wav_wake` zusammen 170 von 178 (deutsche Fälle, macOS-Stimme „Anna“, kleines deutsches
Vosk-Modell; die restlichen Fehlschläge liegen an diesem Modell, zum Beispiel „Queen“ → „wen“ und „Ed Sheeran“ →
„engagieren“). `unit`: 312 JVM-Tests, einer davon übersprungen. Spot Clock: `test.sh` mit 42 Prüfungen von `AlarmMath`
und 86 von `UiLogicTest`. Details in [Kapitel 6](06-voice-commands.md#prüfen).

<a id="contributing"></a>

## Mitmachen

- Lies zuerst [docs/SPEC.md](../SPEC.md); dort sind die Verträge zwischen Installer, Apps und Doku festgelegt.
- **Shell:** bash-3.2-kompatibel und shellcheck-sauber bleiben, jede Aktion an Gerät oder Netzwerk über die Wrapper in
  `lib.sh` laufen lassen, damit `./install.sh --dry-run --yes` ohne Gerät weiter funktioniert, und jede Meldung in beiden
  Sprachen mit `L "…" "…"` schreiben.
- **Spot Voice:** die JVM-Tests ausführen (`./gradlew testDebugUnitTest`) und, mit einem Spot, `scripts/test-voice.sh`
  ([Testen auf dem Spot](#testen-auf-dem-spot)). Die Claude-Beschriftungen sind durch einen Test festgeschrieben, weil sie
  auf einem echten Spot abgestimmt wurden; ändere sie nur nach einem neuen Test mit `DUMP_NODES`. Neue gesprochene
  Antworten: `tools/voice-prompts/phrases.py` und `speech/Composer.kt` zusammen ändern, dann rendern.
- **Spot Clock:** Java 8, keine Lambdas, jeder sichtbare Text in `res/values` und `res/values-de`; `./test.sh` ausführen.
- **Doku:** `docs/en` und `docs/de` haben dieselben Dateien und denselben Aufbau. Screenshots dürfen keine privaten Chat-Inhalte zeigen.
- **Datenschutz:** nie `.state/`, `downloads/`, `backups/`, Keystores, WLAN-Daten, Seriennummern oder echte IP-Adressen
  einchecken (`.gitignore` deckt die Ordner ab).
- **Ehrlichkeit:** Sag, was du auf einem echten Spot getestet hast und was nicht.

<a id="what-the-installer-does-for-you"></a>

## Was der Installer für dich erledigt

Welche Phase welchen Teil einrichtet:

| Phase | Teile |
|---|---|
| `setup` | Sprache und Zeitzone, Anzeigedichte 120, Display aus nach 60 s, Aurora Store, adb über WLAN |
| `apps` | Claude oder ChatGPT (und Spotify) über Aurora, mit dem Split-APK-Notweg; Hilfe bei der Anmeldung |
| `voice` | installiert Spot Voice; Mikrofon-Recht; `appops SYSTEM_ALERT_WINDOW`; `deviceidle`-Ausnahmeliste; Echounterdrückung in `/vendor/etc/audio_effects.xml` nach `[j/N]` (braucht Root); startet `WakeWordService`; kopiert `hey_/danke_<assistent>.onnx` und das Vosk-Modell; Bedienungshilfe nach `[j/N]`; fragt nach dem Wake-Modus (`choose_wake_mode`, `--wake`); sendet `SET_ASSISTANT`, `SET_LANG`, `SET_THRESHOLD` (mit `--ez duplex`, `--es wake_mode`, `--ef cmd_wake`, `--ei cmd_frames`) |
| `clock` | installiert Spot Clock; Benachrichtigungszugriff nach `[j/N]`; Startbildschirm; Einstellungen für den Bildschirmschoner; sucht den Wetter-Ort und startet `ClockActivity` mit `lat`, `lon`, `place` |
| `button` | nach `[j/N]` (Standard Nein; abgelehnt = `PHASE_SKIPPED`, nicht als erledigt vermerkt) und mit Root: Tastenbelegung `/data/system/devices/keylayout/mtk-kpd.kl` (`system:system`, 644, `restorecon`); Neustart und Warten (`reboot_and_wait`: wartet auf `sys.boot_completed`, fragt erst nach dem Hochfahren nach adb über WLAN); wieder `adb root`; prüft `KeyLayoutFile` in `dumpsys input`; stellt den Wake-Modus ein (`_voice_send_wake_mode`: wartet bis zu 30 s auf den `WakeWordService`, schickt `SET_THRESHOLD` bis zu dreimal, bis das Log `wakeMode=` bestätigt). Scheitert ein Schritt nach der Frage zum Wake-Modus, stellt sie das vorige `WAKE` wieder her. `button-off` liest den Modus auf dem Spot (`wake_mode_on_spot`) und `WAKE`; steht einer davon auf `alexa`, `hey_jarvis` oder `off`, bietet es `assistant` an und schickt das, bevor es die Datei löscht; es startet neu, wenn die Tastenbelegung aktiv war |
| `verify` | prüft alles oben Genannte und macht einen Live-Test |
| `build` / `--from-source` | baut beide Apps aus diesem Repository |
| `train` | startet `training/train.sh` |

<a id="check"></a>

## Prüfen

Jeden Teil kannst du einzeln prüfen (Spot per adb verbunden):

```bash
# der Zuhör-Dienst läuft
adb shell dumpsys activity services ai.pocket.heyclaude | grep WakeWordService
# eine Sitzung ohne Sprechen starten und das Log mitlesen
adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW
adb logcat -s HeyClaude OpenWakeWord
# den Lichtring der Uhr langsam pulsieren lassen (wie während eines Gesprächs)
adb shell am broadcast -a ai.pocket.heyclaude.STATE -p ai.pocket.spotclock --es state active --es wake Alexa
# ein Timer über 10 Minuten auf der Uhr, dann wieder abbrechen
adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 600
adb shell am broadcast -a ai.pocket.spotclock.TIMER -p ai.pocket.spotclock --el seconds 0
# eine gesprochene Antwort, und der Zustand von Spot Voice als eine Logzeile
adb shell am broadcast -a ai.pocket.heyclaude.SAY -p ai.pocket.heyclaude --es utter "TimerSet:300"
adb shell am broadcast -a ai.pocket.heyclaude.DUMP_STATE -p ai.pocket.heyclaude
```

Nach dem Test mit `STATE` schickst du `--es state listening`, oder du drückst „Startbildschirm“: Sobald ein Zifferblatt
erscheint, fragt die Uhr Spot Voice nach seinem echten Zustand. Oder alles auf einmal: `./install.sh verify`, und mit
einem Spot `scripts/test-voice.sh`.

<a id="if-something-goes-wrong"></a>

## Wenn etwas schiefgeht

- Logs und was sie bedeuten: [Logs sammeln](09-troubleshooting.md#logs-sammeln).
- Das automatische Antippen findet den Button nicht: [Sprachmodus-Button wird nicht gefunden](09-troubleshooting.md#sprachmodus-button-wird-nicht-gefunden).
- Der Assistent hört sich selbst: [Der Assistent unterbricht sich selbst](09-troubleshooting.md#der-assistent-unterbricht-sich-selbst).
- Ein Gespräch endet nicht: [Das Gespräch endet nicht](09-troubleshooting.md#das-gespräch-endet-nicht).
- Die mittlere Taste ist wieder die Ein/Aus-Taste: [Die mittlere Taste arbeitet wieder als Ein/Aus-Taste](09-troubleshooting.md#die-mittlere-taste-arbeitet-wieder-als-einaus-taste).
- Das Bauen der Apps scheitert: Die Build-Skripte melden, was fehlt (JDK 17, Android-SDK-Plattformen 34 und 30,
  build-tools); `./install.sh build` erklärt, wie du sie installierst.
- Alles andere: [9 · Fehlerbehebung und FAQ](09-troubleshooting.md).

---
[← 9 · Fehlerbehebung und FAQ](09-troubleshooting.md) · [Übersicht](../../README.de.md)
