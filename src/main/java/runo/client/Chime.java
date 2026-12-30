package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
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
    private static final SoundEvent DONE = here("work.done");
    /** Who can sing one note: another one takes over at each phrase. The first is only for the blocks that settle. */
    private static final String[] SINGERS = {"work.note", "grimoire.tone_harp", "grimoire.tone_glass", "grimoire.tone_pluck", "grimoire.tone_flute", "grimoire.tone_bow"};
    /** How many recordings there are of a stroke of each rune, and of the hand that goes on with it (tools/sound.py). */
    static final int STROKES = 6, BRUSHES = 6;
    /** And of somebody whom a plume lifts, or sets down. */
    private static final int WINGS = 3;
    /** Runes that go on for as long as the button is down. */
    private static final Set<Page> HELD = Set.of(Page.PLAIN, Page.WIND, Page.MOSS, Page.PLATE, Page.PEBBLE, Page.SEED, Page.RAIN);
    /** Ways a tune can go, in steps of the scale. */
    private static final int[][] WAYS = {{1, 1, 1, -1}, {2, -1, 2, -1}, {1, 2, -1, -1}, {-1, -1, 2, 1}, {3, -1, -1, 1}, {2, 2, -1}, {-2, 1, 1, 2}, {1, -2, 1, 3, -1}};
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
    private static final Set<Page> SPOKEN = Set.of(Page.PLATE, Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.RIVER, Page.MOUNTAIN, Page.PEBBLE, Page.COMPASS, Page.TRAIL, Page.SEED, Page.RAIN, Page.TIDE);

    private static final Map<BlockPos, Hum> HUMS = new HashMap<>();
    private static long drew = -REST, settled = -REST, ended = -REST;
    private static int stroke, way = 1, ground, phrase, before, earlier, size = 3, refused;
    /** The last block that settled and was not heard yet: it waits for the beat. */
    @Nullable private static Vec3 waiting;
    @Nullable private static Page lesson;
    private static boolean lessonCuts;
    /** The hand that goes on: when it was last heard, and the tune it hums. */
    private static long brushed;
    private static int tune, step, silence, at = 3, singer = 1, builder;
    /** A note to be played after the sound that brought it. */
    @Nullable private static Runnable after;
    /** How strong the air is that goes by, and what is heard of it. */
    private static float air;
    @Nullable private static Air gale;
    /** The last two recordings that were heard of each sound. */
    private static final Map<String, int[]> LAST = new HashMap<>();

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

    /** How loud the music is going to be, by one of those that play in it. */
    static void sample(int note) {
        var s = SimpleSoundInstance.forUI(here("grimoire.tone_bow_wide"), pitch(note), 1);
        if (s.resolve(Minecraft.getInstance().getSoundManager()) != null) Minecraft.getInstance().getSoundManager().play(new Voice("grimoire.tone_bow_wide", s, 1, pitch(note), true).at(Loud.music()));
    }

    /** A stroke in a lesson, with the voice of its rune. */
    static void stroke(Page rune, boolean cuts, float volume) {
        lesson = rune;
        lessonCuts = cuts;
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
        var now = after;
        after = null;
        if (now != null) now.run();
        // One that the game did not play, as with the volume at zero, is tried again.
        HUMS.values().removeIf(h -> !Minecraft.getInstance().getSoundManager().isActive(h));
        Music.tick();
        Loud.tick();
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
        Loud.clear();
        Music.clear();
        waiting = null;
        refused = 0;
        after = null;
        air = 0;
        gale = null;
        drew = settled = ended = ClientBook.ticks - REST;
    }

    /** The own work is done, however far away it was. A small one says so in a small voice. */
    static void finished() {
        ended = ClientBook.ticks;
        boolean small = Music.total() > 0 && Music.total() < Music.SMALL;
        Music.finished();
        waiting = null;
        Paper.play(small ? DONE : ModRegistry.SOUND_FINISH.get(), 1, 1);
    }

    /** One work is over and the next begins: only a small sign of it. The music goes on, and the end is of the last. */
    static void next() {
        waiting = null;
        Paper.play(DONE, 0.55f, 1);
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
            builder = r.nextInt(SINGERS.length);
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
            builder = (builder + 1 + r.nextInt(SINGERS.length - 1)) % SINGERS.length;
        }
        earlier = before;
        before = note;
        level.playLocalSound(at.x, at.y, at.z, here(SINGERS[builder]), SoundSource.BLOCKS, 0.55f + 0.2f * r.nextFloat(), pitch(note), false);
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

    // ---- somebody flies

    /** A plume lifts somebody, or gives them back to the ground. */
    static void wings(Player who, boolean up) {
        boolean mine = who == Minecraft.getInstance().player;
        var s = here(another((up ? "grimoire.rise" : "grimoire.alight") + (mine ? "_wide" : ""), WINGS));
        if (mine) Paper.play(s, 1, 0.8f);
        else who.level().playLocalSound(who.getX(), who.getY() + 1, who.getZ(), s, SoundSource.PLAYERS, 0.8f, 1, false);
    }

    /** The air going by, at so many blocks a tick. Whoever stands still in it, to build, hears nothing. */
    static void aloft(float pace) {
        air = Mth.clamp((pace - 0.2f) * 0.5f, 0, 0.35f);
        if (air > 0 && Config.SOUNDS.get() && (gale == null || !Minecraft.getInstance().getSoundManager().isActive(gale))) Minecraft.getInstance().getSoundManager().play(gale = new Air());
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
                if (volume < 0.3f && s.getPitch() < 1.2f) return mine ? goesOn(s, !drawn) : Math.random() < 0.3 ? s : null;
                if (mine) brushed = ClientBook.ticks;
                pitch = pitch(climb(pitch, mine));
                if (mine && drawn && SPOKEN.contains(rune())) return new Voice(another(name + "_" + voice(rune()), STROKES), s, volume, pitch, true);
            }
            case "grimoire.close" -> {
                if (pitch > 1.2f) name = "grimoire.erase";
                pitch = 1;
            }
            case "grimoire.stake" -> {
                if (mine && lesson == null && ClientBook.page() == Page.PLUMB) return new Voice("grimoire.mirror", s, volume, pitch < 1 ? bent(-5) : 1, true); // lower when it goes
            }
            case "grimoire.copy" -> pitch = pitch < 0.9f ? bent(-5) : 1;
            case "work.start" -> {
                boolean work = mine && !s.isRelative(); // those of a lesson are around the head from the start
                // It is put on the list, and has its turn later: nothing begins, and nobody else has to know.
                if (pitch > 1.2f && pitch < 1.3f) return mine ? new Voice(another("grimoire.queued", 4), s, 1, 1, true) : null;
                if (pitch > 1.2f) {
                    name = "work.rewind";
                    if (work) Music.rewind();
                } else if (pitch < 0.85f) name = "work.deliver";
                else if (work) return new Voice(Music.call(), s, volume, 1, true);
                pitch = 1;
            }
            case "work.fail" -> {
                refused = 0;
                if (mine) Music.stopped();
            }
            case "work.finish" -> {
                if (!s.isRelative() && ClientBook.ticks - ended < 20) return null;
            }
            case "grimoire.charge" -> pitch = 1;
            default -> { }
        }
        if (!WIDE.contains(name)) return s;
        return new Voice(name + (mine ? "_wide" : ""), s, volume, pitch, mine);
    }

    /** The same as loud as was chosen in the book, and lower the more often it came lately. What goes on for long looks after itself. */
    @Nullable
    static SoundInstance soft(@Nullable SoundInstance s) {
        if (s == null || s instanceof TickableSoundInstance || s instanceof Voice v && v.set) return s;
        if (!(s instanceof Voice) && s.resolve(Minecraft.getInstance().getSoundManager()) == null) return s;
        String name = s.getLocation().getPath();
        var v = s instanceof Voice of ? of : new Voice(name, s, s.getVolume(), s.getPitch(), s.isRelative());
        return v.at(Loud.sounds() * Loud.worn(name));
    }

    /** Which rune the hand has now: the one of the lesson, if it is a lesson that draws. */
    @Nullable
    private static Page rune() {
        return lesson != null ? lesson : ClientBook.page();
    }

    /** The seed that cuts sounds like a blade, and the pebble that chips like a chisel. */
    private static String voice(Page p) {
        if (p == Page.PEBBLE && (lesson != null ? lessonCuts : Gesture.sculpt == runo.core.Op.CHIP)) return "chip";
        return p == Page.SEED && (lesson != null ? lessonCuts : Gesture.reaping()) ? "reap" : p.name().toLowerCase(Locale.ROOT);
    }

    /** How many recordings there are of a block that goes far, and of one that comes back. */
    static final int GOES = 5, COMES = 3;
    private static long flew = -REST;
    private static int flown = 3;

    /** One goes far, or comes back. While they follow each other they go up and down the scale, never twice on the same note; {@code from} is where it is heard, or null for whoever did it. */
    static void far(boolean back, @Nullable Vec3 from) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (ClientBook.ticks - flew > REST) flown = 3;
        else flown = Mth.clamp(flown + (flown > 5 ? -2 : flown < 2 ? 2 : level.random.nextBoolean() ? 1 : -1) * (1 + level.random.nextInt(2)), 0, 6);
        flew = ClientBook.ticks;
        if (flown == 4) flown = 5; // they were made with re and la, and a third up would leave the five notes
        String name = back ? "grimoire.far_back" : "grimoire.far";
        int many = back ? COMES : GOES;
        if (from == null) Paper.play(here(another(name + "_wide", many)), pitch(flown), 0.6f);
        else level.playLocalSound(from.x, from.y, from.z, here(another(name, many)), SoundSource.PLAYERS, 0.5f, pitch(flown), false);
    }

    /** One of the recordings of a sound, and not one of the last two. */
    private static String another(String name, int many) {
        var last = LAST.computeIfAbsent(name, k -> new int[]{-1, -1});
        int n;
        do n = (int) (Math.random() * many); while (n == last[0] || n == last[1]);
        last[1] = last[0];
        last[0] = n;
        return name + "." + n;
    }

    /**
     * The button stays down, and it draws several times a second. What is heard is what the hand touches, short and never quite the same, with a tune over it
     * that comes and goes, each time by another instrument.
     * The longer it takes, the lower it all is ({@link Loud}), and the longer the tune is silent.
     */
    @Nullable
    private static SoundInstance goesOn(SoundInstance s, boolean rub) {
        long now = ClientBook.ticks;
        if (now - brushed < 5 + (int) (Math.random() * 4)) return null;
        brushed = drew = now;
        int note = hum();
        if (note >= 0) {
            var who = here(SINGERS[singer] + "_wide");
            after = () -> Paper.play(who, pitch(note), 0.42f);
        }
        var p = rune();
        var of = rub || p == null || !HELD.contains(p) ? "rub" : voice(p);
        return new Voice(another("grimoire.brush_" + of, BRUSHES), s, 0.5f + 0.15f * (float) Math.random(), 0.88f + 0.26f * (float) Math.random(), true);
    }

    /** The next note of the tune, or -1 while it is silent. */
    private static int hum() {
        if (silence > 0) {
            silence--;
            return -1;
        }
        if (step >= WAYS[tune].length) {
            step = 0;
            tune = (tune + 1 + (int) (Math.random() * (WAYS.length - 1))) % WAYS.length;
            singer = 1 + (singer + (int) (Math.random() * (SINGERS.length - 2))) % (SINGERS.length - 1);
            silence = 2 + (int) (Math.random() * 5 + 10 * (1 - Loud.wear("grimoire.brush")));
            return -1;
        }
        int to = at + WAYS[tune][step++];
        return at = to < 0 ? -to : to > SCALE.length - 1 ? 2 * (SCALE.length - 1) - to : to;
    }

    /** Each stroke is one note above the last, and at the top they turn round. Undoing goes down. */
    private static int climb(float asked, boolean mine) {
        if (!mine) return asked < 0.8f ? 1 : asked > 1.25f ? 6 : 2 + (int) (Math.random() * 4);
        if (ClientBook.ticks - drew > REST) {
            stroke = asked < 0.8f ? 5 : (Math.max(0, stroke) + 1 + (int) (Math.random() * 3)) % 4 - 1; // not from the same note as the last time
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
        /** How far it goes, as times what the file says: the game goes by how loud a sound is, and one made lower would not be heard from as far any more. */
        private float far = 1;
        private boolean set;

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

        /** Lower than it was, but from as far as before. */
        Voice at(float part) {
            far = Math.max(1, volume);
            volume = Math.min(1, volume) * part;
            set = true;
            return this;
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager all) {
            var of = super.resolve(all);
            if (far > 1 && of != null && sound != SoundManager.EMPTY_SOUND) sound = new Sound(sound.getLocation().toString(), sound.getVolume(), sound.getPitch(), sound.getWeight(), Sound.Type.FILE, sound.shouldStream(),
                    sound.shouldPreload(), Math.round(sound.getAttenuationDistance() * far));
            return of;
        }
    }

    private static final class Air extends AbstractTickableSoundInstance {
        Air() {
            super(here("grimoire.aloft"), SoundSource.PLAYERS, RandomSource.create());
            looping = relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.01f;
        }

        @Override
        public float getVolume() {
            return super.getVolume() * Loud.sounds();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += Mth.clamp((Config.SOUNDS.get() ? air : 0) - volume, -0.02f, 0.01f);
            pitch = 0.9f + 0.5f * volume;
            if (air == 0 && volume <= 0.01f) stop();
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
        public float getVolume() {
            return super.getVolume() * Loud.sounds();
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
