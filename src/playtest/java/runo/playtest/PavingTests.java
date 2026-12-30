package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.core.Mold;
import runo.core.Op;
import runo.net.ToServer.Action;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Slabs and stairs among the blocks of a way: each of them lies where it fits, and is turned the way it goes up. */
@GameTestHolder("runo_mold")
@PrefixGameTestTemplate(false)
public final class PavingTests {
    private static final String T = "bench";
    private static final Block SLAB = Blocks.STONE_BRICK_SLAB, DARK = Blocks.BLACKSTONE_SLAB, STAIRS = Blocks.STONE_BRICK_STAIRS;

    private static void pick(Bench b, Block... of) {
        b.data.palette.clear();
        for (var o : of) b.data.palette.add(o.defaultBlockState());
    }

    private static int count(Map<Long, BlockState> all, java.util.function.Predicate<BlockState> of) {
        return (int) all.values().stream().filter(of).count();
    }

    private static boolean type(BlockState s, SlabType t) {
        return s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == t;
    }

    private static Bench hill(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 6 + Bench.bump(x, z, 22, 20, 60, 7));
        return b;
    }

    /** Straight along both sides of the world, through a bend, and right between two sides. */
    private static BlockPos[][] ways(Bench b) {
        return new BlockPos[][]{{b.abs(3, b.top(3, 20), 20), b.abs(36, b.top(36, 20), 20)}, {b.abs(20, b.top(20, 36), 36), b.abs(20, b.top(20, 3), 3)},
                {b.abs(4, b.top(4, 8), 8), b.abs(20, b.top(20, 12), 12), b.abs(24, b.top(24, 35), 35)}, {b.abs(4, b.top(4, 4), 4), b.abs(35, b.top(35, 35), 35)}};
    }

    /** What is there with the drawing over it. */
    private static BlockState seen(Bench b, Map<Long, BlockState> now, BlockPos p) {
        var s = now.get(p.asLong());
        return s != null ? s : b.level.getBlockState(p);
    }

    /** Every piece one by one: what it stands on, and what it leads to. */
    private static void fits(Bench b, Map<Long, BlockState> now, String what) {
        for (var e : now.entrySet()) {
            var p = BlockPos.of(e.getKey());
            var s = e.getValue();
            String at = what + ", " + s + " at " + p.subtract(b.abs(0, 0, 0)).toShortString() + ": ";
            if (s.getBlock() instanceof StairBlock) {
                var up = s.getValue(StairBlock.FACING);
                b.check(s.getValue(StairBlock.HALF) == Half.BOTTOM && seen(b, now, p.above()).isAir(), at + "nobody walks on it");
                b.check(seen(b, now, p.relative(up.getOpposite())).isAir() && !seen(b, now, p.relative(up.getOpposite()).below()).isAir(), at + "it does not begin on a floor one block lower");
                b.check(!seen(b, now, p.below()).isAir() && !type(seen(b, now, p.below()), SlabType.TOP), at + "it stands on nothing");
            } else if (type(s, SlabType.BOTTOM)) {
                var under = seen(b, now, p.below());
                b.check(!under.isAir() && !type(under, SlabType.BOTTOM), at + "there is a gap under it");
                b.check(seen(b, now, p.above()).isAir(), at + "it is under something");
            }
        }
    }

    /** The blocks of a book that somebody really had: two kinds of slabs, stairs and grass. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void each_piece_lies_where_it_fits(GameTestHelper t) {
        var b = hill(t);
        pick(b, SLAB, DARK, STAIRS, Blocks.GRASS_BLOCK);
        for (int way : new int[]{Op.GROUND, Op.BRIDGE, Op.STEPPED_GROUND, Op.STEPPED_BRIDGE})
            for (var w : ways(b)) {
                String what = "way " + way + " to " + w[w.length - 1].subtract(b.abs(0, 0, 0)).toShortString();
                b.trail(way, Op.span(way) == Op.BRIDGE ? 4 : 0, 2, w);
                var now = b.drawing();
                fits(b, now, what);
                int stairs = count(now, s -> s.is(STAIRS)), even = count(now, s -> type(s, SlabType.TOP)), up = count(now, s -> type(s, SlabType.BOTTOM));
                b.check(stairs >= 5 && even > 20 && count(now, s -> s.is(DARK)) > 10 && count(now, s -> s.is(SLAB)) > 10, what + ": " + stairs + " stairs, " + even + " even slabs, " + up + " half steps");
                if (w.length == 2 && w[0].getX() != w[1].getX() && w[0].getZ() != w[1].getZ()) { // on a slant they all look the same way, up and down
                    var looks = new TreeSet<Direction.Axis>();
                    now.values().stream().filter(s -> s.is(STAIRS)).forEach(s -> looks.add(s.getValue(StairBlock.FACING).getAxis()));
                    b.check(looks.size() == 1 || count(now, s -> s.is(STAIRS) && s.getValue(StairBlock.FACING).getAxis() == Direction.Axis.Z) * 2 < stairs, what + ": the stairs look here and there, " + count(now, s -> s.is(STAIRS) && s.getValue(StairBlock.FACING).getAxis() == Direction.Axis.Z) + " of " + stairs);
                }
                b.act(Action.CLEAR);
            }
        t.succeed();
    }

    /** What was drawn at the height of the land, on the way itself: at the edge of this land there is a pit, and it is banked up there. */
    private static Map<Long, BlockState> lane(Bench b) {
        var all = new java.util.HashMap<>(b.drawing());
        all.keySet().removeIf(k -> BlockPos.getY(k) != b.abs(0, 8, 0).getY() || Math.abs(BlockPos.getZ(k) - b.abs(0, 8, 10).getZ()) > 1 || Math.abs(BlockPos.getX(k) - b.abs(19, 8, 10).getX()) > 15);
        return all;
    }

    /** All of one material: whole where it is level, and the slab and the stairs only where it climbs. And of whole blocks alone it is as it always was. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void a_set_is_told_apart(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        pick(b, Blocks.STONE_BRICKS, SLAB, STAIRS);
        b.trail(Op.GROUND, 0, 1, b.abs(4, 8, 10), b.abs(34, 8, 10));
        var now = lane(b);
        b.check(now.size() == 93 && count(now, s -> !s.isAir() && !s.is(Blocks.STONE_BRICKS)) == 0, "it is level, and there is something else in it: " + now.values().stream().filter(s -> !s.is(Blocks.STONE_BRICKS)).distinct().toList());
        b.act(Action.CLEAR);
        pick(b, SLAB);
        b.trail(Op.GROUND, 0, 1, b.abs(4, 8, 10), b.abs(34, 8, 10));
        now = lane(b);
        b.check(now.size() == 93 && count(now, s -> !s.isAir() && !type(s, SlabType.TOP)) == 0, "slabs do not lie even with the land");
        b.act(Action.CLEAR);
        pick(b, STAIRS);
        b.trail(Op.GROUND, 0, 1, b.abs(4, 8, 10), b.abs(34, 8, 10));
        now = lane(b);
        b.check(now.size() == 93 && count(now, s -> !s.isAir() && !s.is(Blocks.STONE_BRICKS)) == 0, "with stairs alone the floor is of their own block");
        b.act(Action.CLEAR);
        b.leave();
        t.succeed();
    }

    /** With blocks and stairs there are no slabs that nobody asked for: it goes up by a block at a time, and never without one of the stairs. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void stairs_that_were_picked_are_used(GameTestHelper t) {
        var b = hill(t);
        pick(b, Blocks.OAK_PLANKS, STAIRS);
        for (int way : new int[]{Op.GROUND, Op.BRIDGE})
            for (var w : ways(b)) {
                b.trail(way, way == Op.BRIDGE ? 4 : 0, 1, w);
                var now = b.drawing();
                String what = "way " + way + " to " + w[w.length - 1].subtract(b.abs(0, 0, 0)).toShortString();
                fits(b, now, what);
                b.check(count(now, s -> s.is(STAIRS)) >= 9 && count(now, s -> s.getBlock() instanceof SlabBlock) == 0, what + ": " + count(now, s -> s.is(STAIRS)) + " stairs");
                // Along its middle nobody has to jump.
                if (w.length == 2 && w[0].getZ() == w[1].getZ()) {
                    int last = w[0].getY();
                    for (int x = w[0].getX(); x <= w[1].getX(); x++) {
                        var p = new BlockPos(x, b.abs(0, Bench.HIGH - 1, 0).getY(), w[0].getZ());
                        while (seen(b, now, p).isAir()) p = p.below();
                        if (p.getY() > last) b.check(seen(b, now, p).is(STAIRS) && p.getY() == last + 1, what + ": a jump up at " + p.subtract(b.abs(0, 0, 0)).toShortString());
                        else if (p.getY() < last) b.check(seen(b, now, new BlockPos(x - 1, last, p.getZ())).is(STAIRS) && p.getY() == last - 1, what + ": a jump down at " + p.subtract(b.abs(0, 0, 0)).toShortString());
                        last = p.getY();
                    }
                }
                b.act(Action.CLEAR);
            }
        t.succeed();
    }

    /** What was put into a mold as a slab or as stairs stays that, in half steps too; and on a slant its edge looks to one side all along. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void a_mold_keeps_its_pieces(GameTestHelper t) {
        var b = hill(t);
        BlockState low = SLAB.defaultBlockState(), kerb = STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        var m = Mold.empty("kerbs").put(0, 0, Mold.ALL, Blocks.OAK_PLANKS.defaultBlockState());
        for (int s : new int[]{-1, 1}) m = m.put(s, 0, Mold.ALL, Blocks.OAK_PLANKS.defaultBlockState());
        m = m.put(-2, 0, Mold.ALL, low).put(2, 0, Mold.ALL, kerb);
        for (int way : new int[]{Op.GROUND, Op.STEPPED_GROUND, Op.BRIDGE, Op.STEPPED_BRIDGE})
            for (var w : ways(b)) {
                b.trail(m, way, 0, 0, w);
                var now = b.drawing();
                String what = "way " + way + " to " + w[w.length - 1].subtract(b.abs(0, 0, 0)).toShortString();
                int long1 = (int) Math.sqrt(w[0].distSqr(w[w.length - 1]));
                b.check(count(now, s -> s.is(STAIRS)) >= long1 * 0.6, what + ": of the stairs at its edge there are " + count(now, s -> s.is(STAIRS)) + " in " + long1);
                b.check(count(now, s -> s.is(SLAB) && !type(s, SlabType.DOUBLE)) >= long1 * 0.35, what + ": of the slabs there are " + count(now, s -> s.is(SLAB) && !type(s, SlabType.DOUBLE)) + " in " + long1);
                if (w.length == 2) {
                    var looks = new TreeSet<Direction>();
                    now.values().stream().filter(s -> s.is(STAIRS)).forEach(s -> looks.add(s.getValue(StairBlock.FACING)));
                    b.same(looks.size(), 1, what + ": the edge looks to " + looks);
                }
                b.act(Action.CLEAR);
            }
        t.succeed();
    }

    /** Handed over, what was drawn is what stands there, and it was paid one by one: a slab for a slab. */
    @GameTest(template = T, timeoutTicks = 2400)
    public static void what_was_picked_is_what_is_paid(GameTestHelper t) {
        var b = hill(t);
        b.goodTools();
        pick(b, SLAB, STAIRS);
        var w = ways(b)[2];
        b.trail(Op.GROUND, 0, 1, w);
        var plan = b.drawing();
        int slabs = count(plan, s -> s.is(SLAB)) + count(plan, s -> type(s, SlabType.DOUBLE)), stairs = count(plan, s -> s.is(STAIRS));
        b.give(SLAB.asItem(), slabs);
        b.give(STAIRS.asItem(), stairs);
        b.give(Items.DIRT, 256);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (var e : plan.entrySet()) if (Mold.can(e.getValue()) && (e.getValue().is(SLAB) || e.getValue().is(STAIRS))) b.same(b.level.getBlockState(BlockPos.of(e.getKey())), e.getValue(), "at " + BlockPos.of(e.getKey()).toShortString());
            b.same(b.has(SLAB.asItem()) + b.has(STAIRS.asItem()), 0, "slabs and stairs left");
            b.done();
        });
    }
}
