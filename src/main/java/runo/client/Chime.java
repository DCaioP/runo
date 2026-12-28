package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.block.MonolithBlockEntity;
import runo.book.Page;
import runo.core.Job;
import runo.registry.ModRegistry;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns the sounds of the mod into music. Everything is tuned to the same five notes (tools/sound.py), and here is chosen which of them plays: strokes that
 * follow each other climb, pages are the keys of an instrument, and each block that settles sings as high as it lies.
 * <p>
 * The server only says what happened, how loud and with which pitch; which voice that has is decided here. The sounds that only exist on this side are not
 * registered, so that a server that doesn't know them is no problem.
 */
final class Chime {
    static final SoundEvent NOTE = here("grimoire.note"), LEAF_NEXT = here("grimoire.leaf_next"), LEAF_BACK = here("grimoire.leaf_back"), WRITE = here("grimoire.write"),
            TOUCH = here("grimoire.touch"), REFUSE = here("grimoire.refuse"), LEARNT = here("lesson.done");
    private static final SoundEvent SETTLE = here("work.note"), DONE = here("work.done");
    /** The five notes, D E G A C, in semitones from A, as far as the game can bend a sound: one octave down and one up. They fit every chord of the music. */
    private static final int[] SCALE = {-7, -5, -2, 0, 3, 5, 7, 10, 12};
    /** The name of the mod, R U N O, and where it goes on from there. */
    private static final int[] NAME = {-12, -7, -5, 0, 3, 5, 7, 10, 12};
    /** What has a version for both ears, for whoever it happens to. */
    private static final Set<String> WIDE = Set.of("grimoire.open", "grimoire.close", "grimoire.float", "grimoire.awaken", "grimoire.draw", "grimoire.stake", "grimoire.copy", "grimoire.link",
            "grimoire.charge", "grimoire.erase", "work.start", "work.rewind", "work.deliver", "work.finish", "work.fail", "story.debt_settled");
    /** Ticks of silence after which a melody begins again. */
    private static final int REST = 30;
    /** Runes with a voice of their own: what is heard is what they do. */
    private static final Set<Page> SPOKEN = Set.of(Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.RIVER, Page.MOUNTAIN);

    private static final Map<BlockPos, Hum> HUMS = new HashMap<>();
    private static long drew = -REST, settled = -REST, ended = -REST;
    private static int stroke, way = 1, ground, phrase, before, earlier, size = 3, refused;
    /** The last block that settled and was not heard yet: it waits for the beat. */
    @Nullable private static Vec3 waiting;
    @Nullable private static Page lesson;

    private Chime() {}

    static SoundEvent here(String name) {
        return SoundEvent.createVariableRangeEvent(Runo.id(name));
    }

    private static float bent(int semitones) {
        return (float) Math.pow(2, semitones / 12.0);
    }

    /** How much a sound is bent to be that note of the scale; 3 is the one it was made with. */
    static float pitch(int note) {
        return bent(SCALE[Mth.clamp(note, 0, SCALE.length - 1)]);
    }

    /** One note of the harp, to be heard only here. */
    static void note(int note, float volume) {
        Paper.play(NOTE, pitch(note), volume);
    }

    /** A stroke in a lesson, with the voice of its rune. */
    static void stroke(Page rune, float volume) {
        lesson = rune;
        Paper.play(ModRegistry.SOUND_DRAW.get(), 1, volume);
        lesson = null;
    }

    /** The name of the mod, one letter for each step of a lesson. */
    static void letter(int step) {
        Paper.play(NOTE, bent(NAME[Mth.clamp(step, 0, NAME.length - 1)]), 0.9f);
    }

    /** What the player does with the hand that the server has nothing to say about. */
    static void did(Motion.Act a, int which) {
        switch (a) {
            case TURN -> note(ClientBook.book.page(), 0.7f);
            case WHEEL -> {
                size = Mth.clamp(size + Integer.signum(which), 0, SCALE.length - 1);
                Paper.play(TOUCH, pitch(size), 0.5f);
            }
            case MODE -> {
                if (ClientBook.open()) Paper.play(TOUCH, pitch(5), 0.6f);
            }
            case REFUSED -> refused = 3;
            default -> { }
        }
    }

    static void tick() {
        // A work that stops says so by itself, and louder: then nothing is added.
        if (refused > 0 && --refused == 0) Paper.play(REFUSE, 1, 0.7f);
        // One that the game did not play, as with the volume at zero, is tried again.
        HUMS.values().removeIf(h -> !Minecraft.getInstance().getSoundManager().isActive(h));
        Music.tick();
    }

    /** At each frame: blocks sing at the beat, or at once when there is no music. */
    static void frame() {
        if ((Music.beat() || !Music.on()) && waiting != null) {
            sing(waiting);
            waiting = null;
        }
    }

    static void clear() {
        HUMS.clear();
        Music.clear();
        waiting = null;
        refused = 0;
        drew = settled = ended = ClientBook.ticks - REST;
    }

    /** The own work is done, however far away it was. A small one says so in a small voice. */
    static void finished() {
        ended = ClientBook.ticks;
        boolean small = Music.total() > 0 && Music.total() < Music.SMALL;
        Music.end();
        waiting = null;
        Paper.play(small ? DONE : ModRegistry.SOUND_FINISH.get(), 1, 1);
    }

    /** A block found its place. It is heard at the next beat, so that a land being made plays along with the music. */
    static void settle(Vec3 at) {
        waiting = at;
    }

    /**
     * Each block is a note. The melody goes up with the land, in short phrases with silence between them, and each phrase comes to rest on a D or an A. It
     * never goes to and fro between the same two notes.
     */
    private static void sing(Vec3 at) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var r = level.random;
        if (ClientBook.ticks - settled > REST) {
            ground = Mth.floor(at.y);
            phrase = 5 + r.nextInt(5);
            before = 2;
            earlier = -1;
        }
        settled = ClientBook.ticks;
        if (phrase <= 0) {
            if (++phrase == 1) phrase = 5 + r.nextInt(5);
            return;
        }
        if (phrase > 1 && r.nextFloat() < 0.2f) return;
        int home = 2 + Mth.clamp((Mth.floor(at.y) - ground) / 2, -1, 4), note = before;
        for (int i = 0; i < 8 && (note == before || note == earlier); i++) {
            boolean up = before < home - 2 || before <= home + 2 && r.nextBoolean();
            note = Mth.clamp(before + (up ? 1 : -1) * (1 + r.nextInt(3)), 0, SCALE.length - 1);
        }
        if (--phrase == 0) {
            note = note < 2 ? 0 : note < 4 ? 3 : note < 7 ? 5 : 8;
            phrase = -2 - r.nextInt(4);
        }
        earlier = before;
        before = note;
        level.playLocalSound(at.x, at.y, at.z, SETTLE, SoundSource.BLOCKS, 0.55f + 0.2f * r.nextFloat(), pitch(note), false);
    }

    /** The Monolith is at work: it hums until it is done. */
    static void hum(MonolithBlockEntity m) {
        if (!Config.SOUNDS.get()) return;
        var h = HUMS.get(m.getBlockPos());
        if (h != null && h.of == m) return;
        h = new Hum(m);
        HUMS.put(m.getBlockPos().immutable(), h);
        Minecraft.getInstance().getSoundManager().play(h);
    }

    // ---- what the game is about to play

    /** Gives a sound of the mod its voice. Nothing when it was already heard. */
    @Nullable
    static SoundInstance heard(SoundInstance s) {
        var mc = Minecraft.getInstance();
        if (s instanceof Voice || s instanceof TickableSoundInstance || mc.player == null || mc.level == null || s.resolve(mc.getSoundManager()) == null) return s;
        String name = s.getLocation().getPath();
        float pitch = s.getPitch(), volume = s.getVolume();
        boolean mine = s.isRelative() || mc.level.getNearestPlayer(s.getX(), s.getY(), s.getZ(), 2.5, false) == mc.player;
        switch (name) {
            case "grimoire.draw" -> {
                boolean drawn = pitch > 0.85f && pitch < 1.2f; // not when a stroke is undone or a block is picked
                pitch = pitch(climb(pitch, mine));
                if (mine && drawn && SPOKEN.contains(rune())) return new Voice(name + "_" + rune().name().toLowerCase(Locale.ROOT), s, volume, pitch, true);
            }
            case "grimoire.close" -> {
                if (pitch > 1.2f) name = "grimoire.erase";
                pitch = 1;
            }
            case "grimoire.copy" -> pitch = pitch < 0.9f ? bent(-5) : 1;
            case "work.start" -> {
                if (pitch > 1.2f) name = "work.rewind";
                else if (pitch < 0.85f) name = "work.deliver";
                pitch = 1;
            }
            case "work.fail" -> refused = 0;
            case "work.finish" -> {
                if (!s.isRelative() && ClientBook.ticks - ended < 20) return null;
            }
            case "grimoire.charge" -> pitch = 1;
            default -> { }
        }
        if (!WIDE.contains(name)) return s;
        return new Voice(name + (mine ? "_wide" : ""), s, volume, pitch, mine);
    }

    /** Which rune the hand has now: the one of the lesson, if it is a lesson that draws. */
    @Nullable
    private static Page rune() {
        return lesson != null ? lesson : ClientBook.page();
    }

    /** Each stroke is one note above the last, and at the top they turn round. Undoing goes down. */
    private static int climb(float asked, boolean mine) {
        if (!mine) return asked < 0.8f ? 1 : asked > 1.25f ? 6 : 2 + (int) (Math.random() * 4);
        if (ClientBook.ticks - drew > REST) {
            stroke = asked < 0.8f ? 5 : -1;
            way = 1;
        }
        drew = ClientBook.ticks;
        if (asked < 0.8f) way = -1;
        else if (way < 0 && stroke <= 0) way = 1;
        else if (stroke >= SCALE.length - 1) way = -1;
        stroke = Mth.clamp(stroke + way, 0, SCALE.length - 1);
        return asked > 1.25f ? Math.max(stroke, 4) : stroke;
    }

    /** A sound of the server, with another name and another note. What is one's own is around the head; the rest stays where it is. */
    private static final class Voice extends AbstractSoundInstance {
        Voice(String name, SoundInstance s, float volume, float pitch, boolean mine) {
            super(Runo.id(name), s.getSource(), RandomSource.create());
            this.volume = volume;
            this.pitch = pitch;
            relative = mine;
            attenuation = mine ? Attenuation.NONE : s.getAttenuation();
            if (mine) return;
            x = s.getX();
            y = s.getY();
            z = s.getZ();
        }
    }

    private static final class Hum extends AbstractTickableSoundInstance {
        final MonolithBlockEntity of;

        Hum(MonolithBlockEntity m) {
            super(ModRegistry.SOUND_HUM.get(), SoundSource.BLOCKS, RandomSource.create());
            of = m;
            looping = true;
            volume = 0.01f;
            pitch = m.heart ? bent(7) : 1; // with a heart in it, it sings higher
            x = m.getBlockPos().getX() + 0.5;
            y = m.getBlockPos().getY() + 1.5;
            z = m.getBlockPos().getZ() + 0.5;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean gone = of.isRemoved() || of.getLevel() != Minecraft.getInstance().level;
            float want = gone || !of.working || !Config.SOUNDS.get() ? 0 : of.status == Job.Status.WORKING.ordinal() ? 0.8f : 0.25f;
            volume += Mth.clamp(want - volume, -0.03f, 0.02f);
            if (gone || want == 0 && volume < 0.01f) stop();
        }
    }
}
