<sub>[English](../en/05-voice-assistant.md) · **Deutsch**</sub>

# 5 · Sprachassistent: Claude oder ChatGPT

> **Ziel:** „Hey Claude“ sagen und freihändig mit Claude (oder ChatGPT) reden, im Sprachmodus der jeweiligen App. · **Zeit:** etwa 20–30 Minuten · **Installer:** `./install.sh apps voice`

Das ist das Herzstück des Projekts. Nach diesem Kapitel funktioniert dein Spot so:

1. Du sagst das Wake-Word. Der Spot erkennt es selbst, ganz ohne Internet, und antwortet mit zwei kurzen, steigenden Tönen: „Ich höre dich.“
2. Der Spot schaltet den Bildschirm ein, öffnet in der Claude-App (oder ChatGPT) einen neuen Chat und tippt für dich auf den Sprachmodus-Button.
3. Du sprichst mit dem Assistenten, und er antwortet mit seiner eigenen Stimme. Sprache rein, Sprache raus, genau wie am Handy. Zwischen zwei Fragen brauchst du kein Wake-Word. Mit Echounterdrückung kannst du ihm jederzeit ins Wort fallen.
4. Wenn 10 Sekunden lang niemand mit Claude redet, geht das Gespräch in die Pause (zwei fallende Töne). „Hey Claude“ macht weiter.
5. Das Gespräch endet mit „Danke Claude“ (drei fallende Töne), nach 60 Sekunden Pause oder auf einem der anderen Wege. Der Spot geht zurück zur Uhr und wartet auf das nächste Wake-Word.

> [!TIP]
> Ist die mittlere Taste eingerichtet (`./install.sh button`), empfiehlt sich eine andere Aufteilung: „Alexa“ startet nur Sprachbefehle, und die mittlere Taste startet und beendet Claude. Siehe [Alexa für Befehle, Claude per Taste](#alexa-für-befehle-claude-per-taste).

> [!WARNING]
> Der freihändige Sprachmodus antwortet **jedem**, der im Raum spricht, nicht nur dir. Solange Claudes Mikrofon offen ist, hört und transkribiert Claude alles, was in der Nähe des Spot gesagt wird, auch den Fernseher. Der Spot hilft so: Redet 10 Sekunden niemand mit Claude, schaltet er Claudes Mikrofon stumm ([Pause](#pause-wenn-niemand-mit-claude-redet)). Geräusche im Raum halten das Gespräch dabei nicht offen. Sagt Claude, dass es nicht gemeint war („Klingt, als würdest du gerade mit … reden“), geht das Gespräch sofort in die Pause. Ein [Tipp für Claudes Einstellungen](#tipp-claude-auf-den-lautsprecher-einstellen) hilft zusätzlich.

Dafür sorgen zwei kleine Android-Apps aus diesem Projekt. **Spot Voice** hört auf das Wake-Word, startet den Sprachmodus und hält das Gespräch am Laufen. **Spot Clock** ist die runde Uhr (Kapitel 7). Das Gespräch selbst läuft in der offiziellen Claude- oder ChatGPT-App. Dieses Projekt ersetzt oder imitiert sie nicht.

<p align="center">
  <img src="../images/voice-session.de.svg" alt="Ablauf eines Sprachgesprächs: Du sagst Hey Claude, der Spot öffnet in etwa 3 Sekunden den Sprachmodus in einem neuen Chat, Claude spricht, du sprichst, und so weiter, ohne Wake-Word zwischen den Fragen. Redet 10 Sekunden niemand mit Claude, geht das Gespräch in die Pause. Es endet mit Danke Claude, nach 60 Sekunden Pause oder mit der mittleren Taste, danach kehrt der Spot zur Uhr zurück. Darunter: Der Lichtring am Rand der Uhr zeigt den Zustand" width="880">
</p>

---

## Claude oder ChatGPT?

Beide werden unterstützt, und du kannst jederzeit wechseln (siehe [Zwischen Claude und ChatGPT wechseln](#zwischen-claude-und-chatgpt-wechseln)). Nimm den, für den du ein Konto hast.

| | Claude | ChatGPT |
|---|---|---|
| App | Claude von Anthropic (`com.anthropic.claude`) | ChatGPT von OpenAI (`com.openai.chatgpt`) |
| Installiert über | Aurora Store (kein Google-Konto nötig) | Aurora Store (kein Google-Konto nötig) |
| Anmeldung | Magic Link per E-Mail, auf dem Spot geöffnet mit `./install.sh open-link` | E-Mail-Adresse und Code aus der E-Mail, auf dem Spot eingetippt |
| Wake-Word | „Hey Claude“ | „Hey ChatGPT“ |
| Stoppwort (auf dem Spot erkannt) | „Danke Claude“, „Claude stopp“, „Stopp Claude“, „Tschüss Claude“, „Sei still Claude“ | „Danke ChatGPT“, „ChatGPT stopp“, „thanks ChatGPT“ |
| Stand | auf einem echten Spot getestet | neu, weniger getestet als Claude |

Du brauchst ein eigenes Konto bei Anthropic oder OpenAI. Was der Sprachmodus der App in deinem Tarif kann, bekommst du auch auf dem Spot.

> [!NOTE]
> **Die ChatGPT-Unterstützung ist neu und weniger getestet als Claude.** Die ChatGPT-App lässt sich installieren und läuft auf dem Spot. Spot Voice findet die Buttons in einer Assistenten-App über ihre Beschriftung auf dem Bildschirm: den Sprachmodus-Button, den Stummschalt-Button und den Beenden-Button. Für Claude wurden diese Beschriftungen auf einem echten Spot abgeglichen. Für ChatGPT läuft der Abgleich auf dem Gerät noch. Die [Pause](#pause-wenn-niemand-mit-claude-redet) und das [Unterbrechen ohne Echounterdrückung](#dazwischenreden-und-unterbrechen) hängen an den Beschriftungen des Mikrofon-Buttons und sind mit ChatGPT deshalb noch nicht erprobt. Wird der Sprachmodus-Button oder der Stummschalt-Button nicht gefunden, lies [ChatGPT-Beschriftungen kalibrieren](#chatgpt-beschriftungen-kalibrieren-dump_nodes) und melde bitte, was du siehst.

---

## Schritt 1 · Assistenten-App installieren

Der Installer öffnet die Seite der App im **Aurora Store**. Das ist ein quelloffener Client für den Play Store, der ohne Google-Konto auskommt. Aurora hast du in Kapitel 4 installiert.

1. Starte am Computer im Projektordner:

   ```bash
   ./install.sh apps
   ```

   Für ChatGPT hängst du `--assistant chatgpt` an. Ohne diese Option fragt der Installer beim ersten Lauf nach. Standard ist Claude.
2. Beim ersten Mal fragt der Installer: `Auch Spotify installieren (für Sprachbefehle wie "spiele ..."; braucht ein Spotify-Konto)? [j/N]`. Antworte `j`, wenn du Musik per Stimme steuern willst (Kapitel 6). Nachholen kannst du das mit `./install.sh apps --spotify`. Dieser Lauf zeigt die Anmeldeschritte deines Assistenten noch einmal. Bist du schon angemeldet, drück einfach Enter bei `Enter drücken, wenn du angemeldet bist ...` (bei Claude vorher `Login-Link jetzt einfügen?` mit `n` beantworten).
3. Schau auf den Spot. Aurora Store öffnet die Seite der App. Bist du zum ersten Mal in Aurora, geh durch die Willkommensseiten und wähle den Login **„Anonym“**.
4. Tippe auf **„Installieren“** und bestätige den Android-Dialog mit **„Installieren“**.
5. Warte. Der Installer merkt selbst, wann die Installation fertig ist (er wartet bis zu 10 Minuten), und meldet `[ok] Claude installiert`.
6. Der Installer fragt, ob er das Mikrofon für die App gleich erlauben soll. Antworte `J`. Sonst fragt die App beim ersten Gebrauch.

> [!TIP]
> Zeigt Aurora die App nach den Willkommensseiten nicht von selbst an, starte einfach noch einmal `./install.sh apps`.

**Wenn der Installer von Aurora hängt.** Auf diesem ROM wird die Installationsbestätigung von Aurora manchmal nie fertig. Der Installer bietet dann einen geprüften Notweg an. Er holt die Dateien, die Aurora schon heruntergeladen hat, vom Spot, prüft mit `apksigner`, dass jeder Teil (Split-APK) dieselbe gültige Signatur hat, und installiert sie mit `adb install-multiple`. Dieser Notweg braucht „Debugging als Root“ (Kapitel 4) und `apksigner` aus den Build-Tools des Android SDK auf deinem Computer. Fehlt eins davon, sagt dir der Installer Bescheid. So bekommst du `apksigner`: [Aurora-Installation hängt](09-troubleshooting.md#aurora-install-hangs).

## Schritt 2 · Anmelden

Am Ende der Phase `apps` öffnet der Installer die Assistenten-App auf dem Spot und zeigt dir die Schritte zur Anmeldung. Zugangsdaten laufen nie über die Kommandozeile, und der Installer speichert nichts davon.

### Claude: der Magic Link

Claude meldet dich mit einem Link an, den du per E-Mail bekommst. Dieser Link muss **auf dem Spot** geöffnet werden, also auf dem Gerät, auf dem du dich anmeldest. Einen langen Link auf dem kleinen runden Display einzutippen ist unpraktisch. Deshalb reicht der Installer ihn für dich weiter.

1. Wähle auf dem Spot **„Mit E-Mail fortfahren“** und tippe deine E-Mail-Adresse ein. (Mit `scrcpy` tippt es sich leichter, siehe den Tipp unten.)
2. Öffne am Computer die E-Mail von Anthropic. Klick mit der rechten Maustaste auf den Anmelde-Button und kopiere den Link.
3. Der Installer fragt `Login-Link jetzt einfügen? [J/n]`. Drück Enter. Willst du das später erledigen, starte:

   ```bash
   ./install.sh open-link
   ```

4. Füge den Link ein und drück Enter. **Du siehst den Text nicht.** Das ist Absicht. Der Link wird nicht gespeichert, nicht protokolliert und taucht nicht in der Prozessliste deines Computers auf.
5. Schau auf den Spot. Die Claude-App öffnet den Link und schließt die Anmeldung ab.
6. Erlaube das Mikrofon, wenn Claude danach fragt.
7. Zurück am Computer drückst du Enter bei `Enter drücken, wenn du angemeldet bist ...`.

### ChatGPT: E-Mail und Code

1. Auf dem Spot ist die ChatGPT-App offen. Melde dich mit deiner E-Mail-Adresse an.
2. Tippe den Code aus der E-Mail auf dem Spot ein.
3. Erlaube das Mikrofon, wenn ChatGPT danach fragt.
4. Zurück am Computer drückst du Enter.

„Mit Google fortfahren“ braucht die Google-Dienste, und die hat dieses ROM nicht. Das klappt also nicht. Auch die Anmeldung mit Apple funktioniert eventuell nicht. Nimm die E-Mail.

> [!TIP]
> Tippen auf einem runden 2,5-Zoll-Display ist mühsam. `scrcpy` spiegelt den Spot in ein Fenster auf deinem Computer, dann funktionieren Tastatur und Maus:
>
> ```bash
> brew install scrcpy
> scrcpy                       # über WLAN: scrcpy -s 192.168.x.y:5555
> ```

## Schritt 3 · Spot Voice installieren

```bash
./install.sh voice
```

Diese Phase läuft von allein. Sie stellt dir zwei Fragen: zuerst nach der Echounterdrückung, dann nach der Bedienungshilfe. Beim ersten Mal fragt sie außerdem, auf welches Wort Spot Voice hören soll (den [Wake-Modus](#alexa-für-befehle-claude-per-taste)). Jeden ihrer Schritte findest du unter [Was der Installer für dich erledigt](#was-der-installer-für-dich-erledigt).

### Die Echounterdrückung: dem Assistenten ins Wort fallen

Ohne Echounterdrückung hört der Assistent seine eigene Stimme aus dem Lautsprecher und unterbricht sich selbst. Der originale Audiotreiber des Spot (von Amazon und MediaTek) kann das Echo herausrechnen: Er unterstützt den Software-Echofilter von Android (`libaudiopreprocessing.so`) und nimmt den Lautsprecher-Ausgang als Bezug. LineageOS liefert diesen Filter nur abgeschaltet aus. Der Installer kann ihn einschalten:

```text
==> Echounterdrückung (dem Assistenten ins Wort fallen)
Ohne Echounterdrückung hört der Assistent seine eigene Stimme aus dem Lautsprecher. Spot Voice muss ihn deshalb stummschalten, solange er redet, und du musst warten, bis er fertig ist. Der Audiotreiber des Spot kann das Echo herausrechnen, LineageOS liefert es nur abgeschaltet aus. Dafür wird eine Systemdatei geändert (/vendor/etc/audio_effects.xml); das Original bleibt auf dem Spot und in backups/ erhalten.
?? Echounterdrückung jetzt einschalten? [j/N]
[..] Starte den Audiodienst neu ...
[ok] Echounterdrückung an
```

- Antwortest du `j`, ändert der Installer die Datei `/vendor/etc/audio_effects.xml` auf dem Spot. Dafür braucht er „Debugging als Root“ (Kapitel 4). Ohne Root überspringt er den Schritt mit einer Warnung.
- Das Original bleibt zweimal erhalten: auf dem Spot als `/vendor/etc/audio_effects.xml.orig-esl` und auf deinem Computer als `backups/audio_effects.xml.orig`.
- Danach startet der Installer den Audiodienst des Spot neu. Ein Neustart des Spot ist nicht nötig. Lädt der Echofilter nicht, stellt der Installer die Originaldatei sofort wieder her.
- Mit Echounterdrückung arbeitet Spot Voice im **Vollduplex**: Du kannst Claude jederzeit ins Wort fallen, und Claude hört auf, sobald es dich hört. Auf einem echten Spot getestet am 24.11.2026: Claude hat seine Antworten zu Ende gesprochen, ohne sich selbst zu unterbrechen, und ließ sich unterbrechen.
- Antwortest du `N` (oder fehlt Root), arbeitet Spot Voice wie bisher im **Halbduplex**: Solange Claude spricht, ist sein Mikrofon stumm. „Hey Claude“ unterbricht es (siehe [Dazwischenreden und unterbrechen](#dazwischenreden-und-unterbrechen)).

`./install.sh verify` zeigt dir, ob der Filter läuft (Zeile `Echounterdrückung an` oder `aus`; „aus“ ist nur ein Hinweis, kein Fehler).

**Zurück zum Original.** Willst du die Änderung rückgängig machen, kopiere die Originaldatei zurück, starte den Audiodienst neu und stell Spot Voice auf Halbduplex:

```bash
adb root
adb shell mount -o rw,remount /
adb shell cp /vendor/etc/audio_effects.xml.orig-esl /vendor/etc/audio_effects.xml
adb shell mount -o ro,remount /
adb shell killall audioserver
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ez duplex false
```

### Die Bedienungshilfe: warum sie nötig ist

Die Apps von Claude und ChatGPT bieten keinen offiziellen Weg, über den eine andere App den Sprachmodus starten kann. Es gibt dafür keinen Link, keinen Intent und keine Einstellung. Den Sprachmodus-Button für dich drücken kann nur eine Android-**Bedienungshilfe**, derselbe Mechanismus, den Screenreader nutzen. Spot Voice bringt eine mit. Sie heißt „Spot Voice Auto-Tap“. Sie fängt außerdem die mittlere Taste ab (nach der Phase `button`), und sie drückt für den Sprachbefehl „spiel …“ in Spotify auf Abspielen, weil Spotify Wiedergabe-Anfragen anderer Apps ignoriert ([Kapitel 6](06-voice-commands.md#spotify)).

Eine Bedienungshilfe ist mächtig. Sie kann lesen, was auf dem Bildschirm steht, und überall hintippen. Deshalb fragt der Installer vorher, und die Standardantwort ist **Nein**:

```text
==> Bedienungshilfe
Spot Voice braucht seine Bedienungshilfe, um in der Claude-App für dich auf den Sprachmodus-Button zu tippen und für "spiel ..." in Spotify auf Abspielen zu drücken.
     Eine Bedienungshilfe kann den Bildschirm lesen und tippen. Spot Voice handelt nur in der Assistenten-App und in Spotify; das Tippen in Spotify lässt sich in der App Spot Voice abschalten (Erweitert: "Spotify automatisch starten"). Der Code ist offen (apps/voice/.../launch/VoiceModeA11yService.kt).
?? Bedienungshilfe für Spot Voice jetzt per adb aktivieren? [j/N]
```

- Antwortest du `j`, schaltet der Installer sie per adb ein.
- Antwortest du `N` (oder drückst nur Enter), öffnet der Installer die Einstellungen für Bedienungshilfen auf dem Spot. Dann:
  1. Tippe auf **„Spot Voice Auto-Tap“** (unter den heruntergeladenen Apps bzw. Diensten). Der Installer nennt sie kurz „Spot Voice“.
  2. Schalte **„Spot Voice Auto-Tap verwenden“** ein und bestätige mit **„Zulassen“**.

  Der Installer wartet bis zu 5 Minuten und bemerkt das Einschalten von selbst.

**Was die Bedienungshilfe tut.** Sie handelt nur in der gewählten Assistenten-App und, für „spiel …“, in Spotify:

- Nach dem Wake-Word beginnt jede Sitzung in einem **neuen Chat**, damit alter Gesprächsinhalt nicht mitkommt. Bei Claude öffnet Spot Voice dafür den Link `https://claude.ai/new`, den die Claude-App selbst verarbeitet. Bei ChatGPT tippt die Bedienungshilfe auf einen „Neuer Chat“-Button, falls einer zu sehen ist. Danach tippt sie auf den Sprachmodus-Button.
- Sie tippt auf den Stummschalt-Button der App, wenn das Gespräch in die [Pause](#pause-wenn-niemand-mit-claude-redet) geht, und ohne Echounterdrückung auch, solange der Assistent spricht. Danach hebt sie die Stummschaltung wieder auf (siehe [Dazwischenreden und unterbrechen](#dazwischenreden-und-unterbrechen)).
- Sie liest den Transkript-Text auf dem Bildschirm. So bemerkt sie eine gesprochene Verabschiedung wie „Danke Claude“, und wenn Claude sagt, dass es nicht gemeint war.
- Sie tippt auf „Beenden“, wenn das Gespräch vorbei ist.
- Sie bemerkt, wenn du die App verlässt oder der Bildschirm ausgeht, und lässt Spot Voice dann wieder zuhören.
- Sie empfängt die mittlere Taste (nach `./install.sh button`, siehe [Die mittlere Taste](#die-mittlere-taste)).
- Für den Sprachbefehl „spiel …“ öffnet sie in der Suche von Spotify den besten Treffer, drückt dort auf Abspielen und kehrt dann zur Uhr zurück ([Kapitel 6](06-voice-commands.md#spotify)). Abschalten kannst du das in der App Spot Voice unter **Erweitert** → **Spotify automatisch starten**; ohne das Tippen kann „spiel …“ Spotify meist nicht starten.

**Was sie nicht tut.** Sie tippt in keiner anderen App als der Assistenten-App und Spotify. Sie schickt nichts irgendwohin und speichert keine Transkripte. Damit sie merkt, dass die Assistenten-App verlassen wurde, bekommt sie Fensterwechsel aller Apps mit, handelt aber nur in diesen beiden. Zur Fehlersuche landen die Bildschirm-Beschriftungen, die sie angeschaut hat, im lokalen Systemlog des Spot (logcat). Der Code ist offen: `apps/voice/app/src/main/java/ai/pocket/heyclaude/launch/VoiceModeA11yService.kt`.

Ohne Bedienungshilfe öffnet das Wake-Word zwar die Assistenten-App, aber niemand tippt auf den Sprachmodus-Button, EchoGuard kann nicht arbeiten, die mittlere Taste tut nichts, und „spiel …“ kann Spotify nicht starten.

---

## Alexa für Befehle, Claude per Taste

Das trainierte „Hey Claude“-Modell ist nicht perfekt: In einem echten Raum überhört es deine Stimme manchmal, und ab und zu löst es von selbst aus. Dann öffnet sich Claude und fängt an zu reden, obwohl niemand gefragt hat. Deshalb kann Spot Voice die beiden Aufgaben trennen:

- Ein kurzes, vortrainiertes Wort, **„Alexa“**, startet nur die [Offline-Sprachbefehle](06-voice-commands.md): Musik, Radio, Timer, Wecker, Lautstärke. Den Assistenten öffnet es nie.
- Der Assistent startet und endet mit der **mittleren Taste** oben.

Dafür braucht es die Phase `button` des Installers. Sie macht die mittlere Taste zur Sprechtaste (siehe [unten](#die-mittlere-taste)). Auf welches Wort Spot Voice hört, legt der **Wake-Modus** fest:

| Wake-Modus | Hört außerhalb eines Gesprächs auf | Nach dem Wort | Assistent starten |
|---|---|---|---|
| `alexa` | „Alexa“ (`alexa_v0.1.onnx`, das vortrainierte Modell von openWakeWord, steckt in der App) | Ein Sprachbefehl läuft; den Assistenten öffnet es nie. | mittlere Taste |
| `hey_jarvis` | „Hey Jarvis“ (`hey_jarvis_v0.1.onnx`, ebenfalls vortrainiert und eingebaut) | wie `alexa`; für Wohnungen mit anderen Echo-Geräten, die auch auf „Alexa“ antworten würden | mittlere Taste |
| `assistant` | das Wake-Word des Assistenten, „Hey Claude“ oder „Hey ChatGPT“ | wie bisher: Ein Befehl läuft, sonst öffnet sich der Assistent (siehe [Ein Gespräch, Schritt für Schritt](#ein-gespräch-schritt-für-schritt)). | Wake-Word oder mittlere Taste |
| `off` | nichts: Außerhalb von Gesprächen bleibt das Mikrofon zu. | – | mittlere Taste |

Von sich aus steht Spot Voice auf `assistant`, damit das Wake-Word auch auf einem Spot ohne die Phase `button` bei Claude ankommt. Der Installer fragt nach dem Modus. Er empfiehlt `alexa`, wenn die Tastenbelegung für die mittlere Taste auf dem Spot aktiv ist (oder du der Phase `button` gerade zugestimmt hast), sonst `assistant`.

> [!WARNING]
> Mit `alexa`, `hey_jarvis` oder `off`, aber ohne die Phase `button` bleibt die mittlere Taste die Ein/Aus-Taste. Dann lässt sich der Assistent nur noch aus der App Spot Voice starten (**Erweitert** → **Diagnose** → **Claude jetzt öffnen**).

**Einrichten:**

```bash
./install.sh button                 # mittlere Taste als Sprechtaste; startet den Spot neu
./install.sh voice --wake alexa     # oder hey_jarvis, assistant, off
```

Ohne Installer: In der App Spot Voice unter **Aktivierungswort** Alexa, Hey Jarvis, Hey Claude oder Aus wählen, oder `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode alexa` schicken. Spot Voice stellt innerhalb von etwa 2 Sekunden um.

### Die mittlere Taste

`./install.sh button` legt eine kleine Datei mit einer Tastenbelegung auf den Spot (`/data/system/devices/keylayout/mtk-kpd.kl`). Sie macht aus der mittleren Taste oben, die LineageOS als Ein/Aus-Taste nutzt, eine Taste, die die Bedienungshilfe von Spot Voice abfängt:

| Du … | Was passiert |
|---|---|
| drückst kurz, während ein Timer oder Wecker klingelt | Das Klingeln hört auf, und nichts öffnet sich. Das hat Vorrang vor den Zeilen darunter. |
| drückst kurz, und kein Gespräch läuft | Ein Gespräch beginnt: zwei steigende Töne, der Assistent öffnet sich im Sprachmodus in einem neuen Chat. Es gibt keine Prüfung auf einen Sprachbefehl: Sprich, sobald der Sprachbildschirm offen ist. |
| drückst kurz während eines Gesprächs | Das Gespräch endet (drei fallende Töne), auch in der Pause. Der Spot kehrt zur Uhr zurück. |
| hältst sie 1 Sekunde gedrückt | Der Bildschirm geht aus, wie bisher bei der Ein/Aus-Taste. Ein laufendes Gespräch endet. |

Ist der Bildschirm aus, schaltet ein kurzer Druck ihn wieder ein. Die Taste braucht die Bedienungshilfe („Spot Voice Auto-Tap“); ohne sie tut die Taste nichts. Was der Installer genau tut, steht unter [Phase `button`](#phase-button). `./install.sh button-off` löscht die Datei und startet den Spot neu; dann ist die Taste wieder die Ein/Aus-Taste.

> [!NOTE]
> Die Phase `button` braucht „Debugging als Root“ (Kapitel 4) und startet den Spot neu. Dabei schaltet sich adb über WLAN ab, außer du hast es dauerhaft eingeschaltet (Kapitel 4, „adb per WLAN“): Der Installer wartet, bis der Spot über USB wieder da ist.

### Während eines Gesprächs

Hier ändert sich nichts, egal welcher Wake-Modus eingestellt ist. Du kannst dem Assistenten ins Wort fallen (mit Echounterdrückung), „Hey Claude“ holt ein Gespräch aus der Pause oder unterbricht den Assistenten, und „Danke Claude“, „Stopp Claude“ oder ein bloßes „Stopp.“ beenden es, wie unten beschrieben. „Alexa“ und „Hey Jarvis“ sind während eines Gesprächs nicht aktiv; Sprachbefehle gehen wieder, sobald es vorbei ist.

### Nach „Alexa“

Sag „Alexa“, warte auf den kurzen Signalton (zwei steigende Töne) und sag dann den Befehl, zum Beispiel „Alexa … stell einen Timer auf fünf Minuten“ (alle Befehle stehen in [Kapitel 6](06-voice-commands.md)). Der Spot antwortet mit einem kurzen gesprochenen Satz, zum Beispiel „Okay, Timer für fünf Minuten.“ Sagst du nach dem Signalton nichts, passiert nichts: kein Fehlerton, und Musik, die angehalten wurde, spielt weiter. Wörter, die kein Befehl sind, gelten als Fehlalarm: Der Spot bleibt still, und nichts öffnet sich. Nur Wörter, die wie ein Befehl klingen („stell den Wecker auf irgendwann“), bekommen „Das habe ich leider nicht verstanden.“ Ohne das Vosk-Sprachmodell für die Sprachbefehle kann „Alexa“ nichts tun, deshalb hörst du danach gar nichts: keinen Signalton, keine Antwort. Am besten klappt „Alexa“ allein. „Hey Alexa“ geht auch, wird aber öfter überhört.

### Fehlauslösungen

So oft hat jedes Wort auf 10,7 Stunden Validierungsaudio von openWakeWord (Sprache, Musik, Fernsehen) fälschlich ausgelöst. Eine zweite Auslösung innerhalb von 2 Sekunden nach der ersten zählt nicht mit.

| Regel (Schwelle / Fenster) | „Alexa“ | „Hey Jarvis“ | „Hey Claude“ v2 |
|---|---|---|---|
| 0,5 / 2 (Befehlswort mit `--sensitivity high`) | 1,31 pro Stunde | 0,19 | 2,80 |
| 0,5 / 3 (Standard für das Befehlswort) | 0,56 | 0,19 | 1,12 |
| 0,6 / 3 | 0,37 | 0,09 | 0,93 |
| 0,5 / 4 (Befehlswort mit `--sensitivity low`) | 0,09 | 0 | 0,37 |

Lies diese Zahlen mit Vorsicht. Der Validierungsdatensatz gehört zu openWakeWord und wurde wahrscheinlich beim Abstimmen des „Alexa“-Modells benutzt. In echten Räumen kann es also schlechter aussehen. Auf echten Aufnahmen mit Geräuschen und Hall (dem Testsatz von Picovoice) nennt openWakeWord für „Alexa“ etwa 4 % überhörte Rufe bei etwa 0,5 Fehlauslösungen pro Stunde. Wie gut „Alexa“ dich auf einem echten Spot hört, wird noch getestet. Eine falsche „Alexa“ kostet aber wenig: Meist hörst du nur einen Signalton, und ein Gespräch im Raum danach bekommt keine Antwort. Den Assistenten öffnet sie nie.

---

## Ein Gespräch, Schritt für Schritt

Das Beispiel nutzt Claude im Wake-Modus `assistant`, in dem „Hey Claude“ das Gespräch startet. Mit ChatGPT läuft es genauso. Mit der [mittleren Taste](#die-mittlere-taste) ersetzt ein kurzer Druck die Schritte 2 und 3: Du hörst die zwei steigenden Töne, und der Sprachmodus öffnet sich ohne Prüfung auf einen Sprachbefehl.

<p align="center">
  <img src="../images/shot-claude-voice.png" alt="Sprachmodus von Claude auf dem runden Display des Echo Spot, deutsche Oberfläche; das Transkript ist zum Schutz der Privatsphäre unscharf gemacht" width="280">
</p>
<p align="center"><sub>Sprachmodus von Claude auf dem Spot (Transkript zum Schutz der Privatsphäre unscharf).</sub></p>

1. **Der Spot wartet.** Spot Voice hört auf das Wake-Word; die App Spot Voice zeigt dann **Hört auf „Hey Claude“**. Auf der Uhr ist der Lichtring aus.
2. **Sag „Hey Claude“** in Richtung Spot und mach dann eine Pause. Sag nur das Wake-Word.
3. **Du hörst zwei kurze, steigende Töne.** Sie heißen: „Ich habe dich gehört.“ Der Lichtring der Uhr atmet orange, und die Karte „Ich höre zu“ erscheint. Etwa 2 Sekunden lang hört der Spot jetzt auf einen Offline-Sprachbefehl wie „Timer fünf Minuten“ (Kapitel 6). Sagst du nichts, geht es mit dem nächsten Schritt weiter.
4. **Der Spot wacht auf.** Der Bildschirm geht an, die Claude-App öffnet einen neuen Chat, und Spot Voice tippt auf den Sprachmodus-Button. Das dauert etwa 3 Sekunden. Jede Sitzung ist ein neuer Chat.
5. **Sprich, sobald der Sprachbildschirm von Claude offen ist.** Stell deine Frage in ganz normalen Sätzen.
6. **Claude antwortet laut.** Mit Echounterdrückung bleibt Claudes Mikrofon dabei offen: Du kannst jederzeit dazwischenreden, und Claude hört dann auf. Ohne Echounterdrückung schaltet EchoGuard Claudes Mikrofon stumm, solange Claude spricht. Du siehst in der App, wie sich der Stummschalt-Button ändert. Etwa 0,7 Sekunden nachdem Claude fertig ist, ist das Mikrofon wieder offen.
7. **Du bist wieder dran.** Ohne Wake-Word, so lange du willst. Redet 10 Sekunden niemand mit Claude, geht das Gespräch in die [Pause](#pause-wenn-niemand-mit-claude-redet): zwei fallende Töne, Claudes Mikrofon ist stumm, Chat und Bildschirm bleiben. Sag „Hey Claude“, um weiterzumachen. Nach 60 Sekunden Pause endet das Gespräch.
8. **Ende.** Sag **„Danke Claude“** (oder nimm einen der anderen Wege aus [Gespräch beenden](#gespräch-beenden)). Du hörst drei fallende Töne. Der Sprachmodus von Claude schließt sich, der Spot kehrt zur Uhr zurück und hört wieder auf das Wake-Word.

> [!IMPORTANT]
> **Sag das Wake-Word allein und warte auf den Sprachmodus** (Wake-Modus `assistant`). Was du direkt nach dem Wake-Word sagst, wird auf einen Offline-Sprachbefehl geprüft. Es wird **nicht** an Claude weitergegeben. Sagst du mehr als zwei Wörter, die kein Befehl sind (zum Beispiel „Hey Claude, wie weit ist der Mond entfernt“), hält der Spot das für einen Fehlalarm aus einem Gespräch im Raum. Er bleibt still und öffnet Claude nicht (Wörter, die wie ein Befehl klingen, bekommen „Das habe ich leider nicht verstanden.“). Sind die Wörter zufällig ein Sprachbefehl („Hey Claude, wie wird das Wetter morgen“), beantwortet der Spot ihn selbst und öffnet Claude ebenfalls nicht. Ein oder zwei zusätzliche Wörter („Hey Claude, hallo“) öffnen Claude zwar, gehen aber verloren. Warte, bis der Sprachmodus da ist, und stell dann deine Frage.

---

## Wake-Words und Stoppwörter

Außerhalb eines Gesprächs hört Spot Voice auf das Wort des [Wake-Modus](#alexa-für-befehle-claude-per-taste): „Alexa“ oder „Hey Jarvis“ für Sprachbefehle, das Wake-Word des Assistenten im Modus `assistant`, nichts im Modus `off`. Während eines Gesprächs hört es immer auf Wake-Word und Stoppwort des Assistenten, egal in welchem Modus:

| Assistent | Wake-Word (Modus `assistant`: startet; im Gespräch: „hör mir zu“) | Stoppwort (beendet, auf dem Spot erkannt) |
|---|---|---|
| Claude | „Hey Claude“ | „Danke Claude“, „Claude stopp“, „Stopp Claude“, „Tschüss Claude“, „Sei still Claude“ |
| ChatGPT | „Hey ChatGPT“ | „Danke ChatGPT“, „ChatGPT stopp“, „thanks ChatGPT“ |

Zwei Dinge hören zu, und sie arbeiten verschieden:

- **Das Stoppwort-Modell** läuft auf dem Spot selbst, auf seinem eigenen Mikrofon. Es hört dich **immer**, auch während Claude spricht und auch in der Pause, wenn Claudes Mikrofon stumm ist. Wake-Word und Stoppwort sind kleine neuronale Netze ([openWakeWord](https://github.com/dscripka/openWakeWord)). Die trainierten Modelle für Claude und ChatGPT liegen diesem Projekt in `models/` bei. Sie wurden mit synthetischen deutschen und englischen Stimmen trainiert. Kapitel 8 zeigt, wie du eigene trainierst. „Alexa“ und „Hey Jarvis“ sind die eigenen, vortrainierten Modelle von openWakeWord und stecken in der App.
- **Die Prüfung des Transkripts.** EchoGuard liest die neuen Zeilen, die die App auf den Bildschirm schreibt, und sucht dort eine Verabschiedung. Das klappt nur, **solange Claude dich hört**: mit Echounterdrückung immer, ohne sie nur, solange Claude gerade nicht spricht. In der Pause ist Claudes Mikrofon stumm, dann wirkt nur das Stoppwort-Modell. Die App muss außerdem ein Transkript zeigen.

Diese Sätze beenden ein Gespräch zuverlässig:

| Sag | Erkannt von | Auch während Claude spricht? |
|---|---|---|
| „Danke Claude“ | Stoppwort-Modell und Transkript | ja |
| „Stopp Claude“ oder „Tschüss Claude“ | Stoppwort-Modell und Transkript | ja |
| „Thank you Claude“ | Transkript | nur mit Echounterdrückung |
| „Stopp.“ oder „Sei still.“ als ganzer Satz | Transkript | nur mit Echounterdrückung |

Typische Verhörer des Namens wie „Cloud“ oder „Klaud“ zählen auch. Alle Wörter, die die Prüfung kennt, stehen in [Kapitel 10](10-architecture.md#abschiedsformeln-im-transkript).

> [!NOTE]
> **„Alexa“ als Notlösung im Modus `assistant`.** Gibt es für den gewählten Assistenten kein trainiertes Wake-Word-Modell, nimmt Spot Voice das eingebaute **„Alexa“**-Modell von openWakeWord als Wake-Word des Assistenten. Der Installer warnt dich dann: `models/hey_chatgpt.onnx oder models/danke_chatgpt.onnx fehlt - Spot Voice nutzt für ChatGPT das eingebaute Wake-Word "Alexa", bis ein trainiertes Modell da ist.` Nur in diesem Fall öffnet „Alexa“ den Assistenten; im Modus `alexa` startet es nur Sprachbefehle. Ohne Stoppwort-Modell beendest du das Gespräch mit einer Verabschiedung im Transkript, mit der mittleren Taste oder über die Pause. Soll das Wake-Word das Gespräch stattdessen beenden, stell `--es wake_in_session end` ein ([Das Gespräch einstellen](#das-gespräch-einstellen)).

---

## Pause: wenn niemand mit Claude redet

Der Sprachmodus hört alles im Raum. Damit Claude nicht auf den Fernseher oder auf Gespräche antwortet, die nicht ihm gelten, schaltet der Spot Claudes Mikrofon in einer Pause stumm.

**Wann die Pause beginnt:**

- 10 Sekunden lang redet niemand mit Claude: Claude spricht nicht, im Transkript erscheint kein neuer Text, und niemand sagt „Hey Claude“. Geräusche im Raum halten das Gespräch nicht offen.
- Redet gerade jemand, beginnt die Pause spätestens nach 20 Sekunden. Nach einer Frage wartet der Spot bis zu 30 Sekunden auf Claudes Antwort.
- Oder Claude sagt, dass es nicht gemeint war: „Klingt, als würdest du gerade mit … reden“, „Da redet gerade jemand“, „Sprichst du gerade mit mir?“, „Ich bin da, wenn du mich brauchst“ oder auf Englisch „Sounds like you're talking to …“.

**Was dann passiert:** Du hörst zwei fallende Töne, und Claudes Mikrofon ist stumm. Chat und Bildschirm bleiben, wie sie sind.

**Weiter geht es** mit „Hey Claude“ (zwei steigende Töne) oder einem Tipp auf Claudes Mikrofon-Button. Antwortet Claude doch noch auf deine letzte Frage, geht es ebenfalls weiter.

**Ende:** Nach 60 Sekunden Pause endet das Gespräch. Hat Claude in der ganzen Sitzung nie geantwortet (typisch für einen Fehlalarm), endet es schon nach 10 Sekunden, ohne Pause.

Beide Zeiten kannst du ändern: [Das Gespräch einstellen](#das-gespräch-einstellen).

---

## Gespräch beenden

Jeder dieser Wege funktioniert. Danach kehrt der Spot zur Uhr zurück und hört wieder auf das Wake-Word. Beendet Spot Voice das Gespräch selbst (Stoppwort, Transkript, Pause, mittlere Taste, Obergrenze), hörst du vorher drei fallende Töne.

| Du … | Was passiert |
|---|---|
| sagst **„Danke Claude“**, **„Stopp Claude“** oder **„Tschüss Claude“** | Das Stoppwort-Modell auf dem Spot hört es, auch während Claude spricht und in der Pause. EchoGuard drückt den Beenden-Button der App. |
| sagst eine Verabschiedung wie **„Thank you Claude“** oder einfach **„Stopp.“** / **„Sei still.“** | Die Prüfung des Transkripts findet sie, solange Claude dich hört. EchoGuard drückt den Beenden-Button. |
| hörst Claude **„Okay, ich bin still.“** oder einen Abschied wie „Tschüss!“ sagen | EchoGuard beendet das Gespräch. |
| sagst **„Hey Claude“** | Beendet **nicht** mehr. Im Gespräch heißt es „hör mir zu“: weiter nach der Pause, oder Claude unterbrechen. Das alte Verhalten bekommst du mit `--es wake_in_session end`. |
| lässt das Gespräch **60 Sekunden in der Pause** | Das Gespräch endet. |
| sagst nach dem Öffnen nichts, und Claude antwortet nie (meist ein Fehlalarm) | Nach 10 Sekunden endet das Gespräch, ohne Pause. |
| tippst auf den **Beenden-Button** der App („Beenden“) | Der Sprachmodus schließt sich ganz normal. |
| drückst kurz die **mittlere Taste** oben (nach `./install.sh button`) | Spot Voice beendet das Gespräch und drückt den Beenden-Button, auch in der Pause. Im Log steht der Grund `button`. |
| hältst die **mittlere Taste** 1 Sekunde gedrückt, oder drückst sie ohne die Phase `button` (dann ist sie die Ein/Aus-Taste) | Der Bildschirm geht aus, die Sitzung endet, und die Uhr kommt nach vorn. |
| gehst **zum Startbildschirm** (verlässt die App) | Beim Verlassen der App beendet Spot Voice die Sitzung über die Benachrichtigung der App selbst. So redet sie nicht im Hintergrund weiter. |
| bist **30 Minuten** in einer Sitzung | Das ist die Obergrenze für eine Sitzung. Sag danach einfach wieder „Hey Claude“, oder drück die mittlere Taste. |

**Was nicht beendet:** „Danke“ allein, „Okay“, „Warte“, „Moment“, „Pause“, „Claude“ allein und „Hey Claude“.

**Sicherheitsnetz.** Erfährt Spot Voice 31 Minuten lang nicht, dass die Sitzung vorbei ist, beendet es den Sprachmodus selbst und hört wieder auf das Wake-Word. Der Sprachmodus wird dabei wirklich beendet und bleibt nicht im Hintergrund offen.

---

<a id="echoguard-warum-du-nicht-dazwischenreden-kannst"></a>

## Dazwischenreden und unterbrechen

Am Handy filtert die Hardware die eigene Stimme des Assistenten aus dem Mikrofon heraus (akustische Echounterdrückung). Der Spot kann das auch, aber LineageOS liefert den Echofilter abgeschaltet aus. `./install.sh voice` kann ihn einschalten ([Die Echounterdrückung](#die-echounterdrückung-dem-assistenten-ins-wort-fallen)). Davon hängt ab, wie du Claude unterbrichst:

| | Mit Echounterdrückung (Vollduplex) | Ohne Echounterdrückung (Halbduplex) |
|---|---|---|
| Wann | Standard, sobald der Installer-Schritt geklappt hat | Schritt übersprungen oder kein Root |
| Während Claude spricht | Claudes Mikrofon bleibt offen. | EchoGuard schaltet Claudes Mikrofon stumm. |
| Claude unterbrechen | Sprich einfach. Claude hört dich und hört auf. | Sag **„Hey Claude“**. Du hörst die zwei steigenden Töne, das Mikrofon ist für 2,5 Sekunden offen, Claude hört dich und hört auf. |
| Beenden, während Claude spricht | Stoppwort-Modell und Transkript | nur das Stoppwort-Modell |

**So arbeitet EchoGuard im Halbduplex,** wie beim Funkgerät:

1. Er misst, was aus dem Lautsprecher kommt (Androids Visualizer am Audioausgang).
2. Sobald der Assistent spricht, tippt er auf den **Stummschalt-Button im Sprachmodus des Assistenten**. Die systemweite Mikrofon-Stummschaltung ignoriert der Audiotreiber des Spot. Deshalb nutzt EchoGuard den Button der App.
3. Ist der Lautsprecher etwa 0,7 Sekunden lang still, hebt er die **Stummschaltung wieder auf**.

Was das für dich heißt:

- Sind dir die Antworten zu lang, bitte um kurze Antworten („bitte antworte kurz“) oder nutze den [Tipp unten](#tipp-claude-auf-den-lautsprecher-einstellen).
- Schaltest **du** das Mikrofon von Hand stumm, lässt EchoGuard es stumm.
- Beenden klappt immer, auch während der Assistent spricht: Das Stoppwort geht an Spot Voice, nicht an den Assistenten.

---

## Die Töne

Kurze Töne sagen dir, was der Spot gerade tut, ohne dass du hinschauen musst:

| Ton | Bedeutung |
|---|---|
| zwei steigende Töne | „Ich höre dich“: nach dem Wake-Word oder Befehlswort, nach einem Druck auf die mittlere Taste, beim Weitermachen nach der Pause, beim Unterbrechen |
| zwei fallende Töne (dieselben, umgedreht) | Pause: Claudes Mikrofon ist stumm, „Hey Claude“ macht weiter |
| drei fallende Töne | Spot Voice hat das Gespräch beendet. |

Alle Töne des Spot gehören zu einer Familie: weiche, glockenartige Töne, etwas leiser als die gesprochenen Antworten. Die Sprachbefehle nutzen dieselbe Familie: ein kurzer Ton nach oben für „erledigt“, ein leiser Ton nach unten für „hat nicht geklappt“ und ein einzelner kurzer Ton bei der Lautstärke.

Abschalten kannst du die drei Gesprächstöne in der App Spot Voice unter **Erweitert** → **Signaltöne** oder mit `--ez earcons false` ([Das Gespräch einstellen](#das-gespräch-einstellen)). Die zwei steigenden Töne direkt nach dem Wake-Word bleiben, solange die Sprachbefehle an sind, weil sie zu ihnen gehören. Wie die gesprochenen Antworten folgen die Töne der Musiklautstärke; mit **Antworten bei Lautstärke 0** (unter **Erweitert**) bleiben sie auch bei Lautstärke 0 hörbar. Die gesprochenen Antworten und Töne der Sprachbefehle erklärt [Kapitel 6](06-voice-commands.md#gesprochene-antworten).

---

## Tipp: Claude auf den Lautsprecher einstellen

Dieser Schritt ist freiwillig. In Claudes Einstellungen kannst du persönliche Präferenzen eintragen, die für jedes Gespräch gelten. Dieser Text hilft auf dem Spot:

> Ich spreche oft über einen Lautsprecher in einem Raum mit anderen Leuten mit dir. Antworte im Sprachmodus kurz. Ist etwas offensichtlich nicht an dich gerichtet, sag nur: ‚Klingt, als würdest du mit jemandem reden.‘ Auf ‚Stopp‘ oder ‚Sei still‘ sag nur: ‚Okay, ich bin still.‘ Kündige nie an, dich später zu melden.

Damit antwortet Claude kürzer. Sagt es „Klingt, als würdest du mit jemandem reden“, geht das Gespräch sofort in die Pause. „Okay, ich bin still.“ beendet das Gespräch.

Die Präferenzen gelten für dein ganzes Claude-Konto, also auch am Handy. Ideal ist ein eigenes Konto für den Spot.

---

## Die Uhr zeigt, was passiert

Ein Lichtring am Rand der Uhr und eine Karte unten zeigen, was Spot Voice gerade tut (alle Zustände in [Kapitel 7](07-clock.md#der-lichtring-was-der-assistent-gerade-tut)):

<p align="center">
  <img src="../images/shot-listening.png" alt="Zifferblatt mit orange leuchtendem Lichtring am Rand und der Karte Ich höre zu mit drei orangen Punkten" width="300">
  <img src="../images/shot-answer.png" alt="Zifferblatt mit verblassendem orangem Lichtsegment und unten einer Karte mit Timer-Symbol: Timer · 10:00, darunter „Timer auf zehn Minuten“" width="300">
  <img src="../images/shot-not-understood.png" alt="Zifferblatt mit rotem Lichtring und unten einer Karte mit rotem Rand und Fragezeichen-Symbol: Nicht verstanden, darunter „Timer auf blau“" width="300">
</p>
<p align="center"><sub>Hört zu, erledigt, nicht verstanden.</sub></p>

| Uhr | Bedeutung |
|---|---|
| Lichtring atmet orange, Karte „Ich höre zu“ | Spot Voice hört nach dem Wake-Word oder Befehlswort auf einen Sprachbefehl. |
| Ein oranges Segment kreist | Spot Voice hat etwas gehört und arbeitet daran. |
| Karte mit Symbol, darunter in Anführungszeichen, was gehört wurde | Der Befehl ist erledigt, zum Beispiel `Timer · 10:00`. |
| Lichtring pulsiert einmal rot, Karte mit rotem Rand | Nicht verstanden oder ein Fehler, zum Beispiel `Nicht verstanden` oder `Sender nicht gefunden`. |
| Lichtring pulsiert langsam orange | Ein Gespräch mit dem Assistenten läuft (auch in der Pause). |
| Kein Lichtring | Nichts zu tun. Ob Spot Voice zuhört, zeigt die [App Spot Voice](#die-app-spot-voice). |

In der Nachtansicht sind Ring und Karte gedämpft.

---

## Empfindlichkeit: weniger Fehlauslösungen oder besser hören

Alle 80 Millisekunden gibt das Wake-Word-Modell einen Wert zwischen 0 und 1 aus: „War das ‚Hey Claude'?“. Der Spot wacht nur auf, wenn dieser Wert mehrere **Fenster** (je 80 ms) hintereinander über der **Schwelle** bleibt. Die Zahl der Fenster wirkt viel stärker als die Schwelle selbst.

Gemessen mit `training/evaluate.py` an den Modellen `hey_claude` v2 und `hey_chatgpt` v1:

| Empfindlichkeit (`--sensitivity`) | Schwelle / Fenster | „Hey Claude“: Trefferquote¹ | Fehlauslösungen pro Stunde² | „Hey ChatGPT“: Trefferquote¹ | Fehlauslösungen pro Stunde² |
|---|---|---|---|---|---|
| `high` | `0.6` / `3` | 63 % | 0,93 | 79 % | 0,65 |
| `normal` (Standard) | `0.6` / `4` | 55 % | 0,28 (etwa alle 3,5 Stunden einmal) | 73 % | 0,19 (etwa alle 5 Stunden einmal) |
| `low` | `0.6` / `5` | 45 % | 0 in 10,7 Stunden | 67 % | 0,09 (einmal in 10,7 Stunden) |

¹ Anteil neuer synthetischer Aufnahmen, bei denen das Modell ausgelöst hat: 400 „Hey Claude“-Aufnahmen, 2000 „Hey ChatGPT“-Testaufnahmen, die beim Training entstanden, aber nie zum Trainieren benutzt wurden. Die beiden Testsätze sind verschieden. Vergleiche also die Stufen, nicht die beiden Modelle. Das ist eine Obergrenze: Echte Räume mit Abstand, Hall und Geräuschen sind schwieriger. Rechne also damit, das Wake-Word ab und zu wiederholen zu müssen.<br>
² Gemessen an 10,7 Stunden echter Audioaufnahmen (dem Validierungsdatensatz von openWakeWord): Sprache, Musik, Fernsehen.

Warum Fenster? Eine frühere Einstellung mit 0,7 / 2 Fenstern hat dich besser gehört (70 %), ist aber 1,9-mal pro Stunde aufgewacht. In einem Raum mit Stimmen hat sich der Spot „von selbst eingeschaltet“. Muss der Wert etwas länger hoch bleiben, fällt das meiste davon weg. Das Stoppwort hört nur während eines Gesprächs zu, und dort beendet eine Fehlauslösung bloß das Gespräch etwas früher. Seine Fensterzahl ist je Assistent fest eingestellt: „Danke Claude“ (0,5 / 2 Fenster) löst 0,47-mal pro Stunde fälschlich aus, „Danke ChatGPT“ (0,5 / 3 Fenster) 0,84-mal und erkennt 69 % der Testaufnahmen. Mit 2 Fenstern würde „Danke ChatGPT“ ein Gespräch 2,8-mal pro Stunde versehentlich beenden.

Der Installer nutzt für beide Assistenten dieselben Schwellen.

**Das Befehlswort hat eigene Werte.** „Alexa“ und „Hey Jarvis“ (Wake-Modi `alexa` und `hey_jarvis`) haben eine eigene Schwelle und Fensterzahl, denn eine falsche „Alexa“ öffnet nie den Assistenten, und ein überhörter Ruf stört mehr. `--sensitivity` stellt beides ein:

| Empfindlichkeit (`--sensitivity`) | Befehlswort („Alexa“, „Hey Jarvis“): Schwelle / Fenster | Wake-Word des Assistenten: Schwelle / Fenster |
|---|---|---|
| `high` | `0.5` / `2` | `0.6` / `3` |
| `normal` (Standard) | `0.5` / `3` | `0.6` / `4` |
| `low` | `0.5` / `4` | `0.6` / `5` |

Die Fehlauslösungen pro Stunde dieser Regeln stehen in der [Tabelle zu den Fehlauslösungen](#fehlauslösungen). Das Wake-Word des Assistenten behält in jedem Modus seine eigenen Werte, denn es hört auch während eines Gesprächs zu.

### So änderst du sie

**Mit dem Installer** (die Einstellung wird gespeichert und bei jedem späteren `./install.sh voice` wieder gesetzt):

```bash
./install.sh voice --sensitivity low      # weniger Fehlauslösungen
./install.sh voice --sensitivity high     # hört dich besser, wacht aber öfter grundlos auf
```

**Ohne Neuinstallation**, per Broadcast. Dafür brauchst du `adb` und ein laufendes Spot Voice. Die Werte werden auf dem Spot gespeichert:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --ef wake 0.6 --ef stop 0.5 --ei frames 4
# das Befehlswort und der Wake-Modus:
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --es wake_mode alexa --ef cmd_wake 0.5 --ei cmd_frames 3
```

| Extra | Bedeutung | Erlaubter Bereich |
|---|---|---|
| `--ef wake` | Schwelle des Wake-Words des Assistenten (Modus `assistant` und während eines Gesprächs) | 0.05–0.99 |
| `--ef stop` | Schwelle des Stoppworts | 0.05–0.99 |
| `--ei frames` | wie viele 80-ms-Fenster hintereinander der Wake-Wert des Assistenten über der Schwelle bleiben muss | 1–10 |
| `--es wake_mode` | auf welches Wort Spot Voice außerhalb eines Gesprächs hört ([Wake-Modus](#alexa-für-befehle-claude-per-taste)); jeder andere Wert wird mit einer Warnung im Log ignoriert | `alexa`, `hey_jarvis`, `assistant`, `off` |
| `--ef cmd_wake` | Schwelle des Befehlsworts („Alexa“, „Hey Jarvis“) | 0.05–0.99 |
| `--ei cmd_frames` | wie viele 80-ms-Fenster hintereinander der Wert des Befehlsworts über seiner Schwelle bleiben muss | 1–10 |

Jedes Extra ist optional, du kannst also auch nur eins ändern. Derselbe Broadcast stellt auch das Gespräch ein (Duplex, Pause, Töne, neuer Chat), siehe [Das Gespräch einstellen](#das-gespräch-einstellen). Das Ergebnis prüfst du mit `adb logcat -d -s HeyClaude | grep Thresholds`. Dort steht dann eine Zeile wie `Thresholds: wake=0.6 stop=0.5 frames=4 newChat=true duplex=true wakeInSession=interrupt idle=10s park=60s earcons=true wakeMode=alexa cmdWake=0.5/3`.

**Auf dem Spot** in der App Spot Voice unter **Erweitert**: **Empfindlichkeit für „Alexa“** (bzw. für das aktive Wort) hat drei Stufen, **Niedrig**, **Normal** und **Hoch**, mit einem kurzen Hinweis darunter („Springt selten aus Versehen an“, „Ausgewogen“, „Reagiert leichter, auch mal aus Versehen“). Eine Stufe setzt dieselben Werte wie `--sensitivity low`, `normal` oder `high`, für das Befehlswort und das Wake-Word des Assistenten zugleich. Hast du per Broadcast eigene Werte gesetzt, steht dort „Eigene Werte – wähl eine Stufe“. **Mikrofon testen** zeigt einen Ring, der mit der Lautstärke wächst, und **Erkannt**, sobald das aktive Wort fällt, gezählt wie beim echten Zuhören. Hört Spot Voice gerade zu, tippst du auf **Pausieren und testen**: Das Zuhören pausiert für den Test und startet danach von selbst. Sag das aktive Wort („Alexa“ oder „Hey Jarvis“ in diesen Modi, sonst „Hey Claude“) von deinem üblichen Platz aus. Die genauen Werte (Erkennung jetzt, bisher höchste, Auslöseschwelle, Treffer in Folge) zeigt **Erweitert** → **Diagnose**.

> [!TIP]
> - Sprich in Richtung Spot und mach nach „Hey Claude“ eine kurze Pause.
> - Die meisten Fehlauslösungen kommen von einem Fernseher oder Radio in der Nähe. Stell den Spot weiter weg oder nimm `--sensitivity low`.
> - Am besten hilft gegen beides ein Wake-Word, das mit deiner eigenen Stimme trainiert ist: [Kapitel 8](08-wakeword-training.md).
> - Oder halte Fehlauslösungen ganz von Claude fern: Lass „Alexa“ die Sprachbefehle starten und starte Claude mit der mittleren Taste ([Alexa für Befehle, Claude per Taste](#alexa-für-befehle-claude-per-taste)).

---

## Das Gespräch einstellen

Wie sich ein Gespräch verhält, stellst du mit demselben Broadcast ein wie die Empfindlichkeit. Der Zuhör-Dienst muss laufen, und die Werte werden auf dem Spot gespeichert. Sie gelten ab dem nächsten Gespräch.

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude \
  --ei idle_sec 15 --ei park_sec 120
```

| Extra | Bedeutung | Standard | Erlaubter Bereich |
|---|---|---|---|
| `--ez duplex` | `true`: Claudes Mikrofon bleibt offen, während Claude spricht, du kannst dazwischenreden (Vollduplex). Nur mit Echounterdrückung sinnvoll, sonst hört Claude sich selbst. `false`: Halbduplex. | `true` nach dem Installer-Schritt [Echounterdrückung](#die-echounterdrückung-dem-assistenten-ins-wort-fallen), sonst `false` | true / false |
| `--es wake_in_session` | Was „Hey Claude“ während eines Gesprächs tut. `interrupt`: „hör mir zu“ (weiter nach der Pause, Claude unterbrechen). `end`: Gespräch beenden (das alte Verhalten). | `interrupt` | interrupt / end |
| `--ei idle_sec` | Sekunden, die niemand mit Claude redet, bis die [Pause](#pause-wenn-niemand-mit-claude-redet) beginnt | `10` | 3–120 |
| `--ei park_sec` | Sekunden in der Pause, bis das Gespräch endet. `0` = ohne Pause gleich beenden. | `60` | 0–600 |
| `--ez earcons` | die [Töne](#die-töne) für „Ich höre dich“, Pause und Ende | `true` | true / false |
| `--ez new_chat` | `true`: Jede Wake-Word-Sitzung beginnt einen neuen Chat (Claude: über `https://claude.ai/new`). `false`: Der letzte Chat wird fortgesetzt. | `true` | true / false |

Jedes Extra ist optional. Ein späteres `./install.sh voice` setzt `duplex` wieder passend zur Echounterdrückung. Die anderen Werte bleiben. Prüfen kannst du sie mit `adb logcat -d -s HeyClaude | grep Thresholds`.

---

## Zwischen Claude und ChatGPT wechseln

Es gibt drei Wege. Nur der Installer erledigt alles.

**1. Mit dem Installer (empfohlen).** Er installiert die andere App und meldet sie an, kopiert ihre Wake-Word-Modelle auf den Spot und stellt Spot Voice um:

```bash
./install.sh apps voice --assistant chatgpt
./install.sh apps voice --assistant claude     # und zurück
```

**2. In der App Spot Voice.** Tippe auf die Uhr, um die App-Liste zu öffnen, und öffne **Spot Voice**. Tippe auf die Zeile **Assistent** und wähle **Claude** oder **ChatGPT** (eine App, die fehlt, ist mit „Nicht installiert“ markiert). Die Änderung gilt sofort, ohne Neuinstallation. Ein Bild der App steht unter [Die App Spot Voice](#die-app-spot-voice).

**3. Per Broadcast** von deinem Computer:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt
```

Weg 2 und 3 schalten nur um. Sie installieren nichts. Die andere App muss schon installiert und angemeldet sein, und ihr Wake-Word-Modell muss schon auf dem Spot liegen. Sonst ist das Wake-Word im Modus `assistant` „Alexa“. Empfindlichkeit und Wake-Modus gelten für beide Assistenten.

---

## Datenschutz: was auf dem Spot bleibt

| Teil | Läuft | Was den Spot verlässt |
|---|---|---|
| Wake-Word und Stoppwort | auf dem Spot (openWakeWord) | nichts |
| Sprachbefehle (Kapitel 6) | auf dem Spot (Vosk) | nichts, außer dem Sendernamen bei einer Radiosuche (radio-browser.info), dem Suchtext, den du an Spotify gibst, und, wenn Spotify den Ersatzweg braucht, dem Namen des Künstlers (MusicBrainz) |
| Gesprochene Antworten | auf dem Spot (aufgenommene Clips in der App) | nichts |
| Gespräch | in der App von Claude oder ChatGPT | deine Stimme und das Gespräch, genau wie im Sprachmodus am Handy |
| Echounterdrückung | auf dem Spot (Audiotreiber) | nichts |
| Bedienungshilfe | auf dem Spot | nichts |
| Wetter auf der Uhr und per Stimme | Spot Clock | nur die Koordinaten deines Wetter-Orts (Open-Meteo) |

Nur der Sprachmodus des Assistenten nutzt die Cloud. Spot Voice selbst zeichnet keine Gespräche auf und hat weder Konto noch Server. Die Aufnahme eines Sprachbefehls bleibt im Arbeitsspeicher, auch für den zweiten Erkennungsdurchgang, und wird nie gespeichert. Die Radiosender und Künstler, die sich Spot Voice merkt, liegen nur auf dem Spot.

---

## Die App Spot Voice

Du öffnest sie über die App-Liste (auf die Uhr tippen, dann **Spot Voice**; ihr Symbol ist ein Mikrofon auf dunklem Grund mit orangem Ring). Sie ist für den runden Bildschirm gemacht und hat vier Seiten: Start, Erweitert, Diagnose und Einrichtung. Öffnest du sie, startet sie das Zuhören von selbst, wenn es an sein soll. Die App nennt das Wake-Word „Aktivierungswort“.

<p align="center">
  <img src="../images/shot-voice-app.png" alt="Startseite der App Spot Voice, deutsche Oberfläche: oben ein runder Status mit Mikrofon und orangem Ring, darunter Hört auf „Alexa“ und Claude: mittlere Taste, dann die Zeilen Aktivierungswort Alexa, Gesprochene Antworten mit eingeschaltetem Schalter, Sprache Deutsch und Assistent Claude, ganz unten Erweitert" width="300">
  <img src="../images/shot-voice-advanced.png" alt="Seite Erweitert der App Spot Voice: Empfindlichkeit für „Alexa“ mit den Stufen Niedrig, Normal (gewählt) und Hoch und dem Hinweis Ausgewogen, darunter die Schalter Spotify automatisch starten und Signaltöne, die Zeilen Antworten bei Lautstärke 0 Aus, Mikrofon testen Start und Diagnose" width="300">
  <img src="../images/shot-voice-setup.png" alt="Einrichtung der App Spot Voice, Schritt 3 von 3: Über anderen Apps anzeigen, mit der Erklärung, wozu Spot Voice das braucht, abgehakt Mikrofon und Bedienungshilfe, darunter der Button Einstellung öffnen und Später" width="300">
</p>
<p align="center"><sub>Start, Erweitert und Einrichtung (Schritt 3 von 3).</sub></p>

### Start

Oben steht ein runder Status mit einer großen Zeile darunter. Der Ring um das Mikrofon atmet orange, solange Spot Voice zuhört, steht still während eines Gesprächs, ist rot bei einem Problem und fehlt, wenn nichts zuhört. Bei einem Problem sagt die zweite Zeile, was ein Tippen auf den Status tut.

| Status | Bedeutung | Tippen auf den Status |
|---|---|---|
| **Hört auf „Alexa“** · „Claude: mittlere Taste“ | Modi `alexa` und `hey_jarvis`: Das Befehlswort startet Sprachbefehle, die mittlere Taste den Assistenten. | – |
| **Hört auf „Hey Claude“** · „Für Claude und Sprachbefehle“ | Modus `assistant`. | – |
| **Aktivierungswort aus** · „Claude: mittlere Taste“ | Modus `off`: Nur die mittlere Taste startet etwas. | – |
| **Pausiert – Claude ist dran** · „Danach hört Spot Voice wieder zu“ | Ein Gespräch läuft. | – |
| **Startet …** | Das Zuhören startet gerade. | – |
| **Zuhören ist aus** · „Tipp hier zum Einschalten“ | Du hast das Zuhören ausgeschaltet (in der Diagnose oder in der Benachrichtigung). | schaltet es ein |
| **Mikrofon nicht erlaubt** · „Tipp hier zum Einrichten“ | Das Mikrofon-Recht fehlt. | öffnet die Einrichtung |
| **Das Mikrofon hört nur Stille**, **Das Mikrofon geht gerade nicht**, **Das Aktivierungswort lädt nicht** oder **Das Zuhören klappt gerade nicht** · „Tipp hier für einen Neustart“ | Ein Fehler beim Zuhören. | startet das Zuhören neu |

Fehlt die Assistenten-App, steht in der zweiten Zeile rot „Die Claude-App ist nicht installiert“. Darunter folgen vier Zeilen und der Weg zu Erweitert:

| Zeile | Was sie tut |
|---|---|
| **Aktivierungswort** | Alexa („Für Sprachbefehle · Claude: mittlere Taste“), Hey Jarvis („Wie Alexa, falls ein Echo in der Nähe ist“), Hey Claude bzw. Hey ChatGPT („Öffnet Claude, auch für Sprachbefehle“) oder Aus („Nur die mittlere Taste“): der [Wake-Modus](#alexa-für-befehle-claude-per-taste). Spot Voice stellt innerhalb von etwa 2 Sekunden um. |
| **Gesprochene Antworten** | Schalter. An: Sprachbefehle bekommen eine gesprochene Antwort. Aus: nur Töne ([Kapitel 6](06-voice-commands.md#gesprochene-antworten)). |
| **Sprache** | Deutsch oder English, für Sprachbefehle und Antworten (Kapitel 6). |
| **Assistent** | Claude oder ChatGPT, „Die App, mit der du sprichst“. |
| **Erweitert ⌄** | öffnet die Seite Erweitert. |

### Erweitert

| Zeile | Was sie tut |
|---|---|
| **Empfindlichkeit für „Alexa“** | **Niedrig**, **Normal** oder **Hoch**, für das aktive Wort (im Modus `assistant` heißt sie „Empfindlichkeit für „Hey Claude““). Siehe [Empfindlichkeit](#empfindlichkeit-weniger-fehlauslösungen-oder-besser-hören). |
| **Spotify automatisch starten** | An: Für „spiel …“ drückt die Bedienungshilfe in Spotify auf Abspielen. Aus: kein Tippen in Spotify. |
| **Signaltöne** | Die drei Gesprächstöne an oder aus ([Die Töne](#die-töne)). |
| **Antworten bei Lautstärke 0** | An: „Antworten bleiben hörbar, auch wenn die Lautstärke auf 0 steht“ (sie laufen über den Wecker-Kanal). Aus (Standard): „Antworten folgen der Lautstärke“. |
| **Mikrofon testen** | Ein Ring zeigt, wie laut es ist, und **Erkannt** erscheint, sobald das aktive Wort fällt. Hört Spot Voice gerade zu, pausiert **Pausieren und testen** das Zuhören für den Test; danach startet es von selbst. |
| **Diagnose** | öffnet die Diagnose. |

### Diagnose

Für die Fehlersuche, von oben nach unten: **Zustand** (Hört zu, Pausiert (Claude aktiv), Gestoppt, Startet oder Fehler), **Erkennung jetzt · bisher höchste** (der Wake-Score, zum Beispiel `0,02 · 0,87`), **Aktivierungswort** (dieselbe Zeile wie in der Benachrichtigung, zum Beispiel `Hört auf „Alexa“ · Claude: mittlere Taste`), **Modell** (zum Beispiel `hey_claude (external)` oder im Modus `alexa` `alexa_v0.1 (commands)`), **Auslöseschwelle · Treffer in Folge** (zum Beispiel `0,50 · 3`), **Mikrofon**, **Bedienungshilfe**, **Über anderen Apps anzeigen**, die **Claude-App**, **Sprachbefehle (vosk-de)**, **Letzter Fehler** und **Version**. Darunter zwei Werkzeuge:

- **Zuhören** (Schalter): schaltet das Lauschen auf das Wake-Word ein oder aus. Hast du es hier ausgeschaltet, bleibt es auch nach einem Neustart aus.
- **Claude jetzt öffnen**: startet den Sprachmodus, als hättest du die mittlere Taste gedrückt (ohne Prüfung auf einen Sprachbefehl).

### Einrichtung

Fehlt ein Recht, öffnet sich statt der Startseite die Einrichtung. Sie fragt die drei Rechte der Reihe nach ab: **Mikrofon**, **Bedienungshilfe** und **Über anderen Apps anzeigen**. Jeder Schritt sagt, wofür Spot Voice das Recht braucht, und hat einen Button: **Mikrofon erlauben** bzw. **Einstellung öffnen** (öffnet die passende Seite der Android-Einstellungen). Erledigte Schritte bekommen ein Häkchen. **Später** (oder Zurück) überspringt die Einrichtung, bis die App das nächste Mal neu startet. Sind alle Rechte da, schließt sie sich, und die Startseite ist zurück. Normalerweise erteilt der Installer diese Rechte, du siehst die Einrichtung also nur, wenn etwas fehlt.

Spot Voice startet nach einem Neustart von selbst und unsichtbar: Es blitzt nichts auf dem Bildschirm auf. Ist in Android „Animationen entfernen“ eingeschaltet, steht der Ring des Status still.

---

## Was der Installer für dich erledigt

### Phase `apps`

1. Fragt, ob Spotify auch installiert werden soll, und merkt sich die Antwort.
2. Öffnet `market://details?id=<App>` im Aurora Store auf dem Spot und wartet, bis du auf „Installieren“ getippt hast (bis zu 10 Minuten).
3. Hängt der Installer von Aurora: holt die heruntergeladenen Split-APKs, prüft ihre Signaturen mit `apksigner` und installiert sie mit `adb install-multiple`.
4. Gibt der App das Mikrofon-Recht (nach `[J/n]`).
5. Installiert Spotify auf dieselbe Weise, wenn du das wolltest.
6. Öffnet die App und zeigt die Schritte zur Anmeldung. Für Claude startet er `open-link` für den Magic Link.

### Phase `voice`

1. Lädt `spot-voice.apk` aus dem neuesten GitHub-Release, prüft die SHA-256-Prüfsumme gegen `SHA256SUMS` und installiert die App. Mit `--from-source` baut er sie stattdessen selbst.
2. Gibt das Mikrofon-Recht, erlaubt „Über anderen Apps einblenden“ (damit Spot Voice den Assistenten nach vorn holen darf) und nimmt Spot Voice aus der Akku-Optimierung.
3. Schaltet die Echounterdrückung ein, nach deinem `[j/N]` und nur mit „Debugging als Root“: Er sichert `/vendor/etc/audio_effects.xml` (auf dem Spot als `audio_effects.xml.orig-esl`, auf deinem Computer als `backups/audio_effects.xml.orig`), trägt den Echofilter ein, startet den Audiodienst neu und prüft, ob der Filter läuft. Klappt das nicht, stellt er das Original wieder her. Ist der Filter schon an, meldet er `schon an`.
4. Startet den Zuhör-Dienst.
5. Kopiert das Wake-Word- und das Stoppwort-Modell deines Assistenten aus `models/` auf den Spot. Fehlen sie, warnt er, dass „Alexa“ benutzt wird.
6. Lädt das kleine Offline-Sprachmodell von Vosk für deine Sprache (etwa 50 MB), prüft seine SHA-256-Prüfsumme und kopiert es auf den Spot. Liegt das Modell schon dort, überspringt er das (`--force` kopiert es neu).
7. Schaltet die Bedienungshilfe ein, nach deinem `[j/N]` (für die Assistenten-App, die mittlere Taste und Abspielen in Spotify).
8. Fragt beim ersten Mal nach dem [Wake-Modus](#alexa-für-befehle-claude-per-taste) (oder nimmt `--wake alexa|hey_jarvis|assistant|off`) und merkt ihn sich. Er empfiehlt `alexa`, wenn die Tastenbelegung für die mittlere Taste auf dem Spot aktiv ist, sonst `assistant`, nennt `hey_jarvis` für Wohnungen mit anderen Echo-Geräten und warnt, wenn `alexa`, `hey_jarvis` oder `off` den Assistenten ohne Taste lassen würden.
9. Stellt Assistent, Sprache der Sprachbefehle, Empfindlichkeit (für das Wake-Word des Assistenten und das Befehlswort), Wake-Modus und Duplex per Broadcast ein (`--ez duplex true`, wenn die Echounterdrückung läuft, sonst `false`) und startet das Zuhören.

`./install.sh --dry-run voice` zeigt jeden Befehl an, statt ihn auszuführen. Die letzten Schritte sehen so aus:

```text
==> Assistent, Sprache und Schwellen einstellen
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant claude
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4 --ez duplex false --es wake_mode assistant --ef cmd_wake 0.5 --ei cmd_frames 3
[ok] Assistent=claude, Sprache=de, wake=0.6/4 Fenster (normal), stop=0.5
[ok] Wake-Modus assistant: Hey Claude → Claude + Sprachbefehle (Schwelle/Fenster 0.6/4)
     Halbduplex: "Hey Claude" unterbricht den Assistenten
+ adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
[ok] Spot Voice hört zu.
```

Ein Probelauf schaltet nichts ein und zeigt deshalb `--ez duplex false`. Läuft die Echounterdrückung, steht dort `--ez duplex true` und `[ok] Vollduplex: du kannst dem Assistenten ins Wort fallen`. Ein Probelauf sieht auch keine Tastenbelegung, deshalb ist der empfohlene Wake-Modus dort `assistant`.

### Phase `button`

`./install.sh button` macht die mittlere Taste zur Sprechtaste ([Die mittlere Taste](#die-mittlere-taste)). Die Phase läuft nach `clock` und vor `verify`, weil sie den Spot neu startet.

1. Erklärt, was sich ändert, und fragt `[j/N]`. Standard ist Nein, weil der Spot neu startet. Ist die Tastenbelegung schon aktiv, lässt sie die Frage aus und stellt nur den Wake-Modus ein (Schritt 6), außer du startest sie mit `--force`.
   Antwortest du mit Nein, gilt die Phase als übersprungen, nicht als erledigt: `Phase "button" übersprungen - nicht als erledigt markiert, der nächste ./install.sh-Lauf bietet sie wieder an.` Steht der Wake-Modus auf `alexa`, `hey_jarvis` oder `off`, warnt sie außerdem, dass sich der Assistent dann nur aus der App Spot Voice starten lässt.
2. Braucht „Debugging als Root“. Fragt nach dem Wake-Modus und empfiehlt `alexa`; ein gespeichertes `assistant` wird noch einmal abgefragt, außer du hast es in diesem Lauf mit `--wake` gewählt.
3. Kopiert `scripts/files/mtk-kpd.kl` nach `/data/local/tmp/mtk-kpd.kl` und dann als Root nach `/data/system/devices/keylayout/mtk-kpd.kl`, mit Besitzer `system:system`, Rechten 644 und `restorecon`.
4. Warnt, dass sich adb über WLAN mit dem Neustart abschaltet, startet den Spot neu und wartet, bis Android hochgefahren ist (`sys.boot_completed`). Steck das USB-Kabel an; ist adb über WLAN dauerhaft an, kommt der Spot von selbst über WLAN zurück. Kommt der Spot über USB zurück, obwohl eine WLAN-Adresse gespeichert ist, wartet der Installer nach dem Hochfahren bis zu 30 Sekunden auf das WLAN des Spot und fragt dann einmal, ob er adb über WLAN wieder einschalten soll. Danach schaltet er adb wieder auf Root, denn Root übersteht den Neustart nicht.
5. Prüft, dass `dumpsys input` für `mtk-kpd` die Zeile `KeyLayoutFile: /data/system/devices/keylayout/mtk-kpd.kl` zeigt.
6. Schickt den Wake-Modus: Der Installer startet den Zuhör-Dienst, wartet bis zu 30 Sekunden, bis er läuft, und schickt `SET_THRESHOLD` mit `--es wake_mode`, `--ef cmd_wake` und `--ei cmd_frames`, bis zu dreimal. `[ok] Wake-Modus …` meldet er erst, wenn die Logzeile von Spot Voice `wakeMode=<Modus>` bestätigt. Sonst warnt er: den Modus in der App Spot Voice einstellen (**Aktivierungswort**) oder `./install.sh voice` ausführen. Ist die Bedienungshilfe aus, warnt er ebenfalls, denn die Bedienungshilfe empfängt die Taste.

Scheitert Schritt 3, 4 oder 5, bricht der Installer mit einem Fehler ab und stellt den Wake-Modus von vor Schritt 2 wieder her. So schaltet ein späteres `./install.sh voice` nicht auf einen Modus um, der die fehlende Taste braucht.

Die ganze Datei:

```text
# Echo Spot (rook) top buttons, Echo Spot Second Life (./install.sh button).
# The middle button (kernel: KEY_POWER) becomes F12, which Spot Voice uses as its talk button:
# short press = start / end a conversation, hold 1 s = screen off.
# Undo: ./install.sh button-off (deletes this file and reboots).
key 114   VOLUME_DOWN
key 116   F12               WAKE
key 138   HELP
```

`./install.sh button-off` macht das rückgängig. Es braucht „Debugging als Root“ und geht in dieser Reihenfolge vor:

1. Es liest den Wake-Modus, den Spot Voice hat (aus den Einstellungen der App, sonst aus ihrer letzten Logzeile `wakeMode=`), denn du kannst ihn in der App geändert haben. Steht dieser Modus oder der im Installer gespeicherte auf `alexa`, `hey_jarvis` oder `off`, bietet es an, auf `assistant` zurückzustellen (Standard Ja), weil sich Claude sonst nur noch aus der App starten ließe.
2. Stimmst du zu, schickt es `assistant` sofort an Spot Voice, genauso wie in Schritt 6 oben, solange adb noch Root ist und der Dienst läuft. Die Einstellung übersteht den Neustart.
3. Es löscht die Datei und markiert die Phase `button` als nicht erledigt. War die Tastenbelegung aktiv, startet es den Spot neu und prüft, dass sie weg ist: `[ok] Die mittlere Taste ist wieder die Ein/Aus-Taste.` Sonst ist kein Neustart nötig: `[ok] Die Tastenbelegung war nicht aktiv - kein Neustart nötig.`

---

## Prüfen

### Schneller Selbsttest

```bash
./install.sh verify
```

Der Selbsttest prüft alles, was für die Sprachsteuerung zählt. Jede Zeile sollte ein grünes ✓ zeigen. Ein ✗ kommt mit einem Lösungshinweis nach `->`. Die Prüfungen rund um die Sprache sind: `Spot Voice installiert`, `Claude installiert` (bzw. dein Assistent), `Bedienungshilfe aktiviert`, `Wake-Word-Modelle auf dem Spot`, `Vosk-Sprachmodell auf dem Spot`, `Echounterdrückung an` (oder `aus`, das ist nur ein Hinweis mit `?`, kein Fehler), `WakeWordService läuft`, `Claude vermutlich angemeldet`, die Tastenbelegung der mittleren Taste (`?` ohne die Phase `button`, kein Fehler) und der Wake-Modus. Danach bietet er einen **Live-Test** an: Er öffnet den Sprachmodus, als hättest du das Wake-Word gesagt (oder, mit eingerichteter mittlerer Taste, als hättest du sie gedrückt), und wartet bis zu 25 Sekunden auf das Antippen des Buttons. Klappt es, siehst du:

```text
==> Live-Test
Spot Voice öffnet jetzt den Claude-Sprachmodus, als hättest du das Wake-Word gesagt.
?? Live-Test jetzt starten? [J/n]
     Auf den Spot schauen: Claude öffnet sich und startet den Sprachmodus.
   ✓ Sprachmodus-Button getippt - jetzt mit Claude sprechen oder zum Beenden das Stoppwort sagen
```

Ist die mittlere Taste eingerichtet, lautet die erste Zeile `Spot Voice öffnet jetzt den Claude-Sprachmodus, als hättest du die mittlere Taste gedrückt.`

### Per Stimme

1. Öffne Spot Voice: Die Startseite zeigt **Hört auf „Hey Claude“** mit einem orange atmenden Ring. Zurück zur Uhr.
2. Sag „Hey Claude“. Du hörst zwei steigende Töne, und der Lichtring der Uhr atmet orange. Warte auf den Sprachmodus und frag etwas, worauf Claude länger antwortet.
3. Während Claude antwortet: Mit Echounterdrückung sag einfach etwas, Claude sollte aufhören und dir zuhören. Ohne Echounterdrückung achte auf den Stummschalt-Button: Er sollte auf stumm wechseln und danach zurück. Sag dann „Hey Claude“, Claude sollte aufhören.
4. Sag 10 Sekunden lang nichts. Du hörst die zwei fallenden Töne der Pause. Sag „Hey Claude“, und es geht weiter.
5. Sag „Danke Claude“. Du hörst drei fallende Töne, und der Spot sollte zur Uhr zurückkehren.

Mit der [mittleren Taste](#die-mittlere-taste): Drück sie in Schritt 2 kurz, statt „Hey Claude“ zu sagen, und in Schritt 5 noch einmal. Probier dann im Modus `alexa` das Befehlswort: Sag „Alexa“, warte auf den Signalton und sag „Timer eine Minute“. Die Karte `Timer · 1:00` erscheint, der Timer startet, und Claude öffnet sich nicht.

### Im Log

```bash
adb logcat -s HeyClaude OpenWakeWord
```

Diese Zeilen solltest du während eines Gesprächs sehen:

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

Mit der mittleren Taste gestartet, stehen am Anfang stattdessen `Center button -> start conversation` und `Manual trigger`. Ein Druck während des Gesprächs zeigt `Center button -> end conversation` und `EchoGuard: end conversation (button) -> end button`. Im Modus `alexa` zeigt „Alexa“ die Zeile `Wake word detected (word=alexa, score=…, threshold=0.5, frames=3)` und danach `Command heard: '…'`.

`duplex=full` heißt: Die Echounterdrückung ist an, du kannst dazwischenreden. Bei `duplex=half` kommen diese Zeilen dazu:

```text
EchoGuard: Claude speaks -> mic muted
EchoGuard: Claude done -> mic open
EchoGuard: wake word -> barge-in, mic open
```

`parked (not_addressed)` heißt: Claude hat gesagt, dass es nicht gemeint war. Weiter ging es nach der Pause durch `wake word -> continue (unparked)`, `late answer -> unparked` (Claude hat doch noch geantwortet) oder `mic unmuted by hand -> unparked` (du hast auf Claudes Mikrofon-Button getippt).

Der Grund in Klammern bei `end conversation (…)` zeigt, was das Gespräch beendet hat:

| Grund | Bedeutung |
|---|---|
| `stop word` | das Stoppwort-Modell auf dem Spot, zum Beispiel „Danke Claude“ |
| `stop phrase` | eine Verabschiedung im Transkript, auch Claudes „Okay, ich bin still.“ |
| `button` | ein kurzer Druck auf die mittlere Taste |
| `wake word` | „Hey Claude“, nur mit `wake_in_session end` |
| `no answer in 10 s` | Claude hat in der Sitzung nie geantwortet, meist ein Fehlalarm |
| `parked 60 s` | 60 Sekunden in der Pause |
| `30 min cap` | die Obergrenze für eine Sitzung |
| `timeout` | das Sicherheitsnetz nach 31 Minuten |
| `10 s idle`, `not addressed` | nur mit `park_sec 0`: Ende statt Pause |

---

## Nützliche adb-Befehle

Für Tests und Feinabstimmung von deinem Computer aus. Prüf zuerst, ob `adb` den Spot sieht: `adb devices`. Ist die Liste leer (zum Beispiel nach einem Neustart deines Computers), verbinde dich mit `adb connect 192.168.x.y:5555`, mit der Adresse, die `./install.sh status` unter „Gerät“ zeigt. Listet `adb devices` mehr als ein Gerät, schreib `-s 192.168.x.y:5555` direkt hinter `adb`. Broadcasts erreichen Spot Voice nur, solange sein Zuhör-Dienst läuft. Ausnahmen sind `SET_ASSISTANT` und `SET_LANG`, die auch bei gestopptem Dienst gespeichert werden, und `DUMP_NODES`, das die Bedienungshilfe verarbeitet. Seit Version 1.1 wirken diese Broadcasts nur aus `adb shell` (sie brauchen die Berechtigung `android.permission.DUMP`, die adb hat und andere Apps nicht).

| Was | Befehl | Wirkung |
|---|---|---|
| Gespräch ohne Sprechen starten | `adb root`, dann<br>`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW` | Wie ein erkanntes Wake-Word, nur ohne Prüfung auf einen Sprachbefehl. Braucht „Debugging als Root“ (`adb root`), weil der Dienst nicht exportiert ist. |
| Wieder zuhören | `adb shell am broadcast -a ai.pocket.heyclaude.RESUME -p ai.pocket.heyclaude` | Beendet den Zustand „pausiert“ und hört wieder auf das Wake-Word. |
| Assistent wechseln | `adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt` | `claude` oder `chatgpt`. Lädt Wake- und Stoppwort-Modell neu. Schick den Broadcast noch einmal, nachdem du neue Modelldateien kopiert hast. |
| Sprache der Sprachbefehle | `adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de` | `de` oder `en`; lädt `vosk-de` oder `vosk-en`. |
| Empfindlichkeit | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4` | Siehe [Empfindlichkeit](#empfindlichkeit-weniger-fehlauslösungen-oder-besser-hören). Das Befehlswort: `--ef cmd_wake 0.5 --ei cmd_frames 3`. |
| Wake-Modus | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --es wake_mode alexa` | `alexa`, `hey_jarvis`, `assistant` oder `off`, siehe [Alexa für Befehle, Claude per Taste](#alexa-für-befehle-claude-per-taste). |
| Sprachbefehl testen | `adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer fünf minuten"` | Wertet den Text aus und führt ihn aus, als wäre er gesprochen worden. Im Log steht `Test command 'timer fünf minuten' (de) -> Timer(300s)`. `HEARD` mit demselben Extra geht den ganzen Weg nach „Alexa“ (Musik anhalten, Entscheidung, Antwort). |
| Gesprochene Antworten | `adb shell am broadcast -a ai.pocket.heyclaude.SET_SPEECH -p ai.pocket.heyclaude --ez on false` | `--ez on true\|false`, `--es mode assistant\|alarm\|a11y`, `--ef gain 1.0` (0–2); siehe [Kapitel 6](06-voice-commands.md#gesprochene-antworten). |
| Spotify | `adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --ez spotify_a11y false` | Tippen in Spotify an oder aus; `--es spotify_strategies "S3,S4"` legt die Reihenfolge der Startwege fest ([Kapitel 6](06-voice-commands.md#spotify)). |
| Bildschirm-Beschriftungen ausgeben | `adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude` | Schreibt den Bedienungshilfe-Baum aller Fenster ins Log. Braucht die Bedienungshilfe. |
| Pegel protokollieren | `adb shell am broadcast -a ai.pocket.heyclaude.LEVEL_LOG -p ai.pocket.heyclaude --ez on true` | Schreibt den Mikrofonpegel ins Log und während eines Gesprächs auch den Lautsprecherpegel, den EchoGuard misst. `--ez on false` schaltet das wieder ab. |
| Stummschalt-Button des Assistenten drücken | `adb shell am broadcast -a ai.pocket.heyclaude.MIC_MUTE -p ai.pocket.heyclaude --ez on true` | Testet das Stummschalten durch EchoGuard (`false` = Stummschaltung aufheben). |
| Echounterdrückung prüfen | `adb shell dumpsys media.audio_flinger \| grep "Acoustic Echo Canceler"` | Eine Zeile = der Echofilter läuft. Keine Ausgabe = aus. |
| Gespräch einstellen | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ei idle_sec 15` | Siehe [Das Gespräch einstellen](#das-gespräch-einstellen). |

Die Ergebnisse liest du mit `adb logcat -d -s HeyClaude`.

### ChatGPT-Beschriftungen kalibrieren (DUMP_NODES)

Spot Voice findet Buttons über ihre Beschriftung für Bedienungshilfen, in der deutschen Claude-App zum Beispiel „Mikrofon stummschalten“ oder „Beenden“. Für ChatGPT sind diese Beschriftungen noch begründete Vermutungen, bis sie auf dem Gerät bestätigt sind. So prüfst du sie:

1. Stell sicher, dass die Bedienungshilfe an ist (`./install.sh verify`).
2. Öffne ChatGPT auf dem Spot, sodass der Chat-Bildschirm zu sehen ist.
3. Am Computer:

   ```bash
   adb logcat -c
   adb shell am broadcast -a ai.pocket.heyclaude.DUMP_NODES -p ai.pocket.heyclaude
   adb logcat -d -s HeyClaude > chatgpt-chat.txt
   ```

4. Starte den Sprachmodus in ChatGPT von Hand und wiederhole Schritt 3, diesmal mit `chatgpt-voice.txt` als Datei.
5. Such in den Dateien die Einträge der Buttons mit `desc="…"`: den Sprachmodus-Button, die Buttons zum Stummschalten und Aufheben der Stummschaltung und den Beenden-Button.

Scheitert das automatische Antippen, steht im Log außerdem `A11y: try 1/8: no node matches …` und eine Liste möglicher Buttons als `cand[…]`. Bitte eröffne ein Issue auf [GitHub](https://github.com/Nachtfux/Echo_spot_second_life/issues) mit den passenden Zeilen und der Version der App.

> [!WARNING]
> Ein solcher Abzug enthält alles, was auf dem Bildschirm steht, auch Chat-Text. Entferne persönliche Inhalte, bevor du ihn teilst.

---

## Wenn etwas schiefgeht

| Problem | Siehe |
|---|---|
| Die Installation in Aurora wird nie fertig | [Aurora-Installation hängt](09-troubleshooting.md#aurora-store-hangs-while-installing) |
| `Konnte das App-Release nicht von GitHub laden` | [Das App-Release lässt sich nicht laden](09-troubleshooting.md#the-app-release-cannot-be-downloaded) |
| Der Login-Link tut auf dem Spot nichts | [Probleme bei der Anmeldung](09-troubleshooting.md#the-login-link-does-not-open) |
| `adb` erreicht den Spot nach einem Neustart nicht | [adb über WLAN nach Neustart weg](09-troubleshooting.md#adb-over-wi-fi-is-gone-after-a-reboot) |
| Auf das Wake-Word passiert nichts | [Wake-Word wird nicht erkannt](09-troubleshooting.md#the-wake-word-does-not-react) |
| Der Spot wacht von selbst auf | [Der Spot wacht von selbst auf](09-troubleshooting.md#the-spot-wakes-up-by-itself) |
| Die App öffnet sich, aber der Sprachmodus startet nicht | [Sprachmodus-Button wird nicht gefunden](09-troubleshooting.md#voice-mode-does-not-start) |
| Der Assistent unterbricht sich oder hört sich selbst | [Assistent unterbricht sich selbst](09-troubleshooting.md#the-assistant-hears-itself) |
| Claude antwortet, obwohl niemand mit ihm redet | [Claude antwortet, obwohl niemand mit ihm redet](09-troubleshooting.md#claude-answers-although-nobody-talks-to-it) |
| „Stopp Claude“ wird ignoriert | [„Stopp Claude“ wird ignoriert](09-troubleshooting.md#stop-claude-is-ignored) |
| Das Gespräch endet nicht | [Das Gespräch endet nicht](09-troubleshooting.md#conversation-does-not-end) |
| ChatGPT-Buttons werden nicht angetippt | [ChatGPT-Buttons werden nicht gefunden](09-troubleshooting.md#chatgpt-buttons-are-not-found) |
| Die mittlere Taste schaltet den Bildschirm aus, statt Claude zu starten | [Die mittlere Taste arbeitet wieder als Ein/Aus-Taste](09-troubleshooting.md#the-middle-button-acts-as-the-power-button-again) |
| Ein anderer Echo im Raum antwortet auch auf „Alexa“ | [Andere Echo-Geräte antworten auch auf „Alexa“](09-troubleshooting.md#other-echo-devices-answer-alexa-too) |

---
[← 4 · Android einrichten](04-setup.md) · [Übersicht](../../README.de.md) · [6 · Sprachbefehle →](06-voice-commands.md)
