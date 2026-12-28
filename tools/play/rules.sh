#!/bin/bash
# rules.sh: the four laws, checked in a real server without a screen
. "$(dirname "$0")/lib.sh"
timeout 300 ./gradlew --offline --console=plain runGameTestServer "$@" > "$OUT/rules.log" 2>&1
grep -E 'error:|failed!|BUILD|required tests' "$OUT/rules.log" | cut -c1-240 | sort -u -k2 | head -60
grep -q "BUILD SUCCESSFUL" "$OUT/rules.log"
