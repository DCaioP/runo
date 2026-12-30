package runo.playtest;

import com.mojang.blaze3d.audio.OggAudioStream;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.lwjgl.glfw.GLFW;
import runo.Runo;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Plays with the ears open: which sound answers each thing, how high it is, and whether the game can read every file. With HEAR=file.wav, play.sh keeps what is heard. */
final class SoundScene {
    /** What reached the ears: how high, whether around the head, how loud, and from how far it could have come. */
    private record Heard(String name, float pitch, boolean own, float loud, int reach) {}

    /** Everything that was heard and when, to find it again in the recording. */
    private static final List<String> TOLD = Collections.synchronizedList(new ArrayList<>());

    private static final List<Heard> HEARD = Collections.synchronizedList(new ArrayList<>());
    private static final SoundEventListener EAR = (s, all) -> {
        if (!s.getLocation().getNamespace().equals(Runo.ID)) return;
        var h = new Heard(s.getLocation().getPath(), s instanceof TickableSoundInstance ? 1 : s.getPitch(), s.isRelative(), s.getVolume(), s.getSound().getAttenuationDistance());
        HEARD.add(h);
        TOLD.add(System.nanoTime() / 1000 + " " + h.name + " " + h.pitch); // in microseconds
    };

    /** How loud the game was before. */
    private static final java.util.Map<SoundSource, Double> WAS = new java.util.EnumMap<>(SoundSource.class);

    private SoundScene() {}

    private static List<Float> pitches(String name) {
        synchronized (HEARD) {
            return HEARD.stream().filter(h -> h.name.equals(name) || h.name.matches(java.util.regex.Pattern.quote(name) + "\\.\\d+")).map(Heard::pitch).toList(); // some have their recordings numbered
        }
    }

    /** What the blocks that settle sing, by whatever instrument: those have a place in the world, and the ones of the hand do not. */
    private static List<Float> song() {
        synchronized (HEARD) {
            return HEARD.stream().filter(h -> h.name.equals("work.note") || h.name.startsWith("grimoire.tone_") && !h.name.endsWith("_wide")).map(Heard::pitch).toList();
        }
    }

    private static void hears(String what, String name) {
        check(what + ": " + name, until(40, () -> !pitches(name).isEmpty()), names());
    }

    /** The game writes to that list while it is read, so it is read under its lock. */
    private static List<String> names() {
        synchronized (HEARD) {
            return HEARD.stream().map(Heard::name).distinct().toList();
        }
    }

    /** Every note must be one of the five (D E G A C, counted from A), or it would clash with the music. */
    private static boolean tuned(float pitch) {
        long half = Math.round(12 * Math.log(pitch) / Math.log(2));
        return Math.abs(12 * Math.log(pitch) / Math.log(2) - half) < 0.05 && List.of(0, 3, 5, 7, 10).contains(Math.floorMod((int) half, 12));
    }

    /** One channel or the game could not place it in the world; two only for what is around the head. */
    private static void files() {
        var wrong = new ArrayList<String>();
        int n = game(() -> {
            int many = 0;
            var turns = new java.util.HashMap<String, Integer>(); // each layer of each music, and how long the game believes it to be
            for (var s : songs()) for (int i = 0; i < 3; i++) turns.put(layer(s, i), (int) field(s, "turn"));
            var res = MC.getResourceManager();
            for (var at : MC.getSoundManager().getAvailableSounds()) {
                if (!at.getNamespace().equals(Runo.ID)) continue;
                var all = MC.getSoundManager().getSoundEvent(at);
                var seen = new java.util.HashSet<String>();
                for (int i = 0; i < 40; i++) {
                    var s = all.getSound(net.minecraft.util.RandomSource.create(i * 7919L));
                    if (!seen.add(s.getLocation().getPath())) continue;
                    many++;
                    try (var in = res.open(s.getPath()); var ogg = new OggAudioStream(in)) {
                        int ears = ogg.getFormat().getChannels(), bytes = ogg.readAll().remaining();
                        boolean placed = net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.containsKey(at) || at.getPath().equals("work.note");
                        var turn = turns.get(at.getPath());
                        if (turn != null && bytes != turn * 48 * 4) wrong.add(s.getLocation() + " does not turn round in time: " + bytes);
                        if (placed && ears != 1 || at.getPath().endsWith("_wide") && ears != 2 || bytes < 20_000) wrong.add(s.getLocation() + " " + ears + " " + bytes);
                    } catch (Exception x) {
                        wrong.add(s.getLocation() + " " + x);
                    }
                }
            }
            return many;
        });
        check("the game reads all " + n + " files, with the ears each needs", n > 107 && wrong.isEmpty(), wrong);
    }

    /** The button held for a long while: what is heard must not be the same thing over and over. */
    private static void ears() {
        page(Page.PLAIN);
        rest(24);
        HEARD.clear();
        long t = System.currentTimeMillis();
        look(-4, Land.height(-4, -3) + 1, -3);
        button(USE, true);
        for (int i = 0; i < 26; i++) look(i % 2 == 0 ? 5 : -4, Land.height(i % 2 == 0 ? 5 : -4, -3 + i % 9) + 1, -3 + i % 9, 10);
        button(USE, false);
        double sec = (System.currentTimeMillis() - t) / 1000.0;
        rest(4);
        List<Heard> all;
        synchronized (HEARD) {
            all = List.copyOf(HEARD);
        }
        var hand = all.stream().filter(h -> h.name.startsWith("grimoire.brush_plain")).toList();
        var tune = all.stream().filter(h -> h.name.startsWith("grimoire.tone_")).toList();
        check("a hand that goes on is heard, but not all the time", hand.size() > sec && hand.size() < sec * 4, hand.size() + " in " + sec + " s");
        boolean twice = false;
        for (int i = 2; i < hand.size(); i++) twice |= hand.get(i).name.equals(hand.get(i - 1).name) || hand.get(i).name.equals(hand.get(i - 2).name);
        check("no recording comes back at once", !twice, hand);
        check("there is a tune over it, with silence in between", tune.size() > 4 && tune.size() < hand.size(), tune.size() + " of " + hand.size());
        check("in tune", tune.stream().allMatch(h -> tuned(h.pitch)), tune);
        check("by more than one instrument", tune.stream().map(Heard::name).distinct().count() > 1, tune);
        check("the full voice of the rune only at the start", pitches("grimoire.draw_plain").size() == 1, pitches("grimoire.draw_plain"));
        System.out.println("[playtest] held for " + sec + " s: " + all.stream().map(h -> h.name.replace("grimoire.", "")).toList());
        tap(code("key.runo.undo"));
        rest(24);
        HEARD.clear();
        // The other button, held.
        page(Page.PLAIN);
        look(-4, Land.height(-4, -3) + 1, -3);
        click(USE);
        rest(20);
        HEARD.clear();
        button(HIT, true);
        look(-1, Land.height(-1, -1) + 1, -1, 30);
        button(HIT, false);
        rest(4);
        check("the eraser has a sound of its own", !pitches("grimoire.brush_rub").isEmpty() || !pitches("grimoire.draw_wide").isEmpty(), names());
        while (drawn() > 0) {
            tap(code("key.runo.undo"));
            rest(4);
        }
        rest(24);
    }

    /** Everything as loud as it can be, but what is not of the mod; and from here on it is written down. */
    private static void listen() {
        wide = false; // the scene that begins has the brush as it comes
        game(() -> {
            for (var s : SoundSource.values()) WAS.put(s, MC.options.getSoundSourceOptionInstance(s).get());
            for (var s : SoundSource.values()) MC.options.getSoundSourceOptionInstance(s).set(s == SoundSource.MUSIC || s == SoundSource.AMBIENT ? 0.0 : 1.0);
            MC.getSoundManager().stop();
            MC.getSoundManager().removeListener(EAR); // a scene that broke before this one may have left it there
            MC.getSoundManager().addListener(EAR);
        });
    }

    /** As it was before, and what was heard goes to that file. */
    private static void leave(String file) {
        game(() -> { // a Callable, for the file may fail
            MC.getSoundManager().removeListener(EAR);
            WAS.forEach((s, v) -> MC.options.getSoundSourceOptionInstance(s).set(v));
            java.nio.file.Files.write(OUT.resolve(file), TOLD);
            return null;
        });
    }

    static void run() {
        listen();
        files();
        // The mountain in the place of the moss.
        var bar = BAR.clone();
        bar[7] = Page.MOUNTAIN;
        fresh(bar);
        server(() -> { // what a hill is made of
            var of = List.of(Items.DIRT, Items.GRASS_BLOCK, Items.DIRT, Items.STONE, Items.DIRT, Items.COBBLESTONE, Items.DIRT);
            for (int i = 0, n = 0; i < 30; i++) if (!me().getInventory().getItem(i).is(ModRegistry.GRIMOIRE_DIAMOND.get())) me().getInventory().setItem(i, new ItemStack(of.get(n++ % 7), 64));
        });
        var book = code("key.runo.book");

        // The book: it closes, opens, and its pages are an instrument.
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        rest(20);
        HEARD.clear();
        tap(book);
        hears("closing", "grimoire.close_wide");
        rest(30);
        tap(book);
        hears("opening", "grimoire.open_wide");
        rest(40);
        page(Page.PLUMB);
        rest(8);
        HEARD.clear();
        for (int i = 1; i < 9; i++) {
            tap(GLFW.GLFW_KEY_1 + i);
            rest(5);
        }
        var notes = pitches("grimoire.note");
        check("each page is a note above the one before", notes.size() == 8 && climbs(notes), notes);
        check("the paper is heard too", !pitches("grimoire.page").isEmpty(), "no");
        rest(24);

        // Strokes that follow each other climb; after a rest they begin again.
        page(Page.PLAIN);
        hover(-1, Land.GROUND + 16, -10, 0, Land.GROUND, 0);
        rest(16);
        HEARD.clear();
        int[][] spots = {{-9, -6}, {9, -6}, {-9, 3}, {9, 3}, {0, 9}, {0, -3}};
        for (int i = 0; i < 6; i++) {
            look(spots[i][0] + 0.5, Land.height(spots[i][0], spots[i][1]) + 1, spots[i][1] + 0.5);
            click(USE);
            rest(7);
        }
        notes = pitches("grimoire.draw_plain");
        check("strokes climb the scale", notes.size() >= 5 && climbs(notes), notes);
        check("and stay in tune", notes.stream().allMatch(SoundScene::tuned), notes);
        rest(20);
        HEARD.clear();
        tap(code("key.runo.undo"));
        rest(6);
        tap(code("key.runo.undo"));
        rest(6);
        notes = pitches("grimoire.draw_wide");
        check("undoing goes down", notes.size() == 2 && notes.get(1) < notes.get(0), notes);
        shot("sounds-0-drawn");
        rest(24);

        while (drawn() > 0) {
            tap(code("key.runo.undo"));
            rest(4);
        }
        rest(20);
        ears();
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);

        // Each rune has a voice of its own.
        for (var p : List.of(Page.WIND, Page.SLOPE, Page.SPROUT)) {
            page(p);
            rest(12);
            HEARD.clear();
            int top = Land.height(-2, 1) + 1;
            if (p == Page.WIND) look(-6.5, Land.height(-7, -6) + 1, -5.5); // where there are steps to take away
            else look(-1.5, top, 1.5);
            if (p != Page.WIND) { // these are pulled
                button(USE, true);
                rest(2);
                if (p == Page.SLOPE) look(3.5, Land.height(3, 1) + 1, 1.5, 6);
                else look(-1.5, top + 5, 1.5, 12);
                button(USE, false);
            } else {
                button(USE, true);
                rest(12);
                button(USE, false);
            }
            hears("the voice of its rune", "grimoire.draw_" + p.name().toLowerCase(java.util.Locale.ROOT));
            rest(24);
        }
        for (int i = 0; i < 12 && drawn() > 0; i++) {
            tap(code("key.runo.undo"));
            rest(4);
        }
        check("nothing is drawn", until(20, () -> drawn() == 0), drawn());
        rest(20);

        // The well, dug from close by, for only from there is the top of the ground what one pushes. A small work: no music, and a quiet end.
        page(Page.WELL);
        look(-7.5, Land.height(-8, -9) + 1, -8.5);
        rest(12);
        HEARD.clear();
        button(USE, true);
        rest(2);
        look(-7.5, Land.height(-8, -9) - 1, -8.5, 8);
        button(USE, false);
        hears("the voice of its rune", "grimoire.draw_well");
        rest(16);
        int little = drawn();
        check("a small draft", little > 0 && little < 100, little);
        tap(code("key.runo.execute"));
        check("a small work begins", until(40, () -> !orders().isEmpty()), names());
        finish(400);
        hears("and ends in a low voice", "work.done");
        check("with no music, and not as a great one", played().isEmpty() && pitches("work.finish_wide").isEmpty(), HEARD);
        rest(50);
        tap(code("key.runo.undo"));
        finish(400);
        rest(50);

        // The work, a hill: a blow, the earth, a melody that climbs with it, and the name.
        hill();
        shot("sounds-1-hill");
        rest(30);
        HEARD.clear();
        tap(code("key.runo.execute"));
        check("the order", until(40, () -> !orders().isEmpty()), names());
        check("music follows it, in three layers", until(80, () -> layers() == 3), layers());
        until(400, () -> loud(2) > 0.9f);
        check("and has grown to its height before the end", loud(0) > 0.9f && loud(1) > 0.9f && loud(2) > 0.9f, loud(0) + " " + loud(1) + " " + loud(2));
        check("the work ends", finish(900), "still working");
        hears("the end", "work.finish_wide");
        rest(10);
        check("the music gives way to it", layers() == 0, layers());
        check("the end is heard once", pitches("work.finish_wide").size() == 1 && pitches("work.finish").isEmpty(), HEARD);
        check("the earth is heard from thirty blocks away", !pitches("work.land").isEmpty(), HEARD);
        notes = song();
        // Which note comes next is drawn by lot, around one that rises with the land: the top of the hill is not always the topmost note, but it is above where the melody began.
        check("the blocks sing, in tune", notes.size() > 5 && Collections.max(notes) > 1.3f && Collections.max(notes) > notes.get(0) && notes.stream().allMatch(SoundScene::tuned), notes);
        int stuck = 0, most = 0;
        for (int i = 2; i < notes.size(); i++) most = Math.max(most, stuck = notes.get(i).equals(notes.get(i - 2)) ? stuck + 1 : 0);
        check("and it is a melody, not two notes in turns", most < 3 && notes.stream().distinct().count() > 4, notes);
        shot("sounds-2-done");
        rest(90);

        // Backwards.
        HEARD.clear();
        tap(code("key.runo.undo"));
        hears("undoing a work", "work.rewind_wide");
        hears("the earth lets go", "work.cut");
        finish(900);
        rest(50);

        // Nothing to do there: a small no, and only once.
        HEARD.clear();
        tap(code("key.runo.execute"));
        hears("nothing to do", "grimoire.refuse");
        rest(10);
        check("it says no once", pitches("grimoire.refuse").size() == 1 && pitches("work.fail_wide").isEmpty(), HEARD);
        rest(20);

        // A house is taken and flies.
        stand(8, 4, 20, Land.height(20, 18) + 3, 18);
        HEARD.clear();
        runo.net.Net.toServer(new runo.net.ToServer.Select(new BoundingBox(16, Land.height(20, 18) + 1, 14, 24, Land.height(20, 18) + 8, 21)));
        hears("marking", "grimoire.stake_wide");
        page(Page.PLATE);
        rest(24);
        down(sneak());
        rest(2);
        click(HIT);
        up(sneak());
        hears("taking", "grimoire.copy_wide");
        check("taking sounds lower than copying", pitches("grimoire.copy_wide").stream().allMatch(p -> p < 0.8f), pitches("grimoire.copy_wide"));
        rest(40);
        look(-6.5, Land.height(-7, 14) + 1, 14.5, 8);
        rest(4);
        click(USE);
        rest(16);
        tap(code("key.runo.execute"));
        look(6, Land.height(6, 16) + 8, 16, 6);
        hears("the house rises", "work.lift");
        shot("sounds-3-house");
        finish(900);
        hears("and lands", "work.let_down");
        rest(80);

        // The Monolith hums while it works, and is silent after.
        var c = new BlockPos(-4, Land.height(-4, -6) + 1, -6);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(c.above(i), ModRegistry.MONOLITH.get().defaultBlockState().setValue(runo.block.MonolithBlock.PART, i), 3);
            level().setBlock(c.east(), Blocks.CHEST.defaultBlockState(), 3);
            if (level().getBlockEntity(c.east()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) for (int i = 0; i < 20; i++) b.setItem(i, new ItemStack(i % 4 == 0 ? Items.COBBLESTONE : Items.DIRT, 64));
            if (level().getBlockEntity(c.east()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) {
                b.setItem(20, new ItemStack(Items.DIAMOND_PICKAXE));
                b.setItem(21, new ItemStack(Items.DIAMOND_SHOVEL));
            }
            level().getBlockEntity(c).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY).ifPresent(e -> {
                for (int i = 0; i < 400; i++) e.receiveEnergy(1_000_000, false);
            });
        });
        stand(-9, -12, 4.5, Land.height(4, -9) + 1, -8.5);
        page(Page.PLAIN);
        button(USE, true);
        rest(3);
        look(7.5, Land.height(7, -8) + 1, -7.5, 10);
        button(USE, false);
        rest(20);
        stand(-6.5, -8, -3.5, c.getY() + 1.4, -5.5);
        HEARD.clear();
        click(USE);
        hears("the Monolith takes it", "work.deliver_wide");
        hears("and hums", "monolith.hum");
        check("one hum is enough", pitches("monolith.hum").size() == 1, HEARD);
        until(900, () -> server(() -> Works.of(level().getServer()).byMonolith(level(), c) == null));
        rest(80);
        check("it falls silent when it is done", hums() == 0, hums());

        // Far away nobody else's book is around the head; what is ours always is.
        HEARD.clear();
        server(() -> level().playSound(null, BlockPos.containing(me().position().add(9, 0, 0)), ModRegistry.SOUND_OPEN.get(), SoundSource.PLAYERS, 0.8f, 1));
        hears("the book of somebody else", "grimoire.open");
        check("it is heard from where it is", HEARD.stream().noneMatch(Heard::own), HEARD);
        rest(50);

        // The two great moments.
        HEARD.clear();
        server(() -> {
            data().awakened = false;
            me().getInventory().clearContent();
            Grimoire.awaken(me());
        });
        hears("the book wakes up", "grimoire.awaken_wide");
        look(0, Land.GROUND + 20, 10);
        rest(170);
        HEARD.clear();
        server(() -> {
            var at = me().blockPosition();
            runo.net.Net.near(level(), at, 160, new runo.net.ToClient.Moment(runo.net.ToClient.Scene.DEBT_SETTLED, me().getId(), at, at));
            level().playSound(null, at, ModRegistry.SOUND_DEBT.get(), SoundSource.PLAYERS, 2, 1);
        });
        hears("the debt is paid", "story.debt_settled_wide");
        look(10, Land.GROUND + 24, 20, 20);
        shot("sounds-4-debt");
        rest(240);

        // And the switch turns all of it off.
        HEARD.clear();
        game(() -> runo.Config.SOUNDS.set(false));
        tap(book);
        rest(12);
        tap(book);
        rest(12);
        check("the setting silences it", HEARD.isEmpty(), HEARD);
        game(() -> runo.Config.SOUNDS.set(true));
        leave("heard.txt");
    }

    private static List<Float> louds(String name) {
        synchronized (HEARD) {
            return HEARD.stream().filter(h -> h.name.startsWith(name)).map(Heard::loud).toList();
        }
    }

    /** The bar of that number, from 1, of the sounds or of the music. */
    private static void bar(int row, int n) {
        press(14 + (n - 1) * 11 + 3, 140 + 35 * row + 20);
        rest(3);
    }

    private static String chosen() {
        return runo.Config.SOUNDS.get() + " " + runo.Config.SOUND_VOLUME.get() + " " + runo.Config.MUSIC.get() + " " + runo.Config.MUSIC_VOLUME.get();
    }

    /** How loud it is: as it comes, after a while of the same, and as the player wants it. */
    static void volume() {
        listen();
        int[] was = {runo.Config.SOUND_VOLUME.get(), runo.Config.MUSIC_VOLUME.get()};
        game(() -> {
            runo.Config.SOUND_VOLUME.set(runo.Config.SOUND_VOLUME.getDefault());
            runo.Config.MUSIC_VOLUME.set(runo.Config.MUSIC_VOLUME.getDefault());
        });
        try {
            fresh(BAR);
            page(Page.PLAIN);
            hover(-1, Land.GROUND + 16, -10, 0, Land.GROUND, 0);
            rest(16);
            HEARD.clear();
            look(0.5, Land.height(0, 0) + 1, 0.5);
            click(USE);
            rest(10);
            check("it comes softer than it was recorded", louds("grimoire.draw").size() == 1 && louds("grimoire.draw").get(0) < 0.4f, louds("grimoire.draw"));
            HEARD.clear();
            for (int i = 0; i < 12; i++) {
                tap(code("key.runo.undo"));
                rest(6);
                LinesScene.redo();
                rest(6);
            }
            var all = louds("grimoire.draw");
            check("what comes again and again steps back", all.size() > 10 && all.get(all.size() - 1) < 0.75f * all.get(0), all);
            check("but never away", !all.isEmpty() && all.get(all.size() - 1) > 0.4f * all.get(0), all);
            rest(700);
            HEARD.clear();
            tap(code("key.runo.undo"));
            rest(8);
            check("and after some silence it is itself again", !louds("grimoire.draw").isEmpty() && louds("grimoire.draw").get(0) > 0.93f * all.get(0), louds("grimoire.draw") + " of " + all);
            HEARD.clear();
            server(() -> level().playSound(null, me().blockPosition().offset(24, 0, 0), ModRegistry.SOUND_FINISH.get(), SoundSource.BLOCKS, 2, 1));
            check("a softer one is heard from as far as before", until(20, () -> HEARD.stream().anyMatch(h -> h.name.equals("work.finish") && h.loud < 0.7f && h.reach >= 32)), HEARD);

            pages();
            until(30, () -> MC.screen instanceof runo.client.BookScreen);
            rest(6);
            press(-10, 140);
            rest(14);
            shot("volume-1-comes");
            HEARD.clear();
            bar(0, 3);
            check("a click on a bar is how loud it gets", chosen().equals("true 30 true 70"), chosen());
            check("and it is heard at once", louds("grimoire.note").equals(List.of(0.9f * 0.3f)), HEARD);
            for (int i = 0; i < 4; i++) { // also with the file being written, and read again, on the way
                wheel(1);
                rest(i == 2 ? 17 : 1);
            }
            check("the wheel goes on from there, and loses nothing on the way", chosen().equals("true 70 true 70"), chosen());
            bar(0, 4);
            bar(1, 5);
            check("the music has its own", chosen().equals("true 40 true 50") && louds("grimoire.tone_bow_wide").equals(List.of(0.5f)), chosen() + " " + HEARD);
            point(-30, 60);
            rest(4);
            shot("volume-2-chosen");
            bar(0, 1);
            bar(0, 1);
            check("the last bar goes out", chosen().equals("false 10 true 50"), chosen());
            point(-30, 60);
            rest(16);
            shot("volume-3-off");
            HEARD.clear();
            press(-10, 92);
            rest(10);
            press(-10, 140);
            rest(10);
            check("and then there is silence", HEARD.isEmpty(), HEARD);
            bar(0, 9);
            check("which any other bar ends", chosen().equals("true 90 true 50") && !HEARD.isEmpty(), chosen());
            rest(30);
            var kept = game(() -> java.nio.file.Files.readString(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("runo-client.toml")));
            check("it is kept", kept.contains("soundVolume = 90") && kept.contains("musicVolume = 50"), kept.lines().filter(l -> l.contains("Volume")).toList());
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        } finally {
            game(() -> {
                runo.Config.SOUNDS.set(true);
                runo.Config.SOUND_VOLUME.set(was[0]);
                runo.Config.MUSIC_VOLUME.set(was[1]);
                runo.Config.MUSIC_VOLUME.save();
            });
            leave("volume.txt");
        }
    }

    /** The leaf in every language, in the size that asks the most of it. */
    static void volumeWords() {
        int was = game(() -> MC.options.guiScale().get());
        fresh(BAR);
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        try {
            for (var code : runo.client.Words.all()) {
                game(() -> runo.client.Words.choose(code));
                rest(2);
                pages();
                until(30, () -> MC.screen instanceof runo.client.BookScreen);
                rest(4);
                press(-10, 140);
                rest(14);
                point(-10, 140);
                rest(6);
                shot("volume-tongue-" + code);
                tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
                rest(4);
            }
        } finally {
            game(() -> {
                runo.client.Words.choose("game");
                MC.options.guiScale().set(was);
                MC.resizeDisplay();
            });
        }
    }

    /** Draws a hill in front of where it stands, five steps wider than the brush is at first. */
    private static void hill() {
        hill(0);
    }

    /** The same so many blocks to the south. */
    private static void hill(int z) {
        stand(-20, z - 24, 0.5, Land.height(0, z) + 1, z + 0.5);
        page(Page.MOUNTAIN);
        rest(10);
        if (!wide) {
            down(sneak());
            rest(2);
            for (int i = 0; i < 5; i++) {
                wheel(-1);
                rest(3);
            }
            up(sneak());
            rest(6);
            wide = true;
        }
        button(USE, true);
        rest(2);
        look(0.5, Land.height(0, z) + 9, z + 0.5, 12);
        rest(4);
        button(USE, false);
        until(40, () -> drawn() > 60);
    }

    /** Whether the brush of this scene already has its size. */
    private static boolean wide;

    // ---- the music, and how it changes

    /** Works one after the other: each has another music, called by its own order, and a long one changes on the way. HEAR=file.wav keeps it, and music.txt says when each began. */
    static void music() {
        listen();
        var bar = BAR.clone();
        bar[7] = Page.MOUNTAIN;
        fresh(bar);
        rest(60);
        check("with the book open the next one is already in memory, and no other", until(60, () -> kept().size() == 1), kept());
        System.out.println("[playtest] music read at rest: " + kept());

        // Six works, and between them each is undone, which is a work too.
        var all = new ArrayList<String>();
        server(() -> speed(1, 60));
        for (int i = 0; i < 6; i++) {
            earth();
            hill();
            rest(10);
            int many = drawn();
            server(() -> speed(1, Math.max(20, many / 5))); // no hill is as large as the last one, and what is over in three seconds has no music
            HEARD.clear();
            tap(code("key.runo.execute"));
            check("work " + i + ": the order", until(40, () -> !orders().isEmpty()), names());
            check("work " + i + ": three layers", until(80, () -> played().size() == 3), many + " blocks, " + names());
            if (played().isEmpty()) return;
            var order = orders().get(0);
            var song = song(played().get(0));
            check("the order is played by who plays the music", order.equals(song.equals("march") ? "work.start_wide" : "work.start_" + song), order + " " + played());
            check("the layers are of one music", played().stream().allMatch(l -> song(l).equals(song)), played());
            all.add(song);
            var most = new float[3];
            long t = System.currentTimeMillis();
            check("work " + i + " ends", until(1200, () -> {
                for (int k = 0; k < 3; k++) most[k] = Math.max(most[k], loud(k));
                return server(() -> Works.of(level().getServer()).byBook(me().getUUID()) == null);
            }), "still working");
            double sec = (System.currentTimeMillis() - t) / 1000.0;
            check("and all of it was heard before that, " + many + " blocks in " + sec + " s of music", most[0] > 0.9f && most[1] > 0.9f && most[2] > (sec > 2 ? 0.8f : 0.3f), List.of(most[0], most[1], most[2]));
            rest(50);
            if (i % 2 == 0) {
                HEARD.clear();
                server(() -> speed(1, 15)); // what is taken back is cut, and with these tools it would be over before there is a tune to hear, and then there is none
                tap(code("key.runo.undo"));
                check("and undone, it has its own", until(80, () -> played().size() == 3), played());
                if (played().size() == 3) all.add(song(played().get(0)));
                server(() -> speed(1, 400));
                finish(1200);
                server(() -> speed(1, 60));
                rest(50);
            }
        }
        boolean twice = false;
        for (int i = 1; i < all.size(); i++) twice |= all.get(i).equals(all.get(i - 1)) || i > 1 && all.get(i).equals(all.get(i - 2));
        check("no work has the music of the last two", !twice && all.size() >= 8, all);
        System.out.println("[playtest] the musics, in order: " + all);

        // It lacks a block for a moment, and goes on: the same music, where it was.
        server(() -> speed(1, 8));
        earth();
        hill();
        rest(10);
        HEARD.clear();
        tap(code("key.runo.execute"));
        check("a slower work has music", until(80, () -> played().size() == 3), names());
        var before = state();
        until(200, () -> loud(1) > 0.9f);
        empty();
        check("without blocks it falls silent", until(400, () -> loud(0) == 0 && loud(1) == 0 && loud(2) == 0), loud(0) + " " + loud(1) + " " + loud(2));
        earth();
        check("with blocks it is back", until(60, () -> loud(0) > 0.9f), loud(0));
        check("the same one, that went on meanwhile", state().equals(before) && played().size() == 3, before + " " + state() + " " + played());

        // It lacks a block for longer: it stands still on the list, and goes on by itself once the blocks are there. It is the same work, and has the same music.
        var lost = song(played().get(0));
        empty();
        check("the work stops", until(200, () -> !pitches("work.fail_wide").isEmpty()), names());
        rest(40);
        check("and its music with it", layers() == 0 && drawn() == 0, layers() + " " + drawn());
        shot("music-0-stopped");
        HEARD.clear();
        earth();
        check("with blocks again, it has the same music", until(300, () -> played().size() == 3) && song(played().get(0)).equals(lost), lost + " " + names());

        // A long one: here after one turn instead of three or four, not to wait for a minute.
        game(() -> put("turns", 1));
        server(() -> speed(1, 3)); // the longest music takes 21 s to turn, and none changes with less than 9 s to go
        check("the passage is heard", until(700, () -> !pitches("work.turn").isEmpty()), names());
        var was = song(played().get(0));
        check("and then another music", until(60, () -> played().size() == 6), played());
        var is = song(played().get(3));
        check("it is another one", !is.equals(was), was + " " + is);
        check("the first two layers are there at once", loud(0) > 0.9f && loud(1) > 0.9f, loud(0) + " " + loud(1));
        rest(100);
        check("the one that left is no longer in memory", kept().size() <= 2 && !kept().contains(was), kept() + " after " + was);
        shot("music-1-another");
        server(() -> speed(1, 400));
        check("the work ends", finish(1200), "still working");
        rest(20);
        check("the music gives way to the end", layers() == 0, layers());
        check("only the next one stays in memory", until(100, () -> kept().size() == 1), kept());
        System.out.println("[playtest] music read at the end: " + kept());

        // Three works on the list. Each is put there with a small sound, for nothing begins; the music goes on from one to the next, and there is one end.
        server(() -> speed(1, 8));
        earth();
        hill();
        rest(10);
        HEARD.clear();
        int first = drawn();
        tap(code("key.runo.execute"));
        check("the first has music", until(80, () -> played().size() == 3), first + " blocks, " + queue().stream().map(j -> j.total + " " + j.status).toList() + ", " + names());
        var one = state();
        for (int i = 1; i < 3; i++) {
            hill(i * 40);
            rest(5);
            tap(code("key.runo.execute"));
            int n = i;
            check("number " + (i + 1) + " is put on the list, and heard", until(40, () -> pitches("grimoire.queued").size() == n), names());
        }
        check("nothing begins again, and nothing is undone", orders().size() == 1 && pitches("work.rewind_wide").isEmpty() && pitches("work.rewind").isEmpty(), names());
        check("the three are to be done", server(() -> Works.of(level().getServer()).queue(me().getUUID()).size()) == 3, names());
        earth();
        server(() -> speed(1, 120));
        check("the first is done", until(1200, () -> pitches("work.done").size() == 1), names());
        server(() -> speed(1, 60));
        rest(20);
        check("the music goes on into the second", state().equals(one) && loud(0) > 0.9f && played().size() == 3, one + " " + state() + " " + played());
        check("and no end was heard", pitches("work.finish_wide").isEmpty(), names());
        long since = Long.parseLong(one.split(" ")[1]);
        game(() -> put("from", since - 25_000L)); // as if it had been playing for that much longer
        earth();
        check("the second is done", until(1200, () -> pitches("work.done").size() == 2), names());
        server(() -> speed(1, 8));
        check("what was heard for a while gives way in the third", until(500, () -> played().size() == 6) && !song(played().get(3)).equals(song(played().get(0))), played());
        shot("music-2-list");
        server(() -> speed(1, 400));
        earth();
        check("all is done", finish(1200), "still working");
        rest(20);
        check("one end, for all of them", pitches("work.finish_wide").size() == 1 && layers() == 0, names());

        // How long it takes to read one, from nothing.
        long ms = game(() -> {
            var engine = MC.getSoundManager().soundEngine;
            for (var k : List.copyOf(engine.soundBuffers.cache.keySet())) if (songOf(k.getPath()) != null) engine.soundBuffers.cache.remove(k);
            long t = System.nanoTime();
            var three = java.util.stream.IntStream.range(0, 3).mapToObj(i -> engine.soundBuffers.getCompleteBuffer(Runo.id("sounds/" + layer(songs()[2], i).replace('.', '/') + ".ogg"))).toList();
            three.forEach(java.util.concurrent.CompletableFuture::join);
            return (System.nanoTime() - t) / 1_000_000;
        });
        check("a music is read well within the 1.2 s of its order: " + ms + " ms", ms < 1000, ms);
        rest(60);
        server(() -> speed(1, -1));
        leave("music.txt");
    }

    /** Each of the five musics in a work of some 25 s, from the order to the last note of the end, for whoever records it: HEAR=file.wav, and music.txt says when each began. */
    static void concert() {
        listen();
        var bar = BAR.clone();
        bar[7] = Page.MOUNTAIN;
        for (var song : songs()) {
            fresh(bar);
            earth();
            hill();
            int many = drawn();
            server(() -> speed(1, Math.max(1, many / 25)));
            game(() -> put("next", song));
            rest(60);
            HEARD.clear();
            tap(code("key.runo.execute"));
            long t = System.currentTimeMillis();
            check(song + " begins", until(80, () -> played().size() == 3 && song(played().get(0)).equalsIgnoreCase(song.toString())), played());
            check(song + " ends", finish(900), "still working");
            System.out.println("[playtest] " + song + ": " + many + " blocks in " + (System.currentTimeMillis() - t) / 1000.0 + " s");
            rest(170);
        }
        server(() -> speed(1, -1));
        leave("music.txt");
    }

    private static void empty() {
        server(() -> {
            for (int i = 0; i < 36; i++) if (blocks(i)) me().getInventory().setItem(i, ItemStack.EMPTY);
        });
    }

    private static boolean blocks(int slot) {
        return me().getInventory().getItem(slot).getItem() instanceof net.minecraft.world.item.BlockItem;
    }

    /** What a hill is made of, in the bag, and room for what comes back when it is undone. */
    private static void earth() {
        server(() -> {
            var of = List.of(Items.DIRT, Items.GRASS_BLOCK, Items.DIRT, Items.STONE, Items.DIRT, Items.COBBLESTONE, Items.DIRT);
            for (int i = 0, n = 0; i < 36; i++) if (blocks(i) || me().getInventory().getItem(i).isEmpty()) me().getInventory().setItem(i, n < 21 ? new ItemStack(of.get(n++ % 7), 64) : ItemStack.EMPTY);
        });
    }

    /** The orders to work that were heard. */
    private static List<String> orders() {
        synchronized (HEARD) {
            return HEARD.stream().map(Heard::name).filter(n -> n.startsWith("work.start")).toList();
        }
    }

    /** The layers of music that began, one after the other. */
    private static List<String> played() {
        synchronized (HEARD) {
            return HEARD.stream().map(Heard::name).filter(n -> n.matches("work\\..*(ground|pulse|glory)")).toList();
        }
    }

    /** Which music that layer is of. */
    private static String song(String layer) {
        return layer.contains("_") ? layer.substring(5, layer.indexOf('_')) : "march";
    }

    /** The same for a file, or null when it is no music. */
    private static String songOf(String path) {
        var name = path.replace("sounds/", "").replace(".ogg", "").replace('/', '.');
        return name.matches("work\\..*(ground|pulse|glory)") ? song(name) : null;
    }

    /** The musics that are in the memory of the game. */
    private static java.util.Set<String> kept() {
        return game(() -> {
            var all = new java.util.TreeSet<String>();
            for (var k : MC.getSoundManager().soundEngine.soundBuffers.cache.keySet()) if (songOf(k.getPath()) != null) all.add(songOf(k.getPath()));
            return all;
        });
    }

    private static Object[] songs() {
        try {
            return Class.forName("runo.client.Music$Song").getEnumConstants();
        } catch (ClassNotFoundException x) {
            throw new IllegalStateException(x);
        }
    }

    private static Object field(Object of, String name) {
        try {
            var f = of.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    private static String layer(Object song, int i) {
        try {
            var m = song.getClass().getDeclaredMethod("layer", int.class);
            m.setAccessible(true);
            return (String) m.invoke(song, i);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    private static Object put(String name, Object value) throws ReflectiveOperationException {
        var f = Class.forName("runo.client.Music").getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, value);
        return null;
    }

    /** Which music plays now and since when. */
    private static String state() {
        return game(() -> {
            var c = Class.forName("runo.client.Music");
            var now = c.getDeclaredField("now");
            var from = c.getDeclaredField("from");
            now.setAccessible(true);
            from.setAccessible(true);
            return now.get(null) + " " + from.get(null);
        });
    }

    private static boolean climbs(List<Float> notes) {
        for (int i = 1; i < notes.size(); i++) if (notes.get(i) <= notes.get(i - 1)) return false;
        return true;
    }

    /** How many layers of the music there are. */
    private static int layers() {
        return (int) java.util.stream.IntStream.range(0, 3).filter(i -> loud(i) >= 0).count();
    }

    /** How loud that layer is now; -1 when there is none. */
    private static float loud(int layer) {
        return game(() -> {
            var f = Class.forName("runo.client.Music").getDeclaredField("LAYERS");
            f.setAccessible(true);
            var l = ((net.minecraft.client.resources.sounds.SoundInstance[]) f.get(null))[layer];
            return l == null ? -1f : l.getVolume() / (runo.Config.MUSIC_VOLUME.get() / 100f); // of what was chosen
        });
    }

    private static int hums() {
        return game(() -> {
            var f = Class.forName("runo.client.Chime").getDeclaredField("HUMS");
            f.setAccessible(true);
            return ((java.util.Map<?, ?>) f.get(null)).size();
        });
    }
}
