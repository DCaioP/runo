package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Line;
import runo.core.Op;
import runo.core.Shape;
import runo.core.Strand;
import runo.net.ToServer.Action;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Lines whose points are moved after they were drawn: what is there then is what would be there had they been drawn like that, and nothing else is touched. */
@GameTestHolder("runo_lines")
@PrefixGameTestTemplate(false)
public final class LineTests {
    private static final String T = "bench";
    private static int gesture = 1000;

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    private static Bench hills(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 10 + Bench.bump(x, z, 25, 14, 40, 5));
        return b;
    }

    private static Op trail(int way, int radius, Line how, BlockPos... at) {
        return new Op(Op.Type.TRAIL, at[0], at[at.length - 1], Direction.UP, 0, radius, way, false, null, List.of(), false, List.of(at), null, null, how);
    }

    private static Op shape(Shape.Kind k, int high, Line how, BlockPos... at) {
        return new Op(Op.Type.COMPASS, at[0], at[at.length - 1], Direction.UP, high, 1, k.ordinal(), false, null, List.of(), false, List.of(at), null, null, how);
    }

    private static int draw(Bench b, Op o) {
        b.page(o.type() == Op.Type.TRAIL ? Page.TRAIL : o.type() == Op.Type.RIVER ? Page.RIVER : Page.COMPASS);
        Grimoire.stroke(b.player, o, ++gesture);
        var l = lines(b);
        return l.isEmpty() ? -1 : l.get(l.size() - 1).id();
    }

    private static void move(Bench b, int id, Op to) {
        Grimoire.lift(b.player, id, ++gesture);
        Grimoire.stroke(b.player, to, gesture);
    }

    private static List<Strand> lines(Bench b) {
        for (var d : b.data.drafts) if (d != null) return d.strands;
        return List.of();
    }

    private static void same(Map<Long, BlockState> got, Map<Long, BlockState> want, String what) {
        int off = 0;
        for (var e : want.entrySet()) if (got.get(e.getKey()) != e.getValue()) off++;
        for (var k : got.keySet()) if (!want.containsKey(k)) off++;
        check(off == 0, what + ": " + off + " blocks are not the same, of " + want.size());
    }

    /** How many pieces it is in, where what touches by a corner is one. */
    private static int pieces(java.util.Collection<Long> cells) {
        var left = new HashSet<>(cells);
        int n = 0;
        while (!left.isEmpty()) {
            n++;
            var next = new ArrayDeque<Long>();
            next.add(left.iterator().next());
            left.remove(next.peek());
            while (!next.isEmpty()) {
                long c = next.poll();
                for (int i = 0; i < 27; i++) {
                    long q = BlockPos.offset(c, i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1);
                    if (left.remove(q)) next.add(q);
                }
            }
        }
        return n;
    }

    /** A point goes somewhere else: it is as if it had been there from the start; and that is one step, back and forth. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void moved(GameTestHelper t) {
        var b = hills(t);
        BlockPos[] land = {b.abs(6, 10, 8), b.abs(18, 10, 24), b.abs(34, 10, 20)}, air = {land[0].above(), land[1].above(6), land[2].above()};
        for (var kind : List.of(trail(Op.GROUND, 1, Line.PLAIN, land), trail(Op.BRIDGE, 1, Line.PLAIN, land), shape(Shape.Kind.WALL, 5, Line.PLAIN, air), shape(Shape.Kind.LINE, 0, Line.PLAIN, air))) {
            var from = kind.type() == Op.Type.TRAIL ? land : air;
            BlockPos[] to = {from[0], from[1].offset(3, 0, -11), from[2]};
            int id = draw(b, kind);
            var before = b.drawing();
            check(before.size() > 20 && lines(b).size() == 1, "nothing was drawn: " + before.size());
            move(b, id, kind.through(List.of(to), Line.PLAIN));
            var after = b.drawing();
            check(lines(b).size() == 1 && lines(b).get(0).id() == id && lines(b).get(0).op().points().get(1).equals(to[1]), "it is another line now");
            b.act(Action.UNDO);
            same(b.drawing(), before, "one step back");
            check(lines(b).get(0).op().points().get(1).equals(from[1]), "its points are not back");
            b.act(Action.REDO);
            same(b.drawing(), after, "and forward");
            check(lines(b).get(0).op().points().get(1).equals(to[1]), "its points did not come along");
            b.act(Action.UNDO);
            b.act(Action.UNDO);
            check(b.drawing().isEmpty() && lines(b).isEmpty(), "something stayed");
            draw(b, kind.through(List.of(to), Line.PLAIN));
            same(after, b.drawing(), "as if it had been drawn there, a " + kind.type());
            b.act(Action.CLEAR);
        }
        t.succeed();
    }

    /** What came after a line is still there when that one moves, and what was painted on it too. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void others(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        var first = shape(Shape.Kind.WALL, 4, Line.PLAIN, b.abs(5, 11, 10), b.abs(20, 11, 10), b.abs(35, 11, 10));
        int id = draw(b, first);
        draw(b, trail(Op.GROUND, 1, Line.PLAIN, b.abs(28, 10, 4), b.abs(28, 10, 18), b.abs(28, 10, 34)));
        int second = lines(b).get(1).id();
        var road = new TreeMap<>(b.drawing());
        road.keySet().removeIf(k -> BlockPos.getZ(k) < b.abs(0, 0, 12).getZ());
        check(road.size() > 30, "no trail: " + road.size());
        // Somebody takes a piece of the wall back, where it is not going to change.
        b.rub(Page.COMPASS, b.abs(7, 12, 10), Direction.UP, 1);
        check(!b.drawing().containsKey(b.abs(7, 12, 10).asLong()), "nothing was taken back");
        move(b, id, first.through(List.of(b.abs(5, 11, 10), b.abs(20, 11, 10), b.abs(35, 11, 3)), new Line(Line.STRAIGHT, 0)));
        var now = b.drawing();
        for (var e : road.entrySet()) check(now.get(e.getKey()) == e.getValue(), "the other line changed at " + BlockPos.of(e.getKey()));
        check(!now.containsKey(b.abs(7, 12, 10).asLong()), "what was taken back came again");
        check(now.containsKey(b.abs(12, 12, 10).asLong()) && !now.containsKey(b.abs(33, 14, 10).asLong()), "the wall did not move");
        // And the one that came later can go as well, and leaves the wall as it is without it.
        b.page(Page.TRAIL);
        Grimoire.lift(b.player, second, ++gesture);
        check(lines(b).size() == 1 && lines(b).get(0).id() == id, "the wrong one was taken");
        for (var k : road.keySet()) check(!b.drawing().containsKey(k), "part of it stayed");
        b.act(Action.PAGE, 0);
        same(b.drawing(), now, "given up, it is back");
        t.succeed();
    }

    /** Its blocks were changed for others, and then a point goes somewhere else: all of it is of the new ones, where it was and where it comes to. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void changed(GameTestHelper t) {
        var b = hills(t);
        BlockPos[] at = {b.abs(6, 13, 8), b.abs(18, 17, 24), b.abs(34, 13, 20)};
        var to = List.of(at[0], at[1].offset(3, 0, -11), at[2]);
        b.data.palette.add(Blocks.OAK_PLANKS.defaultBlockState());
        var across = shape(Shape.Kind.WALL, 5, Line.PLAIN, b.abs(18, 12, 6), b.abs(20, 12, 34));
        draw(b, across);
        var wall = shape(Shape.Kind.WALL, 5, Line.PLAIN, at);
        int id = draw(b, wall);
        var oak = b.drawing();
        Grimoire.swap(b.player, null, false, Map.of(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.OAK_STAIRS, Blocks.SPRUCE_STAIRS.defaultBlockState()));
        var spruce = b.drawing();
        check(spruce.size() == oak.size() && spruce.values().stream().allMatch(s -> s.is(Blocks.SPRUCE_PLANKS)), "it did not change");
        move(b, id, wall.through(to, Line.PLAIN));
        var moved = b.drawing();
        var other = moved.values().stream().filter(s -> !s.is(Blocks.SPRUCE_PLANKS)).toList();
        check(other.isEmpty(), other.size() + " of " + moved.size() + " are of the old block again");
        check(!moved.keySet().equals(spruce.keySet()), "it did not move");
        // One more change on top of it, and it is of that; and every step can be taken back, with what the line is made of.
        Grimoire.swap(b.player, null, false, Map.of(Blocks.SPRUCE_PLANKS, Blocks.BRICKS.defaultBlockState()));
        move(b, id, wall);
        check(b.drawing().values().stream().allMatch(s -> s.is(Blocks.BRICKS)) && b.drawing().keySet().equals(oak.keySet()), "not all of it is of bricks");
        b.act(Action.UNDO);
        b.act(Action.UNDO);
        same(b.drawing(), moved, "before the bricks");
        b.act(Action.UNDO);
        same(b.drawing(), spruce, "before it moved");
        b.act(Action.UNDO);
        same(b.drawing(), oak, "before anything changed");
        move(b, id, wall.through(to, Line.PLAIN));
        check(b.drawing().values().stream().allMatch(s -> s.is(Blocks.OAK_PLANKS)), "taken back, it is of the first block");
        t.succeed();
    }

    /** A fence that became a wall holds on to what is beside it, wherever the line goes; and what the land has already is not changed. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void joined(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        b.data.palette.add(Blocks.OAK_FENCE.defaultBlockState());
        var line = shape(Shape.Kind.LINE, 0, new Line(Line.STRAIGHT, 0), b.abs(5, 11, 10), b.abs(20, 11, 10), b.abs(35, 11, 10));
        int id = draw(b, line);
        Grimoire.swap(b.player, null, false, Map.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL.defaultBlockState()));
        move(b, id, line.through(List.of(b.abs(5, 11, 16), b.abs(20, 11, 16), b.abs(35, 11, 16)), new Line(Line.STRAIGHT, 0)));
        var now = b.drawing();
        check(now.size() == 31, now.size() + " blocks");
        for (int x = 6; x < 35; x++) {
            var s = now.get(b.abs(x, 11, 16).asLong());
            check(s != null && s.is(Blocks.COBBLESTONE_WALL), "at " + x + " is " + s);
            check(s.getValue(net.minecraft.world.level.block.WallBlock.EAST_WALL) != net.minecraft.world.level.block.state.properties.WallSide.NONE && s.getValue(net.minecraft.world.level.block.WallBlock.WEST_WALL) != net.minecraft.world.level.block.state.properties.WallSide.NONE, "at " + x + " it stands alone: " + s);
        }
        t.succeed();
    }

    /** A line in the hand is never lost: with anything else that is done, and with a stroke that is refused, it is where it was. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void givenUp(GameTestHelper t) {
        var b = hills(t);
        var o = trail(Op.GROUND, 1, Line.PLAIN, b.abs(6, 10, 8), b.abs(18, 10, 24), b.abs(34, 10, 20));
        int id = draw(b, o);
        var before = b.drawing();
        Grimoire.lift(b.player, id + 77, ++gesture);
        same(b.drawing(), before, "no such line");
        for (int i = 0; i < 4; i++) {
            Grimoire.lift(b.player, id, ++gesture);
            check(b.drawing().isEmpty() && lines(b).isEmpty(), "it is still there");
            switch (i) {
                case 0 -> b.act(Action.PAGE, 3);
                case 1 -> Grimoire.lift(b.player, 0, 0);
                case 2 -> Grimoire.stroke(b.player, o.through(List.of(b.abs(6, 10, 8), b.abs(18, 10, 24), b.abs(9000, 10, 20)), Line.PLAIN), gesture); // nobody reaches that far
                default -> b.act(Action.TOGGLE);
            }
            same(b.drawing(), before, "given up, " + i);
            check(lines(b).size() == 1 && lines(b).get(0).id() == id, "without its points, " + i);
            if (i == 3) b.act(Action.TOGGLE);
            b.page(Page.TRAIL);
        }
        b.act(Action.UNDO);
        check(b.drawing().isEmpty(), "that were no steps");
        t.succeed();
    }

    /** Raised, a point of a trail brings the land up with it, and it can still be walked; and on a bridge there is no gap. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void raised(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        for (int way : new int[]{Op.GROUND, Op.BRIDGE}) {
            for (int up : new int[]{5, -4}) {
                if (way == Op.BRIDGE && up < 0) continue;
                draw(b, trail(way, 1, new Line(0, 2), b.abs(5, 10, 20), b.abs(20, 10 + up, 20), b.abs(35, 10, 20)));
                var now = b.drawing();
                int last = 10;
                for (int x = 5; x <= 35; x++) {
                    int y = 24;
                    while (y > 0 && now.getOrDefault(b.abs(x, y, 20).asLong(), b.at(x, y, 20)).isAir()) y--;
                    check(Math.abs(y - last) <= 1, "a step of " + (y - last) + " at " + x);
                    last = y;
                    if (x == 20) check(Math.abs(y - 10 - up) <= 1, "it is " + (y - 10) + " high and not " + up);
                }
                check(last == 10, "it does not end on the land: " + last);
                b.act(Action.CLEAR);
            }
        }
        t.succeed();
    }

    /** Closed, there is no end: a wall holds what is inside it, a river goes all around, and so does a trail. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void closed(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        for (int style : new int[]{Line.LOOP, Line.LOOP | Line.STRAIGHT}) {
            BlockPos[] at = {b.abs(8, 11, 8), b.abs(30, 11, 10), b.abs(28, 11, 31), b.abs(10, 11, 27)};
            draw(b, shape(Shape.Kind.WALL, 4, new Line(style, 0), at));
            for (int y = 11; y < 15; y++) check(holds(b, y, s -> !s.isAir()), "the wall is open at " + y);
            b.act(Action.CLEAR);
            for (int i = 0; i < at.length; i++) at[i] = at[i].below();
            draw(b, trail(Op.GROUND, 1, new Line(style, 0), at));
            check(holds(b, 10, s -> s.is(Blocks.DIRT_PATH)), "the trail is open");
            var worn = b.drawing().keySet().stream().filter(k -> BlockPos.getY(k) == at[0].getY()).toList(); // beyond this land there is a pit, and it is banked up there
            check(pieces(worn) == 1, "the trail is in " + pieces(worn) + " pieces, of " + worn.size());
            b.act(Action.CLEAR);
            draw(b, new Op(Op.Type.RIVER, at[0], at[3], Direction.UP, 3, 2, 0, false, null, List.of(), false, List.of(at[1], at[2]), null, null, new Line(style, 0)));
            check(holds(b, 9, s -> s.is(Blocks.WATER)), "the moat is open");
            b.act(Action.CLEAR);
        }
        t.succeed();
    }

    /** Whether nothing gets from the middle to the edge at that height, but through what was drawn. */
    private static boolean holds(Bench b, int y, java.util.function.Predicate<BlockState> wall) {
        var now = b.drawing();
        var next = new ArrayDeque<int[]>();
        var seen = new HashSet<Long>();
        next.add(new int[]{19, 19});
        while (!next.isEmpty()) {
            var c = next.poll();
            if (c[0] < 1 || c[1] < 1 || c[0] > Bench.SIZE - 2 || c[1] > Bench.SIZE - 2) return false;
            long k = b.abs(c[0], y, c[1]).asLong();
            var s = now.get(k);
            if (!seen.add(k) || s != null && wall.test(s)) continue;
            for (int i = 0; i < 4; i++) next.add(new int[]{c[0] + (i == 0 ? 1 : i == 1 ? -1 : 0), c[1] + (i == 2 ? 1 : i == 3 ? -1 : 0)});
        }
        return true;
    }

    /** In pieces, it begins and ends with one, and there is land between them. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void pieces(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        for (int way : new int[]{Op.GROUND, Op.BRIDGE}) {
            draw(b, trail(way, 1, new Line(Line.DASHED, 0), b.abs(4, 10, 20), b.abs(36, 10, 20)));
            var now = b.drawing();
            int n = 0;
            boolean was = false;
            for (int x = 4; x <= 36; x++) {
                boolean on = now.containsKey(b.abs(x, 10, 20).asLong());
                if (on && !was) n++;
                was = on;
            }
            check(n >= 6 && n <= 8 && was && now.containsKey(b.abs(4, 10, 20).asLong()), n + " pieces, way " + way);
            b.act(Action.CLEAR);
        }
        t.succeed();
    }

    /** Handed over, a line is as it is; and more lines than can be kept are still drawn. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void done(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(10);
        for (int i = 0; i < Strand.MOST + 3; i++) draw(b, shape(Shape.Kind.LINE, 0, Line.PLAIN, b.abs(4 + i, 11, 5), b.abs(4 + i, 11, 9)));
        check(lines(b).size() == Strand.MOST && b.drawing().size() == (Strand.MOST + 3) * 5, lines(b).size() + " lines, " + b.drawing().size() + " blocks");
        b.goodTools();
        b.give(net.minecraft.world.item.Items.COBBLESTONE, 64);
        b.give(net.minecraft.world.item.Items.DIRT, 64);
        b.act(Action.EXECUTE);
        check(lines(b).isEmpty(), "they can still be moved");
        t.succeed();
    }
}
