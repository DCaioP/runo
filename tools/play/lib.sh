# Shared by the scripts of this folder: where things are, and a screen that nobody sees.
# HEAR a WAV file for what the game plays (nothing)   DISPLAY_TEST the virtual screen (:78)   OUT where logs go (build/play)   VGL folder of a VirtualGL that is not installed (optional)
cd "$(dirname "${BASH_SOURCE[0]}")/../.." || exit 1
ROOT=$PWD; OUT=${OUT:-$ROOT/build/play}; mkdir -p "$OUT"
export DISPLAY_TEST=${DISPLAY_TEST:-:78} ALSOFT_DRIVERS=null
if [ -n "$HEAR" ]; then # instead of nowhere, what the game plays goes to that WAV file
    printf '[general]\nchannels = stereo\nfrequency = 48000\nsample-type = int16\n[wave]\nfile = %s\n' "$(realpath -m "$HEAR")" > "$OUT/alsoft.conf"
    export ALSOFT_DRIVERS=wave ALSOFT_CONF=$OUT/alsoft.conf
fi
[ -d /usr/lib/jvm/java-17-openjdk ] && export JAVA_HOME=${JAVA_HOME_17:-/usr/lib/jvm/java-17-openjdk}
[ -z "$VGL" ] && [ -d "$ROOT/.dev/vgl/usr/lib/virtualgl" ] && VGL=$ROOT/.dev/vgl/usr/lib/virtualgl

screen() {
    xdpyinfo -display "$DISPLAY_TEST" >/dev/null 2>&1 && return
    setsid nice Xvfb "$DISPLAY_TEST" -screen 0 "${WINDOW:-1600x900}x24" >/dev/null 2>&1 &
    echo $! > "$OUT/xvfb.pid"; sleep 1
}

# Runs something on that screen, on the graphics card when VirtualGL is there and in software when it is not.
seen() {
    ( unset WAYLAND_DISPLAY; export DISPLAY=$DISPLAY_TEST
      if [ -n "$VGL" ]; then
          export VGL_DISPLAY=${VGL_DISPLAY:-egl0} VGL_LOGO=0 VGL_COMPRESS=0 VGL_SYNC=0 VGL_READBACK=sync VGL_SPOIL=0
          export LD_PRELOAD="$VGL/libdlfaker.so:$VGL/libvglfaker.so"
      fi
      "$@" )
}

gradle() { nice -n 10 ./gradlew --offline --console=plain "$@"; }

compile() {
    gradle -q compilePlaytestJava processResources processPlaytestResources 2>&1 | grep -E "error|FAILED" -A3 | head -30 | tee "$OUT/compile.log"
    [ ! -s "$OUT/compile.log" ]
}

# The games and servers that are open in that folder of the project, and no others.
open_in() { local p; for p in $(pgrep java); do [ "$(readlink /proc/$p/cwd)" = "$ROOT/$1" ] && echo $p; done; }

# Ends what is still open in that folder. A game that hangs does not hear a polite request: where it hangs is written down first, and if it stays it is ended by force.
shut() {
    local p i all=$(open_in "$1"); [ -z "$all" ] && return
    for p in $all; do timeout -k 5 20 "${JAVA_HOME:-/usr}/bin/jstack" $p; done > "$OUT/$1.stuck" 2>&1
    echo "[playtest] BAD  $1 was still open after its time, and is closed now; where it was: $OUT/$1.stuck"
    kill $all 2>/dev/null
    for i in $(seq 20); do [ -z "$(open_in "$1")" ] && return; sleep 0.5; done
    kill -9 $(open_in "$1") 2>/dev/null
}

# timed folder seconds task ...: what Gradle runs in that folder, for so long at most. Gradle is not the game: when only Gradle is stopped the game stays, with the world and the settings of the next one in its hands.
timed() {
    local where=$1 most=$2; shift 2
    if [ -n "$(open_in "$where")" ]; then echo "[playtest] BAD  something is already open in $where: $(open_in "$where" | xargs)"; return 1; fi
    nice -n 10 timeout -k 20 "$most" ./gradlew --offline --console=plain "$@"
    local how=$?
    [ $how -ge 124 ] && echo "[playtest] BAD  stopped after $most s"
    shut "$where"
    return $how
}
