package runo.playtest;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Runo;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.core.Bill;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Flip;
import runo.core.Gratis;
import runo.core.Husk;
import runo.core.Job;
import runo.core.Layers;
import runo.core.Op;
import runo.core.Terrain;
import runo.net.ToServer.Action;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What is raised with nothing inside: closed on all sides, standing on the ground there was, paid only for its skin, and taken back whole. */
@GameTestHolder("runo_hollow")
@PrefixGameTestTemplate(false)
public final class HollowTests {
    private static final String T = "bench";
    private static final int LONG = 2400;
    private static int gesture = 70000;

    private static Bench ready(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        return b;
    }

    /** Land with a slope, a step and a hole: nothing about it is even. */
    private static void rough(Bench b) {
        b.land((x, z) -> 6 + x / 13.0 + Bench.bump(x, z, 27, 12, 30, 5) - Bench.bump(x, z, 13, 25, 12, 4) + (z > 22 ? 1 : 0));
    }

    private static void heap(Bench b, int kind, BlockPos at, int radius, int high, boolean hollow) {
        b.page(Page.MOUNTAIN);
        Grimoire.stroke(b.player, new Op(Op.Type.MOUNTAIN, at, at.offset(11, 0, 11), Direction.UP, high, radius, kind, hollow, b.data.selection, List.of(), false), ++gesture);
    }

    private static void sprout(Bench b, BlockPos at, Direction face, int out, int radius, boolean whole) {
        b.page(Page.SPROUT);
        Grimoire.stroke(b.player, new Op(Op.Type.SPROUT, at, at, face, out, whole ? Op.MAX_RADIUS : radius, Op.HOLLOW, whole, b.data.selection, List.of(), false), ++gesture);
    }

    private static void plain(Bench b, int way, BlockPos at, int radius, int gesture) {
        b.page(Page.PLAIN);
        Grimoire.stroke(b.player, new Op(Op.Type.PLAIN, at, at, Direction.UP, 0, radius, way, true, b.data.selection, List.of(), false), gesture);
    }

    /** The places that are left empty, in what is drawn and in what waits to be done. */
    private static LongOpenHashSet hollows(Bench b) {
        var all = new LongOpenHashSet();
        for (var j : b.queue()) j.todo.map.cells.forEach((k, s) -> {
            if (s == BlockMap.HOLLOW) all.add(k.longValue());
            else all.remove(k.longValue());
        });
        b.drawing().forEach((k, s) -> {
            if (s == BlockMap.HOLLOW) all.add(k.longValue());
            else all.remove(k.longValue());
        });
        return all;
    }

    /** The land as it is going to be, for whoever walks on it. */
    private static BlockState later(Bench b, long k) {
        for (var d : b.data.drafts) { // not all of the drawing at once: it is asked for block by block
            var s = d == null ? null : d.map.get(k);
            if (s != null && s != BlockMap.HOLLOW) return s;
        }
        BlockState got = null;
        for (var j : b.queue()) if (j.todo.map.get(k) != null && j.todo.map.get(k) != BlockMap.HOLLOW) got = j.todo.map.get(k);
        return got != null ? got : b.level.getBlockState(BlockPos.of(k));
    }

    /** From nowhere in the open is it nearer to the empty inside than the skin is thick, and what falls has something under it. */
    private static void sealed(Bench b, LongOpenHashSet empty, String what) {
        int far = Husk.THICK;
        for (long k : empty) for (int x = -far; x <= far; x++) for (int y = -far; y <= far; y++) for (int z = -far; z <= far; z++) {
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) > far) continue;
            long n = BlockPos.offset(k, x, y, z);
            var s = later(b, n);
            if (empty.contains(n)) continue;
            b.check(s.isSolidRender(b.level, BlockPos.of(n)), what + ": open at " + spot(b, n) + ", beside the empty " + spot(b, k) + ": " + s);
            if (x == 0 && z == 0 && y == 1) b.check(!Husk.falls(s), what + ": " + s + " hangs over " + spot(b, k));
        }
    }

    private static String spot(Bench b, long k) {
        return BlockPos.of(k).subtract(b.abs(0, 0, 0)).toShortString();
    }

    private static int built(Bench b) {
        return (int) b.drawing().values().stream().filter(s -> s != BlockMap.HOLLOW).count();
    }

    private static Bill bill(Bench b) {
        return Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player, Layers.NONE, Gratis.NONE);
    }

    private static int blocks(Bill l) {
        return l.loose + l.need.values().intStream().sum();
    }

    /** Gives just what it asks for: earth for all that can be anything. */
    private static void giveJust(Bench b) {
        var l = bill(b);
        for (var e : l.need.object2IntEntrySet()) b.give(e.getKey(), e.getIntValue());
        int loose = l.loose;
        while (loose > 0) {
            b.player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, Math.min(64, loose)));
            loose -= 64;
        }
    }

    private static void clear(Bench b) {
        while (!b.drawing().isEmpty()) b.act(Action.CLEAR);
    }

    /** All five, on uneven land: from outside each is what it would be if it were full, and the inside is not on the bill. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void the_five_mountains(GameTestHelper t) {
        var b = ready(t);
        rough(b);
        var at = b.abs(20, b.top(20, 20), 20);
        for (int kind = 0; kind < 5; kind++) {
            heap(b, kind, at, 15, 16, false);
            var full = b.drawing();
            var whole = bill(b);
            clear(b);
            heap(b, kind, at, 15, 16, true);
            var skin = b.drawing();
            var less = bill(b);
            String what = "mountain " + kind;
            b.same(skin.keySet(), full.keySet(), what + " fills the same places");
            var empty = hollows(b);
            for (var e : skin.entrySet()) if (e.getValue() != BlockMap.HOLLOW) {
                boolean seen = false;
                for (var d : Direction.values()) seen |= !later(b, BlockPos.offset(e.getKey(), d)).canOcclude() && !empty.contains(BlockPos.offset(e.getKey(), d));
                if (seen) b.same(e.getValue(), full.get(e.getKey()), what + " as it is seen at " + spot(b, e.getKey()));
            }
            sealed(b, empty, what);
            Runo.LOG.info("[hollow] {}: {} blocks full, {} hollow, {} empty; energy {} and {}", what, blocks(whole), blocks(less), empty.size(), whole.energy, less.energy);
            b.same(blocks(whole) - blocks(less), empty.size(), what + ": what is left empty is what is saved");
            b.check(kind == Op.CRATER || empty.size() * 3 > full.size(), what + " saves " + empty.size() + " of " + full.size());
            b.check(less.energy < whole.energy || empty.isEmpty(), what + " asks for less energy");
            clear(b);
        }
        b.done();
    }

    /** With just the blocks that were asked for it is built, nothing is left over, there is air inside and no way in; and it goes back to the last block. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void built_and_taken_back(GameTestHelper t) {
        var b = ready(t);
        rough(b);
        b.set(20, b.top(20, 20) + 1, 20, Blocks.POPPY); // it stays where it is, in the dark
        int ground = b.top(20, 20) - 1;
        var before = b.snapshot();
        heap(b, Op.PEAK, b.abs(20, ground, 20), 12, 14, true);
        var empty = hollows(b);
        b.check(empty.size() > 300, "empty: " + empty.size());
        giveJust(b);
        var bag = Map.of(Items.DIRT, b.has(Items.DIRT), Items.COBBLESTONE, b.has(Items.COBBLESTONE), Items.STONE, b.has(Items.STONE));
        int asked = blocks(bill(b));
        b.act(Action.EXECUTE);
        b.same(b.queue().get(0).total, asked, "what it counts are the blocks that it puts");
        b.whenDone(() -> {
            b.check(b.drawing().isEmpty() && b.queue().isEmpty(), "nothing is left to do: " + b.leftovers());
            b.check(b.has(Items.DIRT) + b.has(Items.COBBLESTONE) + b.has(Items.STONE) <= 63, "all of it was used: " + b.has(Items.DIRT) + ", " + b.has(Items.COBBLESTONE) + ", " + b.has(Items.STONE));
            sealed(b, empty, "built");
            for (long k : empty) b.check(!Terrain.isGround(b.level.getBlockState(BlockPos.of(k))), "nothing was put at " + spot(b, k));
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), before, "the land is as it was");
                bag.forEach((i, n) -> b.same(b.has(i), n, "given back: " + i));
                b.act(Action.REDO);
                b.whenDone(() -> {
                    sealed(b, empty, "done again");
                    b.done();
                });
            });
        });
    }

    /** Sand never hangs: over the inside there is a block that holds, and after the land has moved about it is all where it was drawn. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_dune_stands(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 6; y <= 8; y++) b.set(x, y, z, Blocks.SAND);
        heap(b, Op.DUNE, b.abs(18, 8, 18), 15, 14, true);
        var empty = hollows(b);
        b.check(empty.size() > 200, "empty: " + empty.size());
        sealed(b, empty, "a dune");
        var drawn = b.drawing();
        giveJust(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.drawing().isEmpty(), "it is done: " + b.leftovers());
            for (long k : drawn.keySet()) for (var d : Direction.values()) b.level.neighborChanged(BlockPos.of(k).relative(d), Blocks.SAND, BlockPos.of(k));
            t.runAfterDelay(40, () -> {
                sealed(b, empty, "a dune");
                b.same(b.level.getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, new net.minecraft.world.phys.AABB(b.abs(0, 0, 0), b.abs(Bench.SIZE, Bench.HIGH, Bench.SIZE))).size(), 0, "falling");
                drawn.forEach((k, s) -> {
                    if (s != BlockMap.HOLLOW) b.check(!b.level.getBlockState(BlockPos.of(k)).isAir(), "nothing went from " + spot(b, k));
                });
                b.done();
            });
        });
    }

    /** The ground pulled up, a whole step of it, a wall pulled out, and powder that would fall. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void sprouts(GameTestHelper t) {
        var b = ready(t);
        rough(b);
        sprout(b, b.abs(20, b.top(20, 20), 20), Direction.UP, 12, 8, false);
        var up = hollows(b);
        b.check(up.size() > 800, "empty: " + up.size());
        sealed(b, up, "pulled up");
        clear(b);
        b.flat(8);
        for (int x = 12; x < 28; x++) for (int z = 12; z < 24; z++) b.column(x, z, 11);
        sprout(b, b.abs(20, 11, 18), Direction.UP, 9, 0, true);
        var step = hollows(b);
        b.same(b.drawing().size(), 16 * 12 * 9, "the whole step");
        b.same(step.size(), 12 * 8 * 7, "all but two at each side and over it"); // and it stands on the step
        sealed(b, step, "a whole step");
        clear(b);
        for (var s : List.of(Blocks.BRICKS, Blocks.YELLOW_CONCRETE_POWDER)) {
            b.flat(4);
            for (int x = 10; x < 30; x++) for (int y = 5; y < 18; y++) b.set(x, y, 30, s);
            sprout(b, b.abs(20, 12, 30), Direction.NORTH, 14, 5, false);
            var out = hollows(b);
            b.same(b.drawing().size(), 11 * 11 * 14, "pulled out");
            b.same(out.size(), 7 * 7 * 11, "two in front, and one more behind the wall it came from"); // that is one block thick
            sealed(b, out, "pulled out of a wall of " + s);
            clear(b);
        }
        b.done();
    }

    /** A valley filled dab after dab: no walls are left inside where one dab ended and the next began. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void a_valley_filled_in_one_gesture(GameTestHelper t) {
        var b = ready(t);
        b.land((x, z) -> 20 - Math.max(0, 15 - Math.abs(x - 20)) * 1.2 + Bench.bump(x, z, 20, 20, 20, 3));
        for (int way : new int[]{Op.LEVEL, Op.FILL}) {
            clear(b);
            int g = ++gesture;
            for (int z = 8; z <= 32; z += 2) for (int x : new int[]{16, 24}) plain(b, way, b.abs(x, 19, z), 7, g);
            var empty = hollows(b);
            sealed(b, empty, "way " + way);
            Runo.LOG.info("[hollow] a valley, way {}: {} places, {} of them empty", way, b.drawing().size(), empty.size());
            for (var e : b.drawing().entrySet()) {
                if (e.getValue().isAir() || Terrain.isGround(b.level.getBlockState(BlockPos.of(e.getKey())))) continue;
                boolean near = false;
                for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++) if (Math.abs(x) + Math.abs(y) + Math.abs(z) <= Husk.THICK) {
                    long n = BlockPos.offset(e.getKey(), x, y, z);
                    near |= !empty.contains(n) && !later(b, n).isSolidRender(b.level, BlockPos.of(n));
                }
                b.check(near, "way " + way + ": a wall that nobody needs at " + spot(b, e.getKey()));
            }
            b.act(Action.UNDO);
            b.check(b.drawing().isEmpty(), "one gesture, one step back");
        }
        b.done();
    }

    /** What is drawn over it later: a well, another hill, one that is full, and the other button. The inside is never open, and every step goes back as it came. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void drawn_over(GameTestHelper t) {
        var b = ready(t);
        rough(b);
        var steps = new ArrayList<Map<Long, BlockState>>();
        heap(b, Op.PEAK, b.abs(16, b.top(16, 20), 20), 13, 15, true);
        steps.add(b.drawing());
        sealed(b, hollows(b), "alone");
        int top = 27;
        while (later(b, b.abs(18, top, 20).asLong()).isAir()) top--;
        b.op(Page.WELL, b.abs(18, top, 20), b.abs(18, top, 20), Direction.UP, 9, 1);
        steps.add(b.drawing());
        b.check(later(b, b.abs(18, top - 8, 20).asLong()).isAir() && !hollows(b).contains(b.abs(18, top - 8, 20).asLong()), "it is dug");
        sealed(b, hollows(b), "with a well in it");
        heap(b, Op.RANGE, b.abs(24, b.top(24, 20), 20), 12, 12, true);
        steps.add(b.drawing());
        sealed(b, hollows(b), "with another hill over it");
        heap(b, Op.MESA, b.abs(20, b.top(20, 30), 30), 8, 9, false);
        steps.add(b.drawing());
        sealed(b, hollows(b), "with a full one beside it");
        b.rub(Page.MOUNTAIN, b.abs(18, 14, 18), Direction.UP, 4);
        steps.add(b.drawing());
        sealed(b, hollows(b), "with a part of it taken back");
        b.rub(Page.PEBBLE, b.abs(26, 13, 20), Direction.UP, 3);
        sealed(b, hollows(b), "with a ball of it taken back");
        for (int i = steps.size() - 1; i >= 0; i--) {
            b.act(Action.UNDO);
            b.same(b.drawing(), steps.get(i), "step " + i + " as it was");
        }
        b.act(Action.UNDO);
        b.check(b.drawing().isEmpty(), "and nothing in the end");
        b.done();
    }

    /** While it waits in the queue, or half of it stands, what is drawn over it knows it is empty: no hole is left when both are done. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void drawn_over_the_queue(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        b.op(Page.WELL, b.abs(36, 8, 36), b.abs(36, 8, 36), Direction.UP, 2, 1); // it keeps the queue busy for a moment
        b.act(Action.EXECUTE);
        heap(b, Op.MESA, b.abs(16, 8, 16), 11, 12, true);
        giveJust(b);
        for (int i = 0; i < 6; i++) b.give(Items.DIRT, 64);
        b.act(Action.EXECUTE);
        var under = hollows(b);
        b.check(under.size() > 300, "empty: " + under.size());
        int top = 27;
        while (later(b, b.abs(16, top, 16).asLong()).isAir()) top--;
        int high = top;
        b.op(Page.WELL, b.abs(16, top, 16), b.abs(16, top, 16), Direction.UP, 7, 1);
        sealed(b, hollows(b), "drawn over what waits");
        b.check(!hollows(b).contains(b.abs(16, top - 5, 16).asLong()), "the well is open though nothing was there");
        // The other button on what closes it: it is needed for as long as the well is there.
        b.rub(Page.MOUNTAIN, b.abs(19, 12, 16), Direction.UP, 1);
        sealed(b, hollows(b), "with the wall of the well taken back");
        b.act(Action.UNDO);
        var after = hollows(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.drawing().isEmpty() && b.queue().isEmpty(), "both are done: " + b.leftovers());
            for (int y = high; y > high - 7; y--) b.check(b.at(16, y, 16).isAir(), "the well is dug at " + y);
            b.check(!b.at(16, high - 7, 16).isAir(), "and has a floor");
            sealed(b, after, "built one over the other");
            b.done();
        });
    }

    /** Given up half way: what is left is a drawing that still knows what is empty, and goes on to the end. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void stopped_and_gone_on(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        heap(b, Op.PEAK, b.abs(20, 8, 20), 12, 12, true);
        var empty = hollows(b);
        giveJust(b);
        b.act(Action.EXECUTE);
        int all = b.queue().get(0).total;
        t.startSequence().thenWaitUntil(() -> b.check(b.queue().get(0).placed > 60, "not begun")).thenExecute(() -> {
            // It is kept on disk like that, and comes back the same.
            var job = b.queue().get(0);
            var copy = Job.load(b.level.holderLookup(Registries.BLOCK), job.save());
            b.same(copy.todo.map.cells, job.todo.map.cells, "read back");
            b.same(copy.remaining(), job.remaining(), "what is left is what there is to do");
            b.check(copy.remaining() < all, "less than at first");
            b.act(Action.STOP);
            b.same(hollows(b), empty, "it is still known");
            b.check(b.halt() != null && b.halt().done() > 0 && b.halt().done() < 100, "how far it came: " + (b.halt() == null ? "nothing" : b.halt().done() + "%"));
            sealed(b, empty, "half of it");
            b.act(Action.EXECUTE);
            b.same(b.queue().get(0).total, all, "the same work");
        }).thenExecute(() -> b.whenDone(() -> {
            b.check(b.drawing().isEmpty(), "done: " + b.leftovers());
            sealed(b, empty, "gone on with");
            b.done();
        }));
    }

    /** A block of its skin is left out: the inside is still empty, and is neither counted nor asked for. With nothing left of the skin there is no inside either. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_block_of_it_left_out(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        heap(b, Op.PEAK, b.abs(20, 8, 20), 12, 12, true);
        var whole = b.drawing();
        var empty = hollows(b);
        int all = built(b), top = (int) whole.values().stream().filter(s -> s.is(Blocks.GRASS_BLOCK)).count();
        b.check(top > 20 && empty.size() > 100, "a hill with grass on it: " + top + ", empty " + empty.size());

        Grimoire.leave(b.player, null, Blocks.GRASS_BLOCK, false);
        int less = built(b);
        b.check(less <= all - top, "the grass is out: " + less + " of " + all);
        b.same(hollows(b), empty, "and the inside is as it was");
        b.same(blocks(bill(b)), less, "nobody is asked for it");
        b.act(Action.UNDO);
        b.same(b.drawing(), whole, "a step back");
        for (var of : List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.STONE)) if (built(b) > 0) Grimoire.leave(b.player, null, of, false);
        if (built(b) == 0) b.check(b.drawing().isEmpty(), "with all of the skin out, nothing is left of it: " + b.drawing().size());
        while (b.drawing().size() != whole.size()) {
            int was = b.drawing().size();
            b.act(Action.UNDO);
            b.check(b.drawing().size() != was, "it cannot be taken back: " + was + " of " + whole.size());
        }

        giveJust(b);
        b.act(Action.EXECUTE);
        var job = b.queue().get(0);
        b.same(job.all(), all, "a work counts what it puts");
        Grimoire.leave(b.player, job.id, Blocks.GRASS_BLOCK, false);
        b.same(job.remaining(), less, "in the queue too");
        b.same(job.all(), less, "and so does how much there is of it");
        b.whenDone(() -> {
            b.check(b.drawing().isEmpty(), "done: " + b.leftovers());
            for (var e : whole.entrySet()) {
                var is = b.level.getBlockState(BlockPos.of(e.getKey()));
                b.check(e.getValue() == BlockMap.HOLLOW || e.getValue().is(Blocks.GRASS_BLOCK) ? is.isAir() || !is.is(Blocks.GRASS_BLOCK) : !is.isAir(), "at " + spot(b, e.getKey()) + ": " + is + " for " + e.getValue());
            }
            for (long k : empty) b.check(b.level.getBlockState(BlockPos.of(k)).isAir(), "the inside is empty at " + spot(b, k));
            b.done();
        });
    }

    /** With a mirror up both sides are one land: where the two hills meet there is no wall between them. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void on_both_sides_of_a_mirror(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        b.page(Page.PLUMB);
        Grimoire.point(b.player, runo.net.ToServer.Use.MIRROR, b.abs(19, 10, 19), Direction.UP, 1 | 4 | 8); // between two blocks
        heap(b, Op.MESA, b.abs(12, 8, 20), 11, 14, true);
        var empty = hollows(b);
        sealed(b, empty, "mirrored");
        b.check(empty.contains(b.abs(19, 9, 20).asLong()) && empty.contains(b.abs(20, 9, 20).asLong()), "it is empty through and through");
        for (var f : b.data.flip.images()) for (long k : empty) b.check(empty.contains(f.at(BlockPos.of(k)).asLong()), "the same on the other side of " + spot(b, k));
        b.done();
    }

    /** A tree in the way goes whole before anything is put: its leaves do not leave holes in the hill. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void over_a_tree(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        b.tree(20, 8, 20);
        for (boolean hollow : new boolean[]{false, true}) {
            heap(b, Op.MESA, b.abs(24, 8, 24), 13, 12, hollow);
            for (int x = 18; x <= 22; x++) for (int z = 18; z <= 22; z++) {
                int top = 27;
                while (later(b, b.abs(x, top, z).asLong()).isAir()) top--;
                var empty = hollows(b);
                for (int y = top; y > 8; y--) b.check(empty.contains(b.abs(x, y, z).asLong()) || later(b, b.abs(x, y, z).asLong()).is(Terrain.NATURAL), (hollow ? "hollow" : "full") + ": earth at " + x + ", " + y + ", " + z + ", and not " + later(b, b.abs(x, y, z).asLong()));
            }
            sealed(b, hollows(b), "over a tree");
            clear(b);
        }
        b.done();
    }

    /** Other blocks in the place of the skin: what falls does not go where nothing holds it. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void made_of_other_blocks(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        heap(b, Op.MESA, b.abs(20, 8, 20), 13, 12, true);
        var empty = hollows(b);
        Grimoire.swap(b.player, null, true, Blocks.DIRT, Blocks.GRAVEL.defaultBlockState());
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.SAND.defaultBlockState());
        Grimoire.swap(b.player, null, false, Blocks.DIRT, Blocks.SAND.defaultBlockState());
        b.same(hollows(b), empty, "what is empty stays empty");
        b.check(b.drawing().containsValue(Blocks.SAND.defaultBlockState()), "there is sand on it");
        sealed(b, empty, "in sand");
        b.done();
    }

    /** The cover counts the blocks that are put. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void what_fits_the_book(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.flat(8);
        int most = runo.Config.BLOCKS[0].get();
        int high = 44;
        heap(b, Op.MESA, b.abs(20, 8, 20), 15, high, false);
        int full = b.drawing().size();
        clear(b);
        heap(b, Op.MESA, b.abs(20, 8, 20), 15, high, true);
        Runo.LOG.info("[hollow] a mesa of {} blocks in height, for a cover of {}: {} full, {} hollow and {} built", high, most, full, b.drawing().size(), built(b));
        b.check(full == 0, "full, it is too much for the first cover: " + full);
        b.check(b.drawing().size() > most && built(b) <= most, "hollow, it fits: " + built(b) + " of " + b.drawing().size());
        b.done();
    }

    /** Drawings of before, which know nothing of it, are read as they were; and one that has it comes back the same. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void kept_on_disk(GameTestHelper t) {
        var b = ready(t);
        b.flat(8);
        for (boolean hollow : new boolean[]{false, true}) {
            heap(b, Op.PEAK, b.abs(20, 8, 20), 10, 10, hollow);
            var d = b.data.drafts[0];
            var back = Draft.load(b.level.holderLookup(Registries.BLOCK), d.save());
            b.same(back.map.cells, d.map.cells, "the blocks");
            b.same(back.map.loose, d.map.loose, "what can be anything");
            b.same(back.map.isHollowed(), hollow, "whether it is hollow");
            b.same(back.mountain, d.mountain, "what it pays of the debt");
            clear(b);
        }
        b.done();
    }

    /** How much there is to it, for the ones who ask. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void how_much_it_saves(GameTestHelper t) {
        var b = ready(t);
        b.flat(4);
        int[][] all = {{6, 6}, {10, 10}, {16, 20}, {24, 30}, {32, 40}, {48, 60}};
        for (var a : all) {
            var full = new Op(Op.Type.MOUNTAIN, b.abs(20, 4, 20), b.abs(31, 4, 31), Direction.UP, a[1], a[0], Op.PEAK, false, null, List.of(), false);
            var skin = new Op(Op.Type.MOUNTAIN, b.abs(20, 4, 20), b.abs(31, 4, 31), Direction.UP, a[1], a[0], Op.PEAK, true, null, List.of(), false);
            var view = new runo.core.View(b.level, null);
            long t0 = System.nanoTime();
            var f = Flip.draw(full, view, null, 512);
            long t1 = System.nanoTime();
            var h = Flip.draw(skin, view, null, 512);
            long t2 = System.nanoTime();
            Runo.LOG.info("[hollow] peak of radius {} and height {}: {} full, {} hollow, saves {} ({}%); {} ms and {} ms", a[0], a[1], f.size(), h.built(), h.hollows(), 100 * h.hollows() / f.size(), (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000);
            b.same(h.size(), f.size(), "the same places");
        }
        b.done();
    }
}
