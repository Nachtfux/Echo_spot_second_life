#!/usr/bin/env bash
# voice.sh - phase "voice": installs Spot Voice (ai.pocket.heyclaude), pushes the wake/stop
# models and the Vosk speech model, grants permissions, (after asking) enables the
# accessibility service and selects assistant, language and thresholds by broadcast.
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
  msg "Spot Voice needs its accessibility service to tap the voice-mode button inside the $name app for you." \
      "Spot Voice braucht seine Bedienungshilfe, um in der $name-App für dich auf den Sprachmodus-Button zu tippen."
  hint "$(L "An accessibility service can read the screen and tap. Spot Voice only acts inside the assistant app; the code is open (apps/voice/.../launch/VoiceModeA11yService.kt)." \
            "Eine Bedienungshilfe kann den Bildschirm lesen und tippen. Spot Voice handelt nur in der Assistenten-App; der Code ist offen (apps/voice/.../launch/VoiceModeA11yService.kt).")"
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
      hint "$(L "Spot Voice is open on the Spot: tap \"Start listening\" there." "Spot Voice ist auf dem Spot offen: dort \"Zuhören starten\" tippen.")" ;;
  esac
  is_dry || sleep 3
  quiet adb_sh mkdir -p "$VOICE_FILES" || true

  _voice_models "$a" || return 1
  _voice_vosk "$lang" || return 1
  _voice_a11y

  step "$(L "Select assistant, language and thresholds" "Assistent, Sprache und Schwellen einstellen")"
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_ASSISTANT -p "$VOICE_PKG" --es assistant "$a" >/dev/null
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_LANG -p "$VOICE_PKG" --es lang "$lang" >/dev/null
  adb_sh am broadcast -a ai.pocket.heyclaude.SET_THRESHOLD -p "$VOICE_PKG" \
    --ef wake "$(assistant_wake_threshold "$a")" --ef stop "$(assistant_stop_threshold "$a")" \
    --ei frames "$(sensitivity_frames "$CFG_SENSITIVITY")" \
    --ez duplex "$(if [ "${VOICE_AEC:-0}" = 1 ]; then printf true; else printf false; fi)" >/dev/null
  ok "$(L "assistant" "Assistent")=$a, $(L "language" "Sprache")=$lang, wake=$(assistant_wake_threshold "$a")/$(sensitivity_frames "$CFG_SENSITIVITY") $(L "frames" "Fenster") (${CFG_SENSITIVITY:-normal}), stop=$(assistant_stop_threshold "$a")"
  if [ "${VOICE_AEC:-0}" = 1 ]; then
    ok "$(L "full duplex: you can talk over the assistant" "Vollduplex: du kannst dem Assistenten ins Wort fallen")"
  else
    hint "$(L "half duplex: say \"Hey Claude\" to interrupt the assistant" "Halbduplex: \"Hey Claude\" unterbricht den Assistenten")"
  fi
  adb_sh am start-foreground-service -n "$VOICE_SERVICE" >/dev/null
  ok "$(L "Spot Voice is listening." "Spot Voice hört zu.")"
}
