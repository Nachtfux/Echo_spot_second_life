<sub>[English](../en/05-voice-assistant.md) · **Deutsch**</sub>

# 5 · Sprachassistent: Claude oder ChatGPT

> **Ziel:** „Hey Claude“ sagen und freihändig mit Claude (oder ChatGPT) reden, im Sprachmodus der jeweiligen App. · **Zeit:** etwa 20–30 Minuten · **Installer:** `./install.sh apps voice`

Das ist das Herzstück des Projekts. Nach diesem Kapitel funktioniert dein Spot so:

1. Du sagst das Wake-Word. Der Spot erkennt es selbst, ganz ohne Internet, und antwortet mit einem hohen Piepton: „Ich höre dich.“
2. Der Spot schaltet den Bildschirm ein, öffnet in der Claude-App (oder ChatGPT) einen neuen Chat und tippt für dich auf den Sprachmodus-Button.
3. Du sprichst mit dem Assistenten, und er antwortet mit seiner eigenen Stimme. Sprache rein, Sprache raus, genau wie am Handy. Zwischen zwei Fragen brauchst du kein Wake-Word. Mit Echounterdrückung kannst du ihm jederzeit ins Wort fallen.
4. Wenn 10 Sekunden lang niemand mit Claude redet, geht das Gespräch in die Pause (tiefer Ton). „Hey Claude“ macht weiter.
5. Das Gespräch endet mit „Danke Claude“ (fallender Doppelton), nach 60 Sekunden Pause oder auf einem der anderen Wege. Der Spot geht zurück zur Uhr und wartet auf das nächste Wake-Word.

> [!WARNING]
> Der freihändige Sprachmodus antwortet **jedem**, der im Raum spricht, nicht nur dir. Solange Claudes Mikrofon offen ist, hört und transkribiert Claude alles, was in der Nähe des Spot gesagt wird, auch den Fernseher. Der Spot hilft so: Redet 10 Sekunden niemand mit Claude, schaltet er Claudes Mikrofon stumm ([Pause](#pause-wenn-niemand-mit-claude-redet)). Geräusche im Raum halten das Gespräch dabei nicht offen. Sagt Claude, dass es nicht gemeint war („Klingt, als würdest du gerade mit … reden“), geht das Gespräch sofort in die Pause. Ein [Tipp für Claudes Einstellungen](#tipp-claude-auf-den-lautsprecher-einstellen) hilft zusätzlich.

Dafür sorgen zwei kleine Android-Apps aus diesem Projekt. **Spot Voice** hört auf das Wake-Word, startet den Sprachmodus und hält das Gespräch am Laufen. **Spot Clock** ist die runde Uhr (Kapitel 7). Das Gespräch selbst läuft in der offiziellen Claude- oder ChatGPT-App. Dieses Projekt ersetzt oder imitiert sie nicht.

<p align="center">
  <img src="../images/voice-session.de.svg" alt="Ablauf eines Sprachgesprächs: Du sagst Hey Claude, der Spot öffnet in etwa 3 Sekunden den Sprachmodus in einem neuen Chat, Claude spricht, du sprichst, und so weiter, ohne Wake-Word zwischen den Fragen. Redet 10 Sekunden niemand mit Claude, geht das Gespräch in die Pause. Es endet mit Danke Claude, nach 60 Sekunden Pause oder mit der Ein/Aus-Taste, danach kehrt der Spot zur Uhr zurück" width="880">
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

Diese Phase läuft von allein. Sie stellt dir zwei Fragen: zuerst nach der Echounterdrückung, dann nach der Bedienungshilfe. Jeden ihrer Schritte findest du unter [Was der Installer für dich erledigt](#was-der-installer-für-dich-erledigt).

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

Die Apps von Claude und ChatGPT bieten keinen offiziellen Weg, über den eine andere App den Sprachmodus starten kann. Es gibt dafür keinen Link, keinen Intent und keine Einstellung. Den Sprachmodus-Button für dich drücken kann nur eine Android-**Bedienungshilfe**, derselbe Mechanismus, den Screenreader nutzen. Spot Voice bringt eine mit. Sie heißt „Spot Voice Auto-Tap“.

Eine Bedienungshilfe ist mächtig. Sie kann lesen, was auf dem Bildschirm steht, und überall hintippen. Deshalb fragt der Installer vorher, und die Standardantwort ist **Nein**:

```text
==> Bedienungshilfe
Spot Voice braucht seine Bedienungshilfe, um in der Claude-App für dich auf den Sprachmodus-Button zu tippen.
     Eine Bedienungshilfe kann den Bildschirm lesen und tippen. Spot Voice handelt nur in der Assistenten-App; der Code ist offen (apps/voice/.../launch/VoiceModeA11yService.kt).
?? Bedienungshilfe für Spot Voice jetzt per adb aktivieren? [j/N]
```

- Antwortest du `j`, schaltet der Installer sie per adb ein.
- Antwortest du `N` (oder drückst nur Enter), öffnet der Installer die Einstellungen für Bedienungshilfen auf dem Spot. Dann:
  1. Tippe auf **„Spot Voice Auto-Tap“** (unter den heruntergeladenen Apps bzw. Diensten). Der Installer nennt sie kurz „Spot Voice“.
  2. Schalte **„Spot Voice Auto-Tap verwenden“** ein und bestätige mit **„Zulassen“**.

  Der Installer wartet bis zu 5 Minuten und bemerkt das Einschalten von selbst.

**Was die Bedienungshilfe tut.** Sie handelt nur in der gewählten Assistenten-App:

- Nach dem Wake-Word beginnt jede Sitzung in einem **neuen Chat**, damit alter Gesprächsinhalt nicht mitkommt. Bei Claude öffnet Spot Voice dafür den Link `https://claude.ai/new`, den die Claude-App selbst verarbeitet. Bei ChatGPT tippt die Bedienungshilfe auf einen „Neuer Chat“-Button, falls einer zu sehen ist. Danach tippt sie auf den Sprachmodus-Button.
- Sie tippt auf den Stummschalt-Button der App, wenn das Gespräch in die [Pause](#pause-wenn-niemand-mit-claude-redet) geht, und ohne Echounterdrückung auch, solange der Assistent spricht. Danach hebt sie die Stummschaltung wieder auf (siehe [Dazwischenreden und unterbrechen](#dazwischenreden-und-unterbrechen)).
- Sie liest den Transkript-Text auf dem Bildschirm. So bemerkt sie eine gesprochene Verabschiedung wie „Danke Claude“, und wenn Claude sagt, dass es nicht gemeint war.
- Sie tippt auf „Beenden“, wenn das Gespräch vorbei ist.
- Sie bemerkt, wenn du die App verlässt oder der Bildschirm ausgeht, und lässt Spot Voice dann wieder zuhören.

**Was sie nicht tut.** Sie tippt in keiner anderen App. Sie schickt nichts irgendwohin und speichert keine Transkripte. Damit sie merkt, dass die Assistenten-App verlassen wurde, bekommt sie Fensterwechsel aller Apps mit, handelt aber nur in der Assistenten-App. Zur Fehlersuche landen die Bildschirm-Beschriftungen, die sie angeschaut hat, im lokalen Systemlog des Spot (logcat). Der Code ist offen: `apps/voice/app/src/main/java/ai/pocket/heyclaude/launch/VoiceModeA11yService.kt`.

Ohne Bedienungshilfe öffnet das Wake-Word zwar die Assistenten-App, aber niemand tippt auf den Sprachmodus-Button, und EchoGuard kann nicht arbeiten.

---

## Ein Gespräch, Schritt für Schritt

Das Beispiel nutzt Claude. Mit ChatGPT läuft es genauso.

<p align="center">
  <img src="../images/shot-claude-voice.png" alt="Sprachmodus von Claude auf dem runden Display des Echo Spot, deutsche Oberfläche; das Transkript ist zum Schutz der Privatsphäre unscharf gemacht" width="280">
</p>
<p align="center"><sub>Sprachmodus von Claude auf dem Spot (Transkript zum Schutz der Privatsphäre unscharf).</sub></p>

1. **Der Spot wartet.** Die Uhr zeigt einen orangen Mittelpunkt mit einem dünnen Lichtring. Das heißt: „Ich höre auf das Wake-Word.“
2. **Sag „Hey Claude“** in Richtung Spot und mach dann eine Pause. Sag nur das Wake-Word.
3. **Du hörst einen kurzen, hohen Piepton.** Er heißt: „Ich habe dich gehört.“ Etwa 2 Sekunden lang hört der Spot jetzt auf einen Offline-Sprachbefehl wie „Timer fünf Minuten“ (Kapitel 6). Sagst du nichts, geht es mit dem nächsten Schritt weiter.
4. **Der Spot wacht auf.** Der Bildschirm geht an, die Claude-App öffnet einen neuen Chat, und Spot Voice tippt auf den Sprachmodus-Button. Das dauert etwa 3 Sekunden. Jede Sitzung ist ein neuer Chat.
5. **Sprich, sobald der Sprachbildschirm von Claude offen ist.** Stell deine Frage in ganz normalen Sätzen.
6. **Claude antwortet laut.** Mit Echounterdrückung bleibt Claudes Mikrofon dabei offen: Du kannst jederzeit dazwischenreden, und Claude hört dann auf. Ohne Echounterdrückung schaltet EchoGuard Claudes Mikrofon stumm, solange Claude spricht. Du siehst in der App, wie sich der Stummschalt-Button ändert. Etwa 0,7 Sekunden nachdem Claude fertig ist, ist das Mikrofon wieder offen.
7. **Du bist wieder dran.** Ohne Wake-Word, so lange du willst. Redet 10 Sekunden niemand mit Claude, geht das Gespräch in die [Pause](#pause-wenn-niemand-mit-claude-redet): ein tiefer Ton, Claudes Mikrofon ist stumm, Chat und Bildschirm bleiben. Sag „Hey Claude“, um weiterzumachen. Nach 60 Sekunden Pause endet das Gespräch.
8. **Ende.** Sag **„Danke Claude“** (oder nimm einen der anderen Wege aus [Gespräch beenden](#gespräch-beenden)). Du hörst einen fallenden Doppelton. Der Sprachmodus von Claude schließt sich, der Spot kehrt zur Uhr zurück, und der orange Lichtring zeigt, dass er wieder zuhört.

> [!IMPORTANT]
> **Sag das Wake-Word allein und warte auf den Sprachmodus.** Was du direkt nach dem Wake-Word sagst, wird auf einen Offline-Sprachbefehl geprüft. Es wird **nicht** an Claude weitergegeben. Sagst du mehr als zwei Wörter, die kein Befehl sind (zum Beispiel „Hey Claude, wie wird das Wetter morgen“), hält der Spot das für einen Fehlalarm aus einem Gespräch im Raum. Er spielt einen tiefen Fehlerton und öffnet Claude nicht. Ein oder zwei zusätzliche Wörter („Hey Claude, hallo“) öffnen Claude zwar, gehen aber verloren. Warte, bis der Sprachmodus da ist, und stell dann deine Frage.

---

## Wake-Words und Stoppwörter

| Assistent | Wake-Word (startet; im Gespräch: „hör mir zu“) | Stoppwort (beendet, auf dem Spot erkannt) |
|---|---|---|
| Claude | „Hey Claude“ | „Danke Claude“, „Claude stopp“, „Stopp Claude“, „Tschüss Claude“, „Sei still Claude“ |
| ChatGPT | „Hey ChatGPT“ | „Danke ChatGPT“, „ChatGPT stopp“, „thanks ChatGPT“ |

Zwei Dinge hören zu, und sie arbeiten verschieden:

- **Das Stoppwort-Modell** läuft auf dem Spot selbst, auf seinem eigenen Mikrofon. Es hört dich **immer**, auch während Claude spricht und auch in der Pause, wenn Claudes Mikrofon stumm ist. Wake-Word und Stoppwort sind kleine neuronale Netze ([openWakeWord](https://github.com/dscripka/openWakeWord)). Die trainierten Modelle für Claude und ChatGPT liegen diesem Projekt in `models/` bei. Sie wurden mit synthetischen deutschen und englischen Stimmen trainiert. Kapitel 8 zeigt, wie du eigene trainierst.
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
> **Notlösung „Alexa“.** Gibt es für den gewählten Assistenten kein trainiertes Wake-Word-Modell, nimmt Spot Voice das eingebaute **„Alexa“**-Modell von openWakeWord. Das passt ja zum Echo Spot. Der Installer warnt dich dann: `models/hey_chatgpt.onnx oder models/danke_chatgpt.onnx fehlt - Spot Voice nutzt für ChatGPT das eingebaute Wake-Word "Alexa", bis ein trainiertes Modell da ist.` Ohne Stoppwort-Modell beendest du das Gespräch mit einer Verabschiedung im Transkript, mit der Ein/Aus-Taste oder über die Pause. Soll das Wake-Word das Gespräch stattdessen beenden, stell `--es wake_in_session end` ein ([Das Gespräch einstellen](#das-gespräch-einstellen)).

---

## Pause: wenn niemand mit Claude redet

Der Sprachmodus hört alles im Raum. Damit Claude nicht auf den Fernseher oder auf Gespräche antwortet, die nicht ihm gelten, schaltet der Spot Claudes Mikrofon in einer Pause stumm.

**Wann die Pause beginnt:**

- 10 Sekunden lang redet niemand mit Claude: Claude spricht nicht, im Transkript erscheint kein neuer Text, und niemand sagt „Hey Claude“. Geräusche im Raum halten das Gespräch nicht offen.
- Redet gerade jemand, beginnt die Pause spätestens nach 20 Sekunden. Nach einer Frage wartet der Spot bis zu 30 Sekunden auf Claudes Antwort.
- Oder Claude sagt, dass es nicht gemeint war: „Klingt, als würdest du gerade mit … reden“, „Da redet gerade jemand“, „Sprichst du gerade mit mir?“, „Ich bin da, wenn du mich brauchst“ oder auf Englisch „Sounds like you're talking to …“.

**Was dann passiert:** Du hörst einen tiefen Ton, und Claudes Mikrofon ist stumm. Chat und Bildschirm bleiben, wie sie sind.

**Weiter geht es** mit „Hey Claude“ (hoher Ton) oder einem Tipp auf Claudes Mikrofon-Button. Antwortet Claude doch noch auf deine letzte Frage, geht es ebenfalls weiter.

**Ende:** Nach 60 Sekunden Pause endet das Gespräch. Hat Claude in der ganzen Sitzung nie geantwortet (typisch für einen Fehlalarm), endet es schon nach 10 Sekunden, ohne Pause.

Beide Zeiten kannst du ändern: [Das Gespräch einstellen](#das-gespräch-einstellen).

---

## Gespräch beenden

Jeder dieser Wege funktioniert. Danach kehrt der Spot zur Uhr zurück und hört wieder auf das Wake-Word. Beendet Spot Voice das Gespräch selbst (Stoppwort, Transkript, Pause, Obergrenze), hörst du vorher einen fallenden Doppelton.

| Du … | Was passiert |
|---|---|
| sagst **„Danke Claude“**, **„Stopp Claude“** oder **„Tschüss Claude“** | Das Stoppwort-Modell auf dem Spot hört es, auch während Claude spricht und in der Pause. EchoGuard drückt den Beenden-Button der App. |
| sagst eine Verabschiedung wie **„Thank you Claude“** oder einfach **„Stopp.“** / **„Sei still.“** | Die Prüfung des Transkripts findet sie, solange Claude dich hört. EchoGuard drückt den Beenden-Button. |
| hörst Claude **„Okay, ich bin still.“** oder einen Abschied wie „Tschüss!“ sagen | EchoGuard beendet das Gespräch. |
| sagst **„Hey Claude“** | Beendet **nicht** mehr. Im Gespräch heißt es „hör mir zu“: weiter nach der Pause, oder Claude unterbrechen. Das alte Verhalten bekommst du mit `--es wake_in_session end`. |
| lässt das Gespräch **60 Sekunden in der Pause** | Das Gespräch endet. |
| sagst nach dem Öffnen nichts, und Claude antwortet nie (meist ein Fehlalarm) | Nach 10 Sekunden endet das Gespräch, ohne Pause. |
| tippst auf den **Beenden-Button** der App („Beenden“) | Der Sprachmodus schließt sich ganz normal. |
| drückst die **Ein/Aus-Taste** (die mittlere Taste oben, unter LineageOS dient sie als Ein/Aus-Taste) | Der Bildschirm geht aus, die Sitzung endet, und die Uhr kommt nach vorn. |
| gehst **zum Startbildschirm** (verlässt die App) | Beim Verlassen der App beendet Spot Voice die Sitzung über die Benachrichtigung der App selbst. So redet sie nicht im Hintergrund weiter. |
| bist **30 Minuten** in einer Sitzung | Das ist die Obergrenze für eine Sitzung. Sag danach einfach wieder „Hey Claude“. |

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
| Claude unterbrechen | Sprich einfach. Claude hört dich und hört auf. | Sag **„Hey Claude“**. Du hörst den hohen Ton, das Mikrofon ist für 2,5 Sekunden offen, Claude hört dich und hört auf. |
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
| hoher Piepton | „Ich höre dich“: nach dem Wake-Word, beim Weitermachen nach der Pause, beim Unterbrechen |
| tiefer Ton | Pause: Claudes Mikrofon ist stumm, „Hey Claude“ macht weiter |
| fallender Doppelton | Spot Voice hat das Gespräch beendet. |

Abschalten kannst du sie mit `--ez earcons false` ([Das Gespräch einstellen](#das-gespräch-einstellen)). Der Piepton direkt nach dem Wake-Word bleibt, solange die Sprachbefehle an sind, weil er zu ihnen gehört. Die Töne der Sprachbefehle (Bestätigung, tiefer Fehlerton) erklärt [Kapitel 6](06-voice-commands.md).

---

## Tipp: Claude auf den Lautsprecher einstellen

Dieser Schritt ist freiwillig. In Claudes Einstellungen kannst du persönliche Präferenzen eintragen, die für jedes Gespräch gelten. Dieser Text hilft auf dem Spot:

> Ich spreche oft über einen Lautsprecher in einem Raum mit anderen Leuten mit dir. Antworte im Sprachmodus kurz. Ist etwas offensichtlich nicht an dich gerichtet, sag nur: ‚Klingt, als würdest du mit jemandem reden.‘ Auf ‚Stopp‘ oder ‚Sei still‘ sag nur: ‚Okay, ich bin still.‘ Kündige nie an, dich später zu melden.

Damit antwortet Claude kürzer. Sagt es „Klingt, als würdest du mit jemandem reden“, geht das Gespräch sofort in die Pause. „Okay, ich bin still.“ beendet das Gespräch.

Die Präferenzen gelten für dein ganzes Claude-Konto, also auch am Handy. Ideal ist ein eigenes Konto für den Spot.

---

## Die Uhr zeigt, was passiert

Der Mittelpunkt der Uhr (Kapitel 7) zeigt den Zustand von Spot Voice:

| Mittelpunkt | Bedeutung |
|---|---|
| Orange mit dünnem Lichtring | Hört auf das Wake-Word. |
| Orange mit pulsierenden Ringen | Aktiv: hört direkt nach dem Wake-Word auf einen Sprachbefehl, oder ein Gespräch läuft (auch in der Pause). |
| Grau | Aus: Spot Voice ist gestoppt oder hat einen Fehler. Öffne Spot Voice, um zu sehen, warum. |

In der gedimmten Nachtansicht ist der Punkt gedämpft orange, solange Spot Voice zuhört, und grau, wenn es aus ist.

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
```

| Extra | Bedeutung | Erlaubter Bereich |
|---|---|---|
| `--ef wake` | Schwelle des Wake-Words | 0.05–0.99 |
| `--ef stop` | Schwelle des Stoppworts | 0.05–0.99 |
| `--ei frames` | wie viele 80-ms-Fenster hintereinander der Wake-Wert über der Schwelle bleiben muss | 1–10 |

Jedes Extra ist optional, du kannst also auch nur eins ändern. Derselbe Broadcast stellt auch das Gespräch ein (Duplex, Pause, Töne, neuer Chat), siehe [Das Gespräch einstellen](#das-gespräch-einstellen). Das Ergebnis prüfst du mit `adb logcat -d -s HeyClaude | grep Thresholds`. Dort steht dann eine Zeile wie `Thresholds: wake=0.6 stop=0.5 frames=4 newChat=true duplex=true wakeInSession=interrupt idle=10s park=60s earcons=true`.

**Auf dem Spot** in der App Spot Voice: Der Regler **„Schwelle“** (0,20–0,90) ändert die Schwelle des Wake-Words. Der **„Mikrofon-Test“** zeigt live den Mikrofonpegel und den Wake-Score. Er läuft nur, solange das Zuhören gestoppt ist. Tippe also vorher auf „Zuhören stoppen“. Sag „Hey Claude“ von deinem üblichen Platz aus und schau, wie hoch der Wert steigt.

> [!TIP]
> - Sprich in Richtung Spot und mach nach „Hey Claude“ eine kurze Pause.
> - Die meisten Fehlauslösungen kommen von einem Fernseher oder Radio in der Nähe. Stell den Spot weiter weg oder nimm `--sensitivity low`.
> - Am besten hilft gegen beides ein Wake-Word, das mit deiner eigenen Stimme trainiert ist: [Kapitel 8](08-wakeword-training.md).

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

**2. In der App Spot Voice.** Tippe auf die Uhr, um die App-Liste zu öffnen, und öffne **Spot Voice**. Wähle unter **„Assistent“** entweder **Claude** oder **ChatGPT**. Die Änderung gilt sofort, ohne Neuinstallation.

<p align="center">
  <img src="../images/shot-voice-app.png" alt="Die App Spot Voice auf dem runden Display, deutsche Oberfläche: Statuszeilen, der Button Zuhören stoppen und die Auswahl des Assistenten mit Claude und ChatGPT" width="280">
</p>
<p align="center"><sub>Spot Voice: Status, „Zuhören stoppen“, Auswahl des Assistenten.</sub></p>

**3. Per Broadcast** von deinem Computer:

```bash
adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt
```

Weg 2 und 3 schalten nur um. Sie installieren nichts. Die andere App muss schon installiert und angemeldet sein, und ihr Wake-Word-Modell muss schon auf dem Spot liegen. Sonst ist das Wake-Word „Alexa“. Die Empfindlichkeit gilt für beide Assistenten.

---

## Datenschutz: was auf dem Spot bleibt

| Teil | Läuft | Was den Spot verlässt |
|---|---|---|
| Wake-Word und Stoppwort | auf dem Spot (openWakeWord) | nichts |
| Sprachbefehle (Kapitel 6) | auf dem Spot (Vosk) | nichts, außer dem Sendernamen bei einer Radiosuche (radio-browser.info) und dem Suchtext, den du an Spotify gibst |
| Gespräch | in der App von Claude oder ChatGPT | deine Stimme und das Gespräch, genau wie im Sprachmodus am Handy |
| Echounterdrückung | auf dem Spot (Audiotreiber) | nichts |
| Bedienungshilfe | auf dem Spot | nichts |
| Wetter auf der Uhr | Spot Clock | nur die Koordinaten deines Wetter-Orts (Open-Meteo) |

Nur der Sprachmodus des Assistenten nutzt die Cloud. Spot Voice selbst zeichnet keine Gespräche auf und hat weder Konto noch Server.

---

## Die App Spot Voice

Du öffnest sie über die App-Liste (auf die Uhr tippen, dann **Spot Voice**). Von oben nach unten:

| Teil | Was er zeigt oder tut |
|---|---|
| Status | `Hört zu · 0,00` (Zustand und aktueller Wake-Score), das benutzte Wake-Word-Modell (zum Beispiel `Modell: hey_claude (external)`) und ja/nein-Zeilen für `Mikrofon-Recht`, `Bedienungshilfe`, `Overlay-Recht`, die Assistenten-App (`Claude-App`) und `Sprachbefehle (vosk-de)`. |
| Buttons für fehlende Rechte | „Mikrofon erlauben“, „Bedienungshilfe aktivieren“, „Overlay-Recht erteilen“. Jeder erscheint nur, solange das jeweilige Recht fehlt. |
| Zuhören starten / Zuhören stoppen | Schaltet das Lauschen auf das Wake-Word ein oder aus. Hast du es hier ausgeschaltet, bleibt es auch nach einem Neustart aus. |
| Assistent | Claude oder ChatGPT. |
| Sprache der Sprachbefehle | Deutsch oder English (Kapitel 6). |
| Schwelle | Der Regler für die Schwelle des Wake-Words. |
| Mikrofon-Test | Pegel und Wake-Score live, solange das Zuhören gestoppt ist. |
| Test: Claude jetzt starten | Startet den Sprachmodus, als hättest du das Wake-Word gesagt. |

Spot Voice startet nach einem Neustart von selbst.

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
7. Schaltet die Bedienungshilfe ein, nach deinem `[j/N]`.
8. Stellt Assistent, Sprache der Sprachbefehle, Empfindlichkeit und Duplex per Broadcast ein (`--ez duplex true`, wenn die Echounterdrückung läuft, sonst `false`) und startet das Zuhören.

`./install.sh --dry-run voice` zeigt jeden Befehl an, statt ihn auszuführen. Die letzten Schritte sehen so aus:

```text
==> Assistent, Sprache und Schwellen einstellen
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant claude
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de
+ adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4 --ez duplex false
[ok] Assistent=claude, Sprache=de, wake=0.6/4 Fenster (normal), stop=0.5
     Halbduplex: "Hey Claude" unterbricht den Assistenten
+ adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService
[ok] Spot Voice hört zu.
```

Ein Probelauf schaltet nichts ein und zeigt deshalb `--ez duplex false`. Läuft die Echounterdrückung, steht dort `--ez duplex true` und `[ok] Vollduplex: du kannst dem Assistenten ins Wort fallen`.

---

## Prüfen

### Schneller Selbsttest

```bash
./install.sh verify
```

Der Selbsttest prüft alles, was für die Sprachsteuerung zählt. Jede Zeile sollte ein grünes ✓ zeigen. Ein ✗ kommt mit einem Lösungshinweis nach `->`. Die Prüfungen rund um die Sprache sind: `Spot Voice installiert`, `Claude installiert` (bzw. dein Assistent), `Bedienungshilfe aktiviert`, `Wake-Word-Modelle auf dem Spot`, `Vosk-Sprachmodell auf dem Spot`, `Echounterdrückung an` (oder `aus`, das ist nur ein Hinweis mit `?`, kein Fehler), `WakeWordService läuft` und `Claude vermutlich angemeldet`. Danach bietet er einen **Live-Test** an: Er öffnet den Sprachmodus, als hättest du das Wake-Word gesagt, und wartet bis zu 25 Sekunden auf das Antippen des Buttons. Klappt es, siehst du:

```text
==> Live-Test
Spot Voice öffnet jetzt den Claude-Sprachmodus, als hättest du das Wake-Word gesagt.
?? Live-Test jetzt starten? [J/n]
     Auf den Spot schauen: Claude öffnet sich und startet den Sprachmodus.
   ✓ Sprachmodus-Button getippt - jetzt mit Claude sprechen oder zum Beenden das Stoppwort sagen
```

### Per Stimme

1. Schau, ob die Uhr den orangen Mittelpunkt mit Lichtring zeigt.
2. Sag „Hey Claude“. Du hörst den hohen Piepton. Warte auf den Sprachmodus und frag etwas, worauf Claude länger antwortet.
3. Während Claude antwortet: Mit Echounterdrückung sag einfach etwas, Claude sollte aufhören und dir zuhören. Ohne Echounterdrückung achte auf den Stummschalt-Button: Er sollte auf stumm wechseln und danach zurück. Sag dann „Hey Claude“, Claude sollte aufhören.
4. Sag 10 Sekunden lang nichts. Du hörst den tiefen Ton der Pause. Sag „Hey Claude“, und es geht weiter.
5. Sag „Danke Claude“. Du hörst den fallenden Doppelton, und der Spot sollte zur Uhr zurückkehren.

### Im Log

```bash
adb logcat -s HeyClaude OpenWakeWord
```

Diese Zeilen solltest du während eines Gesprächs sehen:

```text
Wake word detected (score=…, threshold=0.6, frames=4)
A11y: voice-mode button tapped
EchoGuard on (claude, visualizer=true, duplex=full, idle=10s, park=60s)
EchoGuard: parked (idle) -> mic muted
Wake word during conversation (score=…) -> listen
EchoGuard: wake word -> continue (unparked)
Stop word during conversation (score=…) -> end it
EchoGuard: end conversation (stop word) -> end button
```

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
| `wake word` | „Hey Claude“, nur mit `wake_in_session end` |
| `no answer in 10 s` | Claude hat in der Sitzung nie geantwortet, meist ein Fehlalarm |
| `parked 60 s` | 60 Sekunden in der Pause |
| `30 min cap` | die Obergrenze für eine Sitzung |
| `timeout` | das Sicherheitsnetz nach 31 Minuten |
| `10 s idle`, `not addressed` | nur mit `park_sec 0`: Ende statt Pause |

---

## Nützliche adb-Befehle

Für Tests und Feinabstimmung von deinem Computer aus. Prüf zuerst, ob `adb` den Spot sieht: `adb devices`. Ist die Liste leer (zum Beispiel nach einem Neustart deines Computers), verbinde dich mit `adb connect 192.168.x.y:5555`, mit der Adresse, die `./install.sh status` unter „Gerät“ zeigt. Listet `adb devices` mehr als ein Gerät, schreib `-s 192.168.x.y:5555` direkt hinter `adb`. Broadcasts erreichen Spot Voice nur, solange sein Zuhör-Dienst läuft. Ausnahmen sind `SET_ASSISTANT` und `SET_LANG`, die auch bei gestopptem Dienst gespeichert werden, und `DUMP_NODES`, das die Bedienungshilfe verarbeitet.

| Was | Befehl | Wirkung |
|---|---|---|
| Gespräch ohne Sprechen starten | `adb root`, dann<br>`adb shell am start-foreground-service -n ai.pocket.heyclaude/.WakeWordService -a ai.pocket.heyclaude.TRIGGER_NOW` | Wie ein erkanntes Wake-Word, nur ohne Prüfung auf einen Sprachbefehl. Braucht „Debugging als Root“ (`adb root`), weil der Dienst nicht exportiert ist. |
| Wieder zuhören | `adb shell am broadcast -a ai.pocket.heyclaude.RESUME -p ai.pocket.heyclaude` | Beendet den Zustand „pausiert“ und hört wieder auf das Wake-Word. |
| Assistent wechseln | `adb shell am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p ai.pocket.heyclaude --es assistant chatgpt` | `claude` oder `chatgpt`. Lädt Wake- und Stoppwort-Modell neu. Schick den Broadcast noch einmal, nachdem du neue Modelldateien kopiert hast. |
| Sprache der Sprachbefehle | `adb shell am broadcast -a ai.pocket.heyclaude.SET_LANG -p ai.pocket.heyclaude --es lang de` | `de` oder `en`; lädt `vosk-de` oder `vosk-en`. |
| Empfindlichkeit | `adb shell am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p ai.pocket.heyclaude --ef wake 0.6 --ef stop 0.5 --ei frames 4` | Siehe [Empfindlichkeit](#empfindlichkeit-weniger-fehlauslösungen-oder-besser-hören). |
| Sprachbefehl testen | `adb shell am broadcast -a ai.pocket.heyclaude.COMMAND -p ai.pocket.heyclaude --es text "timer fünf minuten"` | Wertet den Text aus und führt ihn aus, als wäre er gesprochen worden. Im Log steht `Test command 'timer fünf minuten' (de) -> Timer(300s)`. |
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

---
[← 4 · Android einrichten](04-setup.md) · [Übersicht](../../README.de.md) · [6 · Sprachbefehle →](06-voice-commands.md)
