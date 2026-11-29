#!/usr/bin/env bash
# verify.sh - checks the committed voice prompts (apps/voice/app/src/main/assets/prompts):
# index.tsv vs. the .opus files (sha256, missing, extra), lint (wake words, digits), sizes,
# keys and texts vs. phrases.py, PROMPTS.lock. Read-only. Exit code 1 if anything is wrong.
# bash 3.2 compatible (macOS).
set -eu

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
ROOT="$(cd "$HERE/../.." && pwd -P)"
PROMPTS="${PROMPTS_DIR:-$ROOT/apps/voice/app/src/main/assets/prompts}"
LOCK="$HERE/PROMPTS.lock"
MAX_CLIP_KB=64
MAX_LANG_KB=6144
BANNED='alexa|alex|jarvis|claude|chatgpt|alles klar'

case "${LC_ALL:-${LC_MESSAGES:-${LANG:-}}}" in de*|DE*) UI_LANG="${UI_LANG:-de}" ;; *) UI_LANG="${UI_LANG:-en}" ;; esac
L() { if [ "$UI_LANG" = de ]; then printf '%s' "$2"; else printf '%s' "$1"; fi; }

FAILS=0
ok() { printf '[ok] %s\n' "$*"; }
fail() { printf '[xx] %s\n' "$*" >&2; FAILS=$((FAILS + 1)); }

TMP="$(mktemp -d "${TMPDIR:-/tmp}/voice-prompts.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT

sha256_list() {  # prints "<sha>  <file>" for the .opus files in $1, sorted
  if command -v shasum >/dev/null 2>&1; then
    (cd "$1" && shasum -a 256 -- *.opus) | sort -k2
  else
    (cd "$1" && sha256sum -- *.opus) | sort -k2
  fi
}

HAVE_PY=0
if command -v python3 >/dev/null 2>&1 && python3 "$HERE/phrases.py" --out "$TMP" >"$TMP/phrases.log" 2>&1; then
  HAVE_PY=1
  ok "$(L "phrases.py: lint clean ($(tr '\n' ' ' <"$TMP/phrases.log"))" "phrases.py: Lint sauber ($(tr '\n' ' ' <"$TMP/phrases.log"))")"
elif command -v python3 >/dev/null 2>&1; then
  fail "$(L "phrases.py reports problems:" "phrases.py meldet Probleme:") $(head -5 "$TMP/phrases.log" | tr '\n' ' ')"
else
  printf '[!!] %s\n' "$(L "python3 missing: keys are not compared with phrases.py" "python3 fehlt: Schlüssel werden nicht mit phrases.py verglichen")"
fi

for lang in de en; do
  dir="$PROMPTS/$lang"
  index="$dir/index.tsv"
  if [ ! -f "$index" ]; then
    fail "$lang: $(L "index.tsv missing" "index.tsv fehlt") ($index)"
    continue
  fi
  grep -v '^#' "$index" >"$TMP/$lang.idx" || true
  n="$(wc -l <"$TMP/$lang.idx" | tr -d ' ')"

  # index vs. files: same names, same sha256
  awk -F'\t' 'NF >= 3 { print $3 "  " $1 ".opus" }' "$TMP/$lang.idx" | sort -k2 >"$TMP/$lang.want"
  sha256_list "$dir" >"$TMP/$lang.have"
  if diff "$TMP/$lang.want" "$TMP/$lang.have" >"$TMP/$lang.diff"; then
    ok "$lang: $(L "$n clips, index and files match (sha256)" "$n Clips, Index und Dateien passen (sha256)")"
  else
    fail "$lang: $(L "index and files differ (< index, > files):" "Index und Dateien weichen ab (< Index, > Dateien):")"
    grep '^[<>]' "$TMP/$lang.diff" | head -10 >&2
  fi

  # lint of the spoken texts
  if cut -f4 "$TMP/$lang.idx" | grep -Ein "$BANNED" >"$TMP/$lang.lint"; then
    fail "$lang: $(L "texts with a wake word (line: text):" "Texte mit einem Weckwort (Zeile: Text):") $(head -3 "$TMP/$lang.lint" | tr '\n' ' ')"
  elif cut -f4 "$TMP/$lang.idx" | grep -q '[0-9]'; then
    fail "$lang: $(L "texts with digits (write numbers as words)" "Texte mit Ziffern (Zahlen als Wörter schreiben)")"
  else
    ok "$lang: $(L "texts lint clean" "Texte sauber")"
  fi

  # sizes
  big="$(find "$dir" -name '*.opus' -size +"${MAX_CLIP_KB}"k | head -3)"
  kb="$(cat "$dir"/*.opus | wc -c | awk '{ printf "%d", $1 / 1024 }')"
  if [ -n "$big" ]; then
    fail "$lang: $(L "clips over $MAX_CLIP_KB KB:" "Clips über $MAX_CLIP_KB KB:") $big"
  elif [ "$kb" -gt "$MAX_LANG_KB" ]; then
    fail "$lang: $kb KB $(L "in total, limit" "insgesamt, Grenze") $MAX_LANG_KB KB"
  else
    ok "$lang: $kb KB $(L "in total" "insgesamt")"
  fi

  # keys and texts vs. phrases.py
  if [ "$HAVE_PY" = 1 ]; then
    sort "$TMP/phrases.$lang.tsv" >"$TMP/$lang.phr"
    cut -f1,4 "$TMP/$lang.idx" | sort >"$TMP/$lang.got"
    if diff "$TMP/$lang.phr" "$TMP/$lang.got" >"$TMP/$lang.pdiff"; then
      ok "$lang: $(L "keys and texts match phrases.py" "Schlüssel und Texte passen zu phrases.py")"
    else
      fail "$lang: $(L "not rendered yet (< phrases.py, > index); run render.py:" "noch nicht gerendert (< phrases.py, > Index); render.py ausführen:")"
      grep '^[<>]' "$TMP/$lang.pdiff" | head -10 >&2
    fi
  fi
done

# PROMPTS.lock: one entry per language, allowed licence, current phrase list
if [ ! -f "$LOCK" ]; then
  fail "$(L "PROMPTS.lock missing" "PROMPTS.lock fehlt")"
elif [ "$HAVE_PY" = 1 ]; then
  if python3 - "$LOCK" "$TMP" <<'EOF'
import hashlib, json, os, sys
lock = json.load(open(sys.argv[1], encoding="utf-8"))
allowed = ("CC0-1.0", "PD", "CC-BY-4.0", "CC-BY-3.0", "MIT")
bad = []
for lang in ("de", "en"):
    e = lock.get(lang)
    if not e:
        bad.append("%s: no entry" % lang)
        continue
    if e.get("license") not in allowed:
        bad.append("%s: licence %s" % (lang, e.get("license")))
    with open(os.path.join(sys.argv[2], "phrases.%s.tsv" % lang), "rb") as f:
        if hashlib.sha256(f.read()).hexdigest() != e.get("phrases_sha256"):
            bad.append("%s: phrase list changed since the render" % lang)
    print("%s: %s %s (%s), %s clips" % (lang, e.get("backend"), e.get("voice"), e.get("license"), e.get("clips")))
if bad:
    print("; ".join(bad), file=sys.stderr)
    sys.exit(1)
EOF
  then
    ok "PROMPTS.lock"
  else
    fail "$(L "PROMPTS.lock does not match the prompts" "PROMPTS.lock passt nicht zu den Prompts")"
  fi
fi

if [ "$FAILS" -gt 0 ]; then
  printf '%s\n' "$(L "$FAILS problem(s)." "$FAILS Problem(e).")" >&2
  exit 1
fi
printf '%s\n' "$(L "Voice prompts OK." "Sprach-Prompts OK.")"
