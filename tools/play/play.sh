#!/bin/bash
# play.sh scenes [scenes ...]: the robot plays, one game for each argument, at the same time, and only what went wrong is told.
#   tools/play/play.sh help                      one scene
#   tools/play/play.sh lessons_a lessons_b,lean  two games; scenes of one game are separated by commas
# T seconds each may take (200), and then it is closed, even if it hangs   N lines to show (60)   EXTRA more arguments for Gradle
# WINDOW=1920x1080 opens the game that big (1600x900). The game never lets the scale leave less than 320x240: at 1600x900 a scale of 4 is played as 3
# HEAR=file.wav keeps what the game plays, as it would come out of the speakers (one game only)
# It compiles first and never while a game is open: classes would vanish from under it. Two games at once are plenty for 32 GB.
. "$(dirname "$0")/lib.sh"
compile || exit 1
screen
i=0; P=()
for w in "$@"; do
    i=$((i + 1)); R=${DIR:-run-playtest}; [ $i -gt 1 ] && R=$R$i
    rm -rf "$R/playtest"
    ( sleep $(((i - 1) * 3)); seen timed "$R" ${T:-200} runPlaytest -x compileJava -x compilePlaytestJava -Pscenario=$w -PplayDir=$R ${WINDOW:+-Pwindow=$WINDOW} $EXTRA > "$OUT/$R.log" 2>&1 ) &
    P+=($!)
done
wait "${P[@]}"
bad=0; i=0
for w in "$@"; do
    i=$((i + 1)); R=${DIR:-run-playtest}; [ $i -gt 1 ] && R=$R$i
    echo "== $w: $(grep -ac '\[playtest\] ok' "$OUT/$R.log") ok, pictures in $R/playtest"
    grep -aE "\[playtest\]|error:|BUILD FAILED" "$OUT/$R.log" | grep -av "\[playtest\] ok" | cut -c1-260 | head -${N:-60}
    grep -qa "\[playtest\] ALL GOOD" "$OUT/$R.log" || bad=1
done
exit $bad
