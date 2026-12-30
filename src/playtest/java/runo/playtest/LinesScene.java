package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.core.Line;
import runo.core.Op;
import runo.core.Strand;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** Lines whose points are taken again: put, moved, raised, closed, in pieces, while they are marked and after, also from up in the air and on the way. */
final class LinesScene {
    private static final Page[] BAR = {Page.TRAIL, Page.COMPASS, Page.RIVER, Page.MOSS, Page.PLAIN};

    private LinesScene() {}

    private static int points() {
        return ((List<?>) kept("Gesture", "path")).size();
    }

    static void at(double x, double z, int ticks) {
        look(x, Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1, z, ticks);
    }

    static void post(double x, double z) {
        at(x, z, 5);
        rest(2);
        click(USE);
        rest(3);
    }

    static Object part(Object record, String name) {
        return game(() -> {
            var m = record.getClass().getDeclaredMethod(name);
            m.setAccessible(true);
            return m.invoke(record);
        });
    }

    /** Where a point is seen: of the line in the hand, or of the last one that was drawn. */
    @SuppressWarnings("unchecked")
    static Vec3 mark(int i) {
        if (points() > 0) {
            until(20, () -> ((List<?>) kept("Lines", "marks")).size() > i);
            return ((List<Vec3>) kept("Lines", "marks")).get(i);
        }
        var all = server(() -> data().drafts[0].strands);
        int id = all.get(all.size() - 1).id();
        until(20, () -> ((Map<Integer, ?>) kept("Lines", "SEEN")).containsKey(id));
        rest(2);
        return ((List<Vec3>) part(((Map<Integer, ?>) kept("Lines", "SEEN")).get(id), "marks")).get(i);
    }

    static void toPoint(int i) {
        var m = mark(i);
        look(m.x, m.y + 0.8, m.z, 6);
        rest(3);
    }

    /** What is lit: the number of the point, or null. */
    static Integer lit() {
        var l = kept("Lines", "lit");
        return l == null ? null : (Integer) part(l, "point");
    }

    /** All that is seen as drawn, with what is about to be, but for what is as in the world already. */
    @SuppressWarnings("unchecked")
    static Map<Long, BlockState> shown() {
        var ghost = (runo.core.BlockMap) kept("Gesture", "ghost");
        var drafts = (Object[]) kept("ClientBook", "drafts");
        return game(() -> {
            var f = drafts[0].getClass().getDeclaredField("map");
            f.setAccessible(true);
            var all = new HashMap<Long, BlockState>(((runo.core.BlockMap) f.get(drafts[0])).cells);
            all.putAll(ghost.cells);
            all.entrySet().removeIf(e -> MC.level.getBlockState(BlockPos.of(e.getKey())) == e.getValue());
            return all;
        });
    }

    static Map<Long, BlockState> drawing() {
        return server(() -> data().drafts[0] == null ? new HashMap<>() : new HashMap<>(data().drafts[0].map.cells));
    }

    /** Whether what was drawn is what was seen before the button was let go. */
    static void same(String what, Map<Long, BlockState> seen) {
        var got = drawing();
        int off = 0;
        for (var e : seen.entrySet()) if (got.get(e.getKey()) != e.getValue()) off++;
        for (var k : got.keySet()) if (!seen.containsKey(k)) off++;
        check(what, off == 0 && got.size() > 10, off + " of " + got.size() + " are not");
    }

    private static List<Strand> strands() {
        return server(() -> data().drafts[0] == null ? List.of() : data().drafts[0].strands);
    }

    static void undo() {
        tap(code("key.runo.undo"));
        rest(6);
    }

    static void redo() {
        tap(code("key.runo.undo"), GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT);
        rest(6);
    }

    /** Opens the fan and picks one of what is in it, by its picture. */
    static void pick(String picture) {
        int mode = code("key.runo.mode");
        down(mode);
        for (int i = 0; i < 9; i++) again(mode);
        int n = game(() -> {
            var f = Class.forName("runo.client.Modes").getDeclaredMethod("fan", Page.class);
            f.setAccessible(true);
            var c = Class.forName("runo.client.ClientBook").getDeclaredMethod("page");
            c.setAccessible(true);
            int i = 0;
            for (var o : (List<?>) f.invoke(null, c.invoke(null))) {
                var m = o.getClass().getDeclaredMethod("picture");
                m.setAccessible(true);
                if (m.invoke(o).equals(picture)) return i;
                i++;
            }
            return -1;
        });
        int now = game(() -> {
            var f = Class.forName("runo.client.Modes").getDeclaredMethod("lit");
            f.setAccessible(true);
            return (int) f.invoke(null);
        });
        check("the fan has " + picture, n >= 0, n);
        for (int i = 0; i < Math.abs(n - now); i++) wheel(n > now ? -1 : 1);
        rest(4);
        shot("fan-" + picture);
        up(mode);
        rest(5);
    }

    /** Seen from above, no way through from there to the outside. */
    private static boolean tight(java.util.function.Predicate<BlockState> wall, BlockPos in) {
        var around = new HashSet<Long>();
        for (var e : data().drafts[0].map.cells.long2ObjectEntrySet()) if (wall.test(e.getValue())) around.add(BlockPos.asLong(BlockPos.getX(e.getLongKey()), 0, BlockPos.getZ(e.getLongKey())));
        var op = data().drafts[0].strands.get(0).op();
        for (var q : op.thread(new runo.core.View(level(), null)).line()) { // where the hill is higher than the wall, the hill is the wall
            int x = (int) Math.round(q[0]), z = (int) Math.round(q[2]);
            if (Land.height(x, z) >= Math.round(q[1]) + Math.max(0, op.amount() - 1)) around.add(BlockPos.asLong(x, 0, z));
        }
        var seen = new HashSet<BlockPos>();
        var next = new ArrayDeque<BlockPos>();
        next.add(in);
        while (!next.isEmpty()) {
            var p = next.poll();
            if (!seen.add(p)) continue;
            if (p.distManhattan(in) > 60) {
                return false;
            }
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (!around.contains(BlockPos.asLong(p.getX() + d.getStepX(), 0, p.getZ() + d.getStepZ()))) next.add(p.relative(d));
        }
        return true;
    }

    static void run() {
        fresh(BAR);
        trail();
    }

    /** A trail along a lake, with a point of it dragged over the water: there it is a bridge, and it is seen before the button is let go. */
    static void lake() {
        fresh(BAR);
        page(Page.TRAIL);
        int g = Land.height(0, 0);
        PathScene.water(g);
        hover(-19, g + 17, -19, 0.5, g, 0.5);
        rest(60); // so much new land takes the game a while, and it would miss a click
        at(-17.5, g + 1, -13.5);
        at(-18.5, g + 1, 0.5);
        at(-17.5, g + 1, 13.5);
        check("three points on the shore", points() == 3, points());
        toPoint(2);
        click(USE);
        rest(8);
        check("on the shore it is a path, and no bridge", over(drawing(), g) == 0 && drawing().size() > 10, over(drawing(), g) + " of " + drawing().size());
        shot("lake-0-shore");
        toPoint(1);
        button(USE, true);
        rest(3);
        look(-1.5, g + 1, 0.5, 8);
        rest(4);
        var seen = shown();
        check("dragged over the water it is a bridge, before it is let go", over(seen, g) > 20 && piers(seen, g) > 0, over(seen, g) + " of floor, " + piers(seen, g) + " under the water");
        shot("lake-1-dragged");
        button(USE, false);
        rest(8);
        same("as it was seen", seen);
        toPoint(1);
        for (int i = 0; i < 4; i++) wheel(1);
        rest(4);
        seen = shown();
        shot("lake-2-raised");
        rest(24);
        same("raised over the water, too", seen);
        check("and its middle is higher", drawing().keySet().stream().mapToInt(k -> BlockPos.getY(k)).max().orElse(0) >= g + 4, drawing().keySet().stream().mapToInt(k -> BlockPos.getY(k)).max());
        undo();
        toPoint(1);
        click(USE);
        rest(4);
        toPoint(0);
        seen = shown();
        click(USE);
        rest(8);
        same("closed around, from shore to shore and back", seen);
        shot("lake-3-closed");
        undo();
        undo();
        check("back on the shore", over(drawing(), g) == 0 && drawing().size() > 10, over(drawing(), g));
    }

    private static void at(double x, int y, double z) {
        look(x, y, z, 5);
        rest(2);
        click(USE);
        rest(3);
    }

    private static int over(Map<Long, BlockState> all, int g) {
        return (int) all.entrySet().stream().filter(e -> !e.getValue().isAir() && BlockPos.getY(e.getKey()) > g && Math.abs(BlockPos.getX(e.getKey())) < 9).count();
    }

    private static int piers(Map<Long, BlockState> all, int g) {
        return (int) all.entrySet().stream().filter(e -> !e.getValue().isAir() && BlockPos.getY(e.getKey()) < g && Math.abs(BlockPos.getX(e.getKey())) < 9).count();
    }

    /** The same for the lines and walls of the compass, and for a river. */
    static void others() {
        compass();
        river();
    }

    private static void trail() {
        int g = Land.height(0, 0);
        hover(-14, g + 15, -14, 0.5, g, 0.5);
        page(Page.TRAIL);
        rest(10);
        post(-8.5, -7.5);
        post(0.5, -9.5);
        post(9.5, 5.5);
        check("three points", points() == 3, points());

        // While it is marked: one of them goes up, another comes in between, and one step back at a time.
        toPoint(1);
        check("the point under the pointer is lit", Integer.valueOf(1).equals(lit()), lit());
        shot("lines-0-lit");
        for (int i = 0; i < 5; i++) wheel(1);
        rest(4);
        int page = server(() -> data().page);
        check("the wheel raises it, and the page stays", page == 0 && (int) kept("Lines", "held") == 2, page + ", " + kept("Lines", "held"));
        shot("lines-1-raised");
        undo();
        check("that is one step", points() == 3 && (int) kept("Lines", "held") == 0, points() + ", " + kept("Lines", "held"));
        var mid = game(() -> {
            var l = (List<?>) kept0("Gesture", "middle");
            return (Vec3) l.get(l.size() * 3 / 5);
        });
        look(mid.x, mid.y, mid.z, 5);
        rest(3);
        check("on the line there is room for one more", lit() != null && lit() < 0, lit());
        shot("lines-2-between");
        click(USE);
        rest(3);
        check("a click puts it there", points() == 4, points());
        undo();
        check("and that is a step too", points() == 3, points());
        toPoint(1);
        click(HIT);
        rest(3);
        check("the other button takes away the one that is lit", points() == 2 && ((BlockPos) ((List<?>) kept("Gesture", "path")).get(1)).getX() == 9, kept("Gesture", "path"));
        undo();
        toPoint(2);
        shot("lines-3-end");
        var seen = shown();
        click(USE);
        rest(8);
        check("the last one again ends it", points() == 0 && strands().size() == 1, points() + ", " + strands().size());
        same("what is drawn is what was seen", seen);

        // Drawn already, and still alive: taken while flying, and dragged on the way.
        toPoint(1);
        check("its points are still there", Integer.valueOf(1).equals(lit()), lit());
        shot("lines-4-alive");
        var before = drawing();
        button(USE, true);
        rest(3);
        double[][] way = {{1, -6, 0.6}, {3, -3, 1.2}, {4, 0, 1.8}};
        for (var w : way) {
            server(() -> me().teleportTo(level(), -14 + w[2] * 2, g + 15 + w[2], -14, me().getYRot(), me().getXRot()));
            at(w[0] + 0.5, w[1] + 0.5, 5);
            rest(2);
        }
        shot("lines-5-dragged");
        seen = shown();
        button(USE, false);
        rest(8);
        same("dragged while flying, it is as it was seen", seen);
        check("in the place it was let go", strands().get(0).op().path().get(1).closerThan(new BlockPos(4, g, 0), 4), strands().get(0).op().path());
        check("and it moved", !drawing().equals(before), "no");
        undo();
        check("one step back", drawing().equals(before), "not as before");
        check("with its points where they were", strands().size() == 1 && strands().get(0).op().path().get(1).getZ() == -10, strands().get(0).op().path());
        redo();
        same("and forward again", seen);

        // In the air, with the land coming up under it; and it goes sideways at that height.
        toPoint(1);
        for (int i = 0; i < 6; i++) wheel(1);
        rest(4);
        shot("lines-6-high");
        seen = shown();
        rest(22);
        same("raised, it goes back by itself", seen);
        int top = strands().get(0).op().path().get(1).getY();
        toPoint(1);
        button(USE, true);
        rest(3);
        look(-1, g + 9, -4, 6);
        rest(3);
        seen = shown();
        shot("lines-7-sideways");
        button(USE, false);
        rest(8);
        same("up there it goes sideways", seen);
        check("as high as before", strands().get(0).op().path().get(1).getY() == top, strands().get(0).op().path().get(1).getY() + " and " + top);

        // Taken up again with a click, to go on, and closed.
        toPoint(2);
        click(USE);
        rest(5);
        check("a click on a point takes the line up again", points() == 3 && strands().isEmpty(), points() + ", " + strands().size());
        post(-4.5, 9.5);
        check("one more point", points() == 4, points());
        toPoint(0);
        shot("lines-8-about-to-close");
        seen = shown();
        click(USE);
        rest(8);
        same("closed as it was seen before", seen);
        check("the first one closes it", points() == 0 && strands().size() == 1 && strands().get(0).op().line().loop(), points() + ", " + strands().size());
        rest(6);
        shot("lines-9-closed");
        var last = drawing();
        pickOn(0, "corner");
        rest(20);
        check("with corners", strands().get(0).op().line().straight() && !drawing().equals(last), strands().get(0).op().line());
        shot("lines-10-corners");
        pickOn(0, "dashed");
        rest(20);
        check("and in pieces", strands().get(0).op().line().dashed(), strands().get(0).op().line());
        shot("lines-11-pieces");
        check("the next line is not", (int) kept("Lines", "style") == 0, kept("Lines", "style"));
        undo();
        undo();
        check("two steps back", drawing().equals(last), "not as before");
        var plan = drawing();
        tap(code("key.runo.execute"));
        check("it is made", finish(1500), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> !runo.core.Cost.sameGround(level().getBlockState(BlockPos.of(e.getKey())), e.getValue())).count());
        check("as it was drawn", off == 0 && drawn() == 0, off + " are not, " + drawn() + " left");
        rest(10);
        shot("lines-12-made");
    }

    private static Object kept0(String type, String name) throws ReflectiveOperationException {
        var f = Class.forName("runo.client." + type).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static void pickOn(int point, String picture) {
        toPoint(point);
        pick(picture);
    }

    private static void compass() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int i = 0; i < 8; i++) me().getInventory().setItem(20 + i, new ItemStack(Items.STONE_BRICKS, 64));
        });
        hover(-13, g + 15, -13, 0.5, g, 0.5);
        page(Page.COMPASS);
        rest(6);
        CompassScene.choose(runo.core.Shape.Kind.LINE);
        post(-6.5, -6.5);
        check("a click begins one that goes from point to point", points() == 1, points());
        post(4.5, -5.5);
        at(6.5, 2.5, 5);
        button(USE, true); // held, the new point goes along
        rest(2);
        at(7.5, 6.5, 6);
        rest(2);
        button(USE, false);
        rest(3);
        check("held, the new point goes with the pointer", points() == 3 && ((BlockPos) ((List<?>) kept("Gesture", "path")).get(2)).getZ() >= 5, kept("Gesture", "path"));
        toPoint(1);
        for (int i = 0; i < 8; i++) wheel(1);
        rest(4);
        shot("line-0-air");
        toPoint(2);
        var seen = shown();
        click(USE);
        rest(8);
        same("a line through the air", seen);
        check("as high as the wheel said", server(() -> data().drafts[0].map.bounds().getYSpan()) >= 8, server(() -> data().drafts[0].map.bounds()));
        shot("line-1-drawn");
        undo();
        check("one step", drawn() == 0, drawn());

        // A wall all around, without a hole.
        CompassScene.choose(runo.core.Shape.Kind.WALL);
        hover(-13, g + 15, -13, 0.5, g, 0.5);
        post(-6.5, -6.5);
        post(5.5, -7.5);
        post(8.5, 4.5);
        post(-3.5, 8.5);
        toPoint(0);
        seen = shown();
        click(USE);
        rest(8);
        same("a wall all around", seen);
        shot("wall-0-around");
        check("it closes without a hole", server(() -> tight(s -> !s.isAir(), new BlockPos(0, 0, 0))), "open");
        toPoint(2);
        button(USE, true);
        rest(3);
        look(11.5, Land.height(11, 9) + 1 + 4.9, 9.5, 8); // what is held is the top of it
        rest(3);
        seen = shown();
        button(USE, false);
        rest(8);
        same("a corner of it is moved", seen);
        var foot = strands().get(0).op().path().get(2);
        var top = new net.minecraft.world.phys.Vec3(foot.getX() + 0.5, foot.getY() + 4.9, foot.getZ() + 0.5);
        double aside = game(() -> top.subtract(MC.player.getEyePosition()).normalize().distanceTo(MC.player.getViewVector(1)));
        check("its top stays under the pointer", aside < 0.04, aside + ", " + foot);
        check("and its foot on the ground", foot.getY() == Land.height(foot.getX(), foot.getZ()) + 1, foot);
        check("still without a hole", server(() -> tight(s -> !s.isAir(), new BlockPos(0, 0, 0))), "open");
        shot("wall-1-moved");
        // Other blocks are asked for, and then a corner goes back: it is of the new ones all along, and is shown like that before it is let go.
        var earth = drawing().values().stream().filter(s -> !s.isAir()).map(BlockState::getBlock).distinct().toList();
        game(() -> {
            var with = new java.util.LinkedHashMap<net.minecraft.world.level.block.Block, BlockState>();
            for (var k : earth) with.put(k, net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState());
            runo.net.Net.toServer(new runo.net.ToServer.Swap(null, false, with));
            return null;
        });
        rest(8);
        toPoint(2);
        button(USE, true);
        rest(3);
        look(8.5, Land.height(8, 4) + 1 + 4.9, 4.5, 8);
        rest(3);
        seen = shown();
        shot("wall-1-other-blocks");
        button(USE, false);
        rest(8);
        same("a corner of it is moved, of other blocks", seen);
        var old = drawing().values().stream().filter(s -> !s.isAir() && !s.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS)).toList();
        check("and none of the old ones is in it", old.isEmpty(), old.size() + " of " + drawing().size() + ", from " + earth);
        var plan = drawing();
        tap(code("key.runo.execute"));
        check("the wall is built", finish(1500), "still working");
        var off = server(() -> plan.entrySet().stream().filter(e -> !runo.core.Cost.sameGround(level().getBlockState(BlockPos.of(e.getKey())), e.getValue())) // it is of earth, and grass grows on it
                .map(e -> BlockPos.of(e.getKey()).toShortString() + " " + level().getBlockState(BlockPos.of(e.getKey())) + " for " + e.getValue()).toList());
        check("as it was drawn", off.isEmpty() && drawn() == 0, off + " are not, " + drawn() + " left");
        rest(10);
        shot("wall-2-built");
    }

    private static void river() {
        fresh(BAR);
        int g = Land.height(0, 0);
        hover(-14, g + 16, -14, 0.5, g, 0.5);
        page(Page.RIVER);
        rest(6);
        post(-7.5, -6.5);
        post(6.5, -8.5);
        post(9.5, 6.5);
        post(-5.5, 8.5);
        check("a river goes from point to point too", points() == 4, points());
        toPoint(1);
        int deep = (int) kept("Gesture", "wheel");
        wheel(1);
        rest(3);
        check("the wheel on a point makes it deeper", (int) kept("Gesture", "wheel") == deep + 1, kept("Gesture", "wheel"));
        toPoint(0);
        var seen = shown();
        click(USE);
        rest(8);
        same("a moat", seen);
        shot("river-0-moat");
        check("it closes", strands().get(0).op().line().loop() && server(() -> tight(s -> s.is(Blocks.WATER), new BlockPos(1, 0, 1))), "open");
    }
}
