package runo.playtest;

import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import runo.Config;
import runo.client.GuideScreen;
import runo.client.Words;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.function.BooleanSupplier;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Does every lesson of the guide with its hands, on the leaf where it is taught, and tries every rune on its little piece of land. */
final class LessonScene {
    private LessonScene() {}

    // ---- the lesson that is open

    static Object field(Object o, String name) {
        try {
            for (Class<?> c = o instanceof Class<?> k ? k : o.getClass(); c != null; c = c.getSuperclass())
                for (var f : c.getDeclaredFields())
                    if (f.getName().equals(name)) {
                        f.setAccessible(true);
                        return f.get(o);
                    }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalArgumentException(name);
    }

    static Object call(Object o, String name, Object... with) {
        try {
            for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
                for (var m : c.getDeclaredMethods())
                    if (m.getName().equals(name) && m.getParameterCount() == with.length) {
                        m.setAccessible(true);
                        return m.invoke(o, with);
                    }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalArgumentException(name);
    }

    /** The guide, in whichever of the two books is open. */
    private static Object guide() {
        if (MC.screen instanceof GuideScreen) return field(MC.screen, "guide");
        for (var e : ((java.util.Map<?, ?>) field(MC.screen, "readings")).entrySet()) if (e.getKey().toString().equals("GUIDE")) return e.getValue();
        throw new IllegalStateException("no guide in " + MC.screen);
    }

    private static Object lesson() {
        return game(() -> call(guide(), "lesson"));
    }

    private static int step() {
        var l = lesson();
        return game(() -> (int) field(l, "step"));
    }

    private static boolean done() {
        var l = lesson();
        return game(() -> (boolean) field(l, "done"));
    }

    private static double left() {
        return (MC.screen.width - 288) / 2.0 + 157;
    }

    private static double top() {
        return (MC.screen.height - 226) / 2.0 + 14 + 13;
    }

    private static void to(double x, double y) {
        if (MC.screen instanceof GuideScreen) {
            point(left() + x, top() + y);
            return;
        }
        // A pack may show this screen leaning, so the pointer is moved until the lesson says that it is there.
        var l = lesson();
        double px = cursorX, py = cursorY;
        for (int i = 0; i < 9; i++) {
            float dx = game(() -> (float) field(l, "mx")), dy = game(() -> (float) field(l, "my"));
            if (i > 0 && Math.hypot(x - dx, y - dy) < 0.7) return;
            point(px += x - dx, py += y - dy);
            rest(1);
        }
    }

    /** The top of a column of its land. */
    private static void over(int x, int z) {
        over(x, z, "high");
    }

    /** The same, on the face of the water: its bottom may be hidden by the bank in front of it. */
    private static void afloat(int x, int z) {
        over(x, z, "pool");
    }

    private static void over(int x, int z, String what) {
        var l = lesson();
        var p = game(() -> {
            var high = (int[][]) field(field(l, "land"), what);
            return (Vector3f) call(l, "where", x + 0.5f, high[x][z] + 0f, z + 0.5f);
        });
        to(p.x, p.y);
    }

    private static void drag(int b, Runnable from, Runnable... way) {
        from.run();
        button(b, true);
        rest(2);
        for (var w : way) {
            w.run();
            rest(1);
        }
        rest(1);
        button(b, false);
        rest(2);
    }

    /** Back to the contents. */
    private static void front() {
        if (lesson() != null) to(-40, 40); // over the land the wheel may be for something else
        while ((int) game(() -> (int) field(guide(), "spread")) > 0) wheel(1);
    }

    /** Opens a chapter by its line in the contents, wherever that is. */
    static void open(String id) {
        front();
        rest(14);
        var at = game(() -> line(id));
        check("the contents have a line for " + id, at != null, null);
        if (at == null) return;
        point((MC.screen.width - 288) / 2.0 + at[0], (MC.screen.height - 226) / 2.0 + at[1]);
        rest(1);
        click(HIT);
        rest(2);
        to(-60, 190);
    }

    /** Where that line is on the first two leaves of the guide, from the corner of the book; null if it is not on them. */
    static int[] line(String id) {
        var leaves = (List<?>) field(guide(), "leaves");
        for (int side = 0; side < 2; side++) {
            int y = 14;
            for (var row : (List<?>) leaves.get(side)) {
                if (("runo.guide." + id).equals(field(row, "place"))) return new int[]{(side == 0 ? 14 : 157) + 40, y + 5};
                y += (int) field(row, "high");
            }
        }
        return null;
    }

    private static void expect(String what, int step) {
        check(what, until(80, () -> step() >= step), step());
    }

    private static void finished(String id) {
        check(id + " is done", until(260, LessonScene::done), step());
        rest(18);
        shot("lesson-" + id + "-9-done");
        check(id + " is remembered", game(() -> List.of(Config.LESSONS.get().split(",")).contains(id)), Config.LESSONS.get());
    }

    static void begin() {
        game(() -> {
            Words.choose(System.getProperty("runo.playtest.tongue", "pt_br"));
            Config.LESSONS.set("");
            MC.options.guiScale().set(4); // the most the window takes: 3 in the usual one, 4 from 1920x1080 up
            MC.resizeDisplay();
        });
        give(new ItemStack(ModRegistry.PRIMER.get()));
        stand(-10, -14, 0, Land.GROUND + 30, 30);
        rest(5);
        game(() -> GuideScreen.open());
        rest(1);
        front(); // it opens where the scene before this one left it
    }

    static void end() {
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(2);
        game(() -> Words.choose("game"));
    }

    // ---- the seven first steps

    static void lessonsA() {
        begin();
        film("lesson-0-written", 6, 5);
        rest(30);
        shot("lesson-0-contents");
        // The letters of one leaf fly off while the next one is written.
        var first = game(() -> line("start"));
        point((MC.screen.width - 288) / 2.0 + first[0], (MC.screen.height - 226) / 2.0 + first[1]);
        click(HIT);
        film("lesson-0-turn", 9, 2);
        rest(20);
        shot("lesson-start-0");
        rest(50);
        film("lesson-start-1-hint", 2, 12);
        for (int i = 0; i < 260 && !done(); i++) {
            over(2 + i % 6, 1 + i / 6 % 6);
            if (i == 20) shot("lesson-start-2");
        }
        finished("start");

        open("shard");
        rest(34);
        shot("lesson-shard-0");
        crystal(0);
        rest(8);
        shot("lesson-shard-1-small");
        check("a small crystal gives nothing", step() == 0, step());
        crystal(1);
        rest(6);
        shot("lesson-shard-2-none");
        rest(6);
        crystal(5);
        expect("the second big one has the shard", 1);
        rest(24);
        shot("lesson-shard-3-found");
        to(58, 42);
        click(HIT);
        finished("shard");

        open("book");
        rest(34);
        shot("lesson-book-0");
        rest(40);
        shot("lesson-book-0-hint");
        drag(HIT, () -> to(96, 74), () -> to(80, 66), () -> to(64, 56), () -> to(50, 50));
        shot("lesson-book-1-flash");
        expect("the shard wakes the book", 1);
        rest(20);
        shot("lesson-book-1");
        click(HIT);
        expect("the button makes it float", 2);
        rest(24);
        shot("lesson-book-2");
        int book = code("key.runo.book");
        tap(book);
        expect("the key closes it", 3);
        rest(14);
        shot("lesson-book-3");
        tap(book);
        finished("book");

        open("rune");
        rest(34);
        shot("lesson-rune-0");
        to(58, 50);
        pages();
        expect("the key opens the pages", 1);
        rest(16);
        shot("lesson-rune-1");
        // Touching it and then the place works as well as dragging it.
        to(34, 88);
        click(HIT);
        to(17, 22);
        rest(2);
        shot("lesson-rune-1-carried");
        click(HIT);
        expect("the rune goes to the bar", 2);
        drag(HIT, () -> to(82, 88), () -> to(50, 70), () -> to(17, 57));
        expect("the pickaxe goes to the tools", 3);
        rest(20);
        shot("lesson-rune-3");
        tap(GLFW.GLFW_KEY_1);
        finished("rune");
        end();
    }

    static void lessonsB() {
        begin();
        open("energy");
        rest(34);
        shot("lesson-energy-0");
        to(91, 70);
        click(USE);
        rest(4);
        shot("lesson-energy-0-given");
        expect("one shard goes in", 1);
        rest(14);
        for (int i = 0; i < 2; i++) {
            click(USE);
            rest(14);
        }
        finished("energy");

        open("draw");
        rest(34);
        shot("lesson-draw-0");
        drag(USE, () -> over(8, 8), () -> over(6, 6), () -> over(4, 5), () -> over(3, 4), () -> over(4, 3), () -> over(5, 2), () -> over(6, 3));
        expect("the stroke is drawn", 1);
        rest(12);
        shot("lesson-draw-1");
        int sneak = MC.options.keyShift.getKey().getValue();
        down(sneak);
        wheel(1);
        wheel(1);
        up(sneak);
        expect("the wheel changes the brush", 2);
        rest(10);
        shot("lesson-draw-2");
        drag(HIT, () -> over(6, 6), () -> over(5, 5));
        expect("the other button takes some of it back", 3);
        rest(10);
        shot("lesson-draw-3");
        tap(code("key.runo.undo"));
        finished("draw");

        open("work");
        rest(34);
        shot("lesson-work-0");
        tap(code("key.runo.execute"));
        rest(20);
        shot("lesson-work-1");
        check("the work ends", until(200, () -> step() >= 2), step());
        rest(20);
        shot("lesson-work-2");
        tap(code("key.runo.undo"));
        rest(12);
        shot("lesson-work-2-undo");
        finished("work");
        // On to the rest of the chapter, and back to the contents by the path at the foot.
        while ((int) game(() -> (int) field(guide(), "spread")) > 0) wheel(1);
        rest(50);
        shot("lesson-9-contents");
        end();
    }

    private static void crystal(int i) {
        var l = lesson();
        var p = game(() -> {
            var all = (int[][]) field(l, "CRYSTALS");
            return (Vector3f) call(l, "where", all[i][0] + 0.5f, 1.35f, all[i][1] + 0.5f);
        });
        to(p.x, p.y);
        click(HIT);
    }

    /** Whether everything that is said beside a scene has room, in every language. */
    static void words() {
        begin();
        for (var code : Words.all()) {
            var bad = game(() -> {
                Words.choose(code);
                var lesson = Class.forName("runo.client.Lesson");
                var size = lesson.getDeclaredMethod("size", net.minecraft.network.chat.Component.class);
                var lines = lesson.getDeclaredMethod("size", List.class);
                size.setAccessible(true);
                lines.setAccessible(true);
                var font = MC.font;
                var no = new java.util.TreeSet<String>();
                var all = net.minecraft.locale.Language.getInstance();
                for (var key : all.getLanguageData().keySet()) {
                    if (!key.matches("runo\\.lesson\\.[a-z]+\\..+")) continue;
                    var text = Words.fill(key, net.minecraft.network.chat.Style.EMPTY);
                    float k = (float) size.invoke(null, text);
                    if (k < 0.78f) no.add(key + " " + k + " " + text.getString());
                    if (text.getString().contains("{")) no.add(key + " is not filled in: " + text.getString());
                }
                var hints = Class.forName("runo.client.Hints"); // and what the buttons do in the scenes of the runes, each line beside its picture
                for (var what : new Object[]{runo.book.Page.values(), new String[]{"mirrored", "steps", "grove", "reap"}}) for (var one : (Object[]) what) {
                    var of = hints.getDeclaredMethod("of", one instanceof String ? String.class : runo.book.Page.class);
                    of.setAccessible(true);
                    float k = (float) lines.invoke(null, of.invoke(null, one));
                    if (k < 0.78f) no.add("the lines of " + one + " " + k);
                }
                if (font.width(all.getOrDefault("runo.lesson.yours")) > 117 - 46) no.add(all.getOrDefault("runo.lesson.yours"));
                if (font.width(all.getOrDefault("runo.lesson.done") + "  " + all.getOrDefault("runo.lesson.again")) > 117) no.add(all.getOrDefault("runo.lesson.done"));
                if (font.width(all.getOrDefault("runo.bill.cuts").replace("%s", "99") + "  " + all.getOrDefault("runo.bill.fills").replace("%s", "99")) > 117 * 1.25f) no.add(all.getOrDefault("runo.bill.cuts"));
                for (var key : List.of("runo.screen.bar", "runo.screen.tools", "runo.screen.link.title", "runo.screen.tab.draft", "runo.screen.tab.plans", "runo.screen.plans.files")) if (font.width(all.getOrDefault(key)) > 117 - 14) no.add(all.getOrDefault(key));
                if (font.width(all.getOrDefault("runo.screen.tools")) + 14 + font.width("435/s") > 117) no.add(all.getOrDefault("runo.screen.tools") + " and the pace");
                for (var key : List.of("need", "none", "how", "page")) { // between the title and the inventory
                    var said = Words.fill("runo.screen.link." + key, net.minecraft.network.chat.Style.EMPTY);
                    int rows = font.split(said, 117).size();
                    if (rows > (key.equals("page") ? 2 : 3)) no.add(rows + " rows: " + said.getString());
                }
                if (font.width(all.getOrDefault("runo.screen.guide.back")) > 50) no.add(all.getOrDefault("runo.screen.guide.back"));
                // The panel in the corner and the list of blocks: how wide each may be before it has to be written too small, or is cut.
                var most = new java.util.LinkedHashMap<String, Integer>(java.util.Map.of("runo.hud.blocks", 208, "runo.hud.missing", 208, "runo.hud.missing.kinds", 208, "runo.hud.halted", 156, "runo.hud.resume", 156,
                        "runo.bill.loose", 160, "runo.screen.bill.change", 190, "runo.screen.bill.green", 190, "runo.screen.choose.any", 103));
                most.put("runo.screen.family", 134);
                most.putAll(java.util.Map.of("runo.hud.cancel", 156, "runo.hud.enqueue", 156, "runo.hud.queue", 100, "runo.hud.queue.kept", 156, "runo.hud.queue.tired", 193, "runo.screen.queue", 103, "runo.screen.queue.all", 85, "runo.screen.queue.next", 110));
                most.forEach((key, wide) -> {
                    var said = net.minecraft.network.chat.Component.translatable(key, key.contains("missing") || key.contains("halted") ? 100 : "N", 9);
                    if (font.width(said) > wide) no.add(font.width(said) + " of " + wide + ": " + said.getString());
                });
                if (font.width(all.getOrDefault("runo.hud.creative")) > 84) no.add(all.getOrDefault("runo.hud.creative"));
                if (font.width(net.minecraft.network.chat.Component.translatable("runo.screen.creative.bar", "II")) > 117 - 14) no.add(all.getOrDefault("runo.screen.creative.bar"));
                for (var key : List.of("runo.screen.creative", "runo.screen.creative.own")) { // at the foot of the leaf of the runes, in small letters
                    int rows = font.split(net.minecraft.network.chat.Component.translatable(key), 167).size();
                    if (rows > 2) no.add(rows + " rows: " + all.getOrDefault(key));
                }
                for (var p : runo.book.Page.values()) { // on that same leaf, each on one line
                    var name = new net.minecraft.world.item.ItemStack(runo.registry.ModRegistry.PAGES.get(p).get()).getHoverName();
                    if (font.width(name) > 88 / 0.7f) no.add(font.width(name) + " of 125: " + name.getString());
                }
                for (var store : List.of("chest", "network")) {
                    var parts = all.getOrDefault("runo.screen.bill.bag") + " 999  " + all.getOrDefault("runo.screen.bill." + store) + " 999  " + all.getOrDefault("runo.screen.bill.cut") + " 999";
                    if (font.width(parts) > 195) no.add(font.width(parts) + " of 195: " + parts);
                }
                return no;
            });
            check("what the lessons say has room in " + code, bad.isEmpty(), bad);
        }
        end();
    }

    // ---- in the grimoire itself, whose screen is another

    static void grimoire() {
        game(() -> {
            Words.choose("pt_br");
            Config.LESSONS.set("");
        });
        fresh(BAR);
        look(0, Land.GROUND + 30, 30);
        pages();
        until(40, () -> MC.screen instanceof runo.client.BookScreen);
        rest(10);
        game(() -> {
            for (var t : field(MC.screen, "tab").getClass().getEnumConstants()) if (t.toString().equals("GUIDE")) call(MC.screen, "show", t, true);
        });
        rest(4);
        shot("lean-0-turning");
        rest(40);
        front(); // it opens where the scene before this one left it
        rest(14);
        turn("rune");
        rest(40);
        to(58, 50);
        pages();
        expect("the key is for the lesson, and the screen stays", 1);
        shot("lean-1-rune");
        drag(HIT, () -> to(34, 88), () -> to(26, 50), () -> to(17, 22));
        expect("the rune goes to the bar of a leaning book", 2);
        drag(HIT, () -> to(82, 88), () -> to(50, 70), () -> to(17, 57));
        expect("and the pickaxe to the tools", 3);
        tap(GLFW.GLFW_KEY_1);
        check("1 chooses the page", until(40, LessonScene::done), step());
        rest(20);
        shot("lean-2-tool");
        turn("draw");
        rest(40);
        button(USE, false);
        over(8, 8);
        button(USE, true);
        rest(2);
        for (int[] c : new int[][]{{6, 6}, {4, 5}, {3, 4}, {4, 3}, {5, 2}, {6, 3}}) over(c[0], c[1]);
        rest(2);
        shot("lean-3-draw");
        System.out.println("[playtest] the pointer is at " + cursorX * MC.getWindow().getGuiScale() + " " + cursorY * MC.getWindow().getGuiScale());
        button(USE, false);
        expect("a stroke is drawn on a leaning book", 1);
        turn("work");
        rest(40);
        tap(code("key.runo.execute"));
        check("the work is done", until(200, () -> step() >= 2), step());
        tap(code("key.runo.undo"));
        check("and undone", until(200, LessonScene::done), step());
        shot("lean-4-work");
        turn("fly");
        rest(40);
        int jump = MC.options.keyJump.getKey().getValue();
        tap(jump);
        tap(jump);
        expect("jumping twice flies in the grimoire too", 1);
        rest(12);
        shot("lean-4-fly");
        turn("molds");
        rest(40);
        drag(HIT, () -> to(31, 27), () -> to(41, 27), () -> to(51, 27));
        expect("a mold is painted on a leaning book", 1);
        shot("lean-4-molds");
        check("nothing was done to the world", server(() -> java.util.Arrays.stream(data().drafts).allMatch(d -> d == null || d.map.isEmpty())), "a draft");
        to(-40, 40);
        for (int i = 0; i < 90 && (int) game(() -> (int) field(guide(), "spread")) > 0; i++) wheel(1);
        rest(20);
        shot("lean-5-contents");
        pages();
        rest(3);
        check("anywhere else the button closes the book", MC.screen == null, MC.screen);
        game(() -> Words.choose("game"));
    }

    /** Turns leaves until that lesson. */
    private static void turn(String id) {
        if (lesson() != null) to(-40, 40); // over the land the wheel is for the brush
        for (int i = 0; i < 90; i++) {
            var l = lesson();
            if (l != null && game(() -> field(l, "id")).equals(id)) return;
            wheel(-1);
        }
        check("there is a lesson called " + id, false, null);
    }

    // ---- what there is to look up

    private static int[][] land() {
        var l = lesson();
        return game(() -> {
            var high = (int[][]) field(field(l, "land"), "high");
            var copy = new int[9][];
            var grown = (Object[][]) field(field(l, "land"), "grown");
            for (int i = 0; i < 9; i++) {
                copy[i] = high[i].clone();
                for (int k = 0; k < 9; k++) if (grown[i][k] != null) copy[i][k] += 100; // what grows there counts too
                for (int k = 0; k < 9; k++) copy[i][k] += 10000 * ((int[][]) field(field(l, "land"), "pool"))[i][k]; // and the water
            }
            if ((boolean) field(field(l, "land"), "tree")) copy[1][1] += 1000;
            return copy;
        });
    }

    private static boolean still() {
        var l = lesson();
        return game(() -> !(boolean) field(l, "pending") && !(boolean) call(field(l, "land"), "busy"));
    }

    private static int changed(int[][] was) {
        var now = land();
        int n = 0;
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) if (now[x][z] != was[x][z]) n++;
        return n;
    }

    private static void tried(String name, int least, Runnable stroke) {
        tried(name, least, stroke, was -> {});
    }

    private static void tried(String name, int least, Runnable stroke, java.util.function.Consumer<int[][]> then) {
        rest(24);
        shot("field-" + name + "-0");
        var was = land();
        stroke.run();
        rest(2);
        shot("field-" + name + "-1-drawn");
        rest(14);
        shot("field-" + name + "-2-doing");
        check(name + " settles", until(200, LessonScene::still), "still busy");
        rest(4);
        shot("field-" + name + "-3");
        check(name + " changes the land", changed(was) >= least, changed(was));
        then.accept(was);
        tap(code("key.runo.undo"));
        rest(6);
        check(name + " can be undone", until(200, LessonScene::still) && changed(was) == 0, changed(was));
    }

    private static void other() {
        other(1, 2);
    }

    /** One of the runes of the chapter, by its place under the land. */
    private static void other(int i, int of) {
        to(9 + i * 99.0 / (of - 1), 91);
        click(HIT);
        to(-60, 190);
    }

    static void fieldsA() {
        begin();
        open("keys");
        rest(70);
        down(GLFW.GLFW_KEY_X);
        rest(3);
        shot("field-keys");
        up(GLFW.GLFW_KEY_X);
        open("measure");
        rest(24);
        over(3, 5);
        rest(2);
        shot("field-plumb");
        click(USE);
        for (int i = 0; i < 2; i++) { // and as a mirror, or two
            tap(GLFW.GLFW_KEY_R);
            rest(2);
            tried(i == 0 ? "mirror" : "corners", i == 0 ? 8 : 12, () -> drag(USE, () -> over(1, 6), () -> over(1, 7)));
        }
        other();
        rest(30);
        drag(USE, () -> over(2, 3), () -> over(4, 4), () -> over(6, 7));
        drag(HIT, () -> over(5, 5), () -> to(60, 40), () -> to(60, 30));
        shot("field-stake");
        var l = lesson();
        check("the stake marks an area", game(() -> field(l, "box") != null), null);

        open("level");
        tried("plain", 12, () -> drag(USE, () -> over(6, 7), () -> over(5, 6), () -> over(4, 5), () -> over(3, 4), () -> over(4, 3), () -> over(6, 3)));
        tap(GLFW.GLFW_KEY_R);
        rest(2);
        tried("shave", 4, () -> drag(USE, () -> over(6, 7), () -> over(5, 6), () -> over(4, 5), () -> over(3, 4), () -> over(4, 3), () -> over(6, 3)));
        tap(GLFW.GLFW_KEY_R);
        rest(2);
        tried("fill", 4, () -> drag(USE, () -> over(4, 4), () -> over(5, 6), () -> over(6, 6), () -> over(6, 4), () -> over(6, 2)));
        for (int i = 0; i < 4; i++) {
            tap(GLFW.GLFW_KEY_R);
            rest(2);
            tried("steps-" + i, 4, () -> drag(USE, () -> over(6, 7), () -> over(5, 6), () -> over(4, 5), () -> over(3, 4), () -> over(4, 3), () -> over(6, 3)));
        }
        other();
        tried("wind", 4, () -> drag(USE, () -> over(6, 6), () -> over(5, 5), () -> rest(4), () -> over(4, 4), () -> rest(4), () -> over(3, 3), () -> rest(4)));
        open("path");
        tried("slope", 6, () -> drag(USE, () -> over(8, 4), () -> over(5, 4), () -> over(3, 4), () -> over(1, 4)));
        tap(code("key.runo.mode"));
        rest(4);
        drag(USE, () -> over(8, 6), () -> over(5, 6), () -> over(3, 6), () -> over(1, 6), () -> rest(3), () -> shot("field-steps-1"));
        until(120, LessonScene::still);
        rest(20);
        shot("field-steps-2");
        other(1, 4);
        tried("trail", 1, () -> drag(USE, () -> over(0, 4), () -> over(2, 3), () -> over(4, 4), () -> over(6, 5), () -> over(8, 4)));
        other(2, 4);
        tried("river", 12, () -> drag(USE, () -> over(0, 4), () -> over(4, 4), () -> over(8, 4)));
        other(3, 4);
        rest(66);
        shot("field-tide-hint");
        tried("tide", 12, () -> drag(USE, () -> afloat(4, 4), () -> to(58, 44), () -> to(58, 32)));
        drag(USE, () -> afloat(4, 4), () -> to(58, 44), () -> to(58, 32));
        rest(20);
        until(200, LessonScene::still);
        rest(66);
        shot("field-dry-hint");
        tried("dry", 20, () -> drag(USE, () -> afloat(4, 4), () -> to(58, 60), () -> to(58, 74)));
        open("pull");
        tried("sprout", 5, () -> drag(USE, () -> over(4, 4), () -> to(58, 50), () -> to(58, 40)));
        other();
        tried("well", 5, () -> drag(USE, () -> over(4, 4), () -> to(58, 62), () -> to(58, 74)));
        end();
    }

    static void fieldsB() {
        begin();
        open("sculpt");
        tried("sculpt", 4, () -> drag(USE, () -> over(3, 3), () -> rest(4), () -> over(4, 4), () -> rest(4), () -> over(5, 5), () -> rest(6)));
        for (int i = 0; i < 3; i++) {
            tap(GLFW.GLFW_KEY_R);
            rest(2);
            tried("sculpt-" + List.of("off", "on", "rough").get(i), 4, () -> drag(USE, () -> over(3, 3), () -> rest(9), () -> over(5, 5), () -> rest(9)));
        }
        open("shape");
        tried("shape", 6, () -> drag(USE, () -> over(3, 4), () -> over(4, 4), () -> over(5, 4)));
        for (int i = 0; i < 2; i++) {
            tap(GLFW.GLFW_KEY_R);
            rest(2);
            tried("shape-" + (i == 0 ? "dome" : "sphere"), 6, () -> drag(USE, () -> over(3, 4), () -> over(4, 4), () -> over(5, 4)));
        }
        open("paint");
        rest(24);
        for (int i = 0; i < 3; i++) {
            over(1 + i * 2, 8);
            click(HIT);
        }
        drag(USE, () -> over(2, 3), () -> over(4, 4), () -> over(6, 4), () -> over(5, 2));
        shot("field-moss-1");
        check("moss settles", until(200, LessonScene::still), null);
        for (int i = 1; i < 4; i++) {
            tap(code("key.runo.mode"));
            rest(4);
            drag(USE, () -> over(6, 4), () -> over(4, 4), () -> over(2, 3), () -> over(3, 6));
            shot("field-moss-way-" + i);
            check("moss settles, in way " + i, until(200, LessonScene::still), null);
            rest(3);
            shot("field-moss-way-" + i + "-done");
        }
        other();
        tried("seed", 4, () -> drag(USE, () -> over(2, 3), () -> over(4, 4), () -> over(6, 5)));
        for (int i = 0; i < 2; i++) {
            tap(code("key.runo.mode"));
            rest(4);
        }
        tried("reap", 2, () -> drag(USE, () -> over(2, 2), () -> over(4, 4), () -> over(6, 5)));
        tap(code("key.runo.mode"));
        rest(4);
        Runnable crown = () -> {
            var l = lesson();
            var p = game(() -> (Vector3f) call(l, "where", 1.5f, ((int[][]) field(field(l, "land"), "high"))[1][1] + 2.8f, 1.5f));
            to(p.x, p.y);
        };
        tried("fell", 1, () -> drag(USE, crown, crown), was -> check("the tree of the lesson falls when it is pointed at", was[1][1] - land()[1][1] == 1000, was[1][1] + " to " + land()[1][1]));
        rest(4);
        shot("field-moss-3");
        open("mountain");
        tried("mountain", 20, () -> drag(USE, () -> over(4, 4), () -> to(58, 40), () -> to(58, 30)));
        for (int i = 1; i < 5; i++) {
            tap(code("key.runo.mode"));
            rest(2);
            tried("heap-" + i, 10, () -> drag(USE, () -> over(4, 4), () -> to(58, 40), () -> to(58, 30)));
        }
        other();
        tried("rain", 4, () -> drag(USE, () -> over(4, 4), () -> rest(12), () -> over(5, 5), () -> rest(12)));
        for (int i = 0; i < 2; i++) {
            tap(code("key.runo.mode"));
            rest(4);
        }
        tried("slide", 1, () -> drag(USE, () -> over(4, 4), () -> rest(12)));
        open("copy");
        rest(24);
        over(1, 1);
        click(HIT);
        over(6, 6);
        rest(2);
        shot("field-plate-1");
        drag(USE, () -> over(1, 7), () -> over(4, 7), () -> over(7, 7), () -> rest(3), () -> shot("field-plate-2"));
        rest(40);
        shot("field-plate-3");
        var row = lesson();
        check("three houses in a row", game(() -> ((List<?>) field(row, "houses")).size()) == 4, game(() -> ((List<?>) field(row, "houses")).size()));
        tap(code("key.runo.undo"));
        rest(4);
        check("and taken back", game(() -> ((List<?>) field(row, "houses")).size()) == 1, game(() -> ((List<?>) field(row, "houses")).size()));
        for (int i = 0; i < 4; i++) {
            tap(code("key.runo.mode"));
            rest(4);
        }
        over(5, 5);
        rest(4);
        shot("field-plate-4");
        drag(USE, () -> over(6, 2), () -> over(2, 6), () -> over(6, 6), () -> rest(3), () -> shot("field-plate-5"));
        rest(60);
        shot("field-plate-6");
        check("and a wood of them", game(() -> ((List<?>) field(row, "houses")).size()) >= 6, game(() -> ((List<?>) field(row, "houses")).size()));
        open("stock");
        rest(24);
        over(2, 5);
        click(USE);
        rest(30);
        shot("field-link");
        open("farm");
        BooleanSupplier over = LessonScene::done;
        rest(24);
        for (int i = 0; i < 60 && !done(); i++) {
            int side = i % 3;
            var f = lesson();
            boolean ripe = game(() -> ((float[]) field(f, "grown"))[side] >= 3);
            if (ripe) {
                var p = game(() -> (Vector3f) call(f, "tip", side));
                to(p.x, p.y);
                click(HIT);
                rest(4);
                if (i < 12) shot("field-farm-" + side);
            } else rest(8);
        }
        check("the nest was harvested", over.getAsBoolean(), step());
        open("covers");
        rest(50);
        shot("field-covers-0");
        to(60, 50);
        click(HIT);
        rest(5);
        shot("field-covers-1");
        rest(24);
        click(HIT);
        rest(40);
        shot("field-covers-2");
        check("the book has its best cover", done(), step());
        end();
    }

    // ---- what goes into the book besides its runes, and what is learnt later

    static void artsA() {
        begin();
        open("tools");
        rest(34);
        shot("lesson-tools-0");
        rest(40);
        shot("lesson-tools-0-hint");
        toTools();
        expect("the keys go up from the runes to the tools", 1);
        rest(16);
        shot("lesson-tools-1");
        for (int i = 0; i < 24 && !done(); i++) {
            var l = lesson();
            var c = game(() -> {
                var high = (int[][]) field(field(l, "land"), "high");
                int[] best = {4, 4};
                for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) if (high[x][z] > 2 && (high[best[0]][best[1]] <= 2 || x + z > best[0] + best[1])) best = new int[]{x, z};
                return best;
            });
            over(c[0], c[1]);
            button(HIT, true);
            rest(6);
            if (i == 1) shot("lesson-tools-2-breaking");
            rest(3);
            button(HIT, false);
        }
        finished("tools");

        open("fly");
        rest(34);
        shot("lesson-fly-0");
        rest(56);
        shot("lesson-fly-0-hint");
        int jump = MC.options.keyJump.getKey().getValue(), sneak = MC.options.keyShift.getKey().getValue();
        tap(jump);
        rest(1);
        check("one jump does not fly", step() == 0, step());
        tap(jump);
        expect("two do", 1);
        rest(3);
        shot("lesson-fly-1-rise");
        rest(14);
        shot("lesson-fly-1");
        down(jump);
        check("the key goes up to the light", until(80, () -> step() >= 2), step());
        up(jump);
        rest(10);
        shot("lesson-fly-2");
        down(sneak);
        rest(12);
        shot("lesson-fly-2-down");
        check("and the other comes down", until(120, LessonScene::done), step());
        up(sneak);
        finished("fly");

        open("far");
        rest(34);
        over(5, 1);
        rest(3);
        shot("lesson-far-0");
        rest(60);
        shot("lesson-far-0-hint");
        click(USE);
        rest(5);
        shot("lesson-far-0-flying");
        expect("the block goes over the water", 1);
        rest(12);
        shot("lesson-far-1");
        over(2, 1);
        click(HIT);
        rest(8);
        check("what was not placed that way stays", step() == 1 && !done(), step());
        over(5, 1);
        click(HIT);
        rest(5);
        shot("lesson-far-1-back");
        finished("far");
        end();
    }

    static void artsB() {
        begin();
        open("faster");
        rest(44);
        shot("lesson-faster-0");
        rest(30);
        shot("lesson-faster-0-hint");
        drag(HIT, () -> to(16, 88), () -> to(40, 60), () -> to(60, 30), () -> to(77, 20));
        expect("the hourglasses go to a place", 1);
        rest(24);
        shot("lesson-faster-1");
        drag(HIT, () -> to(101, 88), () -> to(100, 60), () -> to(95, 20));
        finished("faster");

        open("queue");
        rest(34);
        shot("lesson-queue-0");
        tap(code("key.runo.execute"));
        expect("the first hill begins", 1);
        rest(30);
        shot("lesson-queue-1");
        rest(50);
        shot("lesson-queue-1-hint");
        drag(USE, () -> over(6, 4), () -> over(5, 3), () -> over(4, 2), () -> over(5, 1), () -> over(6, 0), () -> over(7, 1), () -> over(8, 2), () -> over(7, 3), () -> over(6, 2), () -> over(6, 3));
        expect("the other is drawn while it goes on", 2);
        rest(6);
        shot("lesson-queue-2");
        tap(code("key.runo.execute"));
        expect("and waits for its turn", 3);
        rest(14);
        shot("lesson-queue-3");
        rest(40);
        shot("lesson-queue-3-second");
        finished("queue");

        open("blocks");
        rest(34);
        shot("lesson-blocks-0");
        tap(code("key.runo.blocks"));
        expect("the key opens the list", 1);
        rest(14);
        shot("lesson-blocks-1");
        to(91, 80);
        click(HIT);
        rest(2);
        check("one there is too little of does not do", !done(), step());
        to(58, 80);
        click(HIT);
        rest(5);
        shot("lesson-blocks-1-changing");
        finished("blocks");
        var change = lesson();
        tap(code("key.runo.undo"));
        rest(2);
        check("and it can be taken back", game(() -> (int) field(change, "now")) == 0, game(() -> (int) field(change, "now")));

        open("molds");
        rest(34);
        shot("lesson-molds-0");
        rest(56);
        shot("lesson-molds-0-hint");
        drag(HIT, () -> to(31, 27), () -> to(41, 27), () -> to(51, 27));
        expect("the floor is painted on both sides", 1);
        rest(12);
        shot("lesson-molds-1");
        to(90, 17);
        click(HIT);
        to(51, 17);
        rest(2);
        shot("lesson-molds-1-fence");
        click(HIT);
        expect("and a fence at the edge", 2);
        to(108, 17); // and a lamp on it, which nobody asked for
        click(HIT);
        to(51, 7);
        click(HIT);
        rest(6);
        shot("lesson-molds-2");
        drag(USE, () -> over(4, 8), () -> over(4, 6), () -> over(4, 3), () -> over(4, 0), () -> rest(3), () -> shot("lesson-molds-2-drawn"));
        rest(16);
        shot("lesson-molds-2-building");
        finished("molds");
        rest(20);
        shot("lesson-molds-9-road");
        end();
    }

    /** What a line can do once it is drawn. */
    static void crafts() {
        begin();
        open("line");
        rest(34);
        shot("lesson-line-0");
        rest(56);
        shot("lesson-line-0-hint");
        drag(USE, () -> over(4, 6), () -> over(4, 5), () -> over(4, 3), () -> over(3, 1), () -> rest(3), () -> shot("lesson-line-0-dragged"));
        expect("a point of a line is dragged", 1);
        rest(12);
        shot("lesson-line-1");
        for (int i = 0; i < 3; i++) wheel(1);
        expect("and raised", 2);
        rest(10);
        shot("lesson-line-2");
        rest(70);
        shot("lesson-line-2-hint");
        var l = lesson();
        var p = game(() -> {
            var line = (List<double[]>) field(l, "line");
            var at = (int[]) field(l, "at");
            var q = line.get((at[1] + at[2]) / 2);
            return (Vector3f) call(l, "where", (float) q[0], 2 + (float) q[1], (float) q[2]);
        });
        to(p.x, p.y);
        rest(4);
        shot("lesson-line-2-between");
        click(USE);
        expect("a click between two points puts one more", 3);
        rest(10);
        shot("lesson-line-3");
        over(8, 5);
        click(USE);
        finished("line");
        tap(code("key.runo.undo"));
        rest(4);
        check("and one more can be taken back", game(() -> ((List<?>) field(l, "points")).size()) == 3, game(() -> ((List<?>) field(l, "points")).size()));
        tap(code("key.runo.execute"));
        rest(40);
        shot("lesson-line-9-made");

        open("gradient");
        rest(34);
        shot("lesson-gradient-0");
        rest(56);
        shot("lesson-gradient-0-hint");
        drag(USE, () -> over(1, 4), () -> over(3, 4), () -> over(5, 4), () -> over(7, 4), () -> expect("dragged to the other place", 1), () -> rest(8), () -> shot("lesson-gradient-1"),
                () -> wheel(1), () -> wheel(1), () -> wheel(1), () -> expect("mixed more", 2), () -> rest(8), () -> shot("lesson-gradient-2"));
        finished("gradient");
        tap(code("key.runo.execute"));
        rest(40);
        shot("lesson-gradient-9-made");

        open("loft");
        rest(34);
        shot("lesson-loft-0");
        rest(56);
        shot("lesson-loft-0-hint");
        over(1, 7);
        click(USE);
        rest(3);
        over(7, 7);
        rest(4);
        click(USE);
        expect("the first line has two ends", 1);
        rest(8);
        shot("lesson-loft-1");
        click(USE);
        expect("and is done", 2);
        over(1, 1);
        rest(8);
        shot("lesson-loft-2-tip");
        click(USE);
        rest(3);
        over(7, 1);
        rest(8);
        shot("lesson-loft-2-other");
        click(USE);
        expect("it is stretched to the other line", 3);
        rest(8);
        wheel(1);
        wheel(1);
        rest(6);
        shot("lesson-loft-3-swollen");
        wheel(-1);
        wheel(-1);
        click(USE);
        finished("loft");
        tap(code("key.runo.execute"));
        rest(70);
        shot("lesson-loft-9-made");
        end();
    }

    /** From the runes to the tools: when the keys for it change, only here. */
    static void toTools() {
        tap(code("key.runo.tools"));
    }
}
