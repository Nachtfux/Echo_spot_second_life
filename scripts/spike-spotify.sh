#!/usr/bin/env bash
# spike-spotify.sh - measures how reliably and how fast Spotify starts a search on the Spot,
# per start strategy and per Spotify state, and suggests the strategy order for Spot Voice.
#
# Strategies (see apps/voice/.../media/SpotifyPlayer.kt):
#   S2   cold start: kill Spotify's background process, MEDIA_PLAY_FROM_SEARCH, nudge play
#   S4   MusicBrainz artist -> VIEW spotify:artist:<id>:play, nudge play
#   S1   the clock's media controller (needs the new Spot Clock: content provider "media")
#   S3   Spotify search + accessibility tap (needs the new Spot Voice: SET_MEDIA hook)
#   app  the whole chain of Spot Voice as configured (needs the new Spot Voice)
# S2 and S4 run from this computer over adb; S3 and app go through Spot Voice's SET_MEDIA hook.
# Spotify states: cold (not running), idle (running, paused for a while), playing (was playing
# until just before the request, like after "Alexa" paused it).
# Success = Spotify's media session in state PLAYING with new metadata (dumpsys media_session).
#
# Usage: scripts/spike-spotify.sh [--device <serial|ip:port>] [--strategies "S2 S4 S1 S3 app"]
#          [--states "cold idle playing"] [--runs 2] [--queries "A;B;C"] [--timeout 20] [--lang de|en]
# Needs adb, python3, curl and a Spot with Spotify logged in. Sends only the artist names to
# MusicBrainz (S4). Plays music on the Spot.

# shellcheck source-path=SCRIPTDIR source=lib.sh
[ -n "${ESL_LIB_LOADED:-}" ] || . "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
set -u

SPOTIFY="com.spotify.music"
MB_UA="SpotVoice/1.1 ( https://github.com/Nachtfux/Echo_spot_second_life )"
SP_STRATEGIES=""
SP_STATES="cold idle playing"
SP_RUNS=2
SP_QUERIES="Coldplay;Die Toten Hosen;Kings of Leon;Helene Fischer;Daft Punk"
SP_TIMEOUT=20
SP_RESULTS=""
SP_HAVE_CLOCK=0
SP_HAVE_VOICE=0
SP_OLD_ORDER=""
SP_IDS=""          # "query|id" lines (MusicBrainz cache)

_sp_usage() { sed -n '2,20p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; }

now_s() { python3 -c 'import time; print("%.2f" % time.time())'; }

sp_sh() { adb_q "" shell "$@"; }

# Spotify's session from dumpsys media_session: "<state>|<description>" (state "" = no session).
sp_session() {
  sp_sh dumpsys media_session | awk -v pkg="$SPOTIFY" '
    /package=/ { inpkg = (index($0, "package=" pkg) > 0) }
    inpkg && /state=PlaybackState/ && st == "" { s = $0; sub(/.*state=PlaybackState \{state=/, "", s); sub(/[^0-9].*/, "", s); st = s }
    inpkg && /metadata:/ && md == "" { m = $0; sub(/.*description=/, "", m); md = m }
    END { printf "%s|%s\n", st, md }'
}

sp_state() { local s; s="$(sp_session)"; printf '%s' "${s%%|*}"; }
sp_desc() { local s; s="$(sp_session)"; printf '%s' "${s#*|}"; }

sp_key() { adbx shell input keyevent "$1" >/dev/null 2>&1; }

# play | pause to the active media session (Android 11: cmd media_session dispatch, which
# prints nothing on success); media key events as the fallback.
sp_dispatch() {
  local outp
  outp="$(sp_sh cmd media_session dispatch "$1")"
  [ -z "$outp" ] && return 0
  if [ "$1" = play ]; then sp_key 126; else sp_key 127; fi
}

sp_home() { sp_key 3; }

# Spotify artist id via MusicBrainz (1 request per second, cached for this run).
sp_artist_id() {
  local q="$1" line mbid id
  line="$(printf '%s\n' "$SP_IDS" | grep -F -- "$q|" | head -n 1)"
  if [ -n "$line" ]; then printf '%s' "${line#*|}"; return 0; fi
  sleep 1
  mbid="$(curl -fsS -m 8 -A "$MB_UA" -G "https://musicbrainz.org/ws/2/artist" \
            --data-urlencode "query=artist:\"$q\"" --data-urlencode "fmt=json" --data-urlencode "limit=1" 2>/dev/null |
          python3 -I -c 'import json,sys
a=json.load(sys.stdin).get("artists") or []
print(a[0]["id"] if a and a[0].get("score",0) >= 90 else "")' 2>/dev/null)"
  id=""
  if [ -n "$mbid" ]; then
    sleep 1
    id="$(curl -fsS -m 8 -A "$MB_UA" "https://musicbrainz.org/ws/2/artist/$mbid?inc=url-rels&fmt=json" 2>/dev/null |
          grep -o 'open\.spotify\.com/artist/[A-Za-z0-9]\{22\}' | head -n 1 | sed 's#.*/##')"
  fi
  SP_IDS="$SP_IDS
$q|$id"
  printf '%s' "$id"
}

# Brings Spotify into a state before a run: cold | idle | playing.
sp_prepare() {
  case "$1" in
    cold)
      sp_sh am force-stop "$SPOTIFY" >/dev/null
      sleep 2 ;;
    idle)
      if [ -z "$(sp_state)" ]; then
        sp_sh monkey -p "$SPOTIFY" -c android.intent.category.LAUNCHER 1 >/dev/null
        sleep 8
      fi
      sp_dispatch pause
      sp_home
      sleep 5 ;;
    playing)
      if [ "$(sp_state)" != 3 ]; then
        [ -n "$(sp_state)" ] || { sp_sh monkey -p "$SPOTIFY" -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 8; }
        sp_dispatch play
        sleep 4
      fi
      sp_home
      [ "$(sp_state)" = 3 ] || warn "$(L "Spotify does not play (empty queue?) - 'playing' acts like 'idle'" \
                                          "Spotify spielt nicht (leere Warteschlange?) - 'playing' wirkt wie 'idle'")"
      # Like the capture after "Alexa": pause right before the request.
      sp_dispatch pause
      sleep 1 ;;
  esac
}

# Starts strategy $1 for query $2 (artist search).
sp_start() {
  local s="$1" q="$2" id
  case "$s" in
    S2)
      [ "$(sp_state)" = 3 ] || sp_sh am kill "$SPOTIFY" >/dev/null
      sleep 0.4
      sp_sh am start -a android.media.action.MEDIA_PLAY_FROM_SEARCH -p "$SPOTIFY" -f 0x10018000 \
        --es query "$(shq "$q")" --es android.intent.extra.focus vnd.android.cursor.item/artist \
        --es android.intent.extra.artist "$(shq "$q")" >/dev/null ;;
    S4)
      id="$(sp_artist_id "$q")"
      [ -n "$id" ] || return 1
      sp_sh am start -a android.intent.action.VIEW -d "spotify:artist:$id:play" -p "$SPOTIFY" -f 0x10000000 >/dev/null ;;
    S1)
      sp_sh content call --uri content://ai.pocket.spotclock.api --method media --arg PLAY_SEARCH \
        --extra "query:s:$(shq "$q")" --extra focus:s:vnd.android.cursor.item/artist --extra "pkg:s:$SPOTIFY" >/dev/null ;;
    S3|app)
      if [ "$s" = S3 ]; then sp_media --es spotify_strategies S3 --ez spotify_a11y true; fi
      sp_media --es play "$(shq "$q")" --es kind artist ;;
  esac
  return 0
}

sp_media() { sp_sh am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude "$@" >/dev/null; }

# One measurement: prints seconds to PLAYING with new metadata, or FAIL.
sp_measure() {
  local s="$1" q="$2" before t0 now ses st desc nudged=0 external=0
  before="$(sp_desc)"
  case "$s" in S2|S4) external=1 ;; esac
  t0="$(now_s)"
  sp_start "$s" "$q" || { printf 'FAIL'; return 0; }
  while :; do
    now="$(now_s)"
    if python3 -c "import sys; sys.exit(0 if $now - $t0 > $SP_TIMEOUT else 1)"; then printf 'FAIL'; return 0; fi
    ses="$(sp_session)"
    st="${ses%%|*}"
    desc="${ses#*|}"
    if [ "$st" = 3 ] && [ "$desc" != "$before" ]; then
      python3 -c "print('%.1f' % ($now - $t0))"
      return 0
    fi
    # Loaded but waiting (paused/stopped with new metadata): nudge once, like Spot Voice does.
    if [ "$external" = 1 ] && [ "$nudged" = 0 ] && { [ "$st" = 2 ] || [ "$st" = 1 ]; } && [ "$desc" != "$before" ]; then
      sp_dispatch play
      nudged=1
    fi
    sleep 0.5
  done
}

sp_detect() {
  if sp_sh dumpsys package ai.pocket.spotclock | grep -q "ai.pocket.spotclock.api"; then SP_HAVE_CLOCK=1; fi
  adbx logcat -c >/dev/null 2>&1
  sp_media
  sleep 2
  SP_OLD_ORDER="$(adb_q "" logcat -d -s HeyClaude | grep -o 'spotify_strategies=[A-Z0-9,]*' | tail -n 1 | sed 's/.*=//')"
  if [ -n "$SP_OLD_ORDER" ]; then SP_HAVE_VOICE=1; fi
  if [ -z "$SP_STRATEGIES" ]; then
    SP_STRATEGIES="S2 S4"
    if [ "$SP_HAVE_CLOCK" = 1 ]; then SP_STRATEGIES="$SP_STRATEGIES S1"; fi
    if [ "$SP_HAVE_VOICE" = 1 ]; then SP_STRATEGIES="$SP_STRATEGIES S3 app"; fi
  fi
}

sp_summary() {
  local s
  step "$(L "Results (seconds to PLAYING)" "Ergebnisse (Sekunden bis PLAYING)")"
  printf '%-5s %-8s %7s %8s %7s\n' "$(L strategy Strategie)" "$(L state Zustand)" "ok" "median" "max"
  printf '%s\n' "$SP_RESULTS" | LC_ALL=C awk -F'|' 'NF == 4 { print $1 "|" $2 "|" $4 }' | LC_ALL=C sort |
    LC_ALL=C awk -F'|' '
      function flush() { if (key == "") return; n = 0; for (i = 1; i <= cnt; i++) if (v[i] != "FAIL") ok[++n] = v[i] + 0
        for (i = 2; i <= n; i++) { x = ok[i]; j = i - 1; while (j > 0 && ok[j] > x) { ok[j+1] = ok[j]; j-- } ok[j+1] = x }
        med = n ? (n % 2 ? ok[(n+1)/2] : (ok[n/2] + ok[n/2+1]) / 2) : -1
        split(key, k, SUBSEP)
        printf "%-5s %-8s %3d/%-3d %8s %7s\n", k[1], k[2], n, cnt, (n ? sprintf("%.1f", med) : "-"), (n ? sprintf("%.1f", ok[n]) : "-")
        cnt = 0 }
      { cur = $1 SUBSEP $2; if (cur != key) { flush(); key = cur } v[++cnt] = $3 }
      END { flush() }'
  s="$(printf '%s\n' "$SP_RESULTS" | LC_ALL=C awk -F'|' 'NF == 4 && $1 != "app" {
        t[$1]++; if ($4 != "FAIL") { ok[$1]++; sum[$1] += $4 } }
      END { for (k in t) printf "%s %.3f %.2f\n", k, ok[k] / t[k], (ok[k] ? sum[k] / ok[k] : 99) }' |
      LC_ALL=C sort -k2,2nr -k3,3n | LC_ALL=C awk '{ printf "%s%s", (NR > 1 ? "," : ""), $1 }')"
  [ -n "$s" ] || return 0
  printf '\n'
  ok "$(L "Suggested order (most reliable first, then fastest)" "Vorgeschlagene Reihenfolge (zuverlässigste zuerst, dann schnellste)"): $s"
  hint "adb shell am broadcast -a ai.pocket.heyclaude.SET_MEDIA -p ai.pocket.heyclaude --es spotify_strategies \"$s\""
}

_sp_main() {
  local a s st q r v out
  UI_LANG="$(lang_from_env)"
  config_load
  ADB_TARGET="${CFG_DEVICE:-}"
  [ -n "${CFG_LANG:-}" ] && UI_LANG="$CFG_LANG"
  while [ $# -gt 0 ]; do
    a="$1"
    case "$a" in
      --device) ADB_TARGET="${2:-}"; shift ;;
      --strategies) SP_STRATEGIES="${2:-}"; shift ;;
      --states) SP_STATES="${2:-}"; shift ;;
      --runs) SP_RUNS="${2:-2}"; shift ;;
      --queries) SP_QUERIES="${2:-}"; shift ;;
      --timeout) SP_TIMEOUT="${2:-20}"; shift ;;
      --lang) UI_LANG="${2:-en}"; shift ;;
      -h|--help) _sp_usage; exit 0 ;;
      *) echo "Unknown option: $a" >&2; exit 2 ;;
    esac
    shift
  done
  case "$UI_LANG" in de|en) ;; *) UI_LANG=en ;; esac
  case "$SP_RUNS$SP_TIMEOUT" in *[!0-9]*) die "--runs / --timeout: $(L "numbers only" "nur Zahlen")" ;; esac
  need_adb || exit 1
  have python3 || die "python3 $(L "missing" "fehlt")"
  have curl || die "curl $(L "missing" "fehlt")"
  if is_network_target "$ADB_TARGET"; then run_with_timeout 15 adb connect "$ADB_TARGET" >/dev/null 2>&1; fi
  [ "$(adb_state)" = device ] || die "$(L "No Spot connected (adb)." "Kein Spot verbunden (adb).")"
  sp_sh pm path "$SPOTIFY" | grep -q package: || die "$(L "Spotify is not installed on the Spot." "Spotify ist auf dem Spot nicht installiert.")"

  sp_detect
  step "Spotify spike"
  info "$(L "Strategies" "Strategien"): $SP_STRATEGIES  ·  $(L "states" "Zustände"): $SP_STATES  ·  $(L "runs" "Durchläufe"): $SP_RUNS"
  [ "$SP_HAVE_CLOCK" = 1 ] || hint "$(L "S1 skipped: the new Spot Clock (content provider) is not installed." \
                                       "S1 entfällt: die neue Spot Clock (Content Provider) ist nicht installiert.")"
  [ "$SP_HAVE_VOICE" = 1 ] || hint "$(L "S3/app skipped: the new Spot Voice (SET_MEDIA) is not installed or not running." \
                                       "S3/app entfallen: die neue Spot Voice (SET_MEDIA) ist nicht installiert oder läuft nicht.")"

  for s in $SP_STRATEGIES; do
    case "$s" in
      S1) [ "$SP_HAVE_CLOCK" = 1 ] || continue ;;
      S3|app) [ "$SP_HAVE_VOICE" = 1 ] || continue
              if [ "$s" = app ] && [ -n "$SP_OLD_ORDER" ]; then sp_media --es spotify_strategies "$SP_OLD_ORDER"; fi ;;
      S2|S4) ;;
      *) warn "$(L "unknown strategy" "unbekannte Strategie"): $s"; continue ;;
    esac
    for st in $SP_STATES; do
      for r in $(seq 1 "$SP_RUNS"); do
        out="$(printf '%s' "$SP_QUERIES" | tr ';' '\n')"
        while IFS= read -r q; do
          [ -n "$q" ] || continue
          sp_prepare "$st"
          v="$(sp_measure "$s" "$q")"
          SP_RESULTS="$SP_RESULTS
$s|$st|$r|$v"
          printf '  %-4s %-8s #%s %-22s %s\n' "$s" "$st" "$r" "$q" "$v"
          sp_dispatch pause
          sp_home
          sleep 2
        done <<EOF
$out
EOF
      done
    done
  done
  if [ "$SP_HAVE_VOICE" = 1 ] && [ -n "$SP_OLD_ORDER" ]; then sp_media --es spotify_strategies "$SP_OLD_ORDER"; fi
  sp_summary
}

if [ "${BASH_SOURCE[0]}" = "$0" ]; then _sp_main "$@"; fi
