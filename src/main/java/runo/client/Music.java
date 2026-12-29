package runo.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.core.Job;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The music of a work. There are five, and no work has the one of the last two; in a long one they take turns.
 * <p>
 * Each is three recordings of the same length (tools/sound.py) that turn round together: the ground, the pulse and the glory. All of them play from the beginning,
 * most of them unheard, and how far the work is decides which come forward. So the music grows with the land, and is always in time with itself. What is soon
 * over has no time to grow: there the first two begin together, and the third comes right after.
 */
final class Music {
    /** How long one turn of it is, and the shortest step that sounds in time with it, in milliseconds. The scores are in tools/sound.py. */
    enum Song {
        MARCH(19_200, 150), DANCE(15_360, 160), PROCESSION(21_600, 300), CHASE(19_200, 200), MORNING(21_120, 165);

        final int turn, step;

        Song(int turn, int step) {
            this.turn = turn;
            this.step = step;
        }

        /** The march was here first, and has no name in its files. */
        String layer(int i) {
            return "work." + (this == MARCH ? "" : name().toLowerCase(Locale.ROOT) + "_") + KINDS[i];
        }

        /** The order to work, played by who plays the music that follows. */
        String call() {
            return this == MARCH ? "work.start_wide" : "work.start_" + name().toLowerCase(Locale.ROOT);
        }
    }

    private static final String[] KINDS = {"ground", "pulse", "glory"};
    private static final String TURN = "work.turn";
    /** A work with fewer blocks than this is over before music would make sense. */
    static final int SMALL = 100;
    /** Milliseconds from the order to the first bar: two blows and a call of drums lead into it. So does what is heard when a work is undone, and the passage from one music to another. */
    private static final int CALL = 1200, REWIND = 1450;
    /** A work that takes less than this, in milliseconds, has all of the music from the start. */
    private static final int BRIEF = 14_000;
    /** Ticks a work may stand still, for lack of a block, and still find its music where it was: it goes on unheard. */
    private static final int PATIENCE = 600;
    /** Milliseconds in which a work that stopped for lack of something, and is ordered again, is still the same work. */
    private static final int SOON = 60_000;

    private static final Layer[] LAYERS = new Layer[3];
    /** Those that were told to go, until they are gone. */
    private static final List<Layer> LEAVING = new ArrayList<>();
    /** What was read, and is in memory. */
    private static final Map<ResourceLocation, CompletableFuture<SoundBuffer>> READ = new HashMap<>();

    @Nullable private static Song now, last, before;
    private static Song next = Song.values()[(int) (Math.random() * Song.values().length)];
    /** Whether the order was already played by the next one. */
    private static boolean called;
    /** The music of a work that stopped for lack of something, and until when it is kept for it. */
    @Nullable private static Song again;
    private static long until;
    /** What is being done is an undoing: nobody orders that again. */
    private static boolean back;
    /** Milliseconds that went by; they stand still while the game does, as the sound does. */
    private static long clock, seen;
    /** On that clock: when the music has to begin (-1 when nothing asked for it), when it began, and when the work did. */
    private static long cue = -1, from, since = -1;
    private static long step = -1;
    /** After how many turns it gives way to another. */
    private static int turns;
    /** The passage to the next one is being heard; this one came after another in the same work; the work will soon be over. */
    private static boolean passing, second, brief;
    private static int still, total;

    private Music() {}

    static boolean on() {
        return now != null;
    }

    /** How many blocks the last work had. */
    static int total() {
        return total;
    }

    // ---- what is asked of it

    /** The order to work was given: which sound that is. Each one is another, even for works too small for music. */
    static String call() {
        if (again != null && clock < until) next = again;
        else if (called) choose();
        again = null;
        called = true;
        back = false;
        cue(CALL);
        return next.call();
    }

    /** A work is being undone, which has a sound of its own, and then music like any other. */
    static void rewind() {
        back = true;
        cue(REWIND);
    }

    /** The music begins in so many milliseconds, if there is a work by then. */
    private static void cue(int in) {
        cue = clock + in;
        since = -1;
    }

    /** Fades away. The end of the work has its own sound, and covers it. */
    static void end() {
        leave(0.12f);
        now = null;
        passing = false;
        cue = since = -1;
    }

    /** The work stopped for lack of something. If it is ordered again soon it is the same work, and has the same music. */
    static void stopped() {
        if (!on() || back) return;
        again = now;
        until = clock + SOON;
    }

    /** The work is done, though for a moment the last bill still says that it goes on: that is no reason to begin again. */
    static void finished() {
        end();
        cue(5000);
    }

    static void clear() {
        end();
        again = null;
        total = 0;
    }

    // ---- as time goes by

    /** Called at each frame, for ticks are too far apart to keep time. True once at each step of the music: what sounds now is in time. */
    static boolean beat() {
        long at = Util.getMillis();
        if (!Minecraft.getInstance().isPaused()) clock += at - seen;
        seen = at;
        if (!on()) {
            if (cue >= 0 && clock >= cue && going() && ClientBook.bills.jobTotal() >= SMALL && wanted() && read(next)) begin(false);
            return false;
        }
        long left = (long) turns * now.turn - (clock - from);
        if (!passing && left <= CALL) {
            if (going() && left() > CALL + 8_000 && read(next)) {
                passing = true;
                Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Runo.id(TURN), SoundSource.PLAYERS, 1, 1, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            } else turns++;
        } else if (passing && left <= 0) {
            passing = false;
            if (going()) {
                leave(0.25f);
                begin(true);
            } else turns++;
        }
        long is = (clock - from) / now.step;
        if (is == step) return false;
        step = is;
        return true;
    }

    static void tick() {
        var b = ClientBook.bills;
        boolean job = b != null && b.jobTotal() > 0, going = going();
        if (job) total = b.jobTotal();
        if (going && since < 0) since = clock;
        tidy();
        if (!on()) {
            if (going && cue < 0) cue(CALL); // nobody heard the order
            else if (!job && cue >= 0 && clock > cue + 1000) cue = since = -1;
            // Read before it is needed, so that the order never waits for it.
            if (wanted() && (going ? total >= SMALL : ClientBook.open() && !called)) read(next);
            return;
        }
        still = going ? 0 : still + 1;
        if (!job || !wanted() || still > PATIENCE) {
            end();
            return;
        }
        long played = clock - from;
        if (played > 1000) for (var l : LAYERS) if (!Minecraft.getInstance().getSoundManager().isActive(l)) { // the sounds were loaded again, or silenced: later, the same one
            next = now;
            end();
            cue(5000);
            return;
        }
        if (played > 3000) read(next);
        else brief |= !second && clock - since + left() < BRIEF; // the first steps of a work tell little
        float done = (float) b.jobDone() / total;
        boolean more = going && !passing;
        LAYERS[0].want = going ? 1 : 0;
        LAYERS[1].want = more && (second || brief || done > 0.12f || played > 7000) ? 1 : 0;
        LAYERS[2].want = more && (brief ? done > 0.3f && played > 900 : done > 0.42f && (!second || played > 5000) || done > 0.9f) ? 1 : 0;
        for (var l : LAYERS) {
            l.rise = brief ? 0.1f : 0.03f;
            l.fall = !going ? 0.12f : passing ? 0.04f : 0.02f;
        }
    }

    private static boolean wanted() {
        return Config.MUSIC.get() && Config.SOUNDS.get();
    }

    private static boolean going() {
        var b = ClientBook.bills;
        return b != null && b.jobTotal() > 0 && b.jobStatus() == Job.Status.WORKING.ordinal();
    }

    /** How much longer the work will take, in milliseconds, if it goes on as it did. */
    private static long left() {
        var b = ClientBook.bills;
        if (b == null || since < 0 || b.jobDone() == 0) return Integer.MAX_VALUE;
        return (clock - since) * (b.jobTotal() - b.jobDone()) / b.jobDone();
    }

    // ---- one after the other

    private static void begin(boolean after) {
        now = next;
        choose();
        from = clock;
        step = -1;
        still = 0;
        second = after;
        brief = !after && clock - since + left() < BRIEF;
        turns = 3 + (int) (Math.random() * 2);
        var sounds = Minecraft.getInstance().getSoundManager();
        Minecraft.getInstance().getMusicManager().stopPlaying();
        for (int i = 0; i < LAYERS.length; i++) LAYERS[i] = new Layer(now, i, i == 0 || i == 1 && (brief || after) ? 1 : 0);
        for (var l : LAYERS) sounds.play(l);
    }

    /** Which one comes after the next one: any but that and the one before it. */
    private static void choose() {
        if (next != last) before = last; // the same one twice is a work that was taken up again
        last = next;
        called = false;
        var rest = Arrays.stream(Song.values()).filter(s -> s != last && s != before).toList();
        next = rest.get((int) (Math.random() * rest.size()));
    }

    private static void leave(float fall) {
        for (int i = 0; i < LAYERS.length; i++) {
            if (LAYERS[i] == null) continue;
            LAYERS[i].over = true;
            LAYERS[i].fall = fall;
            LEAVING.add(LAYERS[i]);
            LAYERS[i] = null;
        }
    }

    // ---- what is in memory: one music is some 12 MB there, and the game would keep all of them for good

    private static ResourceLocation file(String sound) {
        return Runo.id("sounds/" + sound.replace('.', '/') + ".ogg");
    }

    /** Has that music read, if it is not yet, away from the game. True when it is there, so that its three layers begin at the same instant. */
    private static boolean read(Song s) {
        var engine = Minecraft.getInstance().getSoundManager().soundEngine;
        boolean all = true;
        for (int i = 0; i <= KINDS.length; i++) {
            var at = file(i < KINDS.length ? s.layer(i) : TURN);
            var f = engine.soundBuffers.getCompleteBuffer(at);
            if (READ.put(at, f) != f) f.thenAcceptAsync(SoundBuffer::getAlBuffer, engine.executor); // handed over to the sound card too, which takes a while
            all &= f.isDone();
        }
        return all;
    }

    /** Lets go of what is neither playing nor next. */
    private static void tidy() {
        var sounds = Minecraft.getInstance().getSoundManager();
        LEAVING.removeIf(l -> !sounds.isActive(l));
        if (READ.size() <= KINDS.length + 1) return;
        for (var s : Song.values()) {
            if (s == now || s == next || LEAVING.stream().anyMatch(l -> l.of == s)) continue;
            for (int i = 0; i < KINDS.length; i++) {
                if (READ.remove(file(s.layer(i))) == null) continue;
                var f = sounds.soundEngine.soundBuffers.cache.remove(file(s.layer(i)));
                if (f != null) f.thenAcceptAsync(SoundBuffer::discardAlBuffer, sounds.soundEngine.executor);
            }
        }
    }

    private static final class Layer extends AbstractTickableSoundInstance {
        final Song of;
        float want, rise = 0.03f, fall = 0.02f;
        boolean over;

        Layer(Song of, int kind, float want) {
            super(Chime.here(of.layer(kind)), SoundSource.PLAYERS, RandomSource.create());
            this.of = of;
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
            volume += Mth.clamp((over ? 0 : want) - volume, -fall, rise);
            if (over && volume <= 0.001f) stop();
        }
    }
}
