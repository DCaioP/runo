package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** A sheet between two lines: without a hole, in one piece, paid for block by block, and still to be moved by its points. */
@GameTestHolder("runo_loft")
@PrefixGameTestTemplate(false)
public final class LoftTests {
    private static final String T = "bench";
    private static int gesture = 9000;

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    private static Op sheet(int belly, int style, int mix, List<BlockPos> first, List<BlockPos> second) {
        var all = new ArrayList<>(first);
        all.addAll(second);
        return new Op(Op.Type.COMPASS, all.get(0), all.get(all.size() - 1), Direction.UP, Math.abs(belly), 1, Shape.Kind.SHEET.ordinal(), belly < 0, null, List.of(), false, all, null, null, new Line(style, 0, mix, first.size()));
    }

    private static void draw(Bench b, Op o) {
        b.page(Page.COMPASS);
        Grimoire.stroke(b.player, o, ++gesture);
    }

    private static List<Strand> lines(Bench b) {
        for (var d : b.data.drafts) if (d != null) return d.strands;
        return List.of();
    }

    private static int pieces(Collection<Long> cells) {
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

    /** From an eave to a ridge: every column has one block, no step is higher than one, and both lines are in it. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void roof(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        draw(b, sheet(0, 0, 0, List.of(b.abs(6, 11, 10), b.abs(30, 11, 10)), List.of(b.abs(30, 20, 24), b.abs(6, 20, 24)))); // the second the other way round
        var now = b.drawing();
        check(now.size() == 25 * 15, now.size() + " blocks, and not " + 25 * 15);
        for (int x = 6; x <= 30; x++) {
            int last = 11;
            for (int z = 10; z <= 24; z++) {
                int y = 11;
                while (y < 21 && !now.containsKey(b.abs(x, y, z).asLong())) y++;
                check(y >= last && y - last <= 1, "at " + x + ", " + z + " it goes from " + last + " to " + y);
                last = y;
            }
            check(last == 20, "it does not reach the ridge at " + x);
        }
        check(lines(b).size() == 1 && lines(b).get(0).op().line().split() == 2, "its lines are not kept");
        t.succeed();
    }

    /** What goes all around is tight, bent or not, and closes to a tip. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void tight(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(5);
        var foot = List.of(b.abs(9, 7, 9), b.abs(30, 7, 11), b.abs(28, 7, 29), b.abs(11, 7, 30));
        var ring = List.of(b.abs(16, 22, 24), b.abs(25, 22, 24), b.abs(24, 22, 15));
        var ridge = List.of(b.abs(15, 18, 20), b.abs(24, 18, 20));
        for (int style : new int[]{Line.LOOP, Line.LOOP | Line.STRAIGHT})
            for (int belly : new int[]{0, 3})
                for (var second : List.of(ring, ridge, List.of(b.abs(20, 24, 20)))) {
                    draw(b, sheet(belly, style, 0, foot, second));
                    var now = b.drawing();
                    int top = second == ring ? 22 : 40;
                    check(now.size() > 200 && pieces(now.keySet()) == 1, now.size() + " blocks in " + pieces(now.keySet()) + " pieces");
                    var next = new ArrayDeque<int[]>();
                    var seen = new HashSet<Long>();
                    next.add(new int[]{20, 8, 20});
                    while (!next.isEmpty()) {
                        var c = next.poll();
                        if (c[1] <= 7 || c[1] >= top) continue;
                        long k = b.abs(c[0], c[1], c[2]).asLong();
                        if (now.containsKey(k) || !seen.add(k)) continue;
                        check(c[0] > 0 && c[0] < 39 && c[2] > 0 && c[2] < 39 && c[1] < 36, "a hole: style " + style + ", belly " + belly + ", " + second.size() + " points above");
                        for (int i = 0; i < 6; i++) next.add(new int[]{c[0] + (i == 0 ? 1 : i == 1 ? -1 : 0), c[1] + (i == 2 ? 1 : i == 3 ? -1 : 0), c[2] + (i == 4 ? 1 : i == 5 ? -1 : 0)});
                    }
                    b.act(Action.CLEAR);
                }
        t.succeed();
    }

    /** A point of either line goes elsewhere: it is as if it had been drawn there, one step, and back again. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void moved(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 6 + Bench.bump(x, z, 25, 14, 40, 5));
        var first = List.of(b.abs(6, 11, 8), b.abs(18, 13, 6), b.abs(32, 11, 9));
        var second = List.of(b.abs(8, 20, 26), b.abs(31, 22, 28));
        for (int which = 0; which < 5; which++) {
            draw(b, sheet(2, 0, 0, first, second));
            var before = b.drawing();
            var to = new ArrayList<>(first);
            to.addAll(second);
            to.set(which, to.get(which).offset(2, 3, which < 3 ? 4 : -5));
            var want = sheet(2, 0, 0, to.subList(0, 3), to.subList(3, 5));
            Grimoire.lift(b.player, lines(b).get(0).id(), ++gesture);
            check(b.drawing().isEmpty(), "it is still there");
            Grimoire.stroke(b.player, want, gesture);
            var after = b.drawing();
            check(!after.equals(before) && pieces(after.keySet()) == 1, "nothing moved, or it fell apart");
            b.act(Action.UNDO);
            check(b.drawing().equals(before), "one step back is not what it was");
            b.act(Action.CLEAR);
            draw(b, want);
            check(b.drawing().equals(after), "it is not as if it had been drawn there");
            b.act(Action.CLEAR);
        }
        t.succeed();
    }

    /** From the first block on the first line to the last one on the second. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void fades(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        Block[] mix = {Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE};
        for (var k : mix) b.data.palette.add(k.defaultBlockState());
        draw(b, sheet(0, 0, 4, List.of(b.abs(6, 11, 8), b.abs(30, 11, 8)), List.of(b.abs(6, 20, 30), b.abs(30, 20, 30))));
        var now = b.drawing();
        for (int x = 6; x <= 30; x++) check(now.get(b.abs(x, 11, 8).asLong()).is(mix[0]) && now.get(b.abs(x, 20, 30).asLong()).is(mix[2]), "its lines are not of one kind at " + x);
        check(now.values().stream().filter(s -> s.is(mix[1])).count() > now.size() / 5, "there is nothing between them");
        t.succeed();
    }

    /** Never trusted: numbers that make no sense do nothing worse than a line, what is too wide or too much is refused, and so is what nobody reaches. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void limits(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        var at = List.of(b.abs(6, 11, 10), b.abs(30, 11, 10), b.abs(30, 20, 24));
        for (int split : new int[]{0, 3, 4, 999, Integer.MAX_VALUE, -7}) {
            draw(b, new Op(Op.Type.COMPASS, at.get(0), at.get(2), Direction.UP, 0, 1, Shape.Kind.SHEET.ordinal(), false, null, List.of(), false, at, null, null, new Line(0, 0, 0, split)));
            int n = b.drawing().size();
            check(n > 20 && n < 80, "with " + split + " there are " + n + " blocks");
            b.act(Action.CLEAR);
        }
        draw(b, sheet(0, 0, 0, List.of(at.get(0), at.get(0)), List.of(at.get(0), at.get(0)))); // all of it in one place
        check(b.drawing().size() <= 1, "from nowhere to nowhere there are " + b.drawing().size());
        b.act(Action.CLEAR);
        draw(b, sheet(0, 0, 0, List.of(b.abs(6, 11, 10), b.abs(900, 11, 10)), List.of(b.abs(6, 11, 900), b.abs(900, 11, 900))));
        check(b.drawing().isEmpty(), "nobody reaches that far: " + b.drawing().size());
        draw(b, sheet(4000, 0, 0, List.of(at.get(0), at.get(1)), List.of(at.get(2))));
        check(b.drawing().keySet().stream().allMatch(k -> BlockPos.getY(k) < b.abs(0, 11 + 2 * Op.MAX_AMOUNT, 0).getY()), "it swells beyond all measure");
        t.succeed();
    }

    /** Built, it took as many blocks as it has, and it is as it was drawn. */
    @GameTest(template = T, timeoutTicks = 900)
    public static void built(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        b.goodTools();
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        for (int i = 0; i < 3; i++) b.give(Items.STONE_BRICKS, 64);
        draw(b, sheet(0, Line.STRAIGHT, 0, List.of(b.abs(10, 11, 10), b.abs(22, 11, 10)), List.of(b.abs(10, 15, 16), b.abs(22, 15, 16))));
        Map<Long, BlockState> plan = b.drawing();
        check(plan.size() == 13 * 7, "it is of " + plan.size());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (var e : plan.entrySet()) check(b.level.getBlockState(BlockPos.of(e.getKey())) == e.getValue(), "it is not there at " + BlockPos.of(e.getKey()));
            check(b.has(Items.STONE_BRICKS) == 3 * 64 - plan.size(), "it took " + (3 * 64 - b.has(Items.STONE_BRICKS)) + " for " + plan.size());
            t.succeed();
        });
    }
}
