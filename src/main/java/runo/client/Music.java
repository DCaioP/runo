package runo.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import runo.Config;
import runo.core.Job;

/**
 * The music of a work. Three recordings of the same length (tools/sound.py) turn round together: the ground, the pulse and the glory. All of them play from the
 * beginning, most of them unheard, and how far the work is decides which come forward. So the music grows with the land, and is always in time with itself.
 */
final class Music {
    /** Eight bars at a hundred beats a minute, and a quarter of a beat, in milliseconds. */
    static final int TURN = 19_200, STEP = 150;
    /** A work with fewer blocks than this is over before music would make sense. */
    static final int SMALL = 100;
    /** Ticks from the order to the first bar: the order has two blows and a call of drums, and they lead into it. */
    private static final int CALL = 24;

    private static final Layer[] LAYERS = new Layer[3];
    private static final String[] NAMES = {"work.ground", "work.pulse", "work.glory"};
    /** How long it has been playing; it stands still while the game does, as the sound does. */
    private static long played, seen;
    private static int waited, total, behind;
    private static long step = -1;

    private Music() {}

    static boolean on() {
        return LAYERS[0] != null;
    }

    /** How many blocks the last work had, with those that went right before it. */
    static int total() {
        return total;
    }

    /** Another work begins right after that one: it is all one thing to do, and the music goes on. */
    static void next() {
        behind = total;
    }

    /** Called at each frame, for ticks are too far apart to keep time. True once at each quarter of a beat: what sounds now is in time. */
    static boolean beat() {
        if (!on()) return false;
        long now = Util.getMillis();
        if (!Minecraft.getInstance().isPaused()) played += now - seen;
        seen = now;
        if (played / STEP == step) return false;
        step = played / STEP;
        return true;
    }

    static void tick() {
        var b = ClientBook.bills;
        boolean job = b != null && b.jobTotal() > 0, going = job && b.jobStatus() == Job.Status.WORKING.ordinal();
        if (job) total = behind + b.jobTotal();
        else behind = 0;
        waited = going ? waited + 1 : 0;
        if (!on()) {
            if (going && waited >= CALL && total >= SMALL && Config.MUSIC.get() && Config.SOUNDS.get()) begin();
            return;
        }
        if (!going || !Config.MUSIC.get() || !Config.SOUNDS.get()) {
            end();
            return;
        }
        float done = (float) b.jobDone() / b.jobTotal();
        long turn = played / TURN;
        // In a long work the horns rest every other time, and the drums sometimes play alone: what never stops is no longer heard.
        LAYERS[0].want = 1;
        LAYERS[1].want = (done > 0.12f || played > 7000) && turn % 4 != 3 ? 1 : 0;
        LAYERS[2].want = done > 0.42f && (turn < 3 || turn % 2 == 0) || done > 0.9f ? 1 : 0;
        for (var l : LAYERS) if (!Minecraft.getInstance().getSoundManager().isActive(l) && played > 1000) { // the sounds were loaded again, or silenced
            end();
            return;
        }
    }

    private static void begin() {
        played = 0;
        step = -1;
        seen = Util.getMillis();
        Minecraft.getInstance().getMusicManager().stopPlaying();
        for (int i = 0; i < LAYERS.length; i++) Minecraft.getInstance().getSoundManager().play(LAYERS[i] = new Layer(NAMES[i], i == 0 ? 1 : 0));
    }

    /** Fades away. The end of the work has its own sound, and covers it. */
    static void end() {
        for (int i = 0; i < LAYERS.length; i++) {
            if (LAYERS[i] != null) LAYERS[i].over = true;
            LAYERS[i] = null;
        }
    }

    static void clear() {
        end();
        waited = total = behind = 0;
    }

    private static final class Layer extends AbstractTickableSoundInstance {
        float want;
        boolean over;

        Layer(String name, float want) {
            super(Chime.here(name), SoundSource.PLAYERS, RandomSource.create());
            this.want = want;
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = want;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += Mth.clamp((over ? 0 : want) - volume, over ? -0.12f : -0.02f, 0.03f);
            if (over && volume <= 0.001f) stop();
        }
    }
}
