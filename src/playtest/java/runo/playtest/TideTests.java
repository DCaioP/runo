package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Runo;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Lake;
import runo.core.Op;
import runo.core.Tide;
import runo.core.View;
import runo.net.ToServer.Action;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lakes that go up and down: which water it is, where it ends, and that nothing runs when it is done. */
@GameTestHolder("runo_tide")
@PrefixGameTestTemplate(false)
public final class TideTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    private static Op op(Bench b, BlockPos at, int by, int mode, int radius, BlockPos... lines) {
        return new Op(Op.Type.TIDE, at, at.east(b.side() - 1), Direction.UP, Math.abs(by), radius, mode, by < 0, b.data.selection, List.of(), false, List.of(lines));
    }

    private static void pull(Bench b, BlockPos at, int by, int mode, int radius, BlockPos... lines) {
        b.page(Page.TIDE);
        Grimoire.stroke(b.player, op(b, at, by, mode, radius, lines), 0);
    }

    private static View land(Bench b) {
        var d = java.util.Arrays.stream(b.data.drafts).filter(java.util.Objects::nonNull).findFirst().orElse(null);
        return new View(b.level, d == null ? null : d.map);
    }

    private static Tide see(Bench b, BlockPos at, int by, int mode, int radius, BlockPos... lines) {
        return op(b, at, by, mode, radius, lines).tide(land(b));
    }

    /** Water where the land is lower than that. */
    private static void water(Bench b, int level) {
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 0; y <= level; y++) if (b.at(x, y, z).isAir()) b.set(x, y, z, Blocks.WATER);
    }

    private static int wet(Bench b) {
        int n = 0;
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 0; y < Bench.HIGH; y++) if (Lake.isWet(b.at(x, y, z))) n++;
        return n;
    }

    private static void still(Bench b, String when) {
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 0; y < Bench.HIGH; y++) {
            var f = b.at(x, y, z).getFluidState();
            b.check(f.isEmpty() || f.isSource(), when + ", water runs at " + x + ", " + y + ", " + z);
        }
    }

    /** Water higher than it should be, layer by layer: how much of it stands, how much runs, and one place of it. */
    private static String where(Bench b, int from) {
        var out = new StringBuilder();
        for (int y = from; y < Bench.HIGH; y++) {
            int stands = 0, runs = 0;
            String one = "";
            for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) {
                var f = b.at(x, y, z).getFluidState();
                if (f.isEmpty()) continue;
                if (f.isSource()) stands++;
                else runs++;
                if (one.isEmpty()) one = x + " " + z;
            }
            if (stands + runs > 0) out.append(y).append(": ").append(stands).append(" + ").append(runs).append(" at ").append(one).append("; ");
        }
        return out.toString();
    }

    private static String told(Bench b, long k) {
        return BlockPos.of(k).subtract(b.abs(0, 0, 0)).toShortString();
    }

    /** Where water that was drawn, or left behind, would run to; and it did not run there before. */
    private static String leak(Bench b, View before, BlockMap out) {
        var after = new View(b.level, out);
        for (long k : out.cells.keySet())
            for (int i = -1; i < 6; i++) {
                var p = BlockPos.of(i < 0 ? k : BlockPos.offset(k, Direction.values()[i]));
                if (!Lake.isWet(after.get(p))) continue;
                for (var d : Direction.values()) {
                    var q = p.relative(d);
                    if (d == Direction.UP || Lake.isWet(after.get(q)) || !opens(after, q)) continue;
                    if (Lake.isWet(before.get(p)) && !Lake.isWet(before.get(q)) && opens(before, q)) continue;
                    return told(b, p.asLong()) + " runs " + d;
                }
            }
        return null;
    }

    private static boolean opens(View v, BlockPos p) {
        var s = v.get(p);
        return s.isAir() || !s.blocksMotion() && s.getFluidState().isEmpty() && !s.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    /** Pointed at, a lake does nothing; pulled, all of its face goes along; and undone, it is as it was. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_lake_goes_up_and_down(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> Math.min(20, 5 + (int) (Math.hypot(x - 20, (z - 20) * 1.4) * 0.8 + 0.7 * Math.sin(x * 0.9))));
        water(b, 11);
        b.give(Items.WATER_BUCKET, 1);
        var before = b.snapshot();
        int had = wet(b), matter = b.matter();
        var at = b.abs(20, 11, 20);
        pull(b, at, 0, 0, 8);
        b.same(b.draftSize(), 0, "a click on the water itself changes nothing");
        var up = see(b, at, 3, 0, 8);
        b.check(up.lake != null && !up.lake.goesOn() && up.base == at.getY() && up.level == at.getY() + 3 && up.dam.isEmpty() && up.gate == null, "it comes up by three: " + (up.level - up.base) + ", " + up.dam.size());
        pull(b, at, 3, 0, 8);
        int more = b.draftSize();
        b.same(more, up.places.size(), "as much as was seen");
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(wet(b), had + more, "water");
            still(b, "raised");
            var high = b.abs(20, 14, 20);
            pull(b, high, -5, 0, 8);
            int less = b.draftSize();
            b.same(runo.core.Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player).gone(), less, "water that goes away, in the bill");
            b.act(Action.EXECUTE);
            var job = b.queue().get(0);
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "left: " + b.leftovers());
                b.same(job.gone(), less, "and as much is said to have gone");
                b.same(wet(b), had + more - less, "water");
                b.check(Lake.isWet(b.at(20, 9, 20)) && b.at(20, 10, 20).isAir(), "five lower");
                still(b, "lowered");
                b.act(Action.UNDO);
                b.whenDone(() -> {
                    b.act(Action.UNDO);
                    b.whenDone(() -> {
                        b.same(b.snapshot(), before, "the lake as it was");
                        b.same(b.matter(), matter, "earth");
                        b.done();
                    });
                });
            });
        });
    }

    /** What is drawn already is drawn anew to another height: it makes no difference how one got there. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_drawn_lake_is_pulled_again(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.land((x, z) -> x > 19 ? 6 : Math.min(18, 6 + (int) (Math.hypot(x - 9, z - 20) * 0.9)));
        for (int x = 15; x < 21; x++) for (int z = 19; z < 22; z++) b.column(x, z, 7);
        water(b, 11);
        var at = b.abs(9, 11, 20);
        pull(b, at, 2, 0, 8);
        var two = b.drawing();
        b.check(two.size() > 60, "it is drawn: " + two.size());
        pull(b, b.abs(9, 13, 20), 2, 0, 8);
        var four = b.drawing();
        pull(b, b.abs(9, 15, 20), -2, 0, 8);
        b.same(b.drawing(), two, "up and down again, with its fence");
        b.check(four.size() > two.size(), "it was higher: " + four.size());
        pull(b, b.abs(9, 13, 20), -5, 0, 8);
        var low = b.drawing();
        pull(b, b.abs(9, 8, 20), 3, 0, 8);
        b.same(b.drawing().size(), 0, "where it was before anything was drawn");
        pull(b, at, -3, 0, 8);
        b.same(b.drawing(), low, "and down at once");
        // The other button takes it back, and the fence with it.
        b.rub(Page.TIDE, b.abs(9, 8, 20), Direction.UP, 1);
        b.same(b.drawing().size(), 0, "nothing of it is left");
        pull(b, at, 2, 0, 8);
        b.rub(Page.TIDE, b.abs(9, 13, 20), Direction.UP, 1);
        b.same(b.drawing().size(), 0, "nor of a fence that stood in the air");
        b.done();
    }

    /** A bay that goes on into the sea by a narrow way is closed there, and only the bay goes. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_bay_is_closed_at_the_narrows(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.goodTools();
        b.land((x, z) -> x == 0 || z == 0 || x == 39 || z == 39 ? 14 : x > 22 ? 6 : Math.hypot(x - 10, z - 20) < 8 ? 6 : x > 10 && Math.abs(z - 20) < 2 ? 8 : 14);
        water(b, 11);
        b.give(Items.DIRT, 64);
        var before = b.snapshot();
        int had = wet(b), matter = b.matter();
        var at = b.abs(8, 11, 20);
        var idle = see(b, at, 0, 0, 8);
        b.check(idle.lake != null && idle.lake.end == Lake.End.STRAIT && idle.lake.fence.size() == 3, "three blocks across: " + (idle.lake == null ? null : idle.lake.end + " " + idle.lake.fence.size()));
        b.check(!idle.lake.has(b.abs(30, 0, 0).getX(), b.abs(0, 0, 20).getZ()), "and not the sea");
        var sea = see(b, b.abs(31, 11, 20), 0, 0, 5);
        b.check(sea.lake != null && sea.lake.end == Lake.End.ROUND, "from the sea it is no bay: " + (sea.lake == null ? null : sea.lake.end));
        pull(b, at, -3, 0, 8);
        int less = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(wet(b), had - less, "water");
            still(b, "with a fence");
            b.check(Lake.isWet(b.at(30, 11, 20)) && b.at(8, 11, 20).isAir() && Lake.isWet(b.at(8, 8, 20)), "the bay is lower, and the sea is not");
            b.same(b.matter(), matter, "earth");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), before, "the bay as it was");
                b.done();
            });
        });
    }

    /** In the middle of the sea it is a round piece, as wide as was chosen, whether it goes up or down; and with a line, all on one side of that. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void open_water_is_closed_all_around(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.goodTools();
        b.land((x, z) -> x == 0 || x == 39 || z < 5 || z > 34 ? 16 : 6);
        water(b, 11);
        b.give(Items.DIRT, 640);
        b.give(Items.WATER_BUCKET, 1);
        int had = wet(b);
        var at = b.abs(20, 11, 20);
        for (int r : new int[]{2, 5, 9}) {
            var l = see(b, at, 0, 0, r).lake;
            b.check(l != null && l.end == Lake.End.ROUND && l.x1 - l.x0 == 2 * r && l.z1 - l.z0 == 2 * r, "radius " + r + ": " + (l == null ? null : l.end + " " + (l.x1 - l.x0)));
        }
        var line = see(b, b.abs(10, 11, 20), -2, 0, 5, b.abs(17, 11, 9), b.abs(17, 11, 30)).lake; // it goes on by itself to the shore
        b.check(line != null && line.end == Lake.End.LINE && line.x1 == b.abs(17, 0, 0).getX() && line.fence.size() == 30 && line.face.size() == 16 * 30, "to one side of the line: " + (line == null ? null : line.end + " " + line.face.size()));
        var loose = see(b, b.abs(10, 11, 20), -2, 0, 5, b.abs(17, 11, 18), b.abs(17, 11, 22)).lake;
        b.check(loose != null && loose.loose && loose.end == Lake.End.ROUND, "a line that ends in the water closes nothing");
        var wide = see(b, b.abs(25, 11, 20), -2, 0, 5, b.abs(5, 11, 9), b.abs(5, 11, 30)).lake;
        b.check(wide != null && wide.loose && wide.end == Lake.End.ROUND, "nor does one with more behind it than a drawing holds");
        pull(b, at, 3, 0, 6);
        b.check(b.draftSize() > 300, "it rises between its walls: " + b.draftSize());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            still(b, "raised in the sea");
            b.check(Lake.isWet(b.at(20, 14, 20)) && b.at(20, 15, 20).isAir() && b.at(8, 12, 20).isAir(), "three higher, and only there");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(wet(b), had, "the sea as it was, " + where(b, 12));
                still(b, "undone");
                pull(b, at, -4, 0, 6);
                b.act(Action.EXECUTE);
                b.whenDone(() -> {
                    b.same(b.draftSize(), 0, "left: " + b.leftovers());
                    still(b, "lowered in the sea");
                    b.check(b.at(20, 8, 20).isAir() && Lake.isWet(b.at(20, 7, 20)) && Lake.isWet(b.at(8, 11, 20)), "four lower, and only there");
                    b.done();
                });
            });
        });
    }

    /** A slow book: what it puts runs into the places that are still to come, and washes the grass away there. All of it has to come back, and none of the water stay. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void taken_back_it_is_as_it_was(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.goodTools();
        b.land((x, z) -> Math.min(18, 5 + (int) (Math.hypot(x - 20, z - 20) * 0.6)));
        water(b, 9);
        for (int x = 1; x < Bench.SIZE - 1; x++) for (int z = 1; z < Bench.SIZE - 1; z++) for (int y = 10; y <= 13; y++) {
            if (!b.at(x, y, z).isAir() || b.at(x, y - 1, z).isAir() || Lake.isWet(b.at(x, y - 1, z)) || (x + z) % 3 != 0) continue;
            b.set(x, y - 1, z, Blocks.GRASS_BLOCK);
            b.set(x, y, z, x % 2 == 0 ? Blocks.GRASS : Blocks.POPPY);
        }
        b.give(Items.WATER_BUCKET, 1);
        b.give(Items.POPPY, 128); // those that are washed away lie about, and going back takes them from the bag
        var had = all(b);
        pull(b, b.abs(20, 9, 20), 3, 0, 5);
        b.check(b.draftSize() > 500, "it goes up: " + b.draftSize());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            still(b, "raised");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                same(b, had);
                b.done();
            });
        });
    }

    /** The water stops halfway up what grows there, and so does the fence: both halves of it have to come back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void half_a_plant_comes_back_whole(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x == 0 || x == 39 || z < 2 || z > 37 ? 16 : 6);
        water(b, 11);
        int low = 11;
        while (Lake.isWet(b.at(20, low - 1, 20))) low--;
        for (int x = 2; x < 38; x++) for (int z = 3; z < 37; z++) {
            if ((x + z) % 2 != 0) continue;
            for (var half : DoubleBlockHalf.values())
                b.level.setBlock(b.abs(x, low + (half == DoubleBlockHalf.UPPER ? 1 : 0), z), Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half), 2 | 16);
        }
        b.give(Items.COBBLESTONE, 640);
        b.give(Items.WATER_BUCKET, 1);
        var had = all(b);
        pull(b, b.abs(20, 11, 20), low - 11, 0, 6);
        b.check(b.draftSize() > 300, "it goes down: " + b.draftSize());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            still(b, "lowered");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                same(b, had);
                b.done();
            });
        });
    }

    private static void same(Bench b, List<BlockState> had) {
        var now = all(b);
        for (int i = 0; i < had.size(); i++) b.check(had.get(i) == now.get(i), "at " + i % Bench.SIZE + ", " + i / (Bench.SIZE * Bench.SIZE) + ", " + i / Bench.SIZE % Bench.SIZE + ": " + now.get(i) + ", and it was " + had.get(i));
    }

    private static List<BlockState> all(Bench b) {
        var all = new ArrayList<BlockState>();
        for (int y = 0; y < Bench.HIGH; y++) for (int z = 0; z < Bench.SIZE; z++) for (int x = 0; x < Bench.SIZE; x++) all.add(b.at(x, y, z));
        return all;
    }

    /** Over the rim only with a wall, that is asked for: the shortest there is. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_wall_only_when_it_is_asked_for(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> z >= 18 && z <= 22 && x > 20 ? 10 : Math.min(18, 5 + (int) (Math.hypot(x - 18, z - 20) * 0.9)));
        water(b, 8);
        b.give(Items.COBBLESTONE, 128);
        b.give(Items.WATER_BUCKET, 1);
        b.select(1, 1, 1, 38, 26, 38);
        int had = wet(b), matter = b.matter();
        var at = b.abs(18, 8, 20);
        var brim = see(b, at, 6, Tide.BRIM, 8);
        b.check(brim.level == b.abs(0, 10, 0).getY() && brim.gate != null && brim.dam.isEmpty(), "to the brim: " + (brim.level - at.getY()) + ", " + brim.dam.size());
        var wall = see(b, at, 6, Tide.WALL, 8);
        b.check(wall.level == at.getY() + 6 && wall.gate == null && !wall.far, "six higher: " + (wall.level - at.getY()) + (wall.far ? ", too far" : ""));
        b.check(wall.dam.size() <= 5 * 4 && !wall.dam.isEmpty(), "with no more than the gap: " + wall.dam.size());
        pull(b, at, 6, Tide.WALL, 8);
        int more = b.draftSize() - wall.dam.size();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(wet(b), had + more, "water");
            still(b, "behind the wall");
            b.same(b.matter(), matter, "earth");
            b.done();
        });
    }

    /** A fence and the like are full of water when it stands on every side of them; and stay dry where it would run out through them. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_stands_in_the_water_is_wet(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(12);
        for (int x = 12; x < 28; x++) for (int z = 12; z < 28; z++) b.column(x, z, 6);
        b.set(20, 7, 20, Blocks.OAK_FENCE);
        b.set(20, 8, 20, Blocks.OAK_FENCE);
        b.set(15, 7, 15, Blocks.COBBLESTONE_WALL);
        b.set(28, 12, 20, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM)); // in the rim, with the open behind it
        b.set(29, 12, 20, Blocks.AIR);
        b.set(12, 7, 20, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        b.give(Items.WATER_BUCKET, 1);
        b.select(1, 1, 1, 38, 24, 38);
        var before = b.snapshot();
        pull(b, b.abs(10, 12, 20), 0, 0, 8);
        b.check(b.draftSize() > 1200, "it fills: " + b.draftSize());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            still(b, "full");
            for (int[] p : new int[][]{{20, 7, 20}, {20, 8, 20}, {15, 7, 15}, {12, 7, 20}}) b.check(!b.at(p[0], p[1], p[2]).getFluidState().isEmpty() && !b.at(p[0], p[1], p[2]).is(Blocks.WATER), "wet, and still there: " + b.at(p[0], p[1], p[2]));
            b.check(b.at(28, 12, 20).getFluidState().isEmpty() && b.at(28, 12, 20).is(Blocks.STONE_SLAB), "the one in the rim is dry: " + b.at(28, 12, 20));
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), before, "as it was");
                b.done();
            });
        });
    }

    /** Whatever the land is like, and whatever is asked of it: nothing runs, nothing is dug, and what is seen is what is drawn. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void nothing_ever_runs(GameTestHelper t) {
        var b = new Bench(t, 0);
        var r = new Random(7);
        int[] ends = new int[Lake.End.values().length];
        int asked = 0, drew = 0, walled = 0;
        for (int n = 0; n < 14; n++) {
            double p = r.nextDouble() * 6, q = r.nextDouble() * 6, k = 0.15 + r.nextDouble() * 0.25, h = 2 + r.nextDouble() * 5, low = 8 + r.nextInt(6);
            boolean open = n % 3 == 0;
            b.land((x, z) -> x == 0 || z == 0 || x == 39 || z == 39 ? 24 : Math.max(2, Math.min(22, low + h * Math.sin(x * k + p) * Math.cos(z * k * 1.2 + q) + 1.5 * Math.sin(x * 0.9 + z * 0.7) - (open && x > 20 ? 6 : 0))));
            int level = 9 + r.nextInt(5);
            water(b, level);
            for (int i = 0; i < 12; i++) { // things that stand about
                int x = 2 + r.nextInt(36), z = 2 + r.nextInt(36), y = b.top(x, z);
                if (y < 24 && !Lake.isWet(b.at(x, y, z))) b.set(x, y + 1, z, i % 3 == 0 ? Blocks.OAK_FENCE : i % 3 == 1 ? Blocks.STONE_SLAB : Blocks.POPPY);
            }
            var land = new View(b.level, null);
            for (int i = 0; i < 40; i++) {
                int x = 1 + r.nextInt(38), z = 1 + r.nextInt(38), y = b.top(x, z), by = r.nextInt(12) - 5, mode = r.nextInt(2);
                var lines = i % 4 == 0 ? new BlockPos[]{b.abs(1 + r.nextInt(38), level, 1 + r.nextInt(38)), b.abs(1 + r.nextInt(38), level, 1 + r.nextInt(38))} : new BlockPos[0];
                var op = op(b, b.abs(x, y, z), by, mode, 2 + r.nextInt(9), lines);
                var tide = op.tide(land);
                var out = op.apply(land);
                var what = n + "/" + i + " at " + x + ", " + y + ", " + z + " by " + by + (mode == Tide.WALL ? " with a wall" : "") + ", " + (tide.lake == null ? "dry" : tide.lake.end) + ", to " + (tide.level - b.abs(0, 0, 0).getY());
                var leak = leak(b, land, out);
                b.check(leak == null, what + ": " + leak);
                var box = out.bounds();
                b.check(box == null || box.getXSpan() <= b.side() + 2 && box.getZSpan() <= b.side() + 2, what + ": as wide as " + (box == null ? "" : box.getXSpan() + ", " + box.getZSpan()));
                for (var e : out.cells.long2ObjectEntrySet()) {
                    var was = land.get(BlockPos.of(e.getLongKey()));
                    b.check(!was.blocksMotion() || was.hasProperty(BlockStateProperties.WATERLOGGED), what + ": digs " + was);
                }
                asked++;
                if (!out.isEmpty()) drew++;
                if (mode == Tide.WALL && !tide.falls && !tide.dam.isEmpty()) walled++;
                if (tide.lake != null) ends[tide.lake.end.ordinal()]++;
            }
        }
        Runo.LOG.info("[tide] {} asked, {} drawn, {} with a wall, ends {}", asked, drew, walled, java.util.Arrays.toString(ends));
        b.check(drew > asked / 3 && walled > 10 && ends[Lake.End.ROUND.ordinal()] > 10 && ends[Lake.End.LINE.ordinal()] > 3, "enough of each kind: " + drew + ", " + walled + ", " + java.util.Arrays.toString(ends));
        b.done();
    }
}
