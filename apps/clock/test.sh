#!/usr/bin/env bash
# test.sh - host self-test of the clock's pure Java logic (AlarmMath): javac + run, no device.
# Needs a JDK 11+ (java.time); uses JAVA_HOME if set. Works with macOS's bash 3.2.
set -euo pipefail
cd "$(dirname "$0")"

JAVAC=javac
JAVA=java
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAVA="$JAVA_HOME/bin/java"
fi
command -v "$JAVAC" >/dev/null 2>&1 || { echo "test.sh: error: javac not found (set JAVA_HOME)" >&2; exit 1; }

OUT=build/test-classes
rm -rf "$OUT"
mkdir -p "$OUT"
"$JAVAC" -encoding UTF-8 -d "$OUT" \
  src/ai/pocket/spotclock/AlarmMath.java test/ai/pocket/spotclock/AlarmMathTest.java \
  src/ai/pocket/spotclock/OverlayText.java src/ai/pocket/spotclock/UiText.java \
  src/ai/pocket/spotclock/RoundLayout.java test/ai/pocket/spotclock/UiLogicTest.java
"$JAVA" -Dfile.encoding=UTF-8 -cp "$OUT" ai.pocket.spotclock.AlarmMathTest
"$JAVA" -Dfile.encoding=UTF-8 -cp "$OUT" ai.pocket.spotclock.UiLogicTest
