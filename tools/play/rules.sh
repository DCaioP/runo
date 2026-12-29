#!/bin/bash
# rules.sh: the four laws, checked in a real server without a screen. T seconds it may take (600)
. "$(dirname "$0")/lib.sh"
R=run-gametest; for a in "$@"; do case $a in -Ptests=*) R=$R${a#-Ptests=};; esac; done
timed "$R" ${T:-600} runGameTestServer "$@" > "$OUT/rules.log" 2>&1
grep -E 'error:|failed!|BUILD|required tests|BAD|LoadingFailed' "$OUT/rules.log" | cut -c1-240 | sort -u -k2 | head -60
grep -qE "All [0-9]+ required tests passed" "$OUT/rules.log" || { echo "BAD: the tests did not all pass, or none was run (a server that does not open still says BUILD SUCCESSFUL)"; exit 1; }
