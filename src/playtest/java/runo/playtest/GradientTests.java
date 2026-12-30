package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Blend;
import runo.core.Line;
import runo.core.Op;
import runo.core.Shape;
import runo.net.ToServer.Action;

import java.util.List;

/** From one block to another little by little: it begins with the first, ends with the last, and paints what is there and what is only drawn. */
@GameTestHolder("runo_gradient")
@PrefixGameTestTemplate(false)
public final class GradientTests {
    private static final String T = "bench";
    private static final Block[] MIX = {Blocks.SAND, Blocks.GRAVEL, Blocks.STONE};
    private static int gesture = 5000;

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    private static Bench bench(GameTestHelper t, Bench.Height land, Block... mix) {
        var b = new Bench(t);
        b.land(land);
        for (var k : mix) b.data.palette.add(k.defaultBlockState());
        return b;
    }

    private static void fade(Bench b, BlockPos from, BlockPos to, int radius, int much) {
        b.page(Page.MOSS);
        Grimoire.stroke(b.player, new Op(Op.Type.MOSS, from, to, Direction.UP, much, radius, Op.FADE, false, null, List.of(), false), ++gesture);
    }

    /** What is there once it is made: drawn, or as it was. */
    private static BlockState now(Bench b, int x, int y, int z) {
        var s = b.drawing().get(b.abs(x, y, z).asLong());
        return s == null ? b.at(x, y, z) : s;
    }

    /** How many of the seven across the way are of that kind. */
    private static int across(Bench b, int x, Block k) {
        int n = 0;
        for (int z = 17; z <= 23; z++) if (now(b, x, 10, z).is(k)) n++;
        return n;
    }

    /** The first block alone where it begins, the last one alone where it ends, all three in between, and where two of them meet no stripe but grains. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void ends(GameTestHelper t) {
        var b = bench(t, (x, z) -> 10, MIX);
        int before = 0;
        for (int much : new int[]{1, Blend.PLAIN, Blend.MOST}) {
            fade(b, b.abs(4, 10, 20), b.abs(35, 10, 20), 3, much);
            for (int x : new int[]{2, 3, 4}) for (int z = 20 - 1; z <= 21; z++) check(now(b, x, 10, z).is(MIX[0]), "it does not begin with the first, at " + x + ": " + now(b, x, 10, z));
            for (int x : new int[]{35, 36, 37}) for (int z = 20 - 1; z <= 21; z++) check(now(b, x, 10, z).is(MIX[2]), "it does not end with the last, at " + x + ": " + now(b, x, 10, z));
            check(across(b, 19, MIX[1]) + across(b, 20, MIX[1]) >= 10, "the middle is not of the second: " + across(b, 19, MIX[1]) + ", " + across(b, 20, MIX[1]));
            int grains = 0;
            for (int x = 4; x <= 35; x++) for (var k : MIX) if (across(b, x, k) > 0 && across(b, x, k) < 7) {
                grains++;
                break;
            }
            check(grains > before, "with " + much + " they do not mix more than before: " + grains + " of 32 rows, and " + before);
            before = grains;
            check(b.drawing().keySet().stream().allMatch(k -> BlockPos.getY(k) == b.abs(0, 10, 0).getY()), "it is not only the ground");
            b.act(Action.CLEAR);
        }
        check(before > 18, "all the way is not mixed: " + before);
        t.succeed();
    }

    /** A block with more parts takes a longer stretch. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void parts(GameTestHelper t) {
        var b = bench(t, (x, z) -> 10, Blocks.SAND, Blocks.SAND, Blocks.SAND, Blocks.STONE);
        fade(b, b.abs(4, 10, 20), b.abs(35, 10, 20), 3, 2);
        int sand = (int) b.drawing().values().stream().filter(s -> s.is(Blocks.SAND)).count(), stone = b.drawing().size() - sand;
        check(sand > stone * 2 && stone > 20, sand + " of the one, " + stone + " of the other");
        t.succeed();
    }

    /** Over hills it lies on the land, down a cliff too; up a wall that is only drawn it goes from its foot to its top. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void anywhere(GameTestHelper t) {
        var b = bench(t, (x, z) -> x < 20 ? 8 : 14, MIX);
        fade(b, b.abs(5, 8, 20), b.abs(34, 14, 20), 2, 3);
        for (int x = 5; x <= 34; x++) check(b.drawing().containsKey(b.abs(x, x < 20 ? 8 : 14, 20).asLong()), "a hole at " + x);
        for (int y = 9; y < 14; y++) check(b.drawing().containsKey(b.abs(20, y, 20).asLong()), "the cliff is bare at " + y);
        b.act(Action.CLEAR);

        b.flat(8);
        b.page(Page.COMPASS);
        BlockPos[] at = {b.abs(12, 9, 20), b.abs(28, 9, 20)};
        Grimoire.stroke(b.player, new Op(Op.Type.COMPASS, at[0], at[1], Direction.UP, 12, 1, Shape.Kind.WALL.ordinal(), false, null, List.of(), false, List.of(at), null, null, Line.PLAIN), ++gesture);
        int wall = b.drawing().size();
        check(wall == 17 * 12, "no wall: " + wall);
        fade(b, b.abs(20, 9, 20), b.abs(20, 20, 20), 9, 3);
        check(now(b, 20, 9, 20).is(MIX[0]) && now(b, 20, 20, 20).is(MIX[2]), "its foot is " + now(b, 20, 9, 20) + ", its top " + now(b, 20, 20, 20));
        int low = 0, high = 0;
        for (int x = 14; x <= 26; x++) {
            if (now(b, x, 10, 20).is(MIX[0])) low++;
            if (now(b, x, 19, 20).is(MIX[2])) high++;
        }
        check(low > 10 && high > 10, "low " + low + " of 13, high " + high);
        t.succeed();
    }

    /** Begun inside an area, it is all of the area and nothing outside. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void marked(GameTestHelper t) {
        var b = bench(t, (x, z) -> 10, MIX);
        b.select(8, 6, 8, 30, 14, 26);
        b.page(Page.MOSS);
        Grimoire.stroke(b.player, new Op(Op.Type.MOSS, b.abs(9, 10, 17), b.abs(29, 10, 17), Direction.UP, 4, 1, Op.FADE, false, b.data.selection, List.of(), false), ++gesture);
        check(b.drawing().size() == 23 * 19, b.drawing().size() + " blocks, and not " + 23 * 19);
        check(b.drawing().keySet().stream().allMatch(k -> b.data.selection.isInside(BlockPos.of(k))), "it went out of the area");
        for (int z = 8; z <= 26; z++) check(now(b, 8, 10, z).is(MIX[0]) && now(b, 30, 10, z).is(MIX[2]), "its sides are not of one kind at " + z);
        t.succeed();
    }

    /** Along a line it is the same from its first point to its last, round a bend; closed, it goes there and comes back. In the air nothing of it falls. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void lines(GameTestHelper t) {
        var b = bench(t, (x, z) -> 10, MIX);
        BlockPos[] land = {b.abs(5, 10, 8), b.abs(20, 10, 22), b.abs(35, 10, 8)}, air = {land[0].above(6), land[1].above(6), land[2].above(6)};
        for (int way : new int[]{Op.GROUND, Op.BRIDGE}) {
            b.page(Page.TRAIL);
            Grimoire.stroke(b.player, new Op(Op.Type.TRAIL, land[0], land[2], Direction.UP, 0, 1, way, false, null, List.of(), false, List.of(land), null, null, new Line(0, 0, 4)), ++gesture);
            boolean falls = way == Op.BRIDGE;
            check(now(b, 5, 10, 8).is(falls ? MIX[2] : MIX[0]) && now(b, 35, 10, 8).is(MIX[2]), "way " + way + ": " + now(b, 5, 10, 8) + " to " + now(b, 35, 10, 8));
            if (falls) check(b.drawing().values().stream().noneMatch(s -> s.getBlock() instanceof FallingBlock), "there is sand in the bridge");
            else check(b.drawing().values().stream().anyMatch(s -> s.is(MIX[1])), "nothing of the second");
            b.act(Action.CLEAR);
        }
        for (var k : new Shape.Kind[]{Shape.Kind.LINE, Shape.Kind.WALL}) {
            b.page(Page.COMPASS);
            for (int style : new int[]{0, Line.LOOP}) {
                Grimoire.stroke(b.player, new Op(Op.Type.COMPASS, air[0], air[2], Direction.UP, k == Shape.Kind.WALL ? 4 : 0, 1, k.ordinal(), false, null, List.of(), false, List.of(air), null, null, new Line(style, 0, 4)), ++gesture);
                check(now(b, 5, 16, 8).is(MIX[0]), k + " begins with " + now(b, 5, 16, 8));
                if (style == 0) check(now(b, 35, 16, 8).is(MIX[2]), k + " ends with " + now(b, 35, 16, 8));
                else check(!now(b, 35, 16, 8).is(MIX[0]) && b.drawing().values().stream().anyMatch(s -> s.is(MIX[2])), k + " closed has no last kind");
                b.act(Action.CLEAR);
            }
        }
        // Two points are a line too.
        Grimoire.stroke(b.player, new Op(Op.Type.COMPASS, air[0], air[2], Direction.UP, 0, 1, Shape.Kind.LINE.ordinal(), false, null, List.of(), false, List.of(air[0], air[2]), null, null, new Line(0, 0, 4)), ++gesture);
        check(b.drawing().size() == 31 && now(b, 5, 16, 8).is(MIX[0]) && now(b, 35, 16, 8).is(MIX[2]), "of two points: " + b.drawing().size());
        t.succeed();
    }

    /** What is told is not believed: an end out of reach draws nothing, and a number out of bounds is brought back. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void told(GameTestHelper t) {
        var b = bench(t, (x, z) -> 10, MIX);
        fade(b, b.abs(4, 10, 20), b.abs(35, 10, 20).offset(100000, 0, 0), 3, 5);
        check(b.drawing().isEmpty(), "drawn to the end of the world: " + b.drawing().size());
        check(new Line(-1, 0, 900).mix() == Blend.MOST && new Line(0, 0, -3).mix() == 0, "any number is taken");
        fade(b, b.abs(4, 10, 20), b.abs(35, 10, 20), 3, 100000);
        check(now(b, 4, 10, 20).is(MIX[0]) && now(b, 35, 10, 20).is(MIX[2]), "mixed beyond all bounds, its ends are not pure");
        t.succeed();
    }
}
