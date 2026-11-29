#!/usr/bin/env bash
# render-utterances.sh - speaks the test phrases of scripts/test/cases.<lang>.tsv into 16 kHz mono
# 16-bit WAV files for scripts/test-voice.sh (suites wav and wav_wake):
#   .state/test-audio/<lang>/<id>.wav        the command alone
#   .state/test-audio/<lang>/<id>.wake.wav   "Alexa", a short pause, the command
# Voices: macOS `say` (Anna for de, Samantha for en; default) or Piper (--engine piper: the venv
# ~/Spot/piper/.venv, voice ~/Spot/piper/voices/de_DE-kerstin-medium.onnx / en_US-joe-medium.onnx,
# or --piper-voice <file.onnx>). Converted with afconvert (macOS), else ffmpeg or sox.
# Runs on this computer only; nothing is sent to the Spot.
#
# Usage: scripts/test/render-utterances.sh [--lang de|en] [--engine say|piper] [--piper-voice FILE]
#                                          [--id <case id>] [--force]
if [ -z "${BASH_VERSION:-}" ]; then
  echo "Please run it with bash: bash scripts/test/render-utterances.sh" >&2
  exit 1
fi
set -u
set -o pipefail

RU_HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source-path=SCRIPTDIR source=../lib.sh
. "$RU_HERE/../lib.sh"
UI_LANG="$(lang_from_env)"

RU_LANG=""
RU_ENGINE=say
RU_ID=""
RU_FORCE=0
RU_PIPER="${PIPER_HOME:-$HOME/Spot/piper}"
RU_PIPER_VOICE=""
RU_WAKE_WORD="Alexa"
RU_TMP=""

_ru_usage() { sed -n '2,13p' "${BASH_SOURCE[0]}"; }

_ru_args() {
  while [ $# -gt 0 ]; do
    case "$1" in
      --lang) RU_LANG="${2:-}"; shift ;;
      --lang=*) RU_LANG="${1#*=}" ;;
      --engine) RU_ENGINE="${2:-}"; shift ;;
      --engine=*) RU_ENGINE="${1#*=}" ;;
      --piper-voice) RU_PIPER_VOICE="${2:-}"; shift ;;
      --piper-voice=*) RU_PIPER_VOICE="${1#*=}" ;;
      --id) RU_ID="${2:-}"; shift ;;
      --id=*) RU_ID="${1#*=}" ;;
      --force|-f) RU_FORCE=1 ;;
      -h|--help) _ru_usage; exit 0 ;;
      *) err "$(L "Unknown option" "Unbekannte Option"): $1"; _ru_usage; exit 2 ;;
    esac
    shift
  done
  config_load
  [ -n "$RU_LANG" ] || RU_LANG="${CFG_LANG:-de}"
  case "$RU_LANG" in de|en) ;; *) die "--lang de|en" ;; esac
  case "$RU_ENGINE" in say|piper) ;; *) die "--engine say|piper" ;; esac
}

# _ru_to_wav <in> <out>: 16 kHz mono 16-bit PCM WAV.
_ru_to_wav() {
  if have afconvert; then
    afconvert -f WAVE -d LEI16@16000 -c 1 "$1" "$2" >/dev/null 2>&1
  elif have ffmpeg; then
    ffmpeg -y -loglevel error -i "$1" -ac 1 -ar 16000 -sample_fmt s16 "$2"
  elif have sox; then
    sox "$1" -r 16000 -c 1 -b 16 "$2"
  else
    err "$(L "Need afconvert (macOS), ffmpeg or sox to convert audio." "Zum Umwandeln wird afconvert (macOS), ffmpeg oder sox gebraucht.")"
    return 1
  fi
}

# _ru_say <text> <out.wav> [wake]: one phrase with macOS say.
_ru_say() {
  local voice=Anna text="$1"
  [ "$RU_LANG" = en ] && voice=Samantha
  # [[slnc 450]]: a pause after the wake word, as people make it.
  [ "${3:-}" = wake ] && text="$RU_WAKE_WORD [[slnc 450]] $text"
  say -v "$voice" -o "$RU_TMP/say.aiff" "$text" || return 1
  _ru_to_wav "$RU_TMP/say.aiff" "$2"
}

# _ru_piper <text> <out.wav> [wake]: one phrase with Piper.
_ru_piper() {
  local text="$1"
  [ "${3:-}" = wake ] && text="$RU_WAKE_WORD. $text"
  printf '%s\n' "$text" | "$RU_PIPER/.venv/bin/piper" -m "$RU_PIPER_VOICE" -f "$RU_TMP/piper.wav" \
    --sentence-silence 0.45 >/dev/null 2>&1 || return 1
  _ru_to_wav "$RU_TMP/piper.wav" "$2"
}

_ru_check_tools() {
  if [ "$RU_ENGINE" = say ]; then
    have say || die "$(L "macOS say not found - use --engine piper" "macOS-say nicht gefunden - --engine piper nehmen")"
    return 0
  fi
  [ -x "$RU_PIPER/.venv/bin/piper" ] || die "$(L "Piper not found in $RU_PIPER/.venv (set PIPER_HOME)" "Piper nicht gefunden in $RU_PIPER/.venv (PIPER_HOME setzen)")"
  if [ -z "$RU_PIPER_VOICE" ]; then
    if [ "$RU_LANG" = de ]; then RU_PIPER_VOICE="$RU_PIPER/voices/de_DE-kerstin-medium.onnx"
    else RU_PIPER_VOICE="$RU_PIPER/voices/en_US-joe-medium.onnx"; fi
  fi
  [ -f "$RU_PIPER_VOICE" ] || die "$(L "Piper voice missing" "Piper-Stimme fehlt"): $RU_PIPER_VOICE"
}

_ru_main() {
  local cases out dir id text n=0 skipped=0 failed=0 tab
  _ru_args "$@"
  _ru_check_tools
  have python3 || die "$(L "python3 not found" "python3 nicht gefunden")"
  cases="$RU_HERE/cases.$RU_LANG.tsv"
  dir="$STATE_DIR/test-audio/$RU_LANG"
  mkdir -p "$dir" || die "mkdir $(rel "$dir")"
  RU_TMP="$(mktemp -d "${TMPDIR:-/tmp}/esl-render.XXXXXX")" || die "mktemp"
  trap 'rm -rf "$RU_TMP"' EXIT
  step "$(L "Rendering the test phrases" "Erzeuge die Test-Sätze") ($RU_LANG, $RU_ENGINE) -> $(rel "$dir")/"
  tab="$(printf '\t')"
  out="$(python3 -I "$RU_HERE/assert.py" texts "$cases")" || die "$(rel "$cases"): $(L "invalid" "ungültig")"
  while IFS="$tab" read -r id text; do
    [ -n "$id" ] || continue
    if [ -n "$RU_ID" ] && [ "$id" != "$RU_ID" ]; then continue; fi
    if [ "$RU_FORCE" = 0 ] && [ -f "$dir/$id.wav" ] && [ -f "$dir/$id.wake.wav" ]; then
      skipped=$((skipped + 1))
      continue
    fi
    if "_ru_$RU_ENGINE" "$text" "$dir/$id.wav" && "_ru_$RU_ENGINE" "$text" "$dir/$id.wake.wav" wake; then
      n=$((n + 1))
    else
      warn "$(L "Could not render" "Nicht erzeugt"): $id '$text'"
      rm -f "$dir/$id.wav" "$dir/$id.wake.wav"
      failed=$((failed + 1))
    fi
  done <<EOF
$out
EOF
  printf '%s\n' "$RU_ENGINE" > "$dir/ENGINE"
  ok "$(L "$n rendered, $skipped already there (--force renders again), $failed failed" \
          "$n erzeugt, $skipped schon vorhanden (--force erzeugt neu), $failed fehlgeschlagen")"
  hint "$(L "Next: scripts/test-voice.sh wav wav_wake --lang $RU_LANG" "Weiter: scripts/test-voice.sh wav wav_wake --lang $RU_LANG")"
  [ "$failed" = 0 ]
}

_ru_main "$@"
