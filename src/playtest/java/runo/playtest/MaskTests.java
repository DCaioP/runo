package runo.playtest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.book.BookData;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Mask;
import runo.core.Op;
import runo.core.Pairs;
import runo.core.Soil;
import runo.core.Terrain;
import runo.core.View;
import runo.net.ToServer.Action;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What the moss leaves alone: the houses when it goes over the land, the land when it goes over a house, and whatever has no pair. */
@GameTestHolder("runo_mask")
@PrefixGameTestTemplate(false)
public final class MaskTests {
    private static final String T = "bench";
    private static final int G = 10;
    private static int gesture = 7000;

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    private static Bench bench(GameTestHelper t, Bench.Height land, Block... mix) {
        var b = new Bench(t);
        b.land(land);
        for (var k : mix) b.data.palette.add(k.defaultBlockState());
        b.page(Page.MOSS);
        return b;
    }

    /** One stroke, of what it began on. */
    private static void paint(Bench b, int where, BlockPos from, BlockPos at, int radius) {
        paint(b, where, from, at, radius, Op.MIXED);
    }

    private static void paint(Bench b, int where, BlockPos from, BlockPos at, int radius, int mode) {
        b.page(Page.MOSS);
        Grimoire.stroke(b.player, op(b, where, from, at, radius, mode), ++gesture);
    }

    private static Op op(Bench b, int where, BlockPos from, BlockPos at, int radius, int mode) {
        var of = new Soil(new View(b.level, null)).of(from);
        return new Op(Op.Type.MOSS, at, at, Direction.UP, 0, radius, mode, false, b.data.selection, List.of(), false).with(new Mask(where, of, Pairs.NONE, null));
    }

    private static BookData load(Bench b, net.minecraft.nbt.CompoundTag t) {
        return BookData.load(b.level.holderLookup(Registries.BLOCK), t, () -> {});
    }

    private static Map<BlockPos, BlockState> drawn(Bench b) {
        var m = new TreeMap<BlockPos, BlockState>();
        b.drawing().forEach((k, s) -> m.put(BlockPos.of(k).subtract(b.abs(0, 0, 0)), s));
        return m;
    }

    // ---- the houses of every village there is

    private static final List<Block> LAND = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.CLAY);

    private static boolean land(BlockState s) {
        return LAND.contains(s.getBlock());
    }

    private static boolean floor(Bench b, BlockPos p) {
        int n = 0;
        for (var d : Direction.Plane.HORIZONTAL) if (Terrain.isGround(b.level.getBlockState(p.relative(d)))) n++;
        return n > 2 && !Terrain.isGround(b.level.getBlockState(p.above())) && b.level.getBlockState(p.below()).is(Terrain.NATURAL);
    }

    /**
     * Each of them is put on level land, as the game does, and all there is around and over it is painted in one go, begun on the land beside it: nothing of the house may change, wherever it is thick or thin and whatever it is
     * made of. And the other way round, begun on a wall, the land stays.
     */
    private static void village(GameTestHelper t, String kind, Block top, Block under) {
        var b = new Bench(t);
        var all = new ArrayList<net.minecraft.resources.ResourceLocation>();
        b.level.getStructureManager().listTemplates().filter(r -> r.getNamespace().equals("minecraft") && r.getPath().startsWith("village/" + kind + "/houses/")).sorted().forEach(all::add);
        check(all.size() > 12, "too few houses: " + all.size());
        var bad = new TreeMap<String, Integer>();
        int kept = 0, ground = 0, missed = 0, foot = 0, feet = 0, laid = 0;
        long plain = 0, masked = 0;
        for (var id : all) {
            var house = b.level.getStructureManager().getOrCreate(id);
            var size = house.getSize();
            if (size.getX() > 28 || size.getZ() > 28 || size.getY() > 17) continue;
            for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 0; y < Bench.HIGH; y++) b.set(x, y, z, y > G ? Blocks.AIR : y == G ? top : y > G - 4 ? under : Blocks.STONE);
            var at = b.abs(6, G, 6);
            house.placeInWorld(b.level, at, at, new StructurePlaceSettings().addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK).addProcessor(JigsawReplacementProcessor.INSTANCE).setIgnoreEntities(true), RandomSource.create(7), 2);
            var v = new View(b.level, null);
            var soil = new Soil(v);
            var area = BoundingBox.fromCorners(b.abs(1, 0, 1), b.abs(38, Bench.HIGH - 1, 38));
            var mix = List.of(Blocks.DIAMOND_BLOCK.defaultBlockState());
            var from = b.abs(2, G, 2);
            var whole = new Op(Op.Type.MOSS, from, from, Direction.UP, 0, 4, Op.MIXED, false, area, mix, false);
            long t0 = System.nanoTime();
            whole.apply(v);
            long t1 = System.nanoTime();
            var got = whole.with(new Mask(Mask.AUTO, soil.of(from), Pairs.NONE, null)).apply(v);
            plain += t1 - t0;
            masked += System.nanoTime() - t1;
            BlockPos wall = null;
            for (var p : BlockPos.betweenClosed(at, at.offset(size).offset(-1, -1, -1))) {
                var s = b.level.getBlockState(p);
                if (!Terrain.isGround(s) || !Op.exposed(v, p.getX(), p.getY(), p.getZ())) continue;
                // A path of worked stone that lies even with the land is walked on, wherever it is; and a heap of snow is only snow.
                boolean painted = got.get(p.asLong()) != null, out = (p.getY() > at.getY() && !floor(b, p) || !s.is(Terrain.NATURAL)) && !s.is(Blocks.SNOW_BLOCK);
                var name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1) + " " + BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + " at " + p.subtract(at).toShortString();
                if (land(s)) {
                    if (soil.of(p.getX(), p.getY(), p.getZ()) == Soil.Of.INSIDE) laid++;
                    else if (painted) ground++;
                    else {
                        missed++;
                        bad.merge("left out: " + name, 1, Integer::sum);
                    }
                } else if (out) {
                    if (!painted) kept++;
                    else bad.merge("PAINTED: " + name, 1, Integer::sum);
                    if (wall == null && p.getY() > at.getY() && soil.of(p.getX(), p.getY(), p.getZ()) == Soil.Of.BUILT) wall = p.immutable();
                } else if (!s.is(Blocks.SNOW_BLOCK) && !id.getPath().contains("meeting_point")) { // the square is there to be walked on
                    feet++;
                    if (!painted) foot++;
                    else bad.merge("a foot: " + name, 1, Integer::sum);
                }
            }
            if (wall == null) continue;
            var other = new Op(Op.Type.MOSS, wall, wall, Direction.UP, 0, 4, Op.MIXED, false, area, mix, false).with(new Mask(Mask.AUTO, soil.of(wall), Pairs.NONE, null)).apply(v);
            for (long k : other.cells.keySet()) {
                var p = BlockPos.of(k);
                var s = b.level.getBlockState(p);
                if (land(s) && soil.of(p) != Soil.Of.INSIDE) bad.merge("FROM THE HOUSE: " + id.getPath() + " " + s.getBlock(), 1, Integer::sum);
            }
        }
        Runo.LOG.info("[mask] {}: {} houses, {} of them kept, {} of {} at their feet; {} of the land painted, {} left out, {} inside", kind, all.size(), kept, foot, feet, ground, missed, laid);
        Runo.LOG.info("[mask] {}: over a house and all around it, {} us, and {} us where it looks at whose each block is", kind, plain / 1000 / all.size(), masked / 1000 / all.size());
        int n = 0;
        for (var e : bad.entrySet()) if (n++ < 60) Runo.LOG.info("[mask] {} {} x{}", kind, e.getKey(), e.getValue());
        check(bad.keySet().stream().noneMatch(k -> k.startsWith("PAINTED") || k.startsWith("FROM")), "a house was painted: " + bad.keySet().stream().filter(k -> k.startsWith("PAINTED") || k.startsWith("FROM")).limit(4).toList());
        // What is paved with rock under the open sky, as around a forge, lies as rock lies anywhere.
        check(foot * 10 >= feet * 8, "the feet of the houses: " + foot + " of " + feet);
        check(missed * 50 <= ground, "too much of the land is left out: " + missed + " of " + (ground + missed));
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 400)
    public static void village_of_the_plains(GameTestHelper t) {
        village(t, "plains", Blocks.GRASS_BLOCK, Blocks.DIRT);
    }

    @GameTest(template = T, timeoutTicks = 400)
    public static void village_of_the_desert(GameTestHelper t) {
        village(t, "desert", Blocks.SAND, Blocks.SANDSTONE);
    }

    @GameTest(template = T, timeoutTicks = 400)
    public static void village_of_the_savanna(GameTestHelper t) {
        village(t, "savanna", Blocks.GRASS_BLOCK, Blocks.DIRT);
    }

    @GameTest(template = T, timeoutTicks = 400)
    public static void village_of_the_taiga(GameTestHelper t) {
        village(t, "taiga", Blocks.GRASS_BLOCK, Blocks.DIRT);
    }

    @GameTest(template = T, timeoutTicks = 400)
    public static void village_of_the_snow(GameTestHelper t) {
        village(t, "snowy", Blocks.GRASS_BLOCK, Blocks.DIRT);
    }

    // ---- the land by itself

    /** Rock is not a wall for being rock, nor for being thin at the top: hills of any stone are painted as they always were. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void hills_are_land(GameTestHelper t) {
        for (var rock : List.of(Blocks.STONE, Blocks.SANDSTONE, Blocks.TERRACOTTA, Blocks.SNOW_BLOCK, Blocks.COBBLESTONE)) {
            var b = bench(t, (x, z) -> 6 + Bench.bump(x, z, 20, 20, 60, 14), Blocks.MOSS_BLOCK);
            for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 5, top = b.top(x, z); y <= top; y++) if (top > 8) b.set(x, y, z, rock);
            var at = b.abs(20, b.top(20, 20) - 5, 20);
            paint(b, Mask.ALL, at, at, 12);
            var all = drawn(b);
            b.act(Action.CLEAR);
            paint(b, Mask.AUTO, b.abs(6, 6, 6), at, 12);
            var some = drawn(b);
            all.keySet().removeAll(some.keySet());
            check(some.size() > 300, "it did not paint: " + some.size());
            check(all.isEmpty(), all.size() + " of a hill of " + rock + " taken for a house: " + all.keySet().stream().limit(5).toList());
            b.leave();
        }
        t.succeed();
    }

    /** What is walked on, what is not, and both of them with a hut in the middle, which none of the two touches. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void ground_and_slopes(GameTestHelper t) {
        var b = bench(t, (x, z) -> x < 12 ? 16 : x < 16 ? 16 - (x - 11) * 2 : 8, Blocks.MOSS_BLOCK);
        Hut.build(b.level, b.abs(22, 9, 14));
        var hut = Hut.blocks();
        var at = b.abs(16, 8, 20);
        paint(b, Mask.GROUND, at, at, 14);
        var flat = drawn(b);
        b.act(Action.CLEAR);
        paint(b, Mask.CLIFF, at, at, 14);
        var steep = drawn(b);
        for (var m : List.of(flat, steep)) for (var p : m.keySet()) check(!hut.containsKey(p.offset(-22, -9, -14)), "of the hut: " + p + " " + b.at(p.getX(), p.getY(), p.getZ()));
        for (var p : flat.keySet()) check(b.at(p.getX(), p.getY() + 1, p.getZ()).isAir() || !b.at(p.getX(), p.getY() + 1, p.getZ()).isCollisionShapeFullBlock(b.level, p), "nobody walks at " + p);
        check(flat.containsKey(new BlockPos(18, 8, 12)) && flat.containsKey(new BlockPos(9, 16, 20)), "the level places are ground");
        check(steep.containsKey(new BlockPos(13, 11, 20)) || steep.containsKey(new BlockPos(12, 13, 20)), "the slope is not: " + steep.keySet().stream().limit(8).toList());
        check(!steep.containsKey(new BlockPos(18, 8, 12)) && !steep.containsKey(new BlockPos(6, 16, 20)), "and what is level is no slope");
        flat.keySet().retainAll(steep.keySet());
        check(flat.isEmpty(), "both at once: " + flat.keySet());
        b.done();
        t.succeed();
    }

    /** Begun on the roof, the house and nothing else; the stroke goes by where it began, and not by what is under it later on. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void where_it_began(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.STONE_BRICKS);
        Hut.build(b.level, b.abs(15, G + 1, 14));
        var hut = Hut.blocks();
        paint(b, Mask.AUTO, b.abs(17, G + 5, 20), b.abs(15, G + 1, 20), 6);
        var got = drawn(b);
        check(got.size() > 20, "nothing of the house: " + got.size());
        // The earth inside of it is its floor.
        for (var e : got.entrySet()) check(hut.keySet().stream().anyMatch(p -> p.offset(15, G + 1, 14).equals(e.getKey()) || p.getX() + 15 == e.getKey().getX() && p.getZ() + 14 == e.getKey().getZ() && p.getY() > 2 && e.getKey().getY() == G), "not of the house: " + e.getKey() + " " + b.at(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ()));
        int turned = 0;
        for (var e : got.entrySet()) { // a stair is a stair again, turned as it was, and half a block is half of one
            var was = b.at(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ());
            check(was.getBlock() instanceof StairBlock == e.getValue().getBlock() instanceof StairBlock && was.getBlock() instanceof SlabBlock == e.getValue().getBlock() instanceof SlabBlock, was + " became " + e.getValue());
            if (!(was.getBlock() instanceof StairBlock)) continue;
            turned++;
            for (var p : was.getProperties()) check(was.getValue(p).equals(e.getValue().getValue(p)), was + " became " + e.getValue());
        }
        check(turned > 4, "no stairs were painted: " + turned);
        b.act(Action.CLEAR);
        paint(b, Mask.AUTO, b.abs(8, G, 20), b.abs(17, G + 5, 20), 6);
        for (var p : drawn(b).keySet()) check(p.getY() <= G, "from the land, and of the house: " + p);
        b.done();
        t.succeed();
    }

    /** Twice over the same place is as once: what was painted does not become something else, also when the paint is of planks and of stairs. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void twice_is_as_once(GameTestHelper t) {
        var b = bench(t, (x, z) -> G + Bench.bump(x, z, 8, 8, 40, 6), Blocks.OAK_PLANKS, Blocks.COBBLESTONE);
        Hut.build(b.level, b.abs(18, G + 1, 16));
        for (var from : List.of(b.abs(14, G, 20), b.abs(20, G + 5, 22))) {
            for (int i = 0; i < 4; i++) paint(b, Mask.AUTO, from, b.abs(14 + i * 2, G, 20), 6);
            var once = drawn(b);
            for (int i = 3; i >= 0; i--) paint(b, Mask.AUTO, from, b.abs(14 + i * 2, G, 20), 6);
            check(once.size() > 60 && once.equals(drawn(b)), "it grew from " + once.size() + " to " + drawn(b).size());
            b.act(Action.CLEAR);
        }
        b.done();
        t.succeed();
    }

    // ---- one block for another

    /** Two pairs, and a block without one: the marked area is painted in one go, stairs stay stairs, and whatever nobody spoke of is as it was. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void pairs_over_all_of_it(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.MOSS_BLOCK, Blocks.PODZOL);
        for (int x = 5; x < 30; x++) for (int z = 18; z < 21; z++) b.set(x, G, z, Blocks.GRAVEL);
        Hut.build(b.level, b.abs(12, G + 1, 24));
        var before = b.snapshot();
        Grimoire.pair(b.player, Blocks.GRASS_BLOCK, Pairs.MIX);
        Grimoire.pair(b.player, Blocks.OAK_STAIRS, Blocks.STONE_BRICK_STAIRS);
        check(b.data.pairs.on() && b.data.pairs.to().size() == 2, "whoever adds a pair means it: " + b.data.pairs);
        b.select(2, 0, 2, 37, Bench.HIGH - 1, 37);
        paint(b, Mask.AUTO, b.abs(20, G, 10), b.abs(20, G, 10), 4);
        var got = drawn(b);
        int grass = 0, stairs = 0;
        for (var e : got.entrySet()) {
            var was = before.get(e.getKey());
            if (was.is(Blocks.GRASS_BLOCK)) {
                grass++;
                check(e.getValue().is(Blocks.MOSS_BLOCK) || e.getValue().is(Blocks.PODZOL), "of the mix: " + e.getValue());
            } else if (was.is(Blocks.OAK_STAIRS)) {
                stairs++;
                check(e.getValue().is(Blocks.STONE_BRICK_STAIRS), "a stair became " + e.getValue());
                for (var p : List.of(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.HALF, BlockStateProperties.STAIRS_SHAPE)) check(was.getValue(p).equals(e.getValue().getValue(p)), was + " became " + e.getValue());
            } else check(false, "nobody spoke of " + was + " at " + e.getKey());
        }
        long all = before.entrySet().stream().filter(e -> e.getKey().getX() >= 2 && e.getKey().getX() <= 37 && e.getKey().getZ() >= 2 && e.getKey().getZ() <= 37 && e.getValue().is(Blocks.GRASS_BLOCK) && Op.exposed(new View(b.level, null), b.abs(e.getKey().getX(), 0, 0).getX(), b.abs(0, e.getKey().getY(), 0).getY(), b.abs(0, 0, e.getKey().getZ()).getZ())).count();
        check(grass == all, "not all of the grass: " + grass + " of " + all);
        check(stairs > 60, "not all of the roof: " + stairs);
        b.act(Action.UNDO);
        check(drawn(b).isEmpty(), "one step takes it all back");
        b.act(Action.REDO);
        check(drawn(b).equals(got), "and one brings it back");
        b.done();
        t.succeed();
    }

    /** Set aside they are kept and everything is painted again; a shape that the material has not got is left as it is; and what is not possible is refused. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void pairs_come_and_go(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.MOSS_BLOCK);
        b.set(20, G + 1, 20, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP));
        b.set(22, G + 1, 20, Blocks.OAK_PLANKS);
        var at = b.abs(20, G, 20);
        Grimoire.pair(b.player, Blocks.OAK_STAIRS, Pairs.MIX);
        paint(b, Mask.AUTO, at, at, 4);
        check(drawn(b).isEmpty(), "there are no stairs of moss: " + drawn(b));
        Grimoire.pair(b.player, Blocks.OAK_PLANKS, Blocks.BIRCH_STAIRS);
        Grimoire.pair(b.player, Blocks.OAK_PLANKS, Blocks.OAK_DOOR);
        Grimoire.pair(b.player, Blocks.OAK_DOOR, Blocks.BIRCH_DOOR);
        Grimoire.pair(b.player, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
        check(b.data.pairs.to().size() == 1, "those are no pairs: " + b.data.pairs);
        b.data.palette.clear();
        Grimoire.pair(b.player, Blocks.OAK_PLANKS, Blocks.BRICKS);
        paint(b, Mask.AUTO, at, at, 4);
        check(drawn(b).equals(Map.of(new BlockPos(22, G + 1, 20), Blocks.BRICKS.defaultBlockState())), "without a mix, what has a block of its own is painted: " + drawn(b));
        b.act(Action.CLEAR);
        b.data.palette.add(Blocks.MOSS_BLOCK.defaultBlockState());
        b.act(Action.PAIRS, 0);
        check(!b.data.pairs.on() && b.data.pairs.to().size() == 2, "set aside, and kept");
        paint(b, Mask.AUTO, at, at, 4);
        check(drawn(b).size() > 40 && drawn(b).values().stream().allMatch(s -> s.is(Blocks.MOSS_BLOCK)) && !drawn(b).containsKey(new BlockPos(22, G + 1, 20)), "as if there were none: " + drawn(b).size());
        b.act(Action.CLEAR);
        b.act(Action.PAIRS, 1);
        check(b.data.pairs.on(), "and in use again");
        Grimoire.pair(b.player, Blocks.OAK_STAIRS, null);
        check(b.data.pairs.to().size() == 1, "one of them out");
        b.act(Action.PAIRS, -1);
        check(b.data.pairs.equals(Pairs.NONE), "and all of them");
        b.act(Action.UNDO);
        check(b.data.pairs.to().size() == 1 && b.data.pairs.on(), "one step brings them back: " + b.data.pairs);
        b.done();
        t.succeed();
    }

    /** Kept with the book and sent to the client as they are; a book from before there were any has none. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void kept_with_the_book(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.MOSS_BLOCK);
        Grimoire.pair(b.player, Blocks.GRASS_BLOCK, Pairs.MIX);
        Grimoire.pair(b.player, Blocks.SAND, Blocks.GRAVEL);
        Grimoire.pair(b.player, Blocks.OAK_LOG, Blocks.BIRCH_LOG);
        b.act(Action.PAIRS, 0);
        var tag = b.data.save();
        check(load(b, tag).pairs.equals(b.data.pairs), "kept: " + load(b, tag).pairs);
        tag.remove("pairs");
        check(load(b, tag).pairs.equals(Pairs.NONE), "an old book");
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        b.data.pairs.write(buf);
        check(Pairs.read(buf).equals(b.data.pairs), "sent");
        var op = op(b, Mask.CLIFF, b.abs(20, G, 20), b.abs(20, G, 20), 3, Op.FADE);
        op.write(buf);
        check(Op.read(buf).equals(op) && buf.readableBytes() == 0, "a stroke says where it paints");
        b.done();
        t.succeed();
    }

    // ---- what is picked by mistake

    /** Right after it, one step back brings the mix back; after a stroke nobody means that any more, and it is the stroke that goes. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void picked_and_taken_back(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.MOSS_BLOCK);
        var moss = List.of(Blocks.MOSS_BLOCK.defaultBlockState());
        var at = b.abs(20, G, 20);
        paint(b, Mask.AUTO, at, at, 3);
        int n = b.draftSize();
        Grimoire.pick(b.player, Blocks.OAK_STAIRS.defaultBlockState());
        check(b.data.palette.size() == 2, "picked");
        b.act(Action.UNDO);
        check(b.data.palette.equals(moss) && b.draftSize() == n, "the pick goes first: " + b.data.palette + ", " + b.draftSize());
        b.act(Action.REDO);
        check(b.data.palette.size() == 2, "and comes back");
        b.act(Action.UNDO);
        b.act(Action.PALETTE_CLEAR);
        check(b.data.palette.isEmpty(), "forgotten");
        b.act(Action.UNDO);
        check(b.data.palette.equals(moss), "and remembered");
        Grimoire.pick(b.player, Blocks.STONE.defaultBlockState());
        paint(b, Mask.AUTO, at, b.abs(30, G, 30), 3);
        b.act(Action.UNDO);
        check(b.data.palette.size() == 2 && b.draftSize() == n, "it is the stroke that goes");
        b.act(Action.UNDO);
        check(b.data.palette.size() == 2 && b.draftSize() == 0, "and the one before, and the mix is let be");
        b.done();
        t.succeed();
    }

    // ---- with all the rest

    /** On both sides of the mirror, each side by the land that is there. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void in_the_mirror(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.MOSS_BLOCK);
        Hut.build(b.level, b.abs(24, G + 1, 14));
        var at = b.abs(12, G, 19);
        b.data.flip = new runo.core.Flip(b.abs(20, 0, 0).getX() * 2, 0, true, false);
        b.data.flipDim = b.level.dimension().location().toString();
        paint(b, Mask.AUTO, at, at, 5);
        var got = drawn(b);
        int here = (int) got.keySet().stream().filter(p -> p.getX() < 20).count();
        check(here > 60 && got.size() - here > 30, "one side has " + here + " of " + got.size());
        for (var p : got.keySet()) check(p.getY() == G, "of the hut on the other side: " + p);
        b.done();
        t.succeed();
    }

    /** Over what the queue is still to do: a floor that will be there is painted, and a wall that will be there is not. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void over_what_is_to_come(GameTestHelper t) {
        var b = bench(t, (x, z) -> G, Blocks.STONE_BRICKS);
        b.shape(runo.core.Shape.Kind.WALL, b.abs(14, G + 1, 20), b.abs(26, G + 1, 20), Direction.UP, 4, 1, false);
        int wall = b.draftSize();
        check(wall > 30, "no wall: " + wall);
        b.act(Action.EXECUTE); // nothing is there to pay for it, so it waits
        b.data.palette.clear();
        b.data.palette.add(Blocks.MOSS_BLOCK.defaultBlockState());
        var at = b.abs(20, G, 17);
        paint(b, Mask.AUTO, at, at, 6);
        var got = drawn(b);
        check(got.size() > 60, "it did not paint: " + got.size());
        for (var p : got.keySet()) check(p.getY() == G, "the wall that is to come was painted: " + p);
        b.done();
        t.succeed();
    }
}
