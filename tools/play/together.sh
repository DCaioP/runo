#!/bin/bash
# together.sh: a dedicated server and two players, at the same time; gives up at once if the server does not open
. "$(dirname "$0")/lib.sh"
mine() { for p in $(pgrep java); do [ "$(readlink /proc/$p/cwd)" = "$ROOT/run-server" ] && echo $p; done; } # only the test server of this folder
compile || exit 1
screen
for p in $(mine); do kill $p; sleep 3; done
mkdir -p run-server; grep -qs "eula=true" run-server/eula.txt || echo "eula=true" > run-server/eula.txt # running this accepts https://aka.ms/MinecraftEULA
[ -f run-server/server.properties ] || printf '%s\n' server-ip=127.0.0.1 server-port=25599 online-mode=false 'level-type=minecraft\:flat' difficulty=peaceful spawn-protection=0 \
    view-distance=8 simulation-distance=6 generate-structures=false > run-server/server.properties
# The two prepare the land with commands, and whoever is no operator is thrown out for sending so many. The ids are the ones a server gives to these names offline.
grep -qs Reader run-server/ops.json || printf '[{"uuid":"%s","name":"%s","level":4},{"uuid":"%s","name":"%s","level":4}]\n' 8e0463a6-9b7b-3485-9ac1-2125506bfc3b Reader \
    e0314eaa-f0cf-36b0-ad18-d19b22fa52c8 Watcher > run-server/ops.json
rm -rf run-server/world run-reader/playtest run-watcher/playtest; [ -p "$OUT/server.in" ] || mkfifo "$OUT/server.in"
sleep 300 > "$OUT/server.in" & H=$!
nice -n 10 timeout 280 ./gradlew --offline --console=plain runServer < "$OUT/server.in" > "$OUT/server.log" 2>&1 & V=$!
until grep -qa "Done (" "$OUT/server.log"; do kill -0 $V 2>/dev/null || { echo "the server did not open"; tail -5 "$OUT/server.log"; kill $H; exit 1; }; sleep 0.5; done
one() {
    seen nice -n 10 timeout 150 ./gradlew --offline --console=plain runPlaytest -x compileJava -x compilePlaytestJava -Pscenario=$1 -PplayDir=run-$1 -Pjoin=127.0.0.1:25599 -Pas=$2 > "$OUT/$1.log" 2>&1
}
one watcher Watcher & W=$!
one reader Reader & R=$!
wait $W $R; for p in $(mine); do kill $p; done; for i in $(seq 1 15); do kill -0 $V 2>/dev/null || break; sleep 1; done; kill $H 2>/dev/null
bad=0
for w in reader watcher; do
    echo "== $w: $(grep -ac '\[playtest\] ok' "$OUT/$w.log") ok"; grep -a "\[playtest\]" "$OUT/$w.log" | grep -av "\[playtest\] ok" | cut -c1-260
    grep -qa "\[playtest\] ALL GOOD" "$OUT/$w.log" || bad=1
done
grep -aE "runo.*(ERROR|WARN)|joined the game|Done \(" "$OUT/server.log" | cut -c1-220 | head -15
exit $bad
