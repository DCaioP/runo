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
    /** What reached the ears. */
    private record Heard(String name, float pitch, boolean own) {}

    /** Everything that was heard and when, to find it again in the recording. */
    private static final List<String> TOLD = Collections.synchronizedList(new ArrayList<>());

    private static final List<Heard> HEARD = Collections.synchronizedList(new ArrayList<>());
    private static final SoundEventListener EAR = (s, all) -> {
        if (!s.getLocation().getNamespace().equals(Runo.ID)) return;
        var h = new Heard(s.getLocation().getPath(), s instanceof TickableSoundInstance ? 1 : s.getPitch(), s.isRelative());
        HEARD.add(h);
        TOLD.add(System.currentTimeMillis() + " " + h.name + " " + h.pitch);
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
                        if (List.of("work.ground", "work.pulse", "work.glory").contains(at.getPath()) && bytes != 921_600 * 4) wrong.add(s.getLocation() + " does not turn round in time: " + bytes);
                        if (placed && ears != 1 || at.getPath().endsWith("_wide") && ears != 2 || bytes < 20_000) wrong.add(s.getLocation() + " " + ears + " " + bytes);
                    } catch (Exception x) {
                        wrong.add(s.getLocation() + " " + x);
                    }
                }
            }
            return many;
        });
        check("the game reads all " + n + " files, with the ears each needs", n > 90 && wrong.isEmpty(), wrong);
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

    static void run() {
        game(() -> {
            for (var s : SoundSource.values()) WAS.put(s, MC.options.getSoundSourceOptionInstance(s).get());
            for (var s : SoundSource.values()) MC.options.getSoundSourceOptionInstance(s).set(s == SoundSource.MUSIC || s == SoundSource.AMBIENT ? 0.0 : 1.0);
            MC.getSoundManager().stop();
            MC.getSoundManager().addListener(EAR);
        });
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
        for (int i = 0; i < 4; i++) {
            tap(code("key.runo.undo"));
            rest(4);
        }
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
        hears("a small work begins", "work.start_wide");
        finish(400);
        hears("and ends in a low voice", "work.done");
        check("with no music, and not as a great one", pitches("work.ground").isEmpty() && pitches("work.finish_wide").isEmpty(), HEARD);
        rest(50);
        tap(code("key.runo.undo"));
        finish(400);
        rest(50);

        // The work, a hill: a blow, the earth, a melody that climbs with it, and the name.
        stand(-20, -24, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.MOUNTAIN);
        rest(10);
        down(sneak());
        rest(2);
        for (int i = 0; i < 5; i++) {
            wheel(-1);
            rest(3);
        }
        up(sneak());
        rest(6);
        button(USE, true);
        rest(2);
        look(0.5, Land.height(0, 0) + 9, 0.5, 12);
        rest(4);
        button(USE, false);
        until(40, () -> drawn() > 60);
        shot("sounds-1-hill");
        rest(30);
        HEARD.clear();
        tap(code("key.runo.execute"));
        hears("the order", "work.start_wide");
        check("music follows it, in three layers", until(80, () -> music() == 3), music());
        until(400, () -> loud(2) > 0.9f);
        check("and has grown to its height before the end", loud(0) > 0.9f && loud(1) > 0.9f && loud(2) > 0.9f, loud(0) + " " + loud(1) + " " + loud(2));
        check("the work ends", finish(900), "still working");
        hears("the end", "work.finish_wide");
        rest(10);
        check("the music gives way to it", music() == 0, music());
        check("the end is heard once", pitches("work.finish_wide").size() == 1 && pitches("work.finish").isEmpty(), HEARD);
        check("the earth is heard from thirty blocks away", !pitches("work.land").isEmpty(), HEARD);
        notes = song();
        check("the blocks sing, in tune", notes.size() > 5 && Collections.max(notes) > 1.4f && notes.stream().allMatch(SoundScene::tuned), notes);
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
        game(() -> { // a Callable, for the file may fail
            runo.Config.SOUNDS.set(true);
            MC.getSoundManager().removeListener(EAR);
            WAS.forEach((s, v) -> MC.options.getSoundSourceOptionInstance(s).set(v));
            java.nio.file.Files.write(OUT.resolve("heard.txt"), TOLD);
            return null;
        });
    }

    private static boolean climbs(List<Float> notes) {
        for (int i = 1; i < notes.size(); i++) if (notes.get(i) <= notes.get(i - 1)) return false;
        return true;
    }

    /** How many layers of the music there are. */
    private static int music() {
        return (int) java.util.stream.IntStream.range(0, 3).filter(i -> loud(i) >= 0).count();
    }

    /** How loud that layer is now; -1 when there is none. */
    private static float loud(int layer) {
        return game(() -> {
            var f = Class.forName("runo.client.Music").getDeclaredField("LAYERS");
            f.setAccessible(true);
            var l = ((net.minecraft.client.resources.sounds.SoundInstance[]) f.get(null))[layer];
            return l == null ? -1f : l.getVolume();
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
