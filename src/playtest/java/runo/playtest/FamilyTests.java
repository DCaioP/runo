package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Runo;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Choice;
import runo.core.Family;
import runo.core.Family.Kind;
import runo.core.Job;
import runo.net.ToServer.Action;
import runo.net.ToServer.Use;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One material for another, with all of its shapes: which blocks are one family, and what becomes of each piece of a drawing. */
@GameTestHolder("runo_family")
@PrefixGameTestTemplate(false)
public final class FamilyTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    private static Family family(Bench b) {
        var server = b.level.getServer();
        long at = System.nanoTime();
        var f = new Family(server.getRecipeManager(), server.registryAccess());
        Runo.LOG.info("[family] found out in {} ms", (System.nanoTime() - at) / 1_000_000);
        return f;
    }

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.tryParse(name));
    }

    private static String name(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).getPath();
    }

    /** Everything that changes with that one, as the leaf asks for it. */
    static Map<Block, BlockState> with(Family f, Block from, Block to, Iterable<BlockState> drawn) {
        var m = new LinkedHashMap<Block, BlockState>();
        m.put(from, to.defaultBlockState());
        var c = f.change(from, to);
        if (c != null) for (var s : drawn) {
            var x = f.same(s.getBlock(), from) ? f.with(s.getBlock(), c) : null;
            if (x != null && Choice.follows(x.defaultBlockState(), s)) m.putIfAbsent(s.getBlock(), x.defaultBlockState());
        }
        return m;
    }

    /** The game has a list of its own, for its own blocks. Ours knows nothing of it, and has to come to the same. */
    @GameTest(template = T)
    public static void the_families_of_the_game(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        var kinds = new EnumMap<BlockFamily.Variant, Kind>(Map.of(BlockFamily.Variant.STAIRS, Kind.STAIRS, BlockFamily.Variant.SLAB, Kind.SLAB, BlockFamily.Variant.WALL, Kind.WALL, BlockFamily.Variant.FENCE, Kind.FENCE,
                BlockFamily.Variant.FENCE_GATE, Kind.GATE, BlockFamily.Variant.DOOR, Kind.DOOR, BlockFamily.Variant.TRAPDOOR, Kind.TRAPDOOR, BlockFamily.Variant.BUTTON, Kind.BUTTON, BlockFamily.Variant.PRESSURE_PLATE, Kind.PLATE));
        kinds.put(BlockFamily.Variant.CUSTOM_FENCE, Kind.FENCE);
        kinds.put(BlockFamily.Variant.CUSTOM_FENCE_GATE, Kind.GATE);
        int families = 0, right = 0, all = 0;
        var wrong = new ArrayList<String>();
        for (var of : BlockFamilies.getAllFamilies().toList()) {
            boolean any = false;
            for (var e : of.getVariants().entrySet()) {
                var kind = kinds.get(e.getKey());
                if (kind == null) continue;
                any = true;
                all++;
                if (new Family.Place(of.getBaseBlock(), kind).equals(f.place(e.getValue()))) right++;
                else wrong.add(name(e.getValue()) + " is of " + f.place(e.getValue()));
            }
            if (any) families++;
        }
        // The trunks are not in that list.
        for (var wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "crimson", "warped", "bamboo")) {
            boolean nether = wood.equals("crimson") || wood.equals("warped"), cane = wood.equals("bamboo");
            var names = new LinkedHashMap<String, Kind>();
            names.put(wood + (nether ? "_stem" : cane ? "_block" : "_log"), Kind.LOG);
            names.put("stripped_" + wood + (nether ? "_stem" : cane ? "_block" : "_log"), Kind.STRIPPED_LOG);
            if (!cane) names.put(wood + (nether ? "_hyphae" : "_wood"), Kind.WOOD);
            if (!cane) names.put("stripped_" + wood + (nether ? "_hyphae" : "_wood"), Kind.STRIPPED_WOOD);
            for (var e : names.entrySet()) {
                all++;
                if (new Family.Place(block(wood + "_planks"), e.getValue()).equals(f.place(block(e.getKey())))) right++;
                else wrong.add(e.getKey() + " is of " + f.place(block(e.getKey())));
            }
        }
        // And whatever has the shape of one of these belongs somewhere.
        for (var x : BuiltInRegistries.BLOCK) {
            var n = name(x);
            if (BuiltInRegistries.BLOCK.getKey(x).getNamespace().equals("minecraft") && f.place(x) == null && n.matches(".*_(stairs|slab|wall|fence|fence_gate|door|trapdoor|button|pressure_plate|glass_pane)")) wrong.add(n + " is of nothing");
        }
        Runo.LOG.info("[family] {} of {} pieces right, in {} families of the game; {}", right, all, families, wrong);
        b.same(right, all, "pieces: " + wrong);
        b.check(families > 50 && all > 240, "the whole list: " + families + ", " + all);
        // Weights are of iron and of gold as metal, not as blocks.
        b.same(wrong, List.of("light_weighted_pressure_plate is of nothing", "heavy_weighted_pressure_plate is of nothing"), "alone");
        b.done();
    }

    /** What each piece becomes, and what it stays when there is nothing like it. */
    @GameTest(template = T)
    public static void each_piece_finds_its_own(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        for (var x : new Block[][]{
                {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_STAIRS, Blocks.STONE_BRICK_STAIRS}, {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_SLAB, Blocks.STONE_BRICK_SLAB},
                {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_FENCE, Blocks.STONE_BRICK_WALL}, {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_DOOR, null},
                {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_LOG, null}, {Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_BUTTON, null}, {Blocks.OAK_PLANKS, Blocks.STONE, Blocks.OAK_BUTTON, Blocks.STONE_BUTTON},
                {Blocks.OAK_PLANKS, Blocks.CRIMSON_PLANKS, Blocks.OAK_LOG, Blocks.CRIMSON_STEM}, {Blocks.OAK_PLANKS, Blocks.CRIMSON_PLANKS, Blocks.STRIPPED_OAK_WOOD, Blocks.STRIPPED_CRIMSON_HYPHAE},
                {Blocks.OAK_PLANKS, Blocks.BAMBOO_PLANKS, Blocks.OAK_WOOD, Blocks.BAMBOO_BLOCK}, {Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.OAK_TRAPDOOR, Blocks.SPRUCE_TRAPDOOR},
                {Blocks.OAK_STAIRS, Blocks.NETHER_BRICK_STAIRS, Blocks.OAK_FENCE, Blocks.NETHER_BRICK_FENCE}, {Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.OAK_PLANKS, Blocks.COBBLESTONE},
                {Blocks.BRICKS, Blocks.OAK_PLANKS, Blocks.BRICK_WALL, Blocks.OAK_FENCE}, {Blocks.QUARTZ_BLOCK, Blocks.PURPUR_BLOCK, Blocks.QUARTZ_SLAB, Blocks.PURPUR_SLAB},
                {Blocks.GLASS, Blocks.WHITE_STAINED_GLASS, Blocks.GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE}, {Blocks.OAK_PLANKS, Blocks.DIRT, Blocks.OAK_STAIRS, null},
                // Another shape says nothing about the rest: whoever lacks stairs may well put dirt there, and only there.
                {Blocks.OAK_STAIRS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, null}, {Blocks.OAK_LOG, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, null}, {Blocks.OAK_STAIRS, Blocks.OAK_PLANKS, Blocks.OAK_SLAB, null},
                // Those that other mods have, with names that say nothing.
                {Blocks.OAK_PLANKS, Oddities.BOARDS.get(), Blocks.OAK_STAIRS, Oddities.STEPS.get()}, {Blocks.OAK_PLANKS, Oddities.BOARDS.get(), Blocks.OAK_SLAB, Oddities.HALF.get()},
                {Blocks.STONE_BRICKS, Oddities.BOARDS.get(), Blocks.STONE_BRICK_WALL, Oddities.RAIL.get()}, {Oddities.BOARDS.get(), Blocks.CHERRY_PLANKS, Oddities.TRUNK.get(), Blocks.CHERRY_LOG},
                {Oddities.STEPS.get(), Blocks.BRICK_STAIRS, Oddities.BOARDS.get(), Blocks.BRICKS}, {Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Oddities.OAK_ROOF.get(), Oddities.SPRUCE_ROOF.get()},
                {Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS, Oddities.OAK_ROOF.get(), null}}) {
            var c = f.change(x[0], x[1]);
            b.same(c == null ? null : f.with(x[2], c), x[3], name(x[2]) + ", with " + name(x[0]) + " for " + name(x[1]));
        }
        b.check(f.same(Blocks.OAK_LOG, Oddities.OAK_ROOF.get()) && !f.same(Blocks.OAK_PLANKS, Blocks.SPRUCE_STAIRS) && !f.same(Blocks.DIRT, Blocks.GRASS_BLOCK), "who is of whose family");
        // They call their side the same, but it is not the same to the game: it still looks the same way.
        var roof = Oddities.OAK_ROOF.get().defaultBlockState().setValue(Oddities.Roof.FACING, Direction.WEST);
        b.same(Choice.dress(Blocks.OAK_STAIRS.defaultBlockState(), roof).getValue(StairBlock.FACING), Direction.WEST, "turned by the name of its side");
        b.same(Choice.dress(Oddities.OAK_ROOF.get().defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH)).getValue(Oddities.Roof.FACING), Direction.SOUTH, "and back");
        b.done();
    }

    /** The hut, remembered with the plate and laid beside where it stands. */
    private static Map<BlockPos, BlockState> hut(Bench b) {
        b.goodTools();
        b.flat(6);
        Hut.build(b.level, b.abs(4, 7, 4));
        b.select(4, 7, 4, 4 + Hut.WIDE - 1, 7 + Hut.HIGH - 1, 4 + Hut.DEEP - 1);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(4, 7, 4), Direction.UP, 0);
        b.check(b.data.plan != null, "remembered");
        Grimoire.point(b.player, Use.PASTE, b.abs(26, 7, 20), Direction.UP, 0);
        b.check(b.draftSize() > 150, "drawn: " + b.draftSize());
        var m = new LinkedHashMap<BlockPos, BlockState>();
        b.drawing().forEach((k, s) -> m.put(BlockPos.of(k), s));
        return m;
    }

    private static Map<BlockPos, BlockState> drawn(Bench b) {
        var m = new LinkedHashMap<BlockPos, BlockState>();
        b.drawing().forEach((k, s) -> m.put(BlockPos.of(k), s));
        for (var j : b.queue()) j.todo.map.cells.forEach((k, s) -> m.put(BlockPos.of(k), s));
        return m;
    }

    /** Each piece is the one it should be, and turned as it was, in everything that the two have in common. */
    private static void turned(Bench b, Map<BlockPos, BlockState> was, Map<BlockPos, BlockState> is, Map<Block, BlockState> with) {
        b.same(is.keySet(), was.keySet(), "places");
        was.forEach((p, s) -> {
            var now = is.get(p);
            var want = with.containsKey(s.getBlock()) ? with.get(s.getBlock()).getBlock() : s.getBlock();
            b.same(now.getBlock(), want, "at " + p.subtract(b.abs(0, 0, 0)));
            for (var x : s.getProperties()) if (now.hasProperty(x) && !x.getName().equals("in_wall")) b.same(now.getValue(x), s.getValue(x), name(now.getBlock()) + " at " + p.subtract(b.abs(0, 0, 0)) + ", " + x.getName());
        });
    }

    /** A whole hut from oak to stone bricks, in one step: every piece looks where it looked, the fence is a wall that holds together, and what bricks have not got is oak. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_hut_changes_with_all_its_pieces(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        var was = hut(b);
        for (var k : List.of(Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.OAK_DOOR, Blocks.OAK_TRAPDOOR, Blocks.OAK_BUTTON, Blocks.OAK_PRESSURE_PLATE, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG))
            b.check(was.values().stream().anyMatch(s -> s.is(k)), "the hut has no " + name(k));
        b.check(was.values().stream().filter(s -> s.is(Blocks.OAK_STAIRS)).map(s -> s.getValue(StairBlock.HALF) + " " + s.getValue(StairBlock.FACING)).distinct().count() >= 3, "stairs of every way");
        int steps = b.data.undo.size();
        var bricks = with(f, Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, was.values());
        b.same(bricks.size(), 4, "what goes along: " + bricks);
        Grimoire.swap(b.player, null, false, bricks);
        var is = drawn(b);
        turned(b, was, is, bricks);
        b.same(b.data.undo.size(), steps + 1, "one step");
        // The yard: the corner holds two ways, and the gate hangs lower between walls.
        int walls = 0;
        for (var e : is.entrySet()) if (e.getValue().is(Blocks.STONE_BRICK_WALL)) {
            walls++;
            for (var d : Direction.Plane.HORIZONTAL) {
                var side = e.getValue().getValue(switch (d) { case NORTH -> WallBlock.NORTH_WALL; case SOUTH -> WallBlock.SOUTH_WALL; case WEST -> WallBlock.WEST_WALL; default -> WallBlock.EAST_WALL; });
                boolean held = was.get(e.getKey()).getValue(switch (d) { case NORTH -> BlockStateProperties.NORTH; case SOUTH -> BlockStateProperties.SOUTH; case WEST -> BlockStateProperties.WEST; default -> BlockStateProperties.EAST; });
                b.same(side != WallSide.NONE, held, "the wall at " + e.getKey().subtract(b.abs(0, 0, 0)) + " holds on to " + d);
            }
        } else if (e.getValue().is(Blocks.OAK_FENCE_GATE)) b.check(e.getValue().getValue(FenceGateBlock.IN_WALL), "the gate is in a wall");
        b.same(walls, 12, "walls");
        b.act(Action.UNDO);
        b.same(drawn(b), was, "a step back");
        b.act(Action.REDO);
        b.same(drawn(b), is, "and forward");
        // From there to spruce, by its stairs: the doors were oak all the time, and are not of that family.
        var spruce = with(f, Blocks.STONE_BRICK_STAIRS, Blocks.SPRUCE_STAIRS, is.values());
        Grimoire.swap(b.player, null, false, spruce);
        var last = drawn(b);
        turned(b, is, last, spruce);
        b.check(last.values().stream().anyMatch(s -> s.is(Blocks.SPRUCE_FENCE) && s.getValue(BlockStateProperties.EAST) && s.getValue(BlockStateProperties.SOUTH)), "a fence again, with its corner");
        // And what is drawn is what is built.
        b.give(Items.SPRUCE_PLANKS, 128);
        b.give(Items.SPRUCE_STAIRS, 128);
        b.give(Items.SPRUCE_SLAB, 64);
        b.give(Items.SPRUCE_FENCE, 32);
        b.give(Items.OAK_LOG, 64);
        for (var i : List.of(Items.STRIPPED_OAK_LOG, Items.OAK_DOOR, Items.OAK_TRAPDOOR, Items.OAK_BUTTON, Items.OAK_PRESSURE_PLATE, Items.OAK_FENCE_GATE)) b.give(i, 8);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            last.forEach((p, s) -> b.same(b.level.getBlockState(p), s, "built at " + p.subtract(b.abs(0, 0, 0))));
            b.done();
        });
    }

    /** From one wood to another nothing stays behind, not even the trunks, the button and the door. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_wood_for_another_leaves_nothing(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        var was = hut(b);
        var with = with(f, Blocks.OAK_STAIRS, Blocks.CRIMSON_STAIRS, was.values());
        Grimoire.swap(b.player, null, false, with);
        var is = drawn(b);
        turned(b, was, is, with);
        var oak = is.values().stream().filter(s -> name(s.getBlock()).contains("oak")).map(s -> name(s.getBlock())).distinct().toList();
        b.same(oak, List.of(), "still of oak");
        b.done();
    }

    /** One block at a time is what it always was. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_alone_changes_only_that_one(GameTestHelper t) {
        var b = new Bench(t);
        var was = hut(b);
        Grimoire.swap(b.player, null, false, Blocks.OAK_PLANKS, Blocks.STONE_BRICKS.defaultBlockState());
        turned(b, was, drawn(b), Map.of(Blocks.OAK_PLANKS, Blocks.STONE_BRICKS.defaultBlockState()));
        b.done();
    }

    /** Water stays in what can hold it, and a corner of stairs stays a corner. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void water_and_corners_stay(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        b.goodTools();
        b.flat(6);
        var stair = Blocks.OAK_STAIRS.defaultBlockState();
        b.set(10, 7, 9, stair.setValue(StairBlock.FACING, Direction.WEST));
        b.set(10, 7, 10, stair.setValue(StairBlock.FACING, Direction.NORTH));
        b.set(9, 7, 10, stair.setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.WATERLOGGED, true));
        b.set(10, 7, 10, Block.updateFromNeighbourShapes(b.at(10, 7, 10), b.level, b.abs(10, 7, 10)));
        b.set(9, 7, 11, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        b.set(9, 7, 12, Blocks.OAK_PLANKS);
        b.select(9, 7, 9, 10, 7, 12);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(9, 7, 9), Direction.UP, 0);
        Grimoire.point(b.player, Use.PASTE, b.abs(24, 7, 24), Direction.UP, 0);
        var was = drawn(b);
        b.check(was.values().stream().filter(s -> s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED)).count() == 2, "two in water: " + was.values());
        b.check(was.values().stream().anyMatch(s -> s.is(Blocks.OAK_STAIRS) && s.getValue(StairBlock.SHAPE) == StairsShape.OUTER_LEFT), "and a corner");
        var with = with(f, Blocks.OAK_PLANKS, Blocks.DEEPSLATE_TILES, was.values());
        b.same(with.size(), 3, "all three shapes");
        Grimoire.swap(b.player, null, false, with);
        turned(b, was, drawn(b), with);
        b.done();
    }

    /** The work stands still for want of oak. With its family changed on the list it goes on, as the same work, and one step back would bring all of them back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_work_that_waits_goes_on_with_the_family(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        var was = hut(b);
        b.give(Items.OAK_PLANKS, 12);
        b.give(Items.OAK_FENCE, 12);
        b.give(Items.OAK_LOG, 64);
        b.give(Items.STRIPPED_OAK_LOG, 16);
        for (var i : List.of(Items.OAK_DOOR, Items.OAK_TRAPDOOR, Items.OAK_BUTTON, Items.OAK_PRESSURE_PLATE, Items.OAK_FENCE_GATE)) b.give(i, 4);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            var job = b.queue().get(0);
            b.check(job.aside && job.status == Job.Status.NO_MATERIAL && job.placed > 5, "it stands still, half way: " + job.status + ", " + job.placed);
            var left = drawn(b);
            var with = with(f, Blocks.OAK_STAIRS, Blocks.COBBLESTONE_STAIRS, left.values());
            b.check(with.size() >= 3, "what is left goes along: " + with);
            Grimoire.swap(b.player, job.id, false, with);
            turned(b, left, drawn(b), with);
            b.act(Action.UNDO);
            b.same(drawn(b), left, "one step back");
            b.act(Action.REDO);
            b.check(!b.busy(), "there is no cobblestone yet");
            b.give(Items.COBBLESTONE, 128);
            b.give(Items.COBBLESTONE_STAIRS, 128);
            b.give(Items.COBBLESTONE_SLAB, 64);
            b.give(Items.COBBLESTONE_WALL, 32);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
                b.same(job.total, was.size(), "it is the same work");
                int stairs = 0;
                for (var p : was.keySet()) if (b.level.getBlockState(p).is(Blocks.COBBLESTONE_STAIRS)) stairs++;
                b.check(stairs > 20, "stairs of cobblestone: " + stairs);
                b.done();
            });
        });
    }

    /** In creative too, where nothing is counted. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void in_creative_as_well(GameTestHelper t) {
        var b = new Bench(t);
        var f = family(b);
        var was = hut(b);
        b.player.setGameMode(GameType.CREATIVE);
        Grimoire.tick(b.player);
        var with = with(f, Blocks.OAK_PLANKS, Blocks.CHERRY_PLANKS, was.values());
        Grimoire.swap(b.player, null, false, with);
        var is = drawn(b);
        turned(b, was, is, with);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            is.forEach((p, s) -> b.same(b.level.getBlockState(p), s, "built at " + p.subtract(b.abs(0, 0, 0))));
            b.done();
        });
    }

    /** What is sent is only asked for: a chest, half a door or nothing at all does not get into a drawing that way. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_server_decides_again(GameTestHelper t) {
        var b = new Bench(t);
        var was = hut(b);
        for (var bad : List.of(Blocks.CHEST, Blocks.BEDROCK, Blocks.AIR, Blocks.WATER, Blocks.OAK_DOOR, Blocks.POPPY)) {
            Grimoire.swap(b.player, null, false, Map.of(Blocks.OAK_STAIRS, bad.defaultBlockState()));
            b.same(drawn(b), was, "with " + name(bad));
        }
        Grimoire.swap(b.player, null, false, Map.of());
        Grimoire.swap(b.player, null, false, Map.of(Blocks.OAK_DOOR, Blocks.STONE.defaultBlockState()));
        b.same(drawn(b), was, "a door is only for a door");
        b.done();
    }
}
