package runo.playtest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.book.BookData;
import runo.book.Grimoire;
import runo.core.Joints;
import runo.core.Mold;
import runo.core.Op;
import runo.core.View;
import runo.net.ToServer.Action;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The trail made by a mold: what was designed is what stands there in the end. */
@GameTestHolder("runo_mold")
@PrefixGameTestTemplate(false)
public final class MoldTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    private static Mold ready(String name) {
        return Mold.ready().stream().filter(m -> m.name.equals(Mold.READY + name)).findFirst().orElseThrow();
    }

    private static Mold example(String name) {
        return Mold.examples().stream().filter(m -> m.name.equals(Mold.READY + name)).findFirst().orElseThrow();
    }

    /** Exactly what the drawing asks for, but for the earth, of which there is plenty. */
    private static Map<Item, Integer> pay(Bench b, Mold m) {
        var need = new HashMap<Item, Integer>();
        for (var s : b.drawing().values()) if (m.kinds().contains(s.getBlock())) need.merge(s.getBlock().asItem(), 1, Integer::sum);
        need.forEach(b::give);
        b.give(Items.DIRT, 256);
        return need;
    }

    /** What the world has there, but for how it holds on to its neighbours. */
    private static void there(Bench b, BlockState want, int x, int y, int z, String what) {
        var got = b.at(x, y, z);
        b.check(Joints.holds(want) ? got.is(want.getBlock()) : got == want, what + " at " + x + ", " + y + ", " + z + ": got " + got + ", want " + want);
    }

    /** Straight ahead, to the north and to the east: block by block what was painted, on the right side, turned the right way, and paid to the last one. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_way_is_what_its_mold_says(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        var m = ready("street").put(3, 1, 3, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)).put(-3, 1, 5, Blocks.IRON_BLOCK.defaultBlockState());
        b.trail(m, Op.GROUND, 0, 0, b.abs(9, 8, 34), b.abs(9, 8, 6));
        b.trail(m, Op.GROUND, 0, 0, b.abs(16, 8, 20), b.abs(36, 8, 20));
        var plan = b.drawing();
        var paid = pay(b, m);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int side = -Mold.HALF; side <= Mold.HALF; side++)
                for (int up = -Mold.DOWN; up <= Mold.UP; up++) {
                    for (int j = 0; j <= 28; j++) {
                        var s = m.at(side, up, j % m.length);
                        if (s != null) there(b, s, 9 + side, 8 + up, 34 - j, "north, slice " + j);
                        else if (up > 0) b.check(b.at(9 + side, 8 + up, 34 - j).isAir(), "north, nothing else at side " + side + ", " + up + " up, slice " + j + ": " + b.at(9 + side, 8 + up, 34 - j));
                    }
                    for (int j = 0; j <= 20; j++) {
                        var s = m.at(side, up, j % m.length);
                        if (s != null) there(b, s.rotate(Rotation.CLOCKWISE_90), 16 + j, 8 + up, 20 + side, "east, slice " + j);
                    }
                }
            // The world is as the drawing was, down to how the fences hold on to each other.
            for (var e : plan.entrySet()) if (m.kinds().contains(e.getValue().getBlock())) b.same(b.level.getBlockState(BlockPos.of(e.getKey())), e.getValue(), "as drawn at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)));
            for (var i : paid.keySet()) b.same(b.has(i), 0, "left over of " + i);
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** Round a bend there is no hole in the floor, a fence never breaks, and there is one post for each repetition, on each side. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_bend_has_every_post(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        var m = Mold.empty("posts").length(5);
        for (int side = -2; side <= 2; side++) m = m.put(side, 0, Mold.ALL, Blocks.STONE_BRICKS.defaultBlockState());
        for (int side = -2; side <= 2; side += 4) m = m.put(side, 1, Mold.ALL, Blocks.OAK_FENCE.defaultBlockState()).put(side, 1, 0, Blocks.GOLD_BLOCK.defaultBlockState());
        var bends = new BlockPos[][]{{b.abs(8, 8, 32), b.abs(12, 8, 14), b.abs(30, 8, 10)}, {b.abs(8, 8, 8), b.abs(31, 8, 31)}, {b.abs(30, 8, 30), b.abs(20, 8, 12), b.abs(9, 8, 28)}, {b.abs(7, 8, 20), b.abs(20, 8, 27), b.abs(33, 8, 17)}};
        for (int n = 0; n < bends.length; n++) {
            b.act(Action.CLEAR);
            b.trail(m, Op.GROUND, 0, 0, bends[n]);
            var plan = b.drawing();
            var mid = new Op(Op.Type.TRAIL, bends[n][0], bends[n][bends[n].length - 1], Direction.UP, 0, 0, Op.GROUND, false, null, java.util.List.of(), false, java.util.List.of(bends[n]), null, m).middle(new View(b.level, null));
            double all = 0;
            for (int i = 1; i < mid.size(); i++) all += Math.hypot(mid.get(i)[0] - mid.get(i - 1)[0], mid.get(i)[2] - mid.get(i - 1)[2]);
            int posts = 0, loose = 0, y = b.abs(0, 9, 0).getY();
            for (var e : plan.entrySet()) {
                var at = BlockPos.of(e.getKey());
                if (e.getValue().is(Blocks.GOLD_BLOCK)) posts++;
                if (e.getValue().is(Blocks.GOLD_BLOCK) || e.getValue().is(Blocks.OAK_FENCE)) {
                    b.same(at.getY(), y, "bend " + n + ": the height of the rail");
                    int by = 0;
                    for (var d : Direction.Plane.HORIZONTAL) {
                        var s = plan.get(at.relative(d).asLong());
                        if (s != null && (s.is(Blocks.GOLD_BLOCK) || s.is(Blocks.OAK_FENCE))) by++;
                    }
                    if (by < 2 && java.util.stream.Stream.of(mid.get(0), mid.get(mid.size() - 1)).noneMatch(c -> Math.hypot(at.getX() - c[0], at.getZ() - c[2]) < 4)) loose++;
                    b.check(plan.getOrDefault(at.below().asLong(), Blocks.AIR.defaultBlockState()).is(Blocks.STONE_BRICKS), "bend " + n + ": floor under the rail at " + at.subtract(b.abs(0, 0, 0)));
                }
            }
            int want = 2 * ((int) Math.floor((all + 0.5) / m.length) + 1);
            b.check(Math.abs(posts - want) <= 1, "bend " + n + ": " + posts + " posts for " + want + ", along " + all);
            b.check(loose <= (n == 2 ? 1 : 0), "bend " + n + ": the rail ends only where the way does: " + loose); // inside of a hairpin two posts may come to stand together
            for (var c : mid) if (Math.hypot(c[0] - mid.get(0)[0], c[2] - mid.get(0)[2]) > 2 && Math.hypot(c[0] - mid.get(mid.size() - 1)[0], c[2] - mid.get(mid.size() - 1)[2]) > 2) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                b.check(plan.containsKey(BlockPos.asLong((int) Math.round(c[0]) + dx, y - 1, (int) Math.round(c[2]) + dz)), "bend " + n + ": a hole in the floor beside " + c[0] + ", " + c[2]);
        }
        b.done();
    }

    /**
     * A way over the ground does not fill a lake. Where nobody could stand it is a floor over the water, on piers, whatever it is made of; at the edge, where it is
     * shallow, it is still on the ground; and from one end to the other it is walked without a jump of more than one block.
     */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void over_deep_water_a_way_is_a_bridge(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        int top = 8, bed = 3, from = 11, to = 29;
        Runnable lake = () -> {
            for (int x = from - 1; x <= to + 1; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = bed + 1; y <= top + 9; y++)
                b.set(x, y, z, y > top ? Blocks.AIR : x >= from && x <= to || y == top ? Blocks.WATER : Blocks.DIRT);
        };
        lake.run();
        var gravel = List.of(Blocks.GRAVEL.defaultBlockState());
        for (int n = 0; n < 7; n++) {
            var m = new Mold[]{null, null, null, example("garden"), ready("street"), ready("wood"), example("lane")}[n];
            String what = "way " + n + (m == null ? "" : ", " + m.name);
            b.act(Action.CLEAR);
            b.data.palette.clear();
            if (n == 1) b.data.palette.addAll(gravel);
            var ends = new BlockPos[]{b.abs(4, 8, 14), b.abs(20, 8, 22), b.abs(36, 8, 20)};
            if (m == null) b.trail(n == 2 ? Op.STEPPED_GROUND : Op.GROUND, 0, 2, ends);
            else b.trail(m, Op.GROUND, 0, 0, ends);
            var plan = b.drawing();
            var piles = new java.util.HashSet<Long>();
            int cells = 0, floors = 0;
            for (var e : plan.entrySet()) {
                var at = BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0));
                if (at.getX() < from + 2 || at.getX() > to - 2 || e.getValue().isAir()) continue;
                cells++;
                b.check(!e.getValue().is(Blocks.DIRT) && !e.getValue().is(Blocks.SAND), what + ": earth in the lake at " + at);
                if (at.getY() < top) piles.add(BlockPos.asLong(at.getX(), 0, at.getZ()));
                if (at.getY() == top + 1) floors++;
                if (e.getValue().getBlock() instanceof net.minecraft.world.level.block.FallingBlock)
                    b.check(plan.containsKey(e.getKey() - 1) && !plan.get(e.getKey() - 1).isAir(), what + ": it would fall at " + at);
            }
            b.check(floors >= 3 * (to - from - 3), what + ": a floor over the water: " + floors + " of " + cells);
            b.check(piles.size() > 1 && piles.size() < 20, what + ": on a few piles: " + piles.size());
            // Straight along its middle, each step is at most one block higher or lower than the one before.
            var mid = new Op(Op.Type.TRAIL, ends[0], ends[2], Direction.UP, 0, m == null ? 2 : 0, n == 2 ? Op.STEPPED_GROUND : Op.GROUND, false, null, List.of(), false, List.of(ends), null, m).middle(new runo.core.View(b.level, null));
            double was = mid.get(0)[1];
            for (var q : mid) {
                b.check(Math.abs(q[1] - was) <= 0.26, what + ": too steep at " + q[0] + ": " + was + " to " + q[1]);
                was = q[1];
                int x = (int) Math.round(q[0]), z = (int) Math.round(q[2]), y = (int) Math.round(q[1]);
                boolean firm = false;
                for (int by = -1; by <= 1; by++) {
                    var s = plan.getOrDefault(BlockPos.asLong(x, y + by, z), b.level.getBlockState(new BlockPos(x, y + by, z)));
                    firm |= !s.isAir() && s.getFluidState().isEmpty();
                }
                b.check(firm, what + ": a hole at " + new BlockPos(x, y, z).subtract(b.abs(0, 0, 0)));
            }
        }
        // Along a shore that is not square to the way no bank is heaped up in the deep: earth goes into it only right under the way itself.
        lake.run();
        for (int z = 0; z < Bench.SIZE; z++) for (int x = from; x < from + z / 4; x++) for (int y = bed + 1; y <= top; y++) b.set(x, y, z, y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT);
        for (var m : new Mold[]{null, ready("street")}) {
            b.act(Action.CLEAR);
            b.data.palette.clear();
            var ends = new BlockPos[]{b.abs(4, 8, 24), b.abs(36, 8, 20)};
            if (m == null) b.trail(2, ends);
            else b.trail(m, Op.GROUND, 0, 0, ends);
            int wide = m == null ? 4 : m.half() + 2;
            for (var e : b.drawing().entrySet()) {
                var at = BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0));
                if (!e.getValue().is(Blocks.DIRT) || at.getY() >= top || !b.at(at.getX(), at.getY(), at.getZ()).is(Blocks.WATER)) continue;
                double aside = Math.abs(at.getZ() - (24 - (at.getX() - 4) / 8.0));
                b.check(aside <= wide, (m == null ? "plain" : m.name) + ": a bank in deep water at " + at);
            }
        }
        // Water one could stand in is a ford, and gets a path over its bed, as it always did.
        for (int x = from; x <= to; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = bed + 1; y < top; y++) b.set(x, y, z, Blocks.DIRT);
        b.act(Action.CLEAR);
        b.data.palette.clear();
        b.trail(2, b.abs(4, 8, 20), b.abs(36, 8, 20));
        for (var e : b.drawing().entrySet()) if (Math.abs(BlockPos.getX(e.getKey()) - b.abs(20, 0, 0).getX()) <= (to - from) / 2) b.check(e.getValue().isAir() || BlockPos.getY(e.getKey()) == b.abs(0, top, 0).getY(), "a ford stays low: " + e.getValue() + " at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)));
        b.check(b.drawing().values().stream().filter(s -> s.is(Blocks.DIRT_PATH)).count() > 100, "and is a path");
        // And the plain one is built: the lake is still a lake.
        b.act(Action.CLEAR);
        lake.run();
        int wet = water(b);
        b.trail(2, b.abs(4, 8, 14), b.abs(20, 8, 22), b.abs(36, 8, 20));
        b.give(Items.COBBLESTONE, 640);
        b.give(Items.DIRT, 256);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.check(water(b) > wet * 0.96, "the water is there: " + water(b) + " of " + wet);
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    private static int water(Bench b) {
        int n = 0;
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 0; y < 14; y++) if (b.at(x, y, z).is(Blocks.WATER)) n++;
        return n;
    }

    /** Up and down a hill a fence is one fence from the first post to the last: where the floor goes up, the lower piece of it is as high as the next. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_rail_climbs_with_its_way(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 6 + (int) Math.round(4 * Math.sin(Math.PI * Math.min(1, Math.max(0, (x - 4) / 32.0)))));
        var fence = Mold.empty("fence").length(6); // its posts are of nothing else there is, so that they can be told from the floor
        for (int side = -2; side <= 2; side++) fence = fence.put(side, 0, Mold.ALL, Blocks.STONE_BRICKS.defaultBlockState());
        for (int side = -2; side <= 2; side += 4) fence = fence.put(side, 1, Mold.ALL, Blocks.OAK_FENCE.defaultBlockState()).put(side, 1, 0, Blocks.GOLD_BLOCK.defaultBlockState());
        for (var m : new Mold[]{fence, ready("stone"), example("lane")}) for (int to = 20; to <= 28; to += 8) {
            b.act(Action.CLEAR);
            b.trail(m, Op.GROUND, 0, 0, b.abs(5, 6, 20), b.abs(35, 6, to));
            var plan = b.drawing();
            var rail = new java.util.HashSet<BlockPos>();
            int low = 99, high = 0;
            for (var e : plan.entrySet()) {
                boolean of = Joints.holds(e.getValue());
                for (int j = 0; j < m.length && !of; j++) of = m.at(m.half(), 1, j) != null && m.at(m.half(), 1, j).is(e.getValue().getBlock());
                if (!of) continue;
                rail.add(BlockPos.of(e.getKey()));
                low = Math.min(low, BlockPos.getY(e.getKey()));
                high = Math.max(high, BlockPos.getY(e.getKey()));
            }
            b.check(high - low >= 3, m.name + ": the hill is climbed: " + (high - low));
            // Everything that holds on to something is one piece on each side.
            int pieces = 0;
            var left = new java.util.HashSet<>(rail);
            while (!left.isEmpty()) {
                var go = new java.util.ArrayDeque<>(java.util.List.of(left.iterator().next()));
                left.remove(go.peek());
                while (!go.isEmpty()) {
                    var at = go.pop();
                    for (var d : Direction.values()) if (left.remove(at.relative(d))) go.push(at.relative(d));
                }
                pieces++;
            }
            b.same(pieces, 2, m.name + " to " + to + ": one rail on each side");
        }
        b.done();
    }

    /** What is marked as a pillar goes down to the bed; nothing else does. Wider, it has more floor and as many fences. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void pillars_reach_the_ground(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x > 9 && x < 31 ? 3 : 10);
        var m = ready("wood");
        b.trail(m, Op.BRIDGE, 0, 0, b.abs(6, 10, 10), b.abs(34, 10, 10));
        b.trail(m, Op.BRIDGE, 0, 2, b.abs(6, 10, 28), b.abs(34, 10, 28));
        pay(b, m);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int x = 11; x <= 29; x++)
                for (int side = -2; side <= 2; side++) {
                    boolean pile = Math.abs(side) == 2 && (x - 6) % m.length == 0;
                    for (int y = 4; y < 10; y++) b.same(b.at(x, y, 10 + side).is(Blocks.SPRUCE_LOG), pile, "a pile at " + x + ", " + y + ", side " + side + ": " + b.at(x, y, 10 + side));
                    b.check(!b.at(x, 10, 10 + side).isAir(), "a floor at " + x);
                }
            for (int x = 11; x <= 29; x++)
                for (int side = -4; side <= 4; side++) {
                    b.check(!b.at(x, 10, 28 + side).isAir(), "the wide one has a floor at " + x + ", side " + side);
                    b.same(!b.at(x, 11, 28 + side).isAir(), Math.abs(side) == 4, "and its rail only at the edge: " + x + ", side " + side);
                }
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** Through the rock there is room for all of it, with its beams where they were painted; arched and in half steps it still goes from one end to the other. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_mold_goes_everywhere(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x > 5 && x < 34 && z < 20 ? 16 : 6);
        var m = ready("mine");
        b.trail(m, Op.TUNNEL, 0, 0, b.abs(3, 6, 10), b.abs(36, 6, 10));
        pay(b, m);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int j = 0; j <= 33; j++)
                for (int side = -2; side <= 2; side++)
                    for (int up = 0; up <= 4; up++) {
                        var s = m.at(side, up, j % m.length);
                        if (s != null) there(b, s.rotate(Rotation.CLOCKWISE_90), 3 + j, 6 + up, 10 + side, "in the tunnel");
                        else if (up < 4) b.check(b.at(3 + j, 6 + up, 10 + side).isAir(), "room in the tunnel at " + j + ", " + up + ", " + side + ": " + b.at(3 + j, 6 + up, 10 + side));
                    }
            var w = ready("wood");
            for (int way : new int[]{Op.STEPPED_BRIDGE, Op.BRIDGE}) {
                b.act(Action.CLEAR);
                b.trail(w, way, 4, 0, b.abs(5, 6, 30), b.abs(34, 6, 30));
                var plan = b.drawing();
                int high = 0;
                for (int x = 5; x <= 34; x++) {
                    int floors = 0;
                    for (int y = 5; y <= 12; y++) {
                        var s = plan.get(b.abs(x, y, 30).asLong());
                        if (s == null || s.isAir()) continue;
                        floors++;
                        high = Math.max(high, y);
                    }
                    b.check(floors > 0, "way " + way + " has a floor at " + x);
                }
                b.same(high, 10, "way " + way + " rises to its arch");
            }
            b.done();
        });
    }

    /** Kept, sent and read again it is the same; and what somebody made up is cleaned before it is believed. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_mold_comes_back_the_same(GameTestHelper t) {
        var b = new Bench(t);
        var blocks = b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        b.check(Mold.examples().size() > Mold.ready().size() && Mold.examples().containsAll(Mold.ready()), "what books begin with can be found again");
        for (var m : Mold.examples()) {
            b.same(Mold.load(blocks, m.save()), m, "from disk");
            var wire = new FriendlyByteBuf(Unpooled.buffer());
            m.write(wire);
            b.same(Mold.read(wire), m, "from the wire");
            b.check(!m.isEmpty() && m.kinds().stream().allMatch(k -> Mold.can(k.defaultBlockState())), "all of it can be paid");
        }
        var bad = Mold.empty("bad").put(0, 0, 0, Blocks.STONE.defaultBlockState());
        for (var k : new BlockState[]{Blocks.CHEST.defaultBlockState(), Blocks.BEDROCK.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.OAK_DOOR.defaultBlockState(), Blocks.COMMAND_BLOCK.defaultBlockState(), Blocks.FIRE.defaultBlockState()})
            b.same(bad.put(1, 0, 0, k), bad, "not in a way: " + k);
        var tag = bad.save();
        var kinds = new net.minecraft.nbt.ListTag();
        kinds.add(net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState()));
        tag.put("kinds", kinds);
        tag.putInt("length", 5000);
        var read = Mold.load(blocks, tag);
        b.check(read.isEmpty() && read.length == Mold.LONG, "what was made up is not believed");

        int had = b.data.molds.size();
        Grimoire.keep(b.player, had, bad);
        b.act(Action.MOLD, had);
        var again = BookData.load(blocks, b.data.save(), () -> {});
        b.same(again.molds, b.data.molds, "all the molds of the book");
        b.same(again.mold, had, "and the one in use");
        Grimoire.keep(b.player, 0, null);
        b.same(b.data.mold, had - 1, "the one in use goes on being it");
        Grimoire.keep(b.player, had - 1, null);
        b.same(b.data.mold, -1, "until it is thrown away");
        for (int i = 0; i < 40; i++) Grimoire.keep(b.player, b.data.molds.size(), bad);
        b.same(b.data.molds.size(), Mold.MOST, "no more than fit");
        Grimoire.keep(b.player, 99, bad);
        b.act(Action.MOLD, 99);
        b.same(b.data.mold, -1, "none beyond the last");
        b.done();
    }

    /** Built once, marked with the Stake and read: it is the mold it was built by, from either end. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_mold_can_be_read_from_the_world(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 2);
        var m = ready("stone");
        for (int j = 0; j < m.length; j++)
            for (int side = -3; side <= 3; side++)
                for (int up = -Mold.DOWN; up <= Mold.UP; up++) if (m.at(side, up, j) != null) b.set(20 + j, 12 + up, 20 + side, m.at(side, up, j).rotate(Rotation.CLOCKWISE_90));
        var box = BoundingBox.fromCorners(b.abs(20, 10, 17), b.abs(20 + m.length - 1, 14, 23));
        var read = Mold.of(new View(b.level, null), box, Direction.EAST, "read");
        b.check(read != null && read.length == m.length, "it is read");
        for (int j = 0; j < m.length; j++)
            for (int side = -Mold.HALF; side <= Mold.HALF; side++)
                for (int up = -Mold.DOWN; up <= Mold.UP; up++) b.same(read.at(side, up, j), m.at(side, up, j), "side " + side + ", " + up + " up, slice " + j);
        b.check(Mold.of(new View(b.level, null), BoundingBox.fromCorners(b.abs(1, 10, 1), b.abs(30, 14, 5)), Direction.EAST, "long") == null, "too long");
        b.done();
    }
}
