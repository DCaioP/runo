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
    setsid nice Xvfb "$DISPLAY_TEST" -screen 0 1600x900x24 >/dev/null 2>&1 &
    echo $! > "$OUT/xvfb.pid"; sleep 1
}

# Runs something on that screen, on the graphics card when VirtualGL is there and in software when it is not.
seen() {
    ( unset WAYLAND_DISPLAY; export DISPLAY=$DISPLAY_TEST
      if [ -n "$VGL" ]; then
          export VGL_DISPLAY=${VGL_DISPLAY:-egl0} VGL_LOGO=0 VGL_COMPRESS=0 VGL_SYNC=0 VGL_READBACK=sync VGL_SPOIL=0
          export LD_PRELOAD="$VGL/libdlfaker.so:$VGL/libvglfaker.so"
      fi
      exec "$@" )
}

gradle() { nice -n 10 ./gradlew --offline --console=plain "$@"; }

compile() {
    gradle -q compilePlaytestJava processResources processPlaytestResources 2>&1 | grep -E "error|FAILED" -A3 | head -30 | tee "$OUT/compile.log"
    [ ! -s "$OUT/compile.log" ]
}

# A new folder has no settings yet, and the game would stop at its welcome screen or pause when nobody looks.
settings() {
    mkdir -p "$1"; [ -f "$1/options.txt" ] && return
    printf '%s\n' version:3465 lang:en_us guiScale:3 fov:0.0 gamma:0.5 autoJump:false renderDistance:8 simulationDistance:5 maxFps:60 graphicsMode:1 \
        enableVsync:false pauseOnLostFocus:false onboardAccessibility:false tutorialStep:none skipMultiplayerWarning:true joinedFirstServer:true narrator:0 > "$1/options.txt"
}
