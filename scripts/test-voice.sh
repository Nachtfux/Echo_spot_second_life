#!/usr/bin/env bash
# test-voice.sh - tests Spot Voice on the Spot over adb: sends its test hooks (HEARD, FEED_WAV,
# SAY, DUMP_STATE) and checks the EVT log lines (tag HeyClaude) with scripts/test/assert.py.
#
# Suites:
#   unit      JVM unit tests of apps/voice (this computer only, no Spot)
#   heard     every case of scripts/test/cases.<lang>.tsv as if Vosk heard it after "Alexa" (HEARD)
#   wav       rendered speech through Vosk (FEED_WAV --ez wake false); render first with
#             scripts/test/render-utterances.sh
#   wav_wake  "Alexa, <command>" replaces the microphone: wake word + Vosk (FEED_WAV --ez wake true)
#   spotify   music and radio cases, checking the media session (playing, artist / station)
#   clock     timer and alarm cases, checking the Spot Clock's state
#   prompts   every kind of spoken answer once (SAY)
#   all       all of them
#
# Usage: scripts/test-voice.sh [suite...] [--lang de|en] [--device serial|ip:port] [--id <case id>]
#                              [--loud] [--yes] [--dry-run]
#   (default suite: heard; --lang: the command language of the cases, default from .state/config.env;
#   --loud: music volume 40 % during the tests instead of 1)
#
# On the Spot the suites play audio and set timers and alarms, so the script asks first ([y/N];
# --yes answers yes). It switches the wake mode to "alexa" and turns the music volume down to 1
# (quiet; --loud: 40 %), and back to that right after every volume case. At the end it restores
# volume, wake mode, command language, play/pause, timer and alarm, and deletes the test folder
# on the Spot. Logs: .state/test-logs/ (local, never committed).
if [ -z "${BASH_VERSION:-}" ]; then
  echo "Please run it with bash: bash scripts/test-voice.sh" >&2
  exit 1
fi
set -u
set -o pipefail

TV_HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source-path=SCRIPTDIR source=lib.sh
. "$TV_HERE/lib.sh"
UI_LANG="$(lang_from_env)"

TV_ASSERT="$TV_HERE/test/assert.py"
TV_SUITES=""
TV_LANG=""
TV_ID=""
TV_CASES=""
TV_AUDIO=""
TV_LOGS=""
TV_T0=0
TV_PASS=0
TV_FAIL=0
TV_SKIP=0
TV_FAILED=""
TV_CHANGED=0
TV_PUSHED=0
TV_LOUD=0          # 1 = --loud: 40 % of the maximum instead of index 1
TV_VOL=1           # music volume index during the tests (set in _tv_setup)
TV_TAB="$(printf '\t')"
TV_REMOTE_TEST="$VOICE_FILES/test"
TV_CLOCK_URI="content://ai.pocket.spotclock.api"
# Spoken answers for the prompts suite (SAY --es utter, see UtterSpec in DebugReceiver.kt).
TV_PROMPTS="Okay Help NotUnderstood TimeNow:7:30 TimeNow:12:0 TimeNow:23:59 DateIs:0:11:29:7 DateIs:1:1:1:4
TimerSet:300 TimerSet:90 TimerSet:5400 TimerRemaining:125 TimerCancelled NoTimer
AlarmSet:7:30:0:1 AlarmSet:19:0:0x1f:0 AlarmNext:6:45:0x60:0 AlarmNext:8:0:0x7f:0 AlarmCancelled NoAlarm
Snoozed:9 SleepSet:1800 SleepCancelled Weather:0:12:15:8:RAIN:1 Weather:1:-:3:-2:SNOW:0
Weather:0:21:25:14:CLEAR:0 VolumeIs:5 Error:SPOTIFY_FAILED Error:STATION_NOT_FOUND Error:NO_INTERNET
Error:NO_WEATHER Error:CLOCK_MISSING Error:NOT_SUPPORTED Error:GENERIC"

# Values saved before the tests, restored by _tv_cleanup.
SAVED_MODE=""
SAVED_LANG=""
SAVED_VOLUME=""
SAVED_MAX=""
SAVED_PLAYING=""
SAVED_TIMER=""
SAVED_ALARM=""

# _tv_usage: the header above in English, or its German version.
_tv_usage() {
  if [ "$UI_LANG" = de ]; then
    cat <<'EOF'
test-voice.sh - testet Spot Voice auf dem Spot über adb: sendet die Test-Hooks (HEARD, FEED_WAV,
SAY, DUMP_STATE) und prüft die EVT-Logzeilen (Tag HeyClaude) mit scripts/test/assert.py.

Suiten:
  unit      JVM-Unit-Tests von apps/voice (nur dieser Rechner, kein Spot)
  heard     jeder Fall aus scripts/test/cases.<lang>.tsv, als hätte Vosk ihn nach "Alexa" gehört (HEARD)
  wav       erzeugte Sprache durch Vosk (FEED_WAV --ez wake false); vorher erzeugen mit
            scripts/test/render-utterances.sh
  wav_wake  "Alexa, <Befehl>" ersetzt das Mikrofon: Wake-Word + Vosk (FEED_WAV --ez wake true)
  spotify   Musik- und Radio-Fälle, prüft die Media-Session (spielt, Künstler / Sender)
  clock     Timer- und Wecker-Fälle, prüft den Zustand der Spot Clock
  prompts   jede Art gesprochener Antwort einmal (SAY)
  all       alle

Aufruf: scripts/test-voice.sh [Suite ...] [--lang de|en] [--device Seriennummer|IP:Port] [--id <Fall-ID>]
                              [--loud] [--yes] [--dry-run]
  (Standard-Suite: heard; --lang: Befehlssprache der Fälle, Standard aus .state/config.env;
  --loud: Musiklautstärke 40 % während der Tests statt 1)

Auf dem Spot spielen die Suiten Audio und stellen Timer und Wecker, deshalb fragt das Skript
vorher nach (--yes antwortet mit Ja). Es stellt den Wake-Modus auf "alexa" und die
Musiklautstärke auf 1 (leise; --loud: 40 %), und direkt nach jedem Lautstärke-Fall wieder
darauf zurück. Am Ende stellt es Lautstärke, Wake-Modus, Befehlssprache, Wiedergabe/Pause,
Timer und Wecker wieder her und löscht den Testordner auf dem Spot.
Logs: .state/test-logs/ (lokal, nie committet).
EOF
  else
    awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "${BASH_SOURCE[0]}"
  fi
}

_tv_args() {
  local dev=""
  while [ $# -gt 0 ]; do
    case "$1" in
      unit|heard|wav|wav_wake|spotify|clock|prompts) TV_SUITES="$TV_SUITES $1" ;;
      all) TV_SUITES="$TV_SUITES unit heard wav wav_wake spotify clock prompts" ;;
      --lang) TV_LANG="${2:-}"; shift ;;
      --lang=*) TV_LANG="${1#*=}" ;;
      --device) dev="${2:-}"; shift ;;
      --device=*) dev="${1#*=}" ;;
      --id) TV_ID="${2:-}"; shift ;;
      --id=*) TV_ID="${1#*=}" ;;
      --loud) TV_LOUD=1 ;;
      --yes|-y) ASSUME_YES=1 ;;
      --dry-run|-n) DRY_RUN=1 ;;
      -h|--help) _tv_usage; exit 0 ;;
      *) err "$(L "Unknown option or suite" "Unbekannte Option oder Suite"): $1"; _tv_usage; exit 2 ;;
    esac
    shift
  done
  [ -n "$TV_SUITES" ] || TV_SUITES=" heard"
  config_load
  if [ -n "$dev" ]; then CFG_DEVICE="$dev"; DEVICE_FROM_CLI=1; fi
  [ -n "$TV_LANG" ] || TV_LANG="${CFG_LANG:-de}"
  case "$TV_LANG" in de|en) ;; *) die "--lang de|en ($(L "got" "erhalten"): $TV_LANG)" ;; esac
  TV_CASES="$TV_HERE/test/cases.$TV_LANG.tsv"
  TV_AUDIO="$STATE_DIR/test-audio/$TV_LANG"
}

_tv_has() { case " $TV_SUITES " in *" $1 "*) return 0 ;; esac; return 1; }

# _tv_device_suites: true when a selected suite needs the Spot.
_tv_device_suites() {
  local s
  for s in $TV_SUITES; do [ "$s" = unit ] || return 0; done
  return 1
}

_tv_py() { python3 -I "$TV_ASSERT" "$@"; }

_tv_sleep() { is_dry || sleep "$1"; }

# ----------------------------------------------------------- device I/O ----

# _tv_now: device time in whole seconds -> TV_T0 (start of the logcat window).
_tv_now() {
  TV_T0="$(adb_shq "0" date +%s)"
  case "$TV_T0" in ''|*[!0-9]*) TV_T0=0 ;; esac
}

# _tv_mark: 1 s pause, then a new window; earlier events then lie before TV_T0.
_tv_mark() { _tv_sleep 1; _tv_now; }

# _tv_bcast <ACTION> [extras...]: adb-only hook of Spot Voice (DebugReceiver).
_tv_bcast() {
  local a="$1"
  shift
  adb_sh am broadcast -a "ai.pocket.heyclaude.$a" -p "$VOICE_PKG" "$@" >/dev/null
}

# _tv_log <file>: the HeyClaude log since TV_T0.
_tv_log() { adb_q "" logcat -d -T "$TV_T0.000" -s HeyClaude > "$1"; }

# _tv_poll <secs> <file> <assert.py args...>: polls the log until assert.py answers 0 (or 2).
_tv_poll() {
  local secs="$1" f="$2" i=0 rc
  shift 2
  if is_dry; then _tv_log "$f"; return 0; fi
  while [ "$i" -lt "$secs" ]; do
    sleep 1
    i=$((i + 1))
    _tv_log "$f"
    _tv_py "$@" "$f" >/dev/null
    rc=$?
    [ "$rc" = 1 ] || return "$rc"
  done
  return 1
}

# _tv_clock <method> [--extra key:type:value ...]: the Spot Clock API; 0 when it answered.
_tv_clock() {
  local m="$1" out
  shift
  out="$(adb_shq "Result: Bundle[{}]" content call --uri "$TV_CLOCK_URI" --method "$m" "$@")"
  case "$out" in *Result:*) return 0 ;; esac
  return 1
}

# _tv_clock_reset: no timer, no alarm, nothing rings (API, else the v1.0 broadcasts).
_tv_clock_reset() {
  _tv_clock stop_ringing || adb_sh am broadcast -a "$CLOCK_PKG.STOP_RINGING" -p "$CLOCK_PKG" >/dev/null
  _tv_clock timer_cancel || adb_sh am broadcast -a "$CLOCK_PKG.TIMER" -p "$CLOCK_PKG" --el seconds 0 >/dev/null
  _tv_clock alarm_cancel || adb_sh am broadcast -a "$CLOCK_PKG.ALARM" -p "$CLOCK_PKG" --ei hour -1 >/dev/null
}

# _tv_volume <index>: music volume (Android 11 "media", newer "cmd media_session").
_tv_volume() {
  adb_sh "media volume --stream 3 --set $1 >/dev/null 2>&1; cmd media_session volume --stream 3 --set $1 >/dev/null 2>&1" >/dev/null
}

_tv_key() { adb_sh input keyevent "$1" >/dev/null; }

# _tv_state_now <file>: DUMP_STATE and wait (5 s) for its line in the log since TV_T0.
_tv_state_now() {
  _tv_bcast DUMP_STATE
  _tv_poll 5 "$1" state
}

# ------------------------------------------------------------- preflight ----

_tv_preflight() {
  local out i
  have python3 || die "$(L "python3 not found (macOS: xcode-select --install)" "python3 nicht gefunden (macOS: xcode-select --install)")"
  _tv_py validate "$TV_CASES" >/dev/null || die "$(rel "$TV_CASES"): $(L "invalid" "ungültig")"
  ensure_device || die "$(L "No Spot reachable." "Kein Spot erreichbar.")"
  if ! is_dry && ! pkg_installed "$VOICE_PKG" 0; then
    die "$(L "Spot Voice is not installed - ./install.sh voice" "Spot Voice ist nicht installiert - ./install.sh voice")"
  fi
  out="$(adb_shq "WakeWordService" dumpsys activity services "$VOICE_PKG")"
  case "$out" in
    *WakeWordService*) ;;
    *)
      info "$(L "Starting the Spot Voice service ..." "Starte den Spot-Voice-Dienst ...")"
      adb_sh am start-foreground-service -n "$VOICE_SERVICE" >/dev/null 2>&1
      i=0
      while [ "$i" -lt 10 ]; do
        sleep 1
        i=$((i + 1))
        case "$(adb_shq "" dumpsys activity services "$VOICE_PKG")" in *WakeWordService*) break ;; esac
      done
      ;;
  esac
  _tv_mark
  if ! _tv_state_now "$TV_LOGS/start.log"; then
    err "$(L "Spot Voice does not answer DUMP_STATE: its service is not running, or the installed build is older than these tests." \
             "Spot Voice antwortet nicht auf DUMP_STATE: der Dienst läuft nicht, oder die installierte Version ist älter als diese Tests.")"
    hint "$(L "Open Spot Voice on the Spot (it starts listening by itself; otherwise tap the status circle), or install the current build: ./install.sh voice --from-source" \
              "Spot Voice auf dem Spot öffnen (hört von selbst zu; sonst auf den Status-Kreis tippen), oder die aktuelle Version installieren: ./install.sh voice --from-source")"
    exit 1
  fi
  if is_dry; then
    SAVED_MODE=assistant; SAVED_LANG="$TV_LANG"; SAVED_VOLUME=7; SAVED_MAX=15; SAVED_PLAYING=false
    return 0
  fi
  SAVED_MODE="$(_tv_py state "$TV_LOGS/start.log" mode)"
  SAVED_LANG="$(_tv_py state "$TV_LOGS/start.log" lang)"
  SAVED_VOLUME="$(_tv_py state "$TV_LOGS/start.log" volume)"
  SAVED_MAX="$(_tv_py state "$TV_LOGS/start.log" vol_max)"
  SAVED_PLAYING="$(_tv_py state "$TV_LOGS/start.log" music)"
  SAVED_TIMER="$(_tv_py state "$TV_LOGS/start.log" timer_s)"
  SAVED_ALARM="$(_tv_py state "$TV_LOGS/start.log" alarm)"
  info "$(L "Before the tests" "Vor den Tests"): mode=$SAVED_MODE lang=$SAVED_LANG volume=$SAVED_VOLUME/$SAVED_MAX music=$SAVED_PLAYING timer=${SAVED_TIMER:-} alarm=${SAVED_ALARM:-}"
}

# _tv_setup: test conditions. From here on _tv_cleanup restores everything (also on Ctrl-C).
_tv_setup() {
  local i
  TV_CHANGED=1
  trap _tv_cleanup EXIT
  trap 'exit 130' INT TERM
  step "$(L "Preparing the Spot" "Spot vorbereiten")"
  # A Spotify start logs a lot (system and accessibility); the default 256 KB ring buffer drops
  # the session's first lines before the case is read. 4 MB keeps a whole case.
  adb_q "" shell logcat -G 4M >/dev/null 2>&1 || true
  _tv_key 127                                         # KEYCODE_MEDIA_PAUSE
  _tv_clock_reset
  _tv_bcast SET_THRESHOLD --es wake_mode alexa
  if [ "$SAVED_LANG" != "$TV_LANG" ]; then _tv_bcast SET_LANG --es lang "$TV_LANG"; fi
  case "$SAVED_MAX" in ''|*[!0-9]*) SAVED_MAX=15 ;; esac
  # Quiet by default (index 1: answers and music stay audible next to the Spot); --loud: 40 %.
  TV_VOL=1
  if [ "$TV_LOUD" = 1 ]; then
    TV_VOL=$((SAVED_MAX * 4 / 10))
    [ "$TV_VOL" -ge 1 ] || TV_VOL=1
  fi
  _tv_volume "$TV_VOL"
  ok "$(L "wake mode alexa, language $TV_LANG, volume $TV_VOL/$SAVED_MAX" "Wake-Modus alexa, Sprache $TV_LANG, Lautstärke $TV_VOL/$SAVED_MAX")"
  # The worker switches the wake word within ~2 s; Vosk loads the model of a new language in a few seconds.
  i=0
  while [ "$i" -lt 30 ]; do
    _tv_mark
    _tv_state_now "$TV_LOGS/setup.log" || true
    if is_dry || { [ "$(_tv_py state "$TV_LOGS/setup.log" mode)" = alexa ] && [ "$(_tv_py state "$TV_LOGS/setup.log" lang)" = "$TV_LANG" ]; }; then
      break
    fi
    i=$((i + 2))
  done
  _tv_sleep 2
}

# shellcheck disable=SC2329  # runs from the EXIT trap
_tv_cleanup() {
  local hm h m r
  [ "$TV_CHANGED" = 1 ] || return 0
  TV_CHANGED=0
  step "$(L "Restoring the Spot" "Spot wiederherstellen")"
  _tv_key 127
  _tv_clock_reset
  case "${SAVED_TIMER:-}" in
    ''|0|*[!0-9]*) ;;
    *) _tv_clock timer_set --extra "seconds:l:$SAVED_TIMER" \
         || adb_sh am broadcast -a "$CLOCK_PKG.TIMER" -p "$CLOCK_PKG" --el seconds "$SAVED_TIMER" >/dev/null ;;
  esac
  if [ -n "${SAVED_ALARM:-}" ]; then
    # DUMP_STATE writes "HH:MM r=0xRR".
    hm="${SAVED_ALARM%% *}"
    r="${SAVED_ALARM##*r=0x}"
    h="${hm%%:*}"
    m="${hm#*:}"
    case "$r" in *[!0-9a-fA-F]*|'') r=0 ;; *) r=$((16#$r)) ;; esac
    case "$h$m" in
      *[!0-9]*|'') warn "$(L "Could not restore the alarm" "Wecker nicht wiederhergestellt"): $SAVED_ALARM" ;;
      *)
        h=$((10#$h)); m=$((10#$m))
        _tv_clock alarm_set --extra "hour:i:$h" --extra "minute:i:$m" --extra "repeat:i:$r" \
          || adb_sh am broadcast -a "$CLOCK_PKG.ALARM" -p "$CLOCK_PKG" --ei hour "$h" --ei minute "$m" >/dev/null
        ;;
    esac
  fi
  case "${SAVED_VOLUME:-}" in ''|*[!0-9]*) ;; *) _tv_volume "$SAVED_VOLUME" ;; esac
  case "${SAVED_MODE:-}" in ''|alexa) ;; *) _tv_bcast SET_THRESHOLD --es wake_mode "$SAVED_MODE" ;; esac
  case "${SAVED_LANG:-}" in de|en) [ "$SAVED_LANG" = "$TV_LANG" ] || _tv_bcast SET_LANG --es lang "$SAVED_LANG" ;; esac
  adb_sh rm -rf "$TV_REMOTE_TEST" >/dev/null
  if [ "${SAVED_PLAYING:-}" = true ]; then _tv_key 126; fi   # KEYCODE_MEDIA_PLAY (the last session, maybe a test track)
  ok "$(L "Restored: volume ${SAVED_VOLUME:-?}, wake mode ${SAVED_MODE:-?}, language ${SAVED_LANG:-?}, timer/alarm as before; test files deleted." \
          "Wiederhergestellt: Lautstärke ${SAVED_VOLUME:-?}, Wake-Modus ${SAVED_MODE:-?}, Sprache ${SAVED_LANG:-?}, Timer/Wecker wie vorher; Testdateien gelöscht.")"
}

# ----------------------------------------------------------------- cases ----

_tv_count() {
  # _tv_count <rc> <id>
  case "$1" in
    0) TV_PASS=$((TV_PASS + 1)) ;;
    *) TV_FAIL=$((TV_FAIL + 1)); TV_FAILED="$TV_FAILED $2" ;;
  esac
}

# _tv_pre <text> <file>: HEARD before a case (sets up a timer, an alarm ...), waits for its end.
_tv_pre() {
  _tv_mark
  _tv_bcast HEARD --es text "$(shq "$1")"
  _tv_poll 30 "$2" session --source heard \
    || warn "$(L "Preparation step did not finish" "Vorbereitungsschritt wurde nicht fertig"): '$1'"
}

# _tv_case <suite> <id>: one case: trigger, wait for the session, DUMP_STATE, clock/media, check.
_tv_case() {
  local suite="$1" id="$2" f kind val text="" media="" clock=0 waitsec=8 src rc ms steps
  local -a args
  f="$TV_LOGS/$suite-$id"
  steps="$(_tv_py plan "$TV_CASES" --id "$id")" || return 1
  while IFS="$TV_TAB" read -r kind val; do
    case "$kind" in
      pre) _tv_pre "$val" "$f.pre.log" ;;
      sleep) _tv_sleep "$val" ;;
      wait) waitsec="$val" ;;
      main) text="$val" ;;
      media) media="$val" ;;
      clock) clock=1 ;;
    esac
  done <<EOF
$steps
EOF
  _tv_mark
  _tv_bcast DUMP_STATE
  case "$suite" in
    wav) src=feed; _tv_bcast FEED_WAV --es file "$id.wav" --ez wake false ;;
    wav_wake) src=voice; _tv_bcast FEED_WAV --es file "$id.wake.wav" --ez wake true ;;
    *) src=heard; _tv_bcast HEARD --es text "$(shq "$text")" ;;
  esac
  _tv_poll 40 "$f.log" session --source "$src"
  rc=$?
  # The test audio ended without a session: maybe the word came late, wait a moment once.
  if [ "$rc" = 2 ]; then _tv_sleep 3; fi
  _tv_bcast DUMP_STATE
  _tv_poll 6 "$f.log" session --source "$src" --state-after yes >/dev/null || true
  args=(--cases "$TV_CASES" --id "$id" --source "$src")
  if [ -n "$media" ]; then
    if [ "$suite" = spotify ]; then
      # Playback starts asynchronously (Spotify search, radio stream): wait for it.
      ms=0
      while [ "$ms" -lt "$waitsec" ]; do
        adb_q "" shell dumpsys media_session > "$f.media"
        if is_dry || _tv_py media "$f.media" "$media"; then break; fi
        sleep 1
        ms=$((ms + 1))
      done
      args+=(--media "$f.media")
    else
      args+=(--skip media)
    fi
  fi
  if [ "$clock" = 1 ]; then
    adb_q "" shell content call --uri "$TV_CLOCK_URI" --method state > "$f.clock" 2>&1
    ms="$(adb_shq "0" date +%s)"
    case "$ms" in ''|*[!0-9]*) ms=0 ;; esac
    args+=(--clock "$f.clock" --device-ms "${ms}000")
  fi
  if is_dry; then
    trace python3 -I "$(rel "$TV_ASSERT")" check "$(rel "$f.log")" "${args[@]}"
    rc=0
  else
    _tv_py check "$f.log" "${args[@]}"
    rc=$?
  fi
  _tv_count "$rc" "$id"
  case "$id" in
    *-timer-*|*-alarm-*) _tv_clock_reset ;;
    # A volume case leaves the volume where the command put it (up to 70 %): back to the test volume.
    *-volume-*) _tv_volume "$TV_VOL" ;;
  esac
  return 0
}

# _tv_run_cases <suite>: every case of the suite (or --id).
_tv_run_cases() {
  local suite="$1" id ids n=0
  ids="$(_tv_py list "$TV_CASES" --suite "$suite" ${TV_ID:+--id "$TV_ID"} --audio "$TV_AUDIO")"
  if [ -z "$ids" ]; then
    warn "$(L "No cases for suite $suite" "Keine Fälle für Suite $suite")${TV_ID:+ (--id $TV_ID)}"
    TV_SKIP=$((TV_SKIP + 1))
    return 0
  fi
  for id in $ids; do n=$((n + 1)); done
  info "$(L "Cases" "Fälle"): $n ($suite, $TV_LANG)"
  for id in $ids; do _tv_case "$suite" "$id"; done
}

# ----------------------------------------------------------------- suites ----

_tv_suite_unit() {
  local voice="$ESL_ROOT/apps/voice"
  step "$(L "Unit tests (apps/voice, JVM)" "Unit-Tests (apps/voice, JVM)")"
  find_java || { err "$(L "JDK 17 not found" "JDK 17 nicht gefunden")"; _tv_count 1 unit; return 0; }
  find_android_sdk || { err "$(L "Android SDK not found" "Android SDK nicht gefunden")"; _tv_count 1 unit; return 0; }
  if is_dry; then
    trace env JAVA_HOME="$JAVA17_HOME" ANDROID_HOME="$ANDROID_SDK" ./gradlew --no-daemon -q testDebugUnitTest
    _tv_count 0 unit
    return 0
  fi
  if ( cd "$voice" && JAVA_HOME="$JAVA17_HOME" ANDROID_HOME="$ANDROID_SDK" PATH="$JAVA17_HOME/bin:$PATH" \
         ./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1536m -q testDebugUnitTest ); then
    ok "$(L "Unit tests passed" "Unit-Tests bestanden")"
    _tv_count 0 unit
  else
    err "$(L "Unit tests failed (report: apps/voice/app/build/reports/tests/)" "Unit-Tests fehlgeschlagen (Bericht: apps/voice/app/build/reports/tests/)")"
    _tv_count 1 unit
  fi
}

_tv_suite_heard() {
  step "$(L "HEARD: the cases as if heard after \"Alexa\"" "HEARD: die Fälle, als wären sie nach \"Alexa\" gehört")"
  _tv_run_cases heard
}

# _tv_audio_ready <wav|wav_wake>: rendered files present, pushed once, Vosk ready.
_tv_audio_ready() {
  local i
  if ! is_dry && ! ls "$TV_AUDIO"/*.wav >/dev/null 2>&1; then
    warn "$(L "No test audio in $(rel "$TV_AUDIO") - render it first: scripts/test/render-utterances.sh --lang $TV_LANG" \
              "Keine Test-Audios in $(rel "$TV_AUDIO") - zuerst erzeugen: scripts/test/render-utterances.sh --lang $TV_LANG")"
    return 1
  fi
  if [ "$TV_PUSHED" = 0 ]; then
    info "$(L "Copying the test audio to the Spot ..." "Kopiere die Test-Audios auf den Spot ...")"
    adb_sh mkdir -p "$TV_REMOTE_TEST" >/dev/null
    adbx push "$TV_AUDIO/." "$TV_REMOTE_TEST/" >/dev/null || { err "adb push"; return 1; }
    TV_PUSHED=1
  fi
  i=0
  while [ "$i" -lt 30 ]; do
    _tv_mark
    _tv_state_now "$TV_LOGS/vosk.log" || true
    if is_dry || [ "$(_tv_py state "$TV_LOGS/vosk.log" vosk)" = true ]; then return 0; fi
    i=$((i + 2))
  done
  warn "$(L "Vosk ($TV_LANG) is not ready on the Spot - ./install.sh voice pushes the speech model." \
            "Vosk ($TV_LANG) ist auf dem Spot nicht bereit - ./install.sh voice kopiert das Sprachmodell.")"
  return 1
}

_tv_suite_wav() {
  step "$(L "WAV: rendered speech through Vosk" "WAV: erzeugte Sprache durch Vosk")"
  if ! _tv_audio_ready; then TV_SKIP=$((TV_SKIP + 1)); return 0; fi
  _tv_run_cases wav
}

_tv_suite_wav_wake() {
  step "$(L "WAV + wake word: \"Alexa, ...\" instead of the microphone" "WAV + Wake-Word: \"Alexa, ...\" statt des Mikrofons")"
  if ! _tv_audio_ready; then TV_SKIP=$((TV_SKIP + 1)); return 0; fi
  _tv_run_cases wav_wake
}

_tv_suite_spotify() {
  step "$(L "Music and radio (media session)" "Musik und Radio (Media-Session)")"
  if ! is_dry && ! pkg_installed "$SPOTIFY_PKG" 0; then
    warn "$(L "Spotify is not installed - the music cases will fail, the radio cases still run." \
              "Spotify ist nicht installiert - die Musik-Fälle schlagen fehl, die Radio-Fälle laufen trotzdem.")"
  fi
  _tv_run_cases spotify
  _tv_key 127
}

_tv_suite_clock() {
  step "$(L "Timers and alarms (Spot Clock state)" "Timer und Wecker (Zustand der Spot Clock)")"
  _tv_run_cases clock
}

_tv_suite_prompts() {
  local spec rc f
  step "$(L "Spoken answers (SAY)" "Gesprochene Antworten (SAY)")"
  for spec in $TV_PROMPTS; do
    f="$TV_LOGS/prompts-$(printf '%s' "$spec" | tr -c 'A-Za-z0-9_-' '_').log"
    _tv_mark
    _tv_bcast SAY --es utter "$spec"
    _tv_poll 20 "$f" said --utter "$spec"
    rc=$?
    if [ "$rc" = 0 ]; then
      printf '%s\n' "PASS say $spec"
    else
      printf '%s\n' "FAIL say $spec  ($(L "no speak_done" "kein speak_done"))"
    fi
    _tv_count "$rc" "say:$spec"
  done
}

# ------------------------------------------------------------------- main ----

_tv_main() {
  local s rc=0
  _tv_args "$@"
  TV_LOGS="$STATE_DIR/test-logs/$(date '+%Y%m%d-%H%M%S')-$TV_LANG"
  mkdir -p "$TV_LOGS" || die "mkdir $(rel "$TV_LOGS")"     # local logs, also in --dry-run
  if _tv_has unit; then _tv_suite_unit; fi
  if _tv_device_suites; then
    step "$(L "Spot Voice tests on the Spot" "Spot-Voice-Tests auf dem Spot")"
    msg "Suites:$TV_SUITES · language $TV_LANG · cases $(rel "$TV_CASES")" \
        "Suiten:$TV_SUITES · Sprache $TV_LANG · Fälle $(rel "$TV_CASES")"
    if [ "$TV_LOUD" = 1 ]; then
      hint "$(L "The Spot will play music and speech at 40 % volume (--loud), change the volume and set timers and alarms. Everything is restored at the end." \
                "Der Spot spielt Musik und Sprache mit 40 % Lautstärke (--loud), ändert die Lautstärke und stellt Timer und Wecker. Am Ende wird alles wiederhergestellt.")"
    else
      hint "$(L "The Spot will play music and speech quietly (volume 1; louder: --loud), change the volume and set timers and alarms. Everything is restored at the end." \
                "Der Spot spielt Musik und Sprache leise (Lautstärke 1; lauter: --loud), ändert die Lautstärke und stellt Timer und Wecker. Am Ende wird alles wiederhergestellt.")"
    fi
    # --yes is the explicit "yes" here (ask_yes_no would take the default N).
    if [ "$ASSUME_YES" = 1 ]; then
      info "$(L "--yes: running the tests on the Spot" "--yes: die Tests laufen auf dem Spot")"
    elif ! ask_yes_no "$(L "Run the tests on the Spot now?" "Tests jetzt auf dem Spot ausführen?")" N; then
      msg "Stopped - nothing was changed on the Spot." "Abgebrochen - auf dem Spot wurde nichts verändert."
      exit 0
    fi
    _tv_preflight
    _tv_setup
    for s in $TV_SUITES; do
      case "$s" in
        heard) _tv_suite_heard ;;
        wav) _tv_suite_wav ;;
        wav_wake) _tv_suite_wav_wake ;;
        spotify) _tv_suite_spotify ;;
        clock) _tv_suite_clock ;;
        prompts) _tv_suite_prompts ;;
      esac
    done
  fi
  step "$(L "Result" "Ergebnis")"
  if [ "$TV_FAIL" = 0 ]; then
    ok "$(L "passed" "bestanden"): $TV_PASS · $(L "failed" "fehlgeschlagen"): 0 · $(L "skipped suites" "übersprungene Suiten"): $TV_SKIP"
  else
    err "$(L "passed" "bestanden"): $TV_PASS · $(L "failed" "fehlgeschlagen"): $TV_FAIL · $(L "skipped suites" "übersprungene Suiten"): $TV_SKIP"
    hint "$(L "Failed" "Fehlgeschlagen"):$TV_FAILED"
    rc=1
  fi
  hint "$(L "Logs" "Logs"): $(rel "$TV_LOGS")/"
  exit "$rc"
}

_tv_main "$@"
