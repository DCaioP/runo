package runo.playtest;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import runo.book.Page;
import runo.client.Words;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import static runo.playtest.Hands.*;
import static runo.playtest.LinesScene.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The lines beside the view that say what each button does: every rune, every way it can be in, on both sides of the screen, and that the one that is used answers. */
final class KeysScene {
    private static final Page[] BAR = {Page.TRAIL, Page.COMPASS, Page.RIVER, Page.MOSS, Page.PLATE, Page.STAKE, Page.SEED, Page.PLUMB, Page.SLOPE},
            MORE = {Page.SPROUT, Page.WELL, Page.MOUNTAIN, Page.PLAIN, Page.WIND, Page.PEBBLE, Page.RAIN, Page.TIDE, Page.LINK};

    /** What is done with every one of them, once it is there. */
    private interface Look {
        void at(String name);
    }

    private KeysScene() {}

    // ---- what is on the screen

    private static Object get(Object of, String name) throws ReflectiveOperationException {
        var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of instanceof Class<?> ? null : of);
    }

    private static double now() {
        return (double) kept("ClientBook", "seconds");
    }

    private static void put(String type, String name, Object to) {
        game(() -> {
            var f = Class.forName("runo.client." + type).getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, to);
            return null;
        });
    }

    /** The lines there are now, or those that are being done. */
    private static List<String> rows(boolean lit) {
        return game(() -> {
            var l = new ArrayList<String>();
            for (var x : (List<?>) get(Class.forName("runo.client.Hints"), "lines"))
                if (!lit || now() - (double) get(x, "done") < 0.12) l.add((String) get(get(x, "row"), "id"));
            return l;
        });
    }

    /** Shows it anew, and waits until it stands still. */
    private static void anew() {
        put("Hints", "since", game(() -> now() - 0.1));
        rest(12);
    }

    /** Whatever does not fit: a word cut or on two lines, a panel out of the screen, or over the bill or the crosshair. */
    private static List<String> wrong(int spare) {
        return game(() -> {
            var no = new ArrayList<String>();
            int w = MC.getWindow().getGuiScaledWidth(), h = MC.getWindow().getGuiScaledHeight();
            var type = Class.forName("runo.client.Hints");
            int most = (int) get(type, "WORDS");
            for (var x : (List<?>) get(type, "lines")) {
                var says = ((net.minecraft.network.chat.Component) get(get(x, "row"), "says")).getString();
                if (MC.font.width(says) > most) no.add(MC.font.width(says) + " of " + most + ": " + says);
                if (says.contains("runo.") || says.contains("%")) no.add("not said: " + says);
            }
            var at = (int[]) get(type, "seen");
            if (at[2] == 0) no.add("nothing is seen");
            if (at[0] < 0 || at[1] < 0 || at[0] + at[2] > w || at[1] + at[3] > h * 11 / 20) no.add("out of its place: " + java.util.Arrays.toString(at) + " of " + w + " x " + h);
            if (at[0] < w / 2 + 12 && at[0] + at[2] > w / 2 - 12) no.add("over the crosshair: " + java.util.Arrays.toString(at));
            if (at[2] > 200) no.add("too wide: " + at[2]);
            if (at[4] > spare) no.add("no room for " + at[4] + " lines");
            return no;
        });
    }

    /** That button goes down now and is held: which line answers. */
    private static void held(String what, int button, String line, int ticks) {
        button(button, true);
        rest(ticks);
        var on = rows(true);
        button(button, false);
        check(what + " lights " + line, on.contains(line), on + " of " + rows(false));
        rest(12);
    }

    private static void turned(String what, int by, String line) {
        wheel(by);
        var on = rows(true);
        check(what + " lights " + line, on.contains(line), on + " of " + rows(false));
        rest(10);
    }

    // ---- everything there is

    /** From where three points on the land are not behind one another. */
    private static void above() {
        hover(0.5, Land.height(0, 0) + 9, -15.5, 0.5, Land.height(0, 0) + 1, 0.5);
    }

    private static void ground() {
        fresh(BAR);
        server(() -> {
            for (int i = 0; i < 9; i++) data().pages.setStackInSlot(9 + i, new ItemStack(ModRegistry.PAGES.get(MORE[i]).get()));
            data().changed();
        });
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        for (var one : List.of("fold", "way", "shape", "ramp", "moss", "sown", "rain", "sculpt", "plain", "heap", "grove", "turn")) put("Gesture", one, 0);
        put("Gesture", "whole", false);
        put("Gesture", "dry", false);
        rest(4);
    }

    /** Every rune as it comes, and then every other way it can be in. */
    private static void all(Look l) {
        ground();
        for (var bar : List.of(BAR, MORE)) for (var p : bar) {
            if (p == Page.TRAIL) continue;
            page(p);
            l.at(p.name().toLowerCase(Locale.ROOT));
        }
        put("Gesture", "whole", true);
        page(Page.SPROUT);
        l.at("sprout-whole");
        put("Gesture", "whole", false);
        put("Gesture", "sculpt", 3);
        page(Page.PEBBLE);
        l.at("pebble-roughen");
        put("Gesture", "rain", 3);
        page(Page.RAIN);
        l.at("rain-landslide");
        put("Gesture", "ramp", 1);
        page(Page.SLOPE);
        l.at("slope-steps");
        put("Gesture", "sown", 3);
        page(Page.SEED);
        l.at("seed-reap");
        put("Gesture", "fold", 1);
        page(Page.PLUMB);
        l.at("plumb-mirror");
        click(USE);
        rest(8);
        l.at("plumb-mirror-stands");
        click(HIT);
        put("Gesture", "fold", 0);
        // Some blocks picked, and then from one to the other.
        server(() -> {
            data().palette.clear();
            data().palette.addAll(List.of(Blocks.STONE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.GRAVEL.defaultBlockState()));
            data().changed();
        });
        page(Page.MOSS);
        rest(6);
        l.at("moss-picked");
        put("Gesture", "moss", 4);
        rest(2);
        l.at("moss-gradient");
        put("Gesture", "moss", 0);
        // An area, and a copy of it.
        int g = Land.height(20, 18);
        runo.net.Net.toServer(new runo.net.ToServer.Select(new BoundingBox(16, g, 14, 24, g + 8, 21)));
        page(Page.STAKE);
        rest(6);
        l.at("stake-marked");
        page(Page.PLATE);
        click(HIT);
        until(20, () -> data().plan != null);
        rest(6);
        l.at("plate-copied");
        put("Gesture", "grove", 1);
        rest(2);
        l.at("plate-grove");
        put("Gesture", "grove", 0);
        // The shapes that are made of lines, and the two lines of a surface.
        above();
        page(Page.COMPASS);
        put("Gesture", "shape", 1);
        rest(2);
        l.at("compass-wall");
        put("Gesture", "shape", 9);
        rest(2);
        l.at("compass-surface");
        post(-4.5, -4.5);
        post(1.5, -5.5);
        post(6.5, -3.5);
        rest(8);
        l.at("compass-surface-first");
        toPoint(2);
        click(USE);
        rest(4);
        post(-3.5, 4.5);
        post(3.5, 5.5);
        rest(8);
        l.at("compass-surface-second");
        tap(code("key.runo.clear"));
        put("Gesture", "shape", 1);
        rest(4);
        post(-4.5, -4.5);
        post(1.5, -5.5);
        post(6.5, -3.5);
        rest(8);
        l.at("compass-wall-points");
        tap(code("key.runo.clear"));
        put("Gesture", "shape", 0);
        page(Page.RIVER);
        post(-4.5, -4.5);
        post(1.5, -5.5);
        rest(8);
        l.at("river-points");
        tap(code("key.runo.clear"));
        page(Page.TRAIL);
        rest(4);
        l.at("trail");
        for (int way = 0; way < 2; way++) {
            put("Gesture", "way", way);
            rest(2);
            post(-4.5, -4.5);
            post(1.5, -5.5);
            post(6.5, -3.5);
            rest(8);
            l.at(way == 0 ? "trail-points" : "trail-bridge-points");
            tap(code("key.runo.clear"));
            rest(4);
        }
        put("Gesture", "way", 0);
        // By hand: nothing in it, a block, the spyglass, and a tool of the book.
        server(() -> {
            data().tools.setStackInSlot(1, new ItemStack(ModRegistry.SPYGLASS.get()));
            data().changed();
            me().getInventory().setItem(4, new ItemStack(Items.BRICKS, 40));
        });
        look(1.5, Land.height(1, 1) + 1, 1.5);
        click(PICK);
        rest(8);
        l.at("by-hand");
        page(Page.TRAIL);
        tap(code("key.runo.tools"));
        rest(6);
        l.at("tool");
        tap(code("key.runo.tools"));
        rest(4);
    }

    private static final int PICK = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;

    /** Each of them, seen on both sides; then the buttons. */
    static void run() {
        game(() -> Words.choose("en_us"));
        all(name -> {
            put("Hints", "right", false);
            anew();
            var no = wrong(0);
            check("the lines of " + name + " are all there: " + rows(false), no.isEmpty(), no);
            shot("keys-" + name);
        });
        presses();
        side();
        put("Hints", "right", false);
        game(() -> Words.choose("game"));
    }

    /** With the bill under it, on the right. */
    private static void side() {
        ground();
        put("Hints", "right", true);
        for (var p : List.of(Page.TRAIL, Page.PLATE, Page.MOSS, Page.PLUMB)) {
            page(p);
            anew();
            check("on the right, the lines of " + p, wrong(1).isEmpty(), wrong(1));
            shot("keys-right-" + p.name().toLowerCase(Locale.ROOT));
        }
        page(Page.TRAIL);
        above();
        post(-4.5, -4.5);
        post(1.5, -5.5);
        post(6.5, -3.5);
        anew();
        check("on the right, with points in the hand", wrong(2).isEmpty(), wrong(2));
        shot("keys-right-points");
        toPoint(2);
        click(USE);
        until(40, () -> drawn() > 5);
        rest(10);
        anew();
        shot("keys-right-bill");
        check("on the right, over the bill", wrong(9).isEmpty() || wrong(9).equals(List.of("nothing is seen")), wrong(9));
        put("Hints", "right", false);
    }

    private static void presses() {
        ground();
        above();
        page(Page.TRAIL);
        anew();
        at(-4.5, -4.5, 5);
        rest(2);
        button(USE, true);
        rest(2);
        shot("keys-lit-post");
        check("a click with the trail lights the post", rows(true).contains("post"), rows(true));
        button(USE, false);
        rest(12);
        check("and then its lines are those of a line with points", rows(false).contains("one_more"), rows(false));
        post(1.5, -5.5);
        post(6.5, -3.5);
        rest(12);
        // On the land, on the line, on a point, on the last one, beside them.
        toPoint(1);
        rest(4);
        button(USE, true);
        rest(8);
        check("held on a point", rows(true).contains("move"), rows(true));
        shot("keys-lit-move");
        button(USE, false);
        rest(12);
        toPoint(1);
        rest(4);
        wheel(1);
        check("the wheel on a point", rows(true).contains("height"), rows(true));
        shot("keys-lit-height");
        rest(20);
        down(sneak());
        rest(3);
        wheel(1);
        check("the wheel, sneaking", rows(true).contains("width"), rows(true));
        shot("keys-lit-width");
        rest(12);
        up(sneak());
        rest(6);
        above();
        var mid = game(() -> {
            var way = (List<?>) get(Class.forName("runo.client.Gesture"), "middle");
            var at = (int[]) get(Class.forName("runo.client.Lines"), "steps");
            return (net.minecraft.world.phys.Vec3) way.get((at[0] + at[1]) / 2);
        });
        look(mid.x, mid.y, mid.z, 6);
        rest(6);
        shot("keys-on-the-line");
        rest(20); // a game that lags runs many ticks at once, and a click would last as long as a hold
        if (until(20, () -> kept("Lines", "lit") != null && lit() < 0)) held("a click on the line", USE, "between", 2);
        else check("the pointer is on the line", false, kept("Lines", "lit"));
        toPoint(1);
        rest(4);
        held("the left button on a point", HIT, "remove", 2);
        at(-1.5, 6.5, 6);
        rest(4);
        held("the left button beside them", HIT, "last_back", 2);
        toPoint((int) game(() -> ((List<?>) kept("Gesture", "path")).size()) - 1);
        rest(4);
        shot("keys-on-the-last");
        rest(20);
        held("a click on the last point", USE, "done", 2);
        tap(code("key.runo.clear"));

        page(Page.PLAIN);
        look(1.5, Land.height(1, 1) + 1, 1.5);
        anew();
        held("the hand on the land", USE, "level", 6);
        until(20, () -> drawn() > 0);
        rest(16);
        check("with something drawn, the left button takes it back", rows(false).contains("rub"), rows(false));
        held("the left button on the drawing", HIT, "rub", 4);
        tap(code("key.runo.clear"));

        page(Page.COMPASS);
        put("Gesture", "shape", 3);
        look(1.5, Land.height(1, 1) + 1, 1.5);
        anew();
        button(USE, true);
        rest(8);
        look(5.5, Land.height(5, 3) + 1, 3.5, 4);
        check("a drag with the compass", rows(true).contains("shape"), rows(true));
        wheel(1);
        check("and the wheel meanwhile", rows(true).containsAll(List.of("tall", "shape")), rows(true));
        shot("keys-lit-drag-wheel");
        button(USE, false);
        rest(6);
        tap(code("key.runo.clear"));

        page(Page.MOSS);
        look(1.5, Land.height(1, 1) + 1, 1.5);
        anew();
        held("a block picked", HIT, "pick", 2);
        until(20, () -> !data().palette.isEmpty());
        rest(8);
        down(sneak());
        rest(3);
        held("and all forgotten", HIT, "forget", 2);
        up(sneak());

        page(Page.WIND);
        anew();
        down(code("key.runo.mode"));
        rest(2);
        check("the mode key", rows(true).contains("stronger"), rows(true));
        shot("keys-lit-mode");
        up(code("key.runo.mode"));
        rest(6);
        // The lines come in one after the other, or all at once for whoever wants no effects.
        int effects = runo.Config.EFFECTS.get();
        page(Page.MOSS);
        for (int much : new int[]{100, 0}) {
            game(() -> runo.Config.EFFECTS.set(much));
            rest(12);
            put("Hints", "page", null);
            film("keys-coming-" + much, 5, 1);
        }
        game(() -> runo.Config.EFFECTS.set(effects));
        // Whoever put the button on a key sees the key.
        var use = MC.options.keyUse;
        var was = use.getKey();
        game(() -> {
            use.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_F));
            net.minecraft.client.KeyMapping.resetMapping();
        });
        anew();
        shot("keys-other-key");
        // And whoever sneaks with Ctrl sees Ctrl.
        var low = MC.options.keyShift;
        var before = low.getKey();
        game(() -> {
            low.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL));
            net.minecraft.client.KeyMapping.resetMapping();
        });
        page(Page.TRAIL);
        anew();
        shot("keys-ctrl");
        game(() -> low.setKey(before));
        game(() -> {
            use.setKey(was);
            net.minecraft.client.KeyMapping.resetMapping();
        });
        rest(4);
    }

    /** The same lines in every language, where the screen is smallest: at 1920 x 1080 and scale 4. Nothing may be cut, or go to a second line. */
    static void words() {
        var full = List.of("trail-points", "plate-copied", "compass-surface-second", "seed-reap", "river-points");
        var no = new TreeSet<String>();
        var scale = MC.options.guiScale().get();
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        check("the screen is as small as it gets", (int) MC.getWindow().getGuiScale() == 4 && MC.getWindow().getGuiScaledWidth() <= 480, MC.getWindow().getGuiScale() + ", " + MC.getWindow().getGuiScaledWidth());
        all(name -> {
            for (var code : Words.all()) {
                game(() -> Words.choose(code));
                for (boolean right : new boolean[]{false, true}) {
                    if (right && !full.contains(name)) continue;
                    put("Hints", "right", right);
                    rest(2);
                    put("Hints", "since", game(() -> now() - 0.6));
                    rest(8);
                    for (var x : wrong(2)) no.add(code + ", " + name + (right ? ", on the right" : "") + ": " + x);
                    if (full.contains(name)) shot("keys-words-" + name + "-" + code + (right ? "-right" : ""));
                }
            }
        });
        for (var code : Words.all()) {
            var bad = no.stream().filter(s -> s.startsWith(code)).toList();
            check("no line is cut in " + code, bad.isEmpty(), bad);
        }
        put("Hints", "right", false);
        game(() -> {
            Words.choose("game");
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        rest(4);
    }
}
