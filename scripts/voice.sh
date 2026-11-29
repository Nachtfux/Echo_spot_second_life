#!/usr/bin/env bash
# voice.sh - phase "voice": installs Spot Voice (ai.pocket.heyclaude), pushes the wake/stop
# models and the Vosk speech model, grants permissions, (after asking) enables the
# accessibility service and selects assistant, language, wake mode and thresholds by broadcast.
# Also phase "button" (middle button as talk button, key layout + reboot) and ./install.sh button-off.
# Sourced by install.sh; running it directly runs "./install.sh voice".
if [ "${BASH_SOURCE[0]}" = "$0" ]; then exec bash "$(dirname "$0")/../install.sh" voice "$@"; fi
# shellcheck source-path=SCRIPTDIR source=lib.sh
[ -n "${ESL_LIB_LOADED:-}" ] || . "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

# _voice_models <assistant>: push wake + stop model from models/ (fallback: built-in "Alexa").
_voice_models() {
  local a="$1" wake stop f missing=0
  wake="$(assistant_wake_model "$a")"
  stop="$(assistant_stop_model "$a")"
  step "$(L "Wake-word models" "Wake-Word-Modelle")"
  for f in "$wake" "$stop"; do
    if [ ! -f "$MODELS_DIR/$f" ]; then missing=1; continue; fi
    adbx push "$MODELS_DIR/$f" "$VOICE_FILES/$f" >/dev/null || { err "adb push $f"; return 1; }
    ok "$f -> $VOICE_FILES/"
  done
  if [ "$missing" = 1 ]; then
    warn "$(L "models/$wake or models/$stop is missing - Spot Voice uses its built-in wake word \"Alexa\" for $(assistant_label "$a") until a trained model exists." \
              "models/$wake oder models/$stop fehlt - Spot Voice nutzt für $(assistant_label "$a") das eingebaute Wake-Word \"Alexa\", bis ein trainiertes Modell da ist.")"
    hint "$(L "Train your own: ./install.sh train   (docs/$UI_LANG/08-wakeword-training.md)" \
              "Eigenes trainieren: ./install.sh train   (docs/$UI_LANG/08-wakeword-training.md)")"
  fi
}

# _voice_vosk <de|en>: download, unpack and push the small Vosk model (folder contents).
_voice_vosk() {
  local lang="$1" url sha zip dir remote="$VOICE_FILES/vosk-$1" present
  if [ "$lang" = de ]; then url="$VOSK_DE_URL"; sha="$VOSK_DE_SHA256"; else url="$VOSK_EN_URL"; sha="$VOSK_EN_SHA256"; fi
  zip="$DOWNLOAD_DIR/$(basename "$url")"
  dir="$DOWNLOAD_DIR/$(basename "$url" .zip)"
  step "$(L "Offline speech model for voice commands (Vosk, $lang)" "Offline-Sprachmodell für Sprachbefehle (Vosk, $lang)")"
  if ! is_dry && [ "$FORCE" = 0 ]; then
    present="$(adb_shq "" "ls $remote/am/final.mdl 2>/dev/null")"
    if [ -n "$present" ]; then ok "$(L "already on the Spot" "schon auf dem Spot"): $remote"; return 0; fi
  fi
  download_verified "$url" "$zip" "$sha" || return 1
  if is_dry || [ ! -f "$dir/am/final.mdl" ]; then
    run unzip -q -o "$zip" -d "$DOWNLOAD_DIR" || { err "$(L "unzip failed" "Entpacken fehlgeschlagen")"; return 1; }
  fi
  if ! is_dry && [ ! -f "$dir/am/final.mdl" ]; then
    err "$(L "Unexpected zip layout: $(rel "$dir")/am/final.mdl missing" "Unerwarteter ZIP-Inhalt: $(rel "$dir")/am/final.mdl fehlt")"
    return 1
  fi
  info "$(L "Copying the model to the Spot (about 50 MB) ..." "Kopiere das Modell auf den Spot (ca. 50 MB) ...")"
  quiet adb_sh rm -rf "$remote" || true
  adbx push "$dir" "$remote" >/dev/null || { err "adb push vosk"; return 1; }
  ok "$(rel "$dir")/ -> $remote/"
}

# _voice_a11y: enable the accessibility service after an explicit [y/N], else open settings.
_voice_a11y() {
  local cur new name
  name="$(assistant_label "${CFG_ASSISTANT:-claude}")"
  step "$(L "Accessibility service" "Bedienungshilfe")"
  if ! is_dry && setting_has secure enabled_accessibility_services "$A11Y_COMPONENT"; then
    ok "$(L "already enabled" "schon aktiviert")"
    return 0
  fi
  msg "Spot Voice needs its accessibility service to tap the voice-mode button inside the $name app for you, and to press play in Spotify for \"play ...\"." \
      "Spot Voice braucht seine Bedienungshilfe, um in der $name-App für dich auf den Sprachmodus-Button zu tippen und für \"spiel ...\" in Spotify auf Abspielen zu drücken."
  hint "$(L "An accessibility service can read the screen and tap. Spot Voice only acts inside the assistant app and Spotify; the Spotify taps can be switched off in the Spot Voice app (Advanced: \"Start Spotify automatically\"). The code is open (apps/voice/.../launch/VoiceModeA11yService.kt)." \
            "Eine Bedienungshilfe kann den Bildschirm lesen und tippen. Spot Voice handelt nur in der Assistenten-App und in Spotify; das Tippen in Spotify lässt sich in der App Spot Voice abschalten (Erweitert: \"Spotify automatisch starten\"). Der Code ist offen (apps/voice/.../launch/VoiceModeA11yService.kt).")"
  if ask_yes_no "$(L "Enable the accessibility service for Spot Voice now via adb?" \
                     "Bedienungshilfe für Spot Voice jetzt per adb aktivieren?")" N; then
    cur="$(adb_shq "null" settings get secure enabled_accessibility_services)"
    case "$cur" in ''|null) new="$A11Y_COMPONENT" ;; *) new="$cur:$A11Y_COMPONENT" ;; esac
    adb_sh settings put secure enabled_accessibility_services "$(shq "$new")"
    adb_sh settings put secure accessibility_enabled 1
    ok "$(L "Accessibility service enabled" "Bedienungshilfe aktiviert")"
    return 0
  fi
  adb_sh am start -a android.settings.ACCESSIBILITY_SETTINGS >/dev/null
  msg "The accessibility settings are open on the Spot:" "Auf dem Spot sind die Bedienungshilfe-Einstellungen offen:"
  howto "$(L "Tap \"Spot Voice Auto-Tap\" (under downloaded apps/services)." "Auf \"Spot Voice Auto-Tap\" tippen (unter heruntergeladene Apps/Dienste).")" \
        "$(L "Switch on \"Use Spot Voice Auto-Tap\" and confirm with \"Allow\"." "\"Spot Voice Auto-Tap verwenden\" einschalten und mit \"Zulassen\" bestätigen.")"
  if wait_setting secure enabled_accessibility_services "$A11Y_COMPONENT" 300; then
    ok "$(L "Accessibility service enabled" "Bedienungshilfe aktiviert")"
  else
    warn "$(L "Not enabled - the wake word cannot start voice mode until you switch it on (./install.sh verify checks it)." \
              "Nicht aktiviert - das Wake-Word kann den Sprachmodus erst starten, wenn es an ist (./install.sh verify prüft das).")"
  fi
}

# Echo cancellation: the Spot's audio HAL (Amazon/MediaTek) supports Android's software
# pre-processing (AEC with the speaker output as echo reference), but LineageOS ships it switched
# off. Enabling it in /vendor/etc/audio_effects.xml lets you talk over the assistant (full duplex).
AUDIO_FX="/vendor/etc/audio_effects.xml"
AUDIO_FX_ORIG="/vendor/etc/audio_effects.xml.orig-esl"

# _voice_aec_active: the echo canceller is loaded by the audio service.
_voice_aec_active() {
  case "$(adb_shq "" dumpsys media.audio_flinger)" in *"Acoustic Echo Canceler"*) return 0 ;; esac
  return 1
}

# _voice_aec_patch <in> <out>: add the pre-processing library, the AEC effect and a <preprocess>
# section for voice_recognition, voice_communication and mic. Idempotent; checks the XML.
_voice_aec_patch() {
  python3 -I - "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
src, dst = sys.argv[1], sys.argv[2]
s = open(src, encoding="utf-8").read()
live = lambda: re.sub(r"<!--.*?-->", "", s, flags=re.S)   # the shipped file has these lines as comments
if '<library name="pre_processing"' not in live():
    s = s.replace("    </libraries>", '        <library name="pre_processing" path="libaudiopreprocessing.so"/>\n    </libraries>', 1)
if 'name="aec" library="pre_processing"' not in live():
    s = s.replace("    </effects>", '        <effect name="aec" library="pre_processing" uuid="bb392ec0-8d4d-11e0-a896-0002a5d5c51b"/>\n'
                  '        <effect name="ns" library="pre_processing" uuid="c06c8400-8e06-11e0-9cb6-0002a5d5c51b"/>\n    </effects>', 1)
if "<preprocess>" not in live():
    block = "".join('        <stream type="%s">\n            <apply effect="aec"/>\n        </stream>\n' % t
                    for t in ("voice_recognition", "voice_communication", "mic"))
    s = s.replace("</audio_effects_conf>", "    <!-- Echo Spot Second Life: echo cancellation -->\n    <preprocess>\n"
                  + block + "    </preprocess>\n</audio_effects_conf>", 1)
ET.fromstring(s.encode("utf-8"))           # must still be valid XML
open(dst, "w", encoding="utf-8").write(s)
PY
}

# _voice_echo_cancel -> sets VOICE_AEC=1 when the echo canceller runs.
_voice_echo_cancel() {
  local local_orig local_new
  VOICE_AEC=0
  step "$(L "Echo cancellation (talk over the assistant)" "Echounterdrückung (dem Assistenten ins Wort fallen)")"
  if is_dry; then _voice_aec_active; adbx pull "$AUDIO_FX" "$BACKUP_DIR/audio_effects.xml.orig"; return 0; fi
  if _voice_aec_active; then ok "$(L "already on" "schon an")"; VOICE_AEC=1; return 0; fi
  if [ "$(adb_shq "" id -u)" != 0 ]; then
    warn "$(L "Needs \"Rooted debugging\" - skipped. Without it you cannot talk while the assistant speaks." \
              "Braucht \"Debugging als Root\" - übersprungen. Ohne kannst du nicht sprechen, während der Assistent redet.")"
    return 0
  fi
  msg "Without echo cancellation the assistant hears its own voice from the speaker, so Spot Voice has to mute it while it talks and you must wait until it has finished. The Spot's audio driver can cancel the echo; LineageOS just ships it switched off. This changes one system file ($AUDIO_FX); the original is kept on the Spot and in backups/." \
      "Ohne Echounterdrückung hört der Assistent seine eigene Stimme aus dem Lautsprecher. Spot Voice muss ihn deshalb stummschalten, solange er redet, und du musst warten, bis er fertig ist. Der Audiotreiber des Spot kann das Echo herausrechnen, LineageOS liefert es nur abgeschaltet aus. Dafür wird eine Systemdatei geändert ($AUDIO_FX); das Original bleibt auf dem Spot und in backups/ erhalten."
  if ! ask_yes_no "$(L "Switch on echo cancellation now?" "Echounterdrückung jetzt einschalten?")" N; then
    hint "$(L "Skipped: Spot Voice works half duplex (\"Hey Claude\" interrupts the assistant)." \
              "Übersprungen: Spot Voice arbeitet halbduplex (\"Hey Claude\" unterbricht den Assistenten).")"
    return 0
  fi
  mkdir -p "$BACKUP_DIR"
  local_orig="$BACKUP_DIR/audio_effects.xml.orig"
  local_new="$BACKUP_DIR/audio_effects.xml.aec"
  if [ ! -f "$local_orig" ]; then
    adbx pull "$AUDIO_FX" "$local_orig" >/dev/null || { err "adb pull $AUDIO_FX"; return 1; }
  fi
  _voice_aec_patch "$local_orig" "$local_new" || { err "$(L "Could not patch audio_effects.xml" "audio_effects.xml ließ sich nicht anpassen")"; return 1; }
  if ! adb_sh "mount -o rw,remount / 2>/dev/null || mount -o rw,remount /system" >/dev/null 2>&1; then
    warn "$(L "The system partition cannot be made writable - skipped." "Die Systempartition lässt sich nicht beschreibbar machen - übersprungen.")"
    return 0
  fi
  adb_sh "[ -f $AUDIO_FX_ORIG ] || cp $AUDIO_FX $AUDIO_FX_ORIG" >/dev/null
  adbx push "$local_new" "$AUDIO_FX" >/dev/null || { err "adb push $AUDIO_FX"; adb_sh "mount -o ro,remount /" >/dev/null 2>&1; return 1; }
  adb_sh "chmod 644 $AUDIO_FX; chcon u:object_r:vendor_configs_file:s0 $AUDIO_FX 2>/dev/null; sync; mount -o ro,remount / 2>/dev/null || true" >/dev/null 2>&1
  info "$(L "Restarting the audio service ..." "Starte den Audiodienst neu ...")"
  adb_sh killall audioserver >/dev/null 2>&1 || true
  sleep 5
  if _voice_aec_active; then
    ok "$(L "Echo cancellation on" "Echounterdrückung an")"
    VOICE_AEC=1
  else
    warn "$(L "The echo canceller did not load - restoring the original file." "Der Echofilter wurde nicht geladen - stelle die Originaldatei wieder her.")"
    _voice_echo_restore
  fi
}

# _voice_echo_restore: put the original audio_effects.xml back (used on failure and for docs).
_voice_echo_restore() {
  adb_sh "mount -o rw,remount / 2>/dev/null; [ -f $AUDIO_FX_ORIG ] && cp $AUDIO_FX_ORIG $AUDIO_FX; sync; mount -o ro,remount / 2>/dev/null; killall audioserver" >/dev/null 2>&1 || true
}

phase_voice() {
  local a="${CFG_ASSISTANT:-claude}" lang="${CFG_LANG:-$UI_LANG}" out
  ensure_device || return 1
  ensure_root || warn "$(L "Without root some steps may fail (starting the service from adb)." \
                           "Ohne Root können einzelne Schritte scheitern (Dienst per adb starten).")"

  step "$(L "Install Spot Voice" "Spot Voice installieren")"
  obtain_apk spot-voice || return 1
  install_apk "$APK_PATH" "$VOICE_PKG" || return 1

  step "$(L "Permissions" "Berechtigungen")"
  adb_sh pm grant "$VOICE_PKG" android.permission.RECORD_AUDIO
  # "Display over other apps" lets Spot Voice bring the assistant to the front from the background.
  adb_sh appops set "$VOICE_PKG" SYSTEM_ALERT_WINDOW allow
  adb_sh dumpsys deviceidle whitelist "+$VOICE_PKG" >/dev/null
  ok "$(L "microphone, overlay, no battery optimisation" "Mikrofon, Überlagern, keine Akku-Optimierung")"

  # Before the service starts: restarting the audio service would cut its microphone.
  _voice_echo_cancel || true

  # Start the service first: it creates the app's files folder and registers the broadcast
  # receivers (SET_ASSISTANT/SET_LANG/SET_THRESHOLD) used below.
  step "$(L "Start the listening service" "Zuhör-Dienst starten")"
  out="$(adb_shq "Starting service: Intent { cmp=$VOICE_SERVICE }" am start-foreground-service -n "$VOICE_SERVICE")"
  case "$out" in
    *Error*|*Exception*)
      warn "$out"
      adb_sh am start -n "$VOICE_PKG/.MainActivity" >/dev/null
      hint "$(L "Spot Voice is open on the Spot and starts listening by itself; if not, tap the status circle." "Spot Voice ist auf dem Spot offen und hört von selbst zu; sonst auf den Status-Kreis tippen.")" ;;
  esac
  is_dry || sleep 3
  quiet adb_sh mkdir -p "$VOICE_FILES" || true

  _voice_models "$a" || return 1
  _voice_vosk "$lang" || return 1
  _voice_a11y

  choose_wake_mode

  step "$(L "Select assistant, language and thresholds" "Assistent, Sprache und Schwellen einstellen")"
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p "$VOICE_PKG" --es assistant "$a" >/dev/null
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_LANG -p "$VOICE_PKG" --es lang "$lang" >/dev/null
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p "$VOICE_PKG" \
    --ef wake "$(assistant_wake_threshold "$a")" --ef stop "$(assistant_stop_threshold "$a")" \
    --ei frames "$(sensitivity_frames "$CFG_SENSITIVITY")" \
    --ez duplex "$(if [ "${VOICE_AEC:-0}" = 1 ]; then printf true; else printf false; fi)" \
    --es wake_mode "${CFG_WAKE:-assistant}" --ef cmd_wake "$(command_word_threshold)" \
    --ei cmd_frames "$(command_word_frames "$CFG_SENSITIVITY")" >/dev/null
  ok "$(L "assistant" "Assistent")=$a, $(L "language" "Sprache")=$lang, wake=$(assistant_wake_threshold "$a")/$(sensitivity_frames "$CFG_SENSITIVITY") $(L "frames" "Fenster") (${CFG_SENSITIVITY:-normal}), stop=$(assistant_stop_threshold "$a")"
  _voice_wake_ok
  if [ "${VOICE_AEC:-0}" = 1 ]; then
    ok "$(L "full duplex: you can talk over the assistant" "Vollduplex: du kannst dem Assistenten ins Wort fallen")"
  else
    hint "$(L "half duplex: say \"Hey Claude\" to interrupt the assistant" "Halbduplex: \"Hey Claude\" unterbricht den Assistenten")"
  fi
  adb_sh am start-foreground-service -n "$VOICE_SERVICE" >/dev/null
  ok "$(L "Spot Voice is listening." "Spot Voice hört zu.")"
}

# ------------------------------------------------------------ wake mode ----
# _voice_wake_ok: one line with the wake mode and its thresholds.
_voice_wake_ok() {
  local w="${CFG_WAKE:-assistant}" thr
  thr=" ($(L "threshold/frames" "Schwelle/Fenster") $(assistant_wake_threshold "${CFG_ASSISTANT:-claude}")/$(sensitivity_frames "$CFG_SENSITIVITY"))"
  case "$w" in
    alexa|hey_jarvis) thr=" ($(L "threshold/frames" "Schwelle/Fenster") $(command_word_threshold)/$(command_word_frames "$CFG_SENSITIVITY"))" ;;
    off) thr="" ;;
  esac
  ok "$(L "Wake mode" "Wake-Modus") $w: $(wake_mode_label "$w" "${CFG_ASSISTANT:-claude}")$thr"
}

# _voice_service_up <secs>: WakeWordService runs (dumpsys activity services), polled up to <secs>.
_voice_service_up() {
  local start=$SECONDS
  if is_dry; then adb_sh dumpsys activity services "$VOICE_PKG" >/dev/null; return 0; fi
  while :; do
    case "$(adb_shq "" dumpsys activity services "$VOICE_PKG")" in *WakeWordService*) return 0 ;; esac
    if [ $((SECONDS - start)) -ge "$1" ]; then return 1; fi
    sleep 2
  done
}

# _voice_wake_logged <mode> <since: device time in s, may be empty>: the service logged
# "Thresholds: ... wakeMode=<mode>" (its answer to SET_THRESHOLD) since then; waits up to 4 s.
_voice_wake_logged() {
  local i out last
  if is_dry; then adb_q "" logcat -d -s HeyClaude >/dev/null; return 0; fi
  for i in 1 2 3 4; do
    out="$(adb_q "" logcat -d ${2:+-T "$2.000"} -s HeyClaude)"
    last="$(printf '%s\n' "$out" | sed -n 's/.*wakeMode=\([a-z_]*\).*/\1/p' | tail -n 1)"
    if [ "$last" = "$1" ]; then return 0; fi
    [ "$i" = 4 ] || sleep 1
  done
  return 1
}

# _voice_send_wake_mode: CFG_WAKE and the command-word thresholds to Spot Voice. Its SET_THRESHOLD
# receiver only lives while the service runs. Starting the service from adb needs root (it is not
# exported), and right after a boot BootReceiver may still be starting it, so this waits up to
# 30 s for the service, then sends (up to 3 times) until its log line confirms the mode.
# Returns 1 (after a warning) when the mode is not confirmed.
_voice_send_wake_mode() {
  local mode="${CFG_WAKE:-assistant}" out t0 try
  if ! pkg_installed "$VOICE_PKG" 0; then
    warn "$(L "Spot Voice is not installed yet - ./install.sh voice sets the wake mode." \
              "Spot Voice ist noch nicht installiert - ./install.sh voice stellt den Wake-Modus ein.")"
    return 0
  fi
  out="$(adb_shq "Starting service: Intent { cmp=$VOICE_SERVICE }" am start-foreground-service -n "$VOICE_SERVICE")"
  if ! _voice_service_up 30; then
    case "$out" in *Error*|*Exception*) warn "$out" ;; esac
    warn "$(L "The Spot Voice service is not running, so the wake mode \"$mode\" was not sent. Open Spot Voice on the Spot (it starts listening by itself; otherwise tap the status circle), then run ./install.sh voice." \
              "Der Spot-Voice-Dienst läuft nicht, deshalb wurde der Wake-Modus \"$mode\" nicht gesendet. Spot Voice auf dem Spot öffnen (hört von selbst zu; sonst auf den Status-Kreis tippen), dann ./install.sh voice ausführen.")"
    return 1
  fi
  is_dry || sleep 2   # the service registers its receivers while it starts
  t0="$(adb_shq "" date +%s)"
  case "$t0" in *[!0-9]*) t0="" ;; esac
  for try in 1 2 3; do
    adb_sh am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p "$VOICE_PKG" \
      --es wake_mode "$mode" --ef cmd_wake "$(command_word_threshold)" \
      --ei cmd_frames "$(command_word_frames "$CFG_SENSITIVITY")" >/dev/null
    if _voice_wake_logged "$mode" "$t0"; then _voice_wake_ok; return 0; fi
    info "$(L "No answer from Spot Voice yet (try $try/3) ..." "Noch keine Antwort von Spot Voice (Versuch $try/3) ...")"
  done
  warn "$(L "Spot Voice did not confirm the wake mode \"$mode\" (no \"wakeMode=$mode\" in its log). Set it in the Spot Voice app (\"Activation word\") or run ./install.sh voice; ./install.sh verify shows the current mode." \
            "Spot Voice hat den Wake-Modus \"$mode\" nicht bestätigt (kein \"wakeMode=$mode\" im Log). In der Spot-Voice-App einstellen (\"Aktivierungswort\") oder ./install.sh voice ausführen; ./install.sh verify zeigt den aktuellen Modus.")"
  return 1
}

# wake_mode_on_spot -> WAKE_ON_SPOT: Spot Voice's current wake mode, from its settings file (root,
# or run-as on a debug build), else from its last "Thresholds: ... wakeMode=" log line. Empty = unknown.
WAKE_ON_SPOT=""
wake_mode_on_spot() {
  local prefs="shared_prefs/hey_claude.xml" out
  WAKE_ON_SPOT=""
  out="$(adb_shq "" "cat /data/data/$VOICE_PKG/$prefs 2>/dev/null || run-as $VOICE_PKG cat $prefs 2>/dev/null")"
  case "$out" in
    *'name="wake_mode"'*) WAKE_ON_SPOT="$(printf '%s\n' "$out" | sed -n 's/.*<string name="wake_mode">\([a-z_]*\)<.*/\1/p' | head -n 1)" ;;
    *'<map'*) WAKE_ON_SPOT=assistant ;;   # never set: the app's default
  esac
  if [ -z "$WAKE_ON_SPOT" ]; then
    out="$(adb_q "" logcat -d -s HeyClaude)"
    WAKE_ON_SPOT="$(printf '%s\n' "$out" | sed -n 's/.*wakeMode=\([a-z_]*\).*/\1/p' | tail -n 1)"
  fi
  is_wake_mode "$WAKE_ON_SPOT" || WAKE_ON_SPOT=""
}

# choose_wake_mode [button]: CFG_WAKE from --wake or the settings, else asked. Recommended is
# "alexa" when the middle-button key layout is active ("button" = it was just accepted), else
# "assistant": without the button, the assistant could only be started from the Spot Voice app.
choose_wake_mode() {
  local a="${CFG_ASSISTANT:-claude}" name def=assistant has_button=0
  name="$(assistant_label "$a")"
  if [ "${1:-}" = button ] || button_layout_active; then has_button=1; def=alexa; fi
  if [ -z "$CFG_WAKE" ]; then
    step "$(L "Wake word and middle button" "Wake-Word und mittlere Taste")"
    msg "What should listen while no conversation is running?" "Was soll zuhören, solange kein Gespräch läuft?"
    hint "alexa      = $(L "\"Alexa\" + a voice command (music, radio, timer, alarm, volume); $name only via the middle button" \
                           "\"Alexa\" + Sprachbefehl (Musik, Radio, Timer, Wecker, Lautstärke); $name nur über die mittlere Taste")"
    hint "hey_jarvis = $(L "the same with \"Hey Jarvis\" - for homes with other Echo devices that react to \"Alexa\"" \
                           "dasselbe mit \"Hey Jarvis\" - für Wohnungen mit weiteren Echo-Geräten, die auf \"Alexa\" hören")"
    hint "assistant  = $(L "\"Hey $name\" opens $name (or runs a voice command) - works without the middle button" \
                           "\"Hey $name\" öffnet $name (oder führt einen Sprachbefehl aus) - geht ohne mittlere Taste")"
    hint "off        = $(L "no wake word, the microphone stays closed; $name only via the middle button" \
                           "kein Wake-Word, das Mikrofon bleibt zu; $name nur über die mittlere Taste")"
    if [ "$has_button" = 0 ]; then
      hint "$(L "The middle button is not set up as talk button (./install.sh button), so \"assistant\" is the default." \
                "Die mittlere Taste ist noch keine Sprechtaste (./install.sh button), deshalb ist \"assistant\" der Standard.")"
    fi
    while :; do
      ask_value "$(L "Wake mode (alexa/hey_jarvis/assistant/off)" "Wake-Modus (alexa/hey_jarvis/assistant/off)")" "$def"
      if is_wake_mode "$(lower "$REPLY_VALUE")"; then CFG_WAKE="$(lower "$REPLY_VALUE")"; break; fi
      warn "alexa / hey_jarvis / assistant / off"
    done
    config_save
  fi
  if [ "$has_button" = 0 ] && [ "$CFG_WAKE" != assistant ]; then
    warn "$(L "Wake mode \"$CFG_WAKE\" without the middle-button key layout: $name can only be started from the Spot Voice app (./install.sh button sets up the button)." \
              "Wake-Modus \"$CFG_WAKE\" ohne Tastenbelegung der mittleren Taste: $name lässt sich nur aus der Spot-Voice-App starten (./install.sh button richtet die Taste ein).")"
  fi
}

# ------------------------------------------------------------- button ----
# Middle button as talk button: a key layout for the top buttons (input device "mtk-kpd") maps
# the middle button (kernel: KEY_POWER) to F12, which Spot Voice handles
# (apps/voice/.../CenterButton.kt). /data/system/devices/keylayout/ is Android's user folder for
# key layouts: no system partition change, read when the input device opens, i.e. at boot.
KEYLAYOUT_SRC="$ESL_ROOT/scripts/files/mtk-kpd.kl"
KEYLAYOUT_DIR="/data/system/devices/keylayout"
KEYLAYOUT_FILE="$KEYLAYOUT_DIR/mtk-kpd.kl"
KEYLAYOUT_TMP="/data/local/tmp/mtk-kpd.kl"

# button_layout_active [dry-run answer: 1 = no (default), 0 = yes]: the input system uses our key
# layout for mtk-kpd (dumpsys input, no root needed).
button_layout_active() {
  if is_dry; then adb_sh dumpsys input >/dev/null; return "${1:-1}"; fi
  case "$(adb_shq "" dumpsys input)" in *"KeyLayoutFile: $KEYLAYOUT_FILE"*) return 0 ;; esac
  return 1
}

# _button_wifi_warning: adb over Wi-Fi is off after the reboot (unless made permanent).
_button_wifi_warning() {
  is_network_target "$ADB_TARGET" || return 0
  if ! is_dry && [ "$(adb_shq "" getprop persist.adb.tcp.port)" = 5555 ]; then
    info "$(L "adb over Wi-Fi is permanent on this Spot: it comes back by itself after the reboot." \
              "adb über WLAN ist auf diesem Spot dauerhaft an: Es kommt nach dem Neustart von selbst zurück.")"
    return 0
  fi
  warn "$(L "adb over Wi-Fi switches off with the reboot unless you made it permanent. When the Spot is back, connect the USB cable. The installer waits." \
            "adb über WLAN schaltet sich mit dem Neustart ab, außer du hast es dauerhaft eingeschaltet. Wenn der Spot wieder da ist, das USB-Kabel anstecken. Das Skript wartet.")"
}

# _button_restore_wake <CFG_WAKE before choose_wake_mode>: the button phase failed. The mode
# chosen for the button was not sent to Spot Voice yet; drop it again, so that a later
# ./install.sh voice does not switch to a mode that needs the (missing) button.
_button_restore_wake() {
  [ "$CFG_WAKE" = "$1" ] && return 0
  CFG_WAKE="$1"
  config_save
}

phase_button() {
  local a="${CFG_ASSISTANT:-claude}" name prev active=0
  name="$(assistant_label "$a")"
  ensure_device || return 1
  if button_layout_active; then active=1; fi
  if [ "$FORCE" = 0 ] && [ "$active" = 1 ]; then
    ok "$(L "The middle button is already the talk button ($KEYLAYOUT_FILE)." "Die mittlere Taste ist schon die Sprechtaste ($KEYLAYOUT_FILE).")"
    choose_wake_mode
    _voice_send_wake_mode || true
    return 0
  fi
  msg "The middle button on top (the microphone button under Fire OS) can become the talk button: a short press starts $name, another press ends the conversation, holding it for 1 s turns the screen off." \
      "Die mittlere Taste oben (unter Fire OS die Mikrofon-Taste) kann zur Sprechtaste werden: kurz drücken startet $name, nochmal drücken beendet das Gespräch, 1 s halten schaltet das Display aus."
  hint "$(L "Then the wake word can stay for voice commands only (\"Alexa\"), so $name never starts talking unasked." \
            "Das Wake-Word kann dann nur für Sprachbefehle bleiben (\"Alexa\"), und $name fängt nie ungefragt an zu reden.")"
  hint "$(L "This copies a key layout file to $KEYLAYOUT_FILE (no system partition change) and reboots the Spot once. Undo: ./install.sh button-off" \
            "Dafür wird eine Tastenbelegung nach $KEYLAYOUT_FILE kopiert (keine Änderung der Systempartition) und der Spot einmal neu gestartet. Rückgängig: ./install.sh button-off")"
  if ! ask_yes_no "$(L "Set up the middle button and reboot the Spot now?" "Mittlere Taste einrichten und den Spot jetzt neu starten?")" N; then
    if [ "$active" = 1 ]; then   # only with --force: the layout from before stays
      hint "$(L "Skipped - the key layout stays as it is ($KEYLAYOUT_FILE)." "Übersprungen - die Tastenbelegung bleibt, wie sie ist ($KEYLAYOUT_FILE).")"
      return 0
    fi
    hint "$(L "Skipped - the middle button stays the power button. Later: ./install.sh button" \
              "Übersprungen - die mittlere Taste bleibt die Ein/Aus-Taste. Später: ./install.sh button")"
    case "$CFG_WAKE" in
      alexa|hey_jarvis|off)
        warn "$(L "Wake mode \"$CFG_WAKE\" needs the middle button: without it $name can only be started from the Spot Voice app. Set up the button later (./install.sh button) or switch back: ./install.sh voice --wake assistant" \
                  "Wake-Modus \"$CFG_WAKE\" braucht die mittlere Taste: ohne sie lässt sich $name nur aus der Spot-Voice-App starten. Die Taste später einrichten (./install.sh button) oder zurückstellen: ./install.sh voice --wake assistant")" ;;
    esac
    return "$PHASE_SKIPPED"   # not marked done: the next ./install.sh offers the button again
  fi
  ensure_root || return 1
  # With the button, "alexa" is the better choice: ask again unless --wake chose on this run.
  prev="$CFG_WAKE"
  if [ "$CFG_WAKE" = assistant ] && [ "$WAKE_FROM_CLI" = 0 ]; then CFG_WAKE=""; fi
  choose_wake_mode button

  # From here on every failure restores the previous wake mode (_button_restore_wake).
  step "$(L "Key layout for the middle button" "Tastenbelegung für die mittlere Taste")"
  if ! adbx push "$KEYLAYOUT_SRC" "$KEYLAYOUT_TMP" >/dev/null; then
    err "adb push $(rel "$KEYLAYOUT_SRC")"
    _button_restore_wake "$prev"
    return 1
  fi
  if ! adb_sh "mkdir -p $KEYLAYOUT_DIR && cp $KEYLAYOUT_TMP $KEYLAYOUT_FILE && chown system:system /data/system/devices $KEYLAYOUT_DIR $KEYLAYOUT_FILE && chmod 755 /data/system/devices $KEYLAYOUT_DIR && chmod 644 $KEYLAYOUT_FILE && restorecon -R /data/system/devices" >/dev/null; then
    err "$(L "Could not copy the key layout to $KEYLAYOUT_FILE." "Die Tastenbelegung ließ sich nicht nach $KEYLAYOUT_FILE kopieren.")"
    _button_restore_wake "$prev"
    return 1
  fi
  quiet adb_sh rm -f "$KEYLAYOUT_TMP" || true
  ok "$(rel "$KEYLAYOUT_SRC") -> $KEYLAYOUT_FILE"
  _button_wifi_warning
  if ! reboot_and_wait; then
    _button_restore_wake "$prev"
    return 1
  fi
  # adb root does not survive the reboot; starting Spot Voice's service from adb needs it.
  ensure_root || true
  if ! button_layout_active 0; then
    err "$(L "After the reboot the input system does not use $KEYLAYOUT_FILE for mtk-kpd (dumpsys input)." \
             "Nach dem Neustart nutzt das Eingabesystem $KEYLAYOUT_FILE nicht für mtk-kpd (dumpsys input).")"
    hint "$(L "Undo: ./install.sh button-off" "Rückgängig: ./install.sh button-off")"
    _button_restore_wake "$prev"
    return 1
  fi
  ok "$(L "Middle button key layout active" "Tastenbelegung der mittleren Taste aktiv")"
  _voice_send_wake_mode || true
  if ! is_dry && ! setting_has secure enabled_accessibility_services "$A11Y_COMPONENT"; then
    warn "$(L "Spot Voice's accessibility service is off - it receives the middle button. Switch it on: ./install.sh voice" \
              "Die Bedienungshilfe von Spot Voice ist aus - sie empfängt die mittlere Taste. Einschalten: ./install.sh voice")"
  fi
  howto "$(L "Press the middle button: $name opens in voice mode. Press it again to end the conversation." \
             "Mittlere Taste drücken: $name öffnet den Sprachmodus. Nochmal drücken beendet das Gespräch.")" \
        "$(L "Hold it for 1 s: screen off." "1 s halten: Display aus.")"
}

# button_off: ./install.sh button-off - delete the key layout and reboot; the middle button is
# the power button again. Offers the "assistant" wake mode, else the assistant has no trigger left.
button_off() {
  local a="${CFG_ASSISTANT:-claude}" name mode="" active=1
  name="$(assistant_label "$a")"
  step "$(L "Middle button back to the power button" "Mittlere Taste wieder als Ein/Aus-Taste")"
  ensure_device || return 1
  ensure_root || return 1
  button_layout_active 0 || active=0
  # The mode can also be changed in the Spot Voice app: what the Spot has counts first.
  wake_mode_on_spot
  case "$WAKE_ON_SPOT" in alexa|hey_jarvis|off) mode="$WAKE_ON_SPOT" ;; esac
  if [ -z "$mode" ]; then
    case "$CFG_WAKE" in alexa|hey_jarvis|off) mode="$CFG_WAKE" ;; esac
  fi
  if [ -n "$mode" ]; then
    warn "$(L "Wake mode \"$mode\": without the middle button $name could only be started from the Spot Voice app." \
              "Wake-Modus \"$mode\": ohne mittlere Taste ließe sich $name nur aus der Spot-Voice-App starten.")"
    if ask_yes_no "$(L "Switch the wake word back to \"Hey $name\" (wake mode assistant)?" \
                       "Wake-Word wieder auf \"Hey $name\" stellen (Wake-Modus assistant)?")" Y; then
      CFG_WAKE=assistant
      config_save
      # Now, before the reboot: adbd is root and the service runs (the setting survives the reboot).
      _voice_send_wake_mode || true
    fi
  fi
  adb_sh rm -f "$KEYLAYOUT_FILE" "$KEYLAYOUT_TMP" >/dev/null || { err "rm $KEYLAYOUT_FILE"; return 1; }
  unmark_done button
  if [ "$active" = 1 ]; then
    _button_wifi_warning
    reboot_and_wait || return 1
    if button_layout_active 1; then err "$(L "The key layout is still active." "Die Tastenbelegung ist noch aktiv.")"; return 1; fi
    ok "$(L "The middle button is the power button again." "Die mittlere Taste ist wieder die Ein/Aus-Taste.")"
  else
    ok "$(L "The key layout was not active - no reboot needed." "Die Tastenbelegung war nicht aktiv - kein Neustart nötig.")"
  fi
}
