package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.client.Words;
import runo.core.BlockMap;
import runo.core.Lake;
import runo.core.Op;
import runo.core.Tide;
import runo.core.View;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The tide, with the mouse: a lake lights up, is pulled up and down, and dammed; a bay is closed at its narrows, and a piece of the sea all around. */
final class TideScene {
    private static final Page[] BAR = {Page.TIDE, Page.STAKE, Page.WELL};
    private static final int R = 20;

    private TideScene() {}

    // ---- what is seen, and what there is

    private static Tide tide() {
        return (Tide) kept("Gesture", "tide");
    }

    private static Lake lake() {
        return (Lake) kept("Shore", "lake");
    }

    private static Map<Long, BlockState> ghost() {
        return game(() -> new TreeMap<>(((BlockMap) kept("Gesture", "ghost")).cells));
    }

    private static Map<Long, BlockState> drawing() {
        return server(() -> {
            var m = new TreeMap<Long, BlockState>();
            for (var d : data().drafts) if (d != null) m.putAll(d.map.cells);
            return m;
        });
    }

    private static String told(Lake l) {
        return l == null ? null : l.end + ", " + (l.x1 - l.x0 + 1) + " x " + (l.z1 - l.z0 + 1) + ", fence " + l.fence.size();
    }

    private static String told(Tide t) {
        return t == null ? null : (t.level - t.base) + " of " + (t.asked - t.base) + ", " + t.places.size() + ", dam " + t.dam.size() + ", gate " + t.gate;
    }

    /** Pulls what is under the crosshair up so many blocks, or down, with the mouse alone. */
    private static void pull(double x, double y, double z, int by) {
        button(USE, true);
        rest(3);
        look(x, y + by, z, 8);
        rest(10);
    }

    /** Lets it go: what is drawn is what was seen, block by block. */
    private static void release(String what) {
        var seen = ghost();
        button(USE, false);
        known();
        var got = drawing();
        check(what + ": as it was seen, block by block", !seen.isEmpty() && got.equals(seen), got.size() + " of " + seen.size());
    }

    private static void work() {
        tap(code("key.runo.execute"));
        rest(5);
        check("it is done", finish(2400), "still working");
        check("all of it", drawn() == 0, drawn());
        rest(30);
    }

    private static void undo() {
        tap(code("key.runo.undo"));
        rest(5);
        tap(code("key.runo.undo"));
        check("it is undone", finish(2400), "still working");
        rest(30);
    }

    /** Blocks of water in there, and how many of them run. */
    private static int[] wet(int x0, int y0, int z0, int x1, int y1, int z1) {
        return server(() -> {
            int all = 0, moving = 0;
            for (var p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
                var f = level().getBlockState(p).getFluidState();
                if (f.isEmpty()) continue;
                all++;
                if (!f.isSource()) moving++;
            }
            return new int[]{all, moving};
        });
    }

    private interface Top {
        int at(int x, int z);
    }

    private static void land(int x0, int z0, int x1, int z1, int g, int water, Top top) {
        server(() -> {
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int t = top.at(x, z);
                for (int y = g - 14; y <= g + 22; y++) {
                    Block b = y > t ? y <= water ? Blocks.WATER : Blocks.AIR : y == t ? y < water ? Blocks.SAND : Blocks.GRASS_BLOCK : y > t - 3 ? Blocks.DIRT : Blocks.STONE;
                    level().setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2 | 16);
                }
            }
        });
    }

    // ---- a lake in a valley

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0), rim = g + 1, low = g - 2, lies = g - 6;
        // A valley with uneven sides and one place in its rim that is lower, and a lake in it.
        land(4 - R, 4 - R, 4 + R, 4 + R, g, lies, (x, z) -> {
            double a = Math.atan2(z - 4, x - 4), r = Math.hypot(x - 4, z - 4) / (1 + 0.12 * Math.sin(3 * a) + 0.07 * Math.sin(5 * a + 1));
            int top = r > 15 ? rim : (int) Math.round(g - 11 + 12 * Math.pow(r / 15, 2.2));
            return x > 4 && Math.abs(z - 6) <= 1 ? Math.min(top, low) : top;
        });
        server(() -> {
            me().getInventory().setItem(0, book(2)); // the fast one
            me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
        });
        int had = wet(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R)[0];
        double face = lies + 0.89;
        hover(4.5, g + 13, -17, 4.5, face, 4.5);
        page(Page.TIDE);
        rest(8);
        shot("tide-0-lights-up");
        rest(16);
        var l = lake();
        check("pointed at, the lake lights up, and nothing else happens", l != null && l.end == Lake.End.SHORE && l.level == lies && l.face.size() > 150 && ghost().isEmpty(), told(l) + ", " + ghost().size());
        shot("tide-1-lake");
        // The pointer goes over it: it stays the same one, and is not looked for again.
        var same = game(() -> kept("Shore", "basins"));
        look(7.5, face, 7.5, 5);
        rest(6);
        check("anywhere on it, it is the same lake", game(() -> kept("Shore", "basins")) == same, null);
        look(4.5, face, 4.5, 5);
        // Held, and pulled up.
        pull(4.5, face, 4.5, 3);
        var t = tide();
        check("it is pulled up by three", t != null && !t.falls && t.level == lies + 3 && t.gate == null && t.dam.isEmpty(), told(t));
        shot("tide-2-up");
        release("up");
        // And down again, from where it is drawn now.
        look(4.5, face + 3, 4.5, 5);
        rest(8);
        check("the lake that is drawn is one like any other", lake() != null && lake().level == lies + 3, told(lake()));
        pull(4.5, face + 3, 4.5, -5);
        t = tide();
        check("down by five, from up there", t != null && t.falls && t.level == lies - 2, told(t));
        shot("tide-3-down");
        int less = t == null ? 0 : t.places.size();
        button(USE, false);
        known();
        check("and what was drawn before is gone", drawn() == less, drawn() + " of " + less);
        work();
        var w = wet(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R);
        check("the lake is lower, and still", w[0] == had - less && w[1] == 0, w[0] + " of " + had + ", " + w[1] + " moving");
        shot("tide-4-lower");
        undo();
        w = wet(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R);
        check("and as it was", w[0] == had && w[1] == 0, w[0] + " of " + had + ", " + w[1] + " moving");
        // A click on the bank: up to there.
        int z = 4;
        while (z < 4 + R && server(top(4, g - 4, z))) z++;
        look(4.5, g - 3.5, z, 5);
        known();
        t = tide();
        check("from the bank, water up to that block", t != null && t.lake != null && t.level == g - 4, told(t));
        shot("tide-5-bank");
        click(USE);
        known();
        check("with a click", drawn() == ghostWas(t), drawn());
        // The other button takes all of it back.
        look(4.5, g - 4 + 0.89, 4.5, 5);
        click(HIT);
        rest(10);
        check("the other button takes it back whole", drawn() == 0, drawn());
        // Higher than the rim: as far as that, and then with a wall.
        look(4.5, face, 4.5, 5);
        pull(4.5, face, 4.5, 3);
        wheel(4);
        rest(10);
        t = tide();
        check("it stops at the lower place of the rim, and shows it", t != null && t.level == low && t.asked == lies + 7 && t.gate != null && t.gate.getX() > 14 && Math.abs(t.gate.getZ() - 6) <= 1, told(t));
        shot("tide-6-brim");
        tap(code("key.runo.mode"));
        known();
        t = tide();
        check("with a wall it goes on", t != null && t.level == lies + 7 && !t.dam.isEmpty() && t.dam.size() < 40, told(t));
        shot("tide-7-wall");
        release("with a wall");
        tap(code("key.runo.mode"));
        rest(3);
        work();
        w = wet(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R);
        check("the wall holds it", w[0] > had + 600 && w[1] == 0, w[0] + " of " + had + ", " + w[1] + " moving");
        shot("tide-8-full");
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("tide-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        undo();
        w = wet(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R);
        check("and as it was", w[0] == had && w[1] == 0, w[0] + " of " + had + ", " + w[1] + " moving");
    }

    private static int ghostWas(Tide t) {
        return t == null ? -1 : t.places.size() + t.dam.size();
    }

    private static java.util.concurrent.Callable<Boolean> top(int x, int y, int z) {
        return () -> !level().getBlockState(new BlockPos(x, y, z)).isSolid();
    }

    // ---- a bay, and the sea

    private static final int X0 = -20, X1 = 56, Z0 = -32, Z1 = 46;

    /** A round bay with a way of three blocks into a sea that is wider than the first book can draw. */
    private static int coast() {
        fresh(BAR);
        int g = Land.height(0, 0);
        land(X0, Z0, X1, Z1, g, g - 1, (x, z) -> {
            if (x == X0 || z == Z0 || x == X1 || z == Z1) return g + 3;
            double r = Math.hypot(x + 6, z - 8) / (1 + 0.1 * Math.sin(3 * Math.atan2(z - 8, x + 6)));
            if (x > 13 + 2 * Math.sin(z * 0.3)) return g - 8 + (x + z & 7) / 6;
            if (r < 9) return (int) Math.round(g - 7 + r * r * 0.07);
            return x > 0 && Math.abs(z - 8) <= 1 ? g - 4 : g + 3 - (r < 11 ? 2 : 0);
        });
        server(() -> {
            me().getInventory().setItem(0, book(0));
            me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
        });
        speed(0, 400);
        return g;
    }

    static void sea() {
        int g = coast();
        double face = g - 1 + 0.89;
        int[] had = wet(X0, g - 14, Z0, X1, g + 6, Z1);
        hover(-6, g + 15, -12, -6, face, 8);
        page(Page.TIDE);
        rest(16);
        var l = lake();
        check("the bay is closed at the narrows by itself", l != null && l.end == Lake.End.STRAIT && l.fence.size() == 3, told(l));
        shot("tide-sea-0-bay");
        pull(-6, face, 8, -4);
        var t = tide();
        check("down by four, with a fence", t != null && t.falls && t.level == g - 5 && t.dam.size() >= 3, told(t));
        shot("tide-sea-1-down");
        release("the bay");
        work();
        var w = wet(X0, g - 14, Z0, X1, g + 6, Z1);
        check("the bay is lower, and nothing runs in", t != null && w[0] == had[0] - t.places.size() - t.dam.size() && w[1] == 0, w[0] + " of " + had[0] + ", " + w[1] + " moving");
        shot("tide-sea-2-lower");
        undo();
        check("and as it was", java.util.Arrays.equals(wet(X0, g - 14, Z0, X1, g + 6, Z1), had), null);

        // In the middle of the sea: a round piece, and there its size counts.
        hover(33, g + 17, -14, 33, face, 8);
        known();
        l = lake();
        check("of the sea, a round piece", l != null && l.end == Lake.End.ROUND && l.x1 - l.x0 == 16, told(l));
        shot("tide-sea-3-round");
        down(sneak());
        rest(2);
        wheel(3);
        rest(2);
        up(sneak());
        hover(33, g + 17, -14, 33, face, 8);
        known();
        l = lake();
        check("the wheel makes it wider", l != null && l.end == Lake.End.ROUND && l.x1 - l.x0 == 22, told(l));
        pull(33, face, 8, 3);
        t = tide();
        check("up by three, between its walls", t != null && t.level == g + 2 && t.dam.size() > 100, told(t));
        shot("tide-sea-4-up");
        release("a piece of the sea");
        look(33, face + 3, 8, 4);
        click(HIT);
        rest(10);
        check("the other button takes it back, and its fence", drawn() == 0, drawn());

        // A line from shore to shore: only what is on this side of it.
        hover(-6, g + 15, -12, -6, face, 3);
        button(HIT, true);
        rest(2);
        look(-6, face, 13, 10);
        rest(6);
        shot("tide-sea-5-line");
        button(HIT, false);
        rest(4);
        look(-10, face, 8, 5);
        known();
        l = lake();
        check("the line closes it", l != null && l.end == Lake.End.LINE && l.x1 == -6, told(l) + (l == null ? "" : " to " + l.x1));
        pull(-10, face, 8, -3);
        shot("tide-sea-6-half");
        release("half of the bay");
        look(-10, g - 4 + 0.89, 8, 4);
        click(HIT);
        rest(10);
        check("taken back", drawn() == 0, drawn());
        look(-2, face, 8, 5);
        click(HIT);
        known();
        l = lake();
        check("a click takes the line away", l != null && l.end == Lake.End.STRAIT, told(l));
        speed(0, -1);
    }

    // ---- in every language

    private static Object shore(String name) {
        try {
            var m = Class.forName("runo.client.Shore").getDeclaredMethod(name);
            m.setAccessible(true);
            return m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** How wide the strip of keys is that the screen shows under the words, and what it says. */
    private static Map.Entry<Integer, String> strip() {
        try {
            var type = Class.forName("runo.client.Hints");
            var rows = (List<?>) shore("does");
            if (rows.isEmpty()) return Map.entry(0, "");
            var wide = type.getDeclaredMethod("stripWide", net.minecraft.client.gui.Font.class, List.class);
            wide.setAccessible(true);
            var said = new StringBuilder();
            for (var r : rows) {
                var f = r.getClass().getDeclaredField("says");
                f.setAccessible(true);
                said.append(said.isEmpty() ? "" : " | ").append(((Component) f.get(r)).getString());
            }
            return Map.entry((int) wide.invoke(null, MC.font, rows), said.toString());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void fits(String name, String code, boolean keys) {
        int room = game(() -> MC.getWindow().getGuiScaledWidth());
        for (var which : List.of("says", "why")) {
            var c = (Component) game(() -> shore(which));
            if (c == null) continue;
            int wide = game(() -> MC.font.width(c));
            check(name + " " + code + ": \"" + c.getString() + "\" has room", wide + 8 <= room && !c.getString().contains("{") && !c.getString().contains("runo."), wide + " of " + room);
        }
        var strip = game(TideScene::strip);
        check(name + " " + code + ": the keys \"" + strip.getValue() + "\" have room", strip.getKey() > 0 == keys && strip.getKey() + 8 <= room && !strip.getValue().contains("runo."), strip.getKey() + " of " + room);
        shot("tide-tongue-" + name + "-" + code);
    }

    static void words() {
        int g = coast();
        double face = g - 1 + 0.89;
        int was = game(() -> MC.options.guiScale().get());
        scale(4);
        page(Page.TIDE);
        hover(33, g + 17, -14, 33, face, 8);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(80); // until the book says nothing more
            fits("round", code, true);
        }
        hover(-6, g + 15, -12, -6, face, 8);
        known();
        pull(-6, face, 8, 2);
        wheel(6);
        rest(10);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(4);
            fits("brim", code, true);
        }
        tap(code("key.runo.mode"));
        known();
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(4);
            fits("wall", code, false);
        }
        tap(code("key.runo.mode"));
        button(USE, false);
        known();
        tap(code("key.runo.clear")); // what was pulled goes, and then a line across the bay
        rest(8);
        check("nothing is left of it", drawn() == 0, drawn());
        look(-6, face, 3, 5);
        button(HIT, true);
        rest(3);
        look(-6, face, 13, 10);
        rest(6);
        button(HIT, false);
        rest(4);
        look(-10, face, 8, 5);
        known();
        rest(80); // the book says that all was erased
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(4);
            fits("line", code, true);
        }
        game(() -> Words.choose("game"));
        scale(was);
        speed(0, -1);
    }

    private static void scale(int to) {
        game(() -> {
            MC.options.guiScale().set(to);
            MC.resizeDisplay();
        });
        rest(4);
    }

    // ---- a sea that nobody made

    /** Whether what is under the pointer was looked at to the end: that is done a little at a time. */
    private static boolean settled() {
        return game(() -> {
            var op = (Op) kept("Gesture", "op");
            var aim = (net.minecraft.world.phys.BlockHitResult) kept("Gesture", "aim");
            if (op == null || aim == null) return false;
            var still = Class.forName("runo.client.Shore").getDeclaredMethod("still", BlockPos.class);
            still.setAccessible(true);
            return op.a().equals(still.invoke(null, aim.getBlockPos()));
        });
    }

    /** Until the lake that is pointed at is known. */
    private static void known() {
        rest(8);
        until(60, TideScene::settled);
        rest(2);
    }

    /** The longest frame since {@link #zero()}, in milliseconds. */
    private static double frame;
    private static long frameAt;

    private static void zero() {
        game(() -> {
            var f = Class.forName("runo.client.Shore").getDeclaredField("slowest");
            f.setAccessible(true);
            f.setDouble(null, 0);
            frame = 0;
            return null;
        });
    }

    /** A picture takes the robot longer than any frame of the game: it is not to be counted. */
    private static void still(String name) {
        shot(name);
        rest(10);
    }

    private static void slow(String when) {
        System.out.printf("[tide] %s: %.1f ms at most for the water in one tick, %.1f ms the longest frame%n", when, (double) kept("Shore", "slowest"), game(() -> frame));
    }

    static void ocean() {
        server(() -> me().setInvulnerable(true));
        fresh(BAR);
        server(() -> {
            me().getInventory().setItem(0, book(2));
            me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
        });
        game(() -> MC.options.renderDistance().set(12));
        var sea = server(() -> level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.DEEP_OCEAN) || b.is(net.minecraft.world.level.biome.Biomes.DEEP_LUKEWARM_OCEAN) || b.is(net.minecraft.world.level.biome.Biomes.DEEP_COLD_OCEAN), me().blockPosition(), 6400, 32, 64));
        check("there is an ocean", sea != null, null);
        if (sea == null) return;
        double x = sea.getFirst().getX() + 0.5, z = sea.getFirst().getZ() + 0.5, face = 62.89;
        hover(x, 82, z - 22, x, face, z);
        check("and it is all there", until(1200, () -> game(() -> {
            for (int i = -128; i <= 128; i += 16) for (int k = -128; k <= 128; k += 16) if (!MC.level.hasChunk((int) x + i >> 4, (int) z + k >> 4)) return false;
            return true;
        })), null);
        game(() -> net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, net.minecraftforge.event.TickEvent.RenderTickEvent.class, e -> {
            if (e.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
            long now = System.nanoTime();
            if (frameAt != 0) frame = Math.max(frame, (now - frameAt) / 1e6);
            frameAt = now;
        }));
        rest(100);
        page(Page.STAKE);
        rest(10);
        zero();
        rest(60);
        slow("the ocean at " + (int) x + ", " + (int) z + ", with nothing in the hand");
        zero();
        page(Page.TIDE);
        Lake[] seen = {null};
        check("a piece of it", until(100, () -> (seen[0] = lake()) != null && seen[0].end == Lake.End.ROUND && settled()), told(seen[0]));
        slow("looked at for the first time");
        still("tide-ocean-0-round");
        game(() -> sizes().put(Page.TIDE, 32)); // as wide as it gets
        zero();
        look(x + 12, face, z + 6, 30);
        look(x - 12, face, z + 3, 30);
        look(x, face, z, 10);
        slow("radius 32, the pointer over it");
        zero();
        long began = server(() -> level().getGameTime());
        check("as wide as it gets", until(100, () -> (seen[0] = lake()) != null && seen[0].x1 - seen[0].x0 == 64 && settled()), told(seen[0]));
        slow("radius 32, looked at in " + (server(() -> level().getGameTime()) - began) + " ticks");
        zero();
        pull(x, face, z, 3);
        wheel(7);
        rest(40);
        var t = tide();
        check("up by ten", t != null && t.level == 72 && t.gate == null, told(t));
        slow("up by ten, " + told(t));
        still("tide-ocean-1-up");
        zero();
        wheel(-7);
        look(x, face - 20, z, 10);
        wheel(-20);
        rest(100);
        t = tide();
        check("down to the bottom, or as far as one drawing goes", t != null && t.falls && t.places.size() > 20_000, told(t));
        slow("down, " + told(t));
        still("tide-ocean-2-down");
        var op = game(() -> (Op) kept("Gesture", "op"));
        double ms = server(() -> {
            long from = System.nanoTime();
            op.apply(new View(level(), null));
            return (System.nanoTime() - from) / 1e6;
        });
        System.out.printf("[tide] the server, all of it at once: %.1f ms%n", ms);
        // Given up: a small one is made for good, in water with whatever grows and swims in it.
        page(Page.STAKE);
        button(USE, false);
        rest(4);
        page(Page.TIDE);
        rest(4);
        game(() -> sizes().put(Page.TIDE, 6));
        look(x, face, z, 5);
        known();
        speed(2, 2000);
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        int grows = server(() -> level().getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING));
        server(() -> { // kelp would go on growing meanwhile
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(0, level().getServer());
            return null;
        });
        rest(4);
        var had = server(() -> around(cx, cz));
        pull(x, face, z, -6);
        t = tide();
        check("six lower", t != null && t.level == 56, told(t));
        release("in the ocean");
        work();
        var w = wet(cx - 9, 40, cz - 9, cx + 9, 66, cz + 9);
        check("nothing runs", w[1] == 0, w[1]);
        shot("tide-ocean-3-done");
        undo();
        var now = server(() -> around(cx, cz));
        int other = 0;
        var first = new StringBuilder();
        for (var e : had.entrySet()) if (now.get(e.getKey()) != e.getValue()) {
            if (other++ < 5) first.append("; ").append(BlockPos.of(e.getKey()).toShortString()).append(": ").append(e.getValue()).append(" is ").append(now.get(e.getKey()));
        }
        check("the ocean is as it was", other == 0, other + first.toString());
        server(() -> {
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(grows, level().getServer());
            return null;
        });
        speed(2, -1);
    }

    private static Map<Long, BlockState> around(int x, int z) {
        var m = new TreeMap<Long, BlockState>();
        for (var p : BlockPos.betweenClosed(x - 9, 40, z - 9, x + 9, 66, z + 9)) m.put(p.asLong(), level().getBlockState(p));
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Map<Page, Integer> sizes() {
        return (Map<Page, Integer>) kept("Gesture", "SIZE");
    }
}
