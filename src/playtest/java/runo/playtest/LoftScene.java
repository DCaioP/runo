package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.core.Op;
import runo.core.Shape;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LinesScene.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** A sheet between two lines: a roof over two walls, a tent that closes to a tip, and a sail with two strokes; put, pulled, raised and swollen from up in the air, and built. */
final class LoftScene {
    private static final Page[] BAR = {Page.COMPASS, Page.MOSS, Page.TRAIL, Page.STAKE, Page.PLAIN};
    private static final int WIDE = 7, DEEP = 4;

    private LoftScene() {}

    private static int split() {
        return (int) kept("Lines", "split");
    }

    private static int points() {
        return ((List<?>) kept("Gesture", "path")).size();
    }

    /** Aims at the top of that block. */
    private static void over(int x, int y, int z) {
        look(x + 0.5, y + 1, z + 0.5, 6);
        rest(3);
    }

    private static void put(int x, int y, int z) {
        over(x, y, z);
        click(USE);
        rest(4);
    }

    private static Op op() {
        return (Op) kept("Gesture", "op");
    }

    private static Op drawn(int i) {
        return server(() -> data().drafts[0].strands.get(i).op());
    }

    /** How many columns between the walls have nothing over them. */
    private static int bare(Map<Long, BlockState> all) {
        var over = new HashSet<Long>();
        for (long k : all.keySet()) over.add(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)));
        int n = 0;
        for (int x = -WIDE; x <= WIDE; x++) for (int z = -DEEP; z <= DEEP; z++) if (!over.contains(BlockPos.asLong(x, 0, z))) n++;
        return n;
    }

    /** Whether nothing gets out from there, over the highest place it stands on: below that the land has hollows. */
    private static boolean tight(Map<Long, BlockState> all, BlockPos in, int foot) {
        var seen = new HashSet<BlockPos>();
        var next = new ArrayDeque<BlockPos>();
        next.add(in);
        while (!next.isEmpty()) {
            var p = next.poll();
            if (all.containsKey(p.asLong()) || p.getY() <= Math.max(foot, Land.height(p.getX(), p.getZ())) || !seen.add(p)) continue;
            if (p.distManhattan(in) > 50) return false;
            for (var d : net.minecraft.core.Direction.values()) next.add(p.relative(d));
        }
        return true;
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0), low = g + 4, high = g + 9;
        server(() -> {
            for (int x = -WIDE; x <= WIDE; x++)
                for (int z : new int[]{DEEP, -DEEP})
                    for (int y = Land.height(x, z) + 1; y <= (z > 0 ? low : high); y++) level().setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            for (int i = 0; i < 10; i++) me().getInventory().setItem(9 + i, new ItemStack(i < 6 ? Items.DARK_OAK_PLANKS : i < 8 ? Items.WHITE_WOOL : Items.LIGHT_BLUE_WOOL, 64));
            data().palette.clear();
            data().palette.add(Blocks.DARK_OAK_PLANKS.defaultBlockState());
            data().changed();
        });
        hover(-4, g + 19, 19, 0, g + 5, 0);
        page(Page.COMPASS);
        rest(8);
        pick("sheet");
        check("the compass goes from one line to another", Shape.Kind.of((int) kept("Gesture", "shape")) == Shape.Kind.SHEET, kept("Gesture", "shape"));
        roof(g, low, high);
        tent();
        sail();
    }

    private static void roof(int g, int low, int high) {
        put(-WIDE, low, DEEP);
        put(WIDE, low, DEEP);
        check("the first line has two ends", points() == 2 && split() == 0, points() + ", " + split());
        toPoint(1);
        shot("loft-0-first");
        click(USE);
        rest(6);
        check("a click on its last point, and it is done, and still in the hand", points() == 2 && split() == 2, points() + ", " + split());
        look(0, low - 1, 12, 6);
        rest(6);
        shot("loft-1-other");
        over(-WIDE, high, -DEEP);
        check("the other one begins under the pointer, and it is stretched to there", op() != null && op().isSheet() && shown().size() > 40, op() == null ? null : shown().size());
        shot("loft-2-tip");
        click(USE);
        rest(4);
        over(WIDE, high, -DEEP);
        shot("loft-3-stretched");
        click(USE);
        rest(4);
        toPoint(3);
        var seen = shown();
        shot("loft-4-end");
        click(USE);
        rest(8);
        same("a roof, as it was seen", seen);
        check("without a hole", bare(drawing()) == 0, bare(drawing()) + " columns are bare");
        check("nothing is in the hand", points() == 0 && split() == 0, points() + ", " + split());

        // Swollen, with the wheel, from any place that is not one of its points.
        toPoint(2);
        click(USE);
        rest(5);
        check("a click on a point, and it is in the hand again", points() == 4 && split() == 2, points() + ", " + split());
        look(0, g + 7, 0, 6);
        rest(20);
        for (int i = 0; i < 3; i++) wheel(1);
        rest(4);
        check("the wheel makes it swell", op() != null && op().amount() == 3 && !op().alt(), op() == null ? null : op().amount());
        shot("loft-5-swollen");
        toPoint(3);
        seen = shown();
        click(USE);
        rest(8);
        same("swollen, as it was seen", seen);
        undo();
        check("a step back, and it is flat", drawn(0).amount() == 0, drawn(0).amount());

        // Raised, and pulled in the air: the point goes at the height it has.
        toPoint(3);
        for (int i = 0; i < 3; i++) wheel(1);
        rest(24);
        var was = drawn(0).points().get(3);
        check("the wheel over a point is its height, also when it is drawn", was.getY() == high + 4, was);
        toPoint(3);
        button(USE, true);
        rest(3);
        look(WIDE + 4.5, high + 4 + 1.9, -DEEP - 3.5, 8);
        rest(3);
        seen = shown();
        shot("loft-6-pulled");
        button(USE, false);
        rest(8);
        same("one of its points is moved", seen);
        var now = drawn(0).points().get(3);
        check("it went along, and at its height", now.getX() > was.getX() + 1 && now.getX() < was.getX() + 8 && now.getY() == was.getY(), was + " to " + now);
        check("still without a hole", bare(drawing()) == 0, bare(drawing()) + " columns are bare");
        undo();
        check("back again", drawn(0).points().get(3).equals(was), drawn(0).points());
        undo();

        var plan = drawing();
        tap(code("key.runo.execute"));
        check("the roof is built", finish(1500), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> level().getBlockState(BlockPos.of(e.getKey())) != e.getValue()).count());
        check("of real blocks, as it was drawn", off == 0 && Playtest.drawn() == 0, off + " are not, " + Playtest.drawn() + " left");
        hover(-15, g + 14, 13, 0, g + 5, 0);
        tap(code("key.runo.book"));
        rest(90);
        shot("loft-7-built");
        tap(code("key.runo.book"));
        rest(12);
    }

    /** Four points closed to a loop, and over them only one: it runs to a tip. */
    private static void tent() {
        server(() -> {
            data().palette.clear();
            data().palette.add(Blocks.WHITE_WOOL.defaultBlockState());
            data().palette.add(Blocks.LIGHT_BLUE_WOOL.defaultBlockState());
            data().changed();
        });
        int cx = 22, cz = -14;
        hover(cx, Land.height(cx, cz) + 21, cz + 17, cx, Land.height(cx, cz), cz);
        int[][] at = {{-6, -6}, {6, -6}, {6, 6}, {-6, 6}};
        for (var q : at) post(cx + q[0] + 0.5, cz + q[1] + 0.5);
        toPoint(0);
        shot("loft-8-loop");
        click(USE);
        rest(6);
        check("a click on the first point closes it, and it is done", split() == 4 && (boolean) kept("Lines", "loop"), split() + ", " + kept("Lines", "loop"));
        post(cx + 0.5, cz + 0.5);
        check("one point over it", points() == 5, points());
        for (int i = 0; i < 9; i++) wheel(1);
        rest(4);
        toPoint(4);
        shot("loft-9-tent");
        var seen = shown();
        click(USE);
        rest(8);
        same("it closes to a tip, as it was seen", seen);
        int foot = drawn(0).points().subList(0, 4).stream().mapToInt(BlockPos::getY).max().orElse(0);
        check("a tent has no hole", tight(drawing(), new BlockPos(cx, foot + 1, cz), foot) && drawn(0).points().get(4).getY() > foot + 4, "open, " + drawn(0).points());
        undo();
        check("one step", Playtest.drawn() == 0, Playtest.drawn());
    }

    /** Each line with one stroke, and the blocks go from the one to the other. */
    private static void sail() {
        int h = Land.height(22, -14);
        hover(22, h + 19, 5, 22, h, -14);
        at(14.5, -8.5, 6);
        rest(3);
        button(USE, true);
        rest(3);
        at(28.5, -8.5, 10);
        rest(3);
        button(USE, false);
        rest(5);
        check("one stroke is the first line", points() == 2 && split() == 2, points() + ", " + split());
        toPoint(1);
        pick("blend");
        at(16.5, -20.5, 6);
        rest(3);
        button(USE, true);
        rest(3);
        at(26.5, -23.5, 10);
        for (int i = 0; i < 2; i++) wheel(1);
        rest(4);
        var seen = shown();
        shot("loft-10-sail");
        button(USE, false);
        rest(8);
        same("and another one the second", seen);
        check("they are two lines of one sheet", drawn(0).isSheet() && drawn(0).points().size() == 4 && drawn(0).amount() == 2, drawn(0).points().size() + ", " + drawn(0).amount());
        check("from one block to the other", drawing().get(drawn(0).points().get(0).asLong()).is(Blocks.WHITE_WOOL) && drawing().get(drawn(0).points().get(3).asLong()).is(Blocks.LIGHT_BLUE_WOOL), "it is not");
        hover(36, h + 12, 4, 22, h + 2, -16);
        rest(8);
        shot("loft-11-sail");
        tap(code("key.runo.clear"));
        rest(6);
        check("and gone", Playtest.drawn() == 0, Playtest.drawn());
    }
}
