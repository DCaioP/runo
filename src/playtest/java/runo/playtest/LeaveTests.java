package runo.playtest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.book.BookData;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Dress;
import runo.core.Job;
import runo.core.Left;
import runo.core.Line;
import runo.core.Mold;
import runo.core.Op;
import runo.core.Plan;
import runo.core.Shape;
import runo.core.Strand;
import runo.net.ToClient;
import runo.net.ToServer.Action;
import runo.net.ToServer.Use;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** One block of a drawing is left out: it is neither cut nor put nor asked for, the land stays there as it is, and what stood on it does not fall. */
@GameTestHolder("runo_leave")
@PrefixGameTestTemplate(false)
public final class LeaveTests {
    private static final String T = "bench";
    private static final int LONG = 2400;
    private static int gesture = 5000;

    // ---- a small garden, half of it on moss

    private static final Map<BlockPos, BlockState> GARDEN = new HashMap<>();

    private static void put(int x, int y, int z, BlockState s) {
        GARDEN.put(new BlockPos(x, y, z), s);
    }

    private static Map<BlockPos, BlockState> garden() {
        if (!GARDEN.isEmpty()) return GARDEN;
        for (int x = 0; x < 7; x++) for (int z = 0; z < 5; z++) put(x, 0, z, (x < 4 ? Blocks.MOSS_BLOCK : Blocks.STONE_BRICKS).defaultBlockState());
        for (int x : new int[]{0, 1, 2, 5}) put(x, 1, 0, Blocks.WHITE_CARPET.defaultBlockState());
        put(0, 1, 2, Blocks.SAND.defaultBlockState());
        put(0, 2, 2, Blocks.GRAVEL.defaultBlockState());
        put(5, 1, 1, Blocks.SAND.defaultBlockState());
        var door = Blocks.OAK_DOOR.defaultBlockState();
        put(1, 1, 2, door);
        put(1, 2, 2, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        var peony = Blocks.PEONY.defaultBlockState();
        put(3, 1, 3, peony);
        put(3, 2, 3, peony.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        for (int y = 1; y < 5; y++) put(6, y, 2, Blocks.STONE_BRICKS.defaultBlockState());
        put(5, 4, 2, Blocks.MOSS_BLOCK.defaultBlockState());
        put(5, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        put(4, 4, 2, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST));
        put(6, 5, 2, Blocks.TORCH.defaultBlockState());
        for (int x = 4; x < 7; x++) put(x, 1, 4, (x == 5 ? Blocks.BIRCH_FENCE : Blocks.OAK_FENCE).defaultBlockState().setValue(BlockStateProperties.WEST, x > 4).setValue(BlockStateProperties.EAST, x < 6));
        return GARDEN;
    }

    /** Lays it with that corner there; gives where each piece is. */
    private static Map<BlockPos, BlockState> lay(Bench b, Map<BlockPos, BlockState> what, int x, int y, int z) {
        var m = new BlockMap();
        int wx = 0, wy = 0, wz = 0;
        for (var e : what.entrySet()) {
            m.put(e.getKey().asLong(), e.getValue(), false);
            wx = Math.max(wx, e.getKey().getX() + 1);
            wy = Math.max(wy, e.getKey().getY() + 1);
            wz = Math.max(wz, e.getKey().getZ() + 1);
        }
        b.data.plan = new Plan(m, new Vec3i(wx, wy, wz), BlockPos.ZERO, false, 0);
        b.page(Page.PLATE);
        var before = b.drawing().size();
        Grimoire.point(b.player, Use.PASTE, b.abs(x + wx / 2, y, z + wz / 2), Direction.UP, 0);
        b.check(b.drawing().size() > before, "it is drawn");
        var at = new HashMap<BlockPos, BlockState>();
        what.forEach((p, s) -> at.put(b.abs(x, y, z).offset(p), s));
        return at;
    }

    private static Map<BlockPos, BlockState> drawn(Bench b) {
        var m = new TreeMap<BlockPos, BlockState>();
        b.drawing().forEach((k, s) -> m.put(BlockPos.of(k), s));
        for (var j : b.queue()) j.todo.map.cells.forEach((k, s) -> m.put(BlockPos.of(k), s));
        return m;
    }

    private static int count(Map<?, BlockState> of, Block b) {
        return (int) of.values().stream().filter(s -> s.is(b)).count();
    }

    private static Draft draft(Bench b) {
        for (var d : b.data.drafts) if (d != null && !d.isEmpty()) return d;
        throw new IllegalStateException("no drawing");
    }

    private static int out(Left left, Block of) {
        return left.get(of) == null ? 0 : left.get(of).size();
    }

    /** One of everything it takes, as often as it takes it. */
    private static void pay(Bench b, Map<BlockPos, BlockState> what, Block... but) {
        var need = new TreeMap<String, Integer>();
        var items = new HashMap<String, Item>();
        for (var s : what.values()) {
            if (List.of(but).contains(s.getBlock()) || s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) continue;
            var i = s.getBlock().asItem();
            need.merge(i.toString(), 1, Integer::sum);
            items.put(i.toString(), i);
        }
        need.forEach((k, n) -> b.give(items.get(k), n));
    }

    private static int bag(Bench b) {
        int n = 0;
        for (var s : b.player.getInventory().items) if (!s.is(b.book.getItem())) n += s.getCount();
        return n;
    }

    private static void quiet(Bench b) {
        b.same(b.litter(), 0, "nothing lies on the floor");
        b.same(b.level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(b.abs(0, 0, 0), b.abs(Bench.SIZE, Bench.HIGH, Bench.SIZE)).inflate(4)).size(), 0, "and nothing falls");
    }

    private static Bench ready(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(6);
        return b;
    }

    /** What stands on the moss, by the rule of each block. */
    private static final List<Block> ON_MOSS = List.of(Blocks.GRAVEL, Blocks.OAK_DOOR, Blocks.PEONY, Blocks.LANTERN, Blocks.WALL_TORCH);

    /** High over the land there is nothing else to stand on: carpets, sand, a door, a tall flower, the lantern and the torch go with the moss. All the rest stays, and is built. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_stood_on_it_goes_along(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        int steps = b.data.undo.size();
        b.same(count(was, Blocks.MOSS_BLOCK), 21, "moss");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var is = drawn(b);
        b.same(count(is, Blocks.MOSS_BLOCK), 0, "moss that is left");
        for (var x : ON_MOSS) b.same(count(is, x), 0, x + " that is left");
        b.same(count(is, Blocks.WHITE_CARPET), 1, "carpets that are left");
        b.same(count(is, Blocks.SAND), 1, "sand that is left");
        b.same(is.size(), 15 + 1 + 1 + 4 + 1 + 3, "and the rest of it: " + is);
        is.forEach((p, s) -> b.same(s, was.get(p), "at " + p.subtract(b.abs(20, 12, 20))));
        b.same(out(draft(b).out(), Blocks.MOSS_BLOCK), was.size() - is.size(), "all of it is kept in mind");
        b.same(b.data.undo.size(), steps + 1, "one step");
        b.act(Action.UNDO);
        b.same(drawn(b), was, "a step back");
        b.check(draft(b).out().isEmpty(), "nothing is out then");
        b.act(Action.REDO);
        b.same(drawn(b), is, "and forward");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(drawn(b), was, "all of it comes back with one click");
        b.check(draft(b).out().isEmpty(), "nothing is out any more");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        pay(b, is);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            is.forEach((p, s) -> b.same(b.level.getBlockState(p), s, "built at " + p.subtract(b.abs(20, 12, 20))));
            was.forEach((p, s) -> b.check(is.containsKey(p) || b.level.getBlockState(p).isAir(), "nothing was put at " + p.subtract(b.abs(20, 12, 20))));
            b.same(bag(b), 0, "what is left in the bag");
            quiet(b);
            b.act(Action.UNDO);
            b.whenDone(() -> {
                was.keySet().forEach(p -> b.check(b.level.getBlockState(p).isAir(), "it is gone again at " + p.subtract(b.abs(20, 12, 20))));
                quiet(b);
                b.done();
            });
        });
    }

    /** Laid into the land, the grass stays where the moss would have been: no hole is opened, and the carpets lie on it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_land_stays_as_it_is(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 6, 20);
        var was = drawn(b);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var is = drawn(b);
        b.same(count(is, Blocks.WHITE_CARPET), 4, "every carpet has the grass under it");
        b.same(count(is, Blocks.OAK_DOOR), 2, "and so has the door");
        b.same(count(is, Blocks.LANTERN) + count(is, Blocks.WALL_TORCH), 0, "but not what hung in the air");
        pay(b, is);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            for (int x = 0; x < 4; x++) for (int z = 0; z < 5; z++) b.check(b.at(20 + x, 6, 20 + z).is(Blocks.GRASS_BLOCK) || b.at(20 + x, 6, 20 + z).is(Blocks.DIRT), "the land at " + x + ", " + z + " is " + b.at(20 + x, 6, 20 + z));
            is.forEach((p, s) -> b.same(b.level.getBlockState(p), s, "built at " + p.subtract(b.abs(20, 6, 20))));
            b.same(b.has(Items.MOSS_BLOCK), 0, "no moss was asked for");
            quiet(b);
            b.check(was.size() > is.size(), "it was more before");
            b.done();
        });
    }

    /** The work stands still for want of moss. Left out, it goes on by itself to the end, as the same work, and one step back takes all of it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_work_that_waits_goes_on_without_it(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        pay(b, was, Blocks.MOSS_BLOCK);
        int bag = bag(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            var job = b.queue().get(0);
            b.check(job.aside && job.status == Job.Status.NO_MATERIAL && job.missing == Items.MOSS_BLOCK, "it stands still for moss: " + job.status + ", " + job.missing);
            var left = drawn(b);
            Grimoire.leave(b.player, job.id, Blocks.MOSS_BLOCK, false);
            var is = drawn(b);
            b.same(count(is, Blocks.MOSS_BLOCK) + count(is, Blocks.LANTERN), 0, "it is out of the work");
            b.check(!job.aside, "and it goes on");
            b.same(job.remaining(), is.size(), "with what is left");
            b.check(job.all() < job.total && job.all() - job.remaining() == job.total - left.size(), "how much is done does not jump: " + job.all() + " of " + job.total + ", " + job.remaining() + " to do");
            // Before it does anything: back, and out again.
            b.act(Action.UNDO);
            b.same(drawn(b), left, "one step back");
            b.same(job.all(), job.total, "it is all there");
            b.act(Action.REDO);
            b.same(drawn(b), is, "and out again");
            b.whenDone(() -> {
                b.same(b.queue().size(), 0, "it is over: " + b.leftovers());
                was.forEach((p, s) -> {
                    var got = b.level.getBlockState(p);
                    if (is.containsKey(p)) b.same(got, s, "built at " + p.subtract(b.abs(20, 12, 20)));
                });
                was.forEach((p, s) -> b.check(!s.is(Blocks.MOSS_BLOCK) || b.level.getBlockState(p).isAir(), "no moss"));
                quiet(b);
                b.act(Action.UNDO);
                b.whenDone(() -> {
                    was.keySet().forEach(p -> b.check(b.level.getBlockState(p).isAir(), "it is gone again"));
                    b.same(bag(b), bag, "and all of it is in the bag");
                    b.done();
                });
            });
        });
    }

    /** Half way: what is there stays there and can still be taken back. What is left was of that block alone, so the work is over. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void half_way_what_is_done_is_done(GameTestHelper t) {
        var b = ready(t);
        b.data.palette.clear();
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        b.shape(Shape.Kind.BOX, b.abs(10, 7, 10), b.abs(17, 7, 17), Direction.UP, 3, 1, false);
        int all = b.draftSize();
        b.give(Items.STONE_BRICKS, 40);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            var job = b.queue().get(0);
            b.same(job.placed, 40, "as far as it went");
            Grimoire.leave(b.player, job.id, Blocks.STONE_BRICKS, false);
            b.check(all > 60 && !job.aside && job.todo.isEmpty(), "nothing is left to do of " + all);
            b.whenDone(() -> {
                b.same(b.queue().size(), 0, "it is over");
                int there = 0;
                for (int x = 8; x < 20; x++) for (int y = 7; y < 14; y++) for (int z = 8; z < 20; z++) if (b.at(x, y, z).is(Blocks.STONE_BRICKS)) there++;
                b.same(there, 40, "what was put is there");
                b.check(b.data.undo.peek() instanceof BookData.Work, "and can be taken back: " + b.data.undo);
                b.act(Action.UNDO);
                b.whenDone(() -> {
                    b.same(b.has(Items.STONE_BRICKS), 40, "all of it");
                    b.done();
                });
            });
        });
    }

    /** The only block there is: the drawing is gone, and one step brings it back. The same with one that waits in the queue. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_only_block(GameTestHelper t) {
        var b = ready(t);
        b.data.palette.clear();
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        b.shape(Shape.Kind.BOX, b.abs(10, 7, 10), b.abs(13, 7, 13), Direction.UP, 2, 1, false);
        var was = b.drawing();
        Grimoire.leave(b.player, null, Blocks.STONE_BRICKS, false);
        b.same(b.draftSize(), 0, "there is no drawing");
        b.act(Action.EXECUTE);
        b.check(b.queue().isEmpty(), "and nothing to do");
        b.act(Action.UNDO);
        b.same(b.drawing(), was, "it is back");
        b.act(Action.EXECUTE);
        var job = b.queue().get(0);
        Grimoire.leave(b.player, job.id, Blocks.STONE_BRICKS, false);
        b.check(b.queue().isEmpty() && b.draftSize() == 0, "it is out of the queue");
        b.act(Action.UNDO);
        b.same(b.drawing(), was, "and back as a drawing");
        b.check(b.queue().isEmpty(), "that nobody works on");
        b.act(Action.REDO);
        b.same(b.draftSize(), 0, "forward");
        b.act(Action.UNDO);
        b.give(Items.STONE_BRICKS, 256);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            was.forEach((k, s) -> b.same(b.level.getBlockState(BlockPos.of(k)), s, "built"));
            b.done();
        });
    }

    /** A fence has nothing to hold on to where its neighbour is left out, and has it again with it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void fences_let_go(GameTestHelper t) {
        var b = ready(t);
        var at = b.abs(20, 7, 20);
        lay(b, garden(), 20, 7, 20);
        var was = drawn(b);
        Grimoire.leave(b.player, null, Blocks.BIRCH_FENCE, false);
        var is = drawn(b);
        b.same(is.size(), was.size() - 1, "only that one is out");
        b.check(!is.get(at.offset(4, 1, 4)).getValue(BlockStateProperties.EAST) && !is.get(at.offset(6, 1, 4)).getValue(BlockStateProperties.WEST), "the others stand alone");
        // Another one goes as well. Each comes back by itself.
        Grimoire.leave(b.player, null, Blocks.LANTERN, false);
        b.same(draft(b).out().of().size(), 2, "two are out");
        Grimoire.leave(b.player, null, Blocks.BIRCH_FENCE, true);
        b.same(drawn(b).size(), was.size() - 1, "the lantern is still out");
        b.check(drawn(b).get(at.offset(4, 1, 4)).getValue(BlockStateProperties.EAST) && drawn(b).get(at.offset(6, 1, 4)).getValue(BlockStateProperties.WEST), "they hold on again");
        Grimoire.leave(b.player, null, Blocks.LANTERN, true);
        b.same(drawn(b), was, "as it was");
        // A fence of the world is not touched for it.
        b.act(Action.CLEAR);
        var fence = Blocks.OAK_FENCE.defaultBlockState();
        b.set(30, 7, 30, fence);
        b.data.palette.clear();
        b.data.palette.add(Blocks.BIRCH_FENCE.defaultBlockState());
        b.shape(Shape.Kind.LINE, b.abs(31, 7, 30), b.abs(34, 7, 30), Direction.UP, 0, 1, false);
        Grimoire.leave(b.player, null, Blocks.BIRCH_FENCE, false);
        b.same(b.draftSize(), 0, "nothing is left to do: " + b.leftovers());
        b.same(b.at(30, 7, 30), fence, "and the one that was there is as it was");
        b.done();
    }

    /** What goes with the carpet that was out before does not come back with the moss; and a carpet alone, without its moss, has nowhere to be. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_by_one(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        Grimoire.leave(b.player, null, Blocks.WHITE_CARPET, false);
        b.same(out(draft(b).out(), Blocks.WHITE_CARPET), 4, "carpets out");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var is = drawn(b);
        Grimoire.leave(b.player, null, Blocks.WHITE_CARPET, true);
        b.same(count(drawn(b), Blocks.WHITE_CARPET), 1, "only the one on stone comes back");
        b.same(out(draft(b).out(), Blocks.WHITE_CARPET), 3, "the others are still told of");
        Grimoire.leave(b.player, null, Blocks.WHITE_CARPET, true);
        b.same(count(drawn(b), Blocks.WHITE_CARPET), 1, "and cannot come");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(count(drawn(b), Blocks.WHITE_CARPET), 1, "nor do they with the moss");
        Grimoire.leave(b.player, null, Blocks.WHITE_CARPET, true);
        b.same(drawn(b), was, "but now they can");
        b.check(draft(b).out().isEmpty() && is.size() < was.size(), "and nothing is out");
        b.done();
    }

    /** What was drawn over a place since then stays there. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_was_drawn_later_stays(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 7, 20);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        b.data.palette.clear();
        b.data.palette.add(Blocks.BRICKS.defaultBlockState());
        b.shape(Shape.Kind.FLOOR, b.abs(20, 7, 20), b.abs(21, 7, 20), Direction.UP, 0, 1, false);
        b.same(count(drawn(b), Blocks.BRICKS), 2, "bricks over two of them");
        b.data.billNow = true;
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(count(drawn(b), Blocks.BRICKS), 2, "they stay");
        b.same(count(drawn(b), Blocks.MOSS_BLOCK), 21 - 2, "and the moss is around them");
        b.same(count(drawn(b), Blocks.WHITE_CARPET), 4, "with every carpet");
        b.check(draft(b).out().isEmpty(), "nothing is out");
        b.done();
    }

    // ---- lines whose points can still be moved

    private static Op line(BlockPos... at) {
        return new Op(Op.Type.COMPASS, at[0], at[at.length - 1], Direction.UP, 4, 1, Shape.Kind.WALL.ordinal(), false, null, List.of(), false, List.of(at), null, null, Line.PLAIN);
    }

    private static int draw(Bench b, Op o) {
        b.page(Page.COMPASS);
        Grimoire.stroke(b.player, o, ++gesture);
        var l = draft(b).strands;
        return l.get(l.size() - 1).id();
    }

    private static void move(Bench b, int id, Op to) {
        Grimoire.lift(b.player, id, ++gesture);
        Grimoire.stroke(b.player, to, gesture);
    }

    /** A line that is moved afterwards is still without it; let in again, it is there wherever the line went. And that goes for one that was drawn over another. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_line_that_is_moved(GameTestHelper t) {
        var b = ready(t);
        b.data.palette.clear();
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        b.data.palette.add(Blocks.MOSS_BLOCK.defaultBlockState());
        BlockPos p = b.abs(5, 9, 10), q = b.abs(20, 9, 10), r = b.abs(34, 9, 10), s = b.abs(20, 9, 22);
        int id = draw(b, line(p, q, r));
        var whole = b.drawing();
        int moss = count(whole, Blocks.MOSS_BLOCK);
        b.check(moss > 20, "there is moss in it: " + moss);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var bare = b.drawing();
        b.same(count(bare, Blocks.MOSS_BLOCK), 0, "moss");
        b.same(bare.size(), whole.size() - moss, "only the moss is out");
        b.same(out(draft(b).out(), Blocks.MOSS_BLOCK), moss, "kept in mind");
        move(b, id, line(p, s, r));
        var moved = b.drawing();
        b.check(!moved.keySet().equals(bare.keySet()) && count(moved, Blocks.STONE_BRICKS) > 20, "it went somewhere else");
        b.same(count(moved, Blocks.MOSS_BLOCK), 0, "and has no moss there either");
        int there = out(draft(b).out(), Blocks.MOSS_BLOCK);
        b.check(there > 20, "that much is out now: " + there);
        move(b, id, line(p, q, r));
        b.same(b.drawing(), bare, "back where it was, it is as it was");
        move(b, id, line(p, s, r));
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        var full = b.drawing();
        b.same(count(full, Blocks.MOSS_BLOCK), there, "the moss is where the line is now");
        b.check(draft(b).out().isEmpty(), "nothing is out");
        b.act(Action.CLEAR);
        draw(b, line(p, s, r));
        b.same(b.drawing(), full, "as if it had been drawn there");
        b.act(Action.CLEAR);

        // Two of them, one over the other.
        int one = draw(b, line(p, q, r));
        int two = draw(b, line(b.abs(20, 9, 4), b.abs(20, 9, 16), b.abs(22, 9, 20)));
        var both = b.drawing();
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        b.same(count(b.drawing(), Blocks.MOSS_BLOCK), 0, "none in either");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(b.drawing(), both, "and all of it again");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var off = b.drawing();
        move(b, two, line(b.abs(20, 9, 4), b.abs(26, 9, 16), b.abs(22, 9, 20)));
        b.same(count(b.drawing(), Blocks.MOSS_BLOCK), 0, "nor under the one that was moved");
        move(b, two, line(b.abs(20, 9, 4), b.abs(20, 9, 16), b.abs(22, 9, 20)));
        b.same(b.drawing(), off, "back again");
        move(b, one, line(p, q, r));
        b.same(count(b.drawing(), Blocks.MOSS_BLOCK), 0, "nor in the first");
        // Handed over, all that was out is still told of.
        int out = draft(b).out().size();
        b.give(Items.STONE_BRICKS, 640);
        b.act(Action.EXECUTE);
        b.same(b.queue().get(0).todo.left.size(), out, "it goes with the work");
        b.whenDone(() -> {
            off.forEach((k, v) -> b.same(b.level.getBlockState(BlockPos.of(k)), v, "built"));
            b.done();
        });
    }

    /** The way a line is drawn goes to the client with what is left out, for its preview is made there. */
    @GameTest(template = T)
    public static void it_goes_over_the_wire(GameTestHelper t) {
        var b = new Bench(t);
        var d = Dress.NONE.then(Map.of(Blocks.OAK_PLANKS, Blocks.STONE.defaultBlockState()), false).without(Blocks.STONE).without(Blocks.MOSS_BLOCK);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        d.write(buf);
        b.same(Dress.read(buf), d, "the same");
        b.same(d.out(), java.util.Set.of(Blocks.OAK_PLANKS, Blocks.STONE, Blocks.MOSS_BLOCK), "by what it was drawn with");
        // What is out does not become anything else, and comes back as what it was.
        var more = d.then(Map.of(Blocks.STONE, Blocks.BRICKS.defaultBlockState()), false).back(Blocks.STONE);
        b.same(more.out(), java.util.Set.of(Blocks.MOSS_BLOCK), "only the moss");
        b.same(more.of(Blocks.OAK_PLANKS.defaultBlockState(), false).getBlock(), Blocks.STONE, "planks are stone");
        b.done();
    }

    // ---- the way made by a mold

    /** A street without its fences: the lamps that stood on them go, the floor stays. Moved to another place, it still has none. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_way_of_a_mold(GameTestHelper t) {
        var b = ready(t);
        var m = Mold.ready().stream().filter(x -> x.name.equals(Mold.READY + "street")).findFirst().orElseThrow();
        b.trail(m, Op.GROUND, 0, 0, b.abs(12, 6, 34), b.abs(12, 6, 6));
        var was = drawn(b);
        var lamps = was.entrySet().stream().filter(e -> e.getValue().is(Blocks.LANTERN)).toList();
        b.check(!lamps.isEmpty(), "it has lamps: " + was.values().stream().map(BlockState::getBlock).distinct().toList());
        var over = was.get(lamps.get(0).getKey().below());
        b.check(over != null && over.is(Blocks.SPRUCE_FENCE), "that stand on a fence: " + over);
        Grimoire.leave(b.player, null, over.getBlock(), false);
        var is = drawn(b);
        b.same(count(is, over.getBlock()), 0, "none of it");
        b.same(count(is, Blocks.LANTERN), 0, "and no lamp stands on nothing");
        int id = draft(b).strands.get(0).id();
        move(b, id, new Op(Op.Type.TRAIL, b.abs(24, 6, 34), b.abs(24, 6, 6), Direction.UP, 0, 0, Op.GROUND, false, null, List.of(), false, List.of(b.abs(24, 6, 34), b.abs(24, 6, 6)), null, m));
        var moved = drawn(b);
        b.same(count(moved, over.getBlock()), 0, "nor where it went");
        b.same(moved.size(), is.size(), "as much as before");
        Grimoire.leave(b.player, null, over.getBlock(), true);
        b.same(drawn(b).size(), was.size(), "and all of it again, there");
        Grimoire.leave(b.player, null, over.getBlock(), false);
        pay(b, moved);
        b.give(Items.DIRT, 256);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            moved.forEach((p, s) -> b.check(b.level.getBlockState(p).is(s.getBlock()), "built at " + p.subtract(b.abs(0, 0, 0)) + ": " + b.level.getBlockState(p)));
            quiet(b);
            b.done();
        });
    }

    // ---- what comes after

    /** Sand that was drawn on what an earlier work leaves out: that work goes, the sand is neither put nor paid, and does not come down. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void sand_on_what_another_work_leaves_out(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 14, 20);
        pay(b, drawn(b), Blocks.MOSS_BLOCK);
        int sand = b.has(Items.SAND);
        b.act(Action.EXECUTE);
        var first = b.queue().get(0);
        b.data.palette.clear();
        b.data.palette.add(Blocks.RED_SAND.defaultBlockState());
        b.shape(Shape.Kind.LINE, b.abs(20, 15, 24), b.abs(22, 15, 24), Direction.UP, 0, 1, false);
        b.same(count(drawn(b), Blocks.RED_SAND), 3, "red sand over the moss that is still to come");
        b.give(Items.RED_SAND, 8);
        b.act(Action.EXECUTE);
        var second = b.queue().get(1);
        b.check(second.over(first), "it was drawn over the first");
        b.whenDone(() -> {
            b.check(first.aside && second.kept, "both wait");
            Grimoire.leave(b.player, first.id, Blocks.MOSS_BLOCK, false);
            b.whenDone(() -> {
                b.same(b.queue().size(), 0, "both are over");
                b.same(b.has(Items.RED_SAND), 8, "no red sand was taken");
                b.same(b.has(Items.SAND), sand - 1, "and of the other only what has stone under it");
                b.same(second.skipped.get(Job.Skip.NO_SUPPORT), 3, "it is told");
                quiet(b);
                b.done();
            });
        });
    }

    /** One that waits in the queue, with another before it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_that_waits_in_the_queue(GameTestHelper t) {
        var b = ready(t);
        b.op(Page.WELL, b.abs(8, 6, 8), b.abs(8, 6, 8), Direction.UP, 2, 3);
        b.act(Action.EXECUTE);
        lay(b, garden(), 20, 12, 20);
        b.act(Action.EXECUTE);
        var job = b.queue().get(1);
        var was = Map.copyOf(job.todo.map.cells);
        b.data.billNow = true;
        Grimoire.tick(b.player);
        long lacked = ((ToClient.Queue) b.data.queue).tasks().get(1).lacks();
        Grimoire.leave(b.player, job.id, Blocks.MOSS_BLOCK, false);
        b.data.billNow = true;
        Grimoire.tick(b.player);
        var told = ((ToClient.Queue) b.data.queue).tasks().get(1);
        b.check(told.lacks() <= lacked - 21, "it lacks less: " + told.lacks() + " after " + lacked);
        b.same(told.total(), job.todo.map.size(), "and there is less to do");
        b.act(Action.UNDO);
        b.same(Map.copyOf(job.todo.map.cells), was, "one step back");
        b.check(b.queue().size() == 2, "it is still in the queue");
        Grimoire.leave(b.player, job.id, Blocks.MOSS_BLOCK, false);
        // Cancelled, it is a drawing again, that still knows what is out.
        Grimoire.task(b.player, runo.net.ToServer.With.OUT, job.id);
        b.check(!draft(b).out().isEmpty(), "what is out is told of there too");
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(Map.copyOf(draft(b).map.cells), was, "and comes back");
        b.act(Action.CLEAR);
        b.whenDone(b::done);
    }

    /** In creative nothing is asked for, and it is left out all the same. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void in_creative_as_well(GameTestHelper t) {
        var b = ready(t);
        b.player.setGameMode(GameType.CREATIVE);
        Grimoire.tick(b.player);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var is = drawn(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            is.forEach((p, s) -> b.same(b.level.getBlockState(p), s, "built at " + p.subtract(b.abs(20, 12, 20))));
            was.forEach((p, s) -> b.check(is.containsKey(p) || b.level.getBlockState(p).isAir(), "nothing was put at " + p.subtract(b.abs(20, 12, 20))));
            quiet(b);
            b.done();
        });
    }

    /** A tree without its trunk: the leaves stay, and are told not to wither. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void leaves_without_their_log(GameTestHelper t) {
        var b = ready(t);
        var tree = new HashMap<BlockPos, BlockState>();
        for (int y = 0; y < 5; y++) tree.put(new BlockPos(2, y, 2), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 3; y < 6; y++)
            tree.putIfAbsent(new BlockPos(x, y, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.min(7, Math.max(1, Math.abs(x - 2) + Math.abs(z - 2) + Math.max(0, y - 4)))));
        lay(b, tree, 20, 7, 20);
        Grimoire.leave(b.player, null, Blocks.OAK_LOG, false);
        var is = drawn(b);
        b.same(count(is, Blocks.OAK_LEAVES), tree.size() - 5, "every leaf");
        b.check(is.values().stream().allMatch(s -> s.getValue(LeavesBlock.PERSISTENT)), "stays for good");
        b.give(Items.OAK_LEAVES, 128);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            is.keySet().forEach(p -> b.check(b.level.getBlockState(p).is(Blocks.OAK_LEAVES) && b.level.getBlockState(p).getValue(LeavesBlock.PERSISTENT), "a leaf at " + p.subtract(b.abs(20, 7, 20)) + ": " + b.level.getBlockState(p)));
            b.done();
        });
    }

    // ---- disk

    /** What is out is still told of after a restart; and what was kept by a version that knew nothing of it is read as ever. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void it_is_kept(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, false);
        var blocks = b.level.holderLookup(Registries.BLOCK);
        var d = draft(b);
        var again = Draft.load(blocks, d.save());
        kept(b, again.left, d.out(), "in a drawing");
        b.act(Action.EXECUTE);
        var job = b.queue().get(0);
        var tag = job.save();
        var back = Job.load(blocks, tag);
        kept(b, back.todo.left, job.todo.left, "in a work");
        b.same(back.all(), job.all(), "how much there is to do");
        // The same as an older version wrote it.
        tag.getCompound("todo").remove("left");
        tag.remove("leftThen");
        var old = Job.load(blocks, tag);
        b.check(old != null && old.todo.left.isEmpty() && old.all() == old.total && old.remaining() == job.remaining(), "an old one is read");
        Grimoire.leave(b.player, job.id, Blocks.MOSS_BLOCK, true);
        b.same(drawn(b), was, "and it comes back");
        b.done();
    }

    private static void kept(Bench b, Left got, Left want, String what) {
        b.same(got.of().keySet(), want.of().keySet(), what + ", the blocks");
        want.of().forEach((k, m) -> b.same(got.of().get(k).cells, m.cells, what + ", the places of " + k));
        b.check(!want.isEmpty(), what + " there is nothing");
    }

    private static List<Strand> lines(Bench b) {
        return draft(b).strands;
    }

    /** Asked for by the wire: a block that is not there, one that cannot be, or nothing at all changes nothing. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_server_decides_again(GameTestHelper t) {
        var b = ready(t);
        lay(b, garden(), 20, 12, 20);
        var was = drawn(b);
        int steps = b.data.undo.size();
        for (var x : List.of(Blocks.AIR, Blocks.WATER, Blocks.BEDROCK, Blocks.OBSIDIAN)) for (boolean back : new boolean[]{false, true}) Grimoire.leave(b.player, null, x, back);
        Grimoire.leave(b.player, java.util.UUID.randomUUID(), Blocks.MOSS_BLOCK, false);
        Grimoire.leave(b.player, null, Blocks.MOSS_BLOCK, true);
        b.same(drawn(b), was, "as it was");
        b.same(b.data.undo.size(), steps, "no step");
        b.check(lines(b).isEmpty(), "no line");
        // The filler that nobody sees is not a block of the drawing: it stays, whatever it is made of.
        b.act(Action.CLEAR);
        b.op(Page.SPROUT, b.abs(20, 6, 20), b.abs(20, 6, 20), Direction.UP, 4, 5);
        int loose = draft(b).map.loose.size();
        b.check(loose > 0, "there is filler in a hill");
        for (var x : draft(b).map.loose.longStream().mapToObj(k -> draft(b).map.get(k).getBlock()).distinct().toList()) Grimoire.leave(b.player, null, x, false);
        b.same(draft(b).map.loose.size(), loose, "all of it is still there");
        b.done();
    }
}
