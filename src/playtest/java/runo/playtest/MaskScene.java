package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import org.lwjgl.glfw.GLFW;
import runo.book.Grimoire;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.Words;
import runo.core.Pairs;
import runo.core.Shape;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LinesScene.*;
import static runo.playtest.Playtest.*;

/** Where the paint takes: around the houses of a village and on none of them, one block for another, and a button that takes back and never puts in what nobody asked for. */
final class MaskScene {
    private static final Page[] BAR = {Page.MOSS, Page.SEED, Page.COMPASS, Page.TRAIL, Page.STAKE};

    private MaskScene() {}

    private static List<Block> mix() {
        return server(() -> data().mix().stream().map(BlockState::getBlock).toList());
    }

    private static void mix(Block... all) {
        server(() -> {
            data().palette.clear();
            for (var b : all) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        rest(4);
    }

    /** Puts a block on the land there, and looks at it. */
    private static void put(int x, int z, Block b) {
        server(() -> level().setBlock(new BlockPos(x, Land.height(x, z) + 1, z), b.defaultBlockState(), 2));
        rest(3);
        look(x + 0.5, Land.height(x, z) + 1.4, z + 0.5, 6);
        rest(3);
    }

    /** The left button beside the paint, and once more where it has just taken it back, with every rune that has blocks of its own. */
    static void beside() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) for (int y = Land.height(x, z) + 2; y > Land.height(x, z); y--) level().setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        });
        mix(Blocks.MOSS_BLOCK);
        hover(-12, g + 11, -12, 0.5, g, 0.5);

        page(Page.MOSS);
        at(0.5, -4.5, 6);
        click(USE);
        rest(6);
        int all = drawn();
        check("the moss paints", all > 10, all);
        put(4, -5, Blocks.OAK_STAIRS);
        shot("mask-button-0-beside");
        click(HIT);
        rest(6);
        check("beside the paint the button puts nothing in the mix", mix().equals(List.of(Blocks.MOSS_BLOCK)), mix());
        check("but takes the paint back", drawn() < all, drawn() + " of " + all);
        mix(Blocks.MOSS_BLOCK);
        tap(code("key.runo.clear"));
        at(0.5, -4.5, 6);
        click(USE);
        rest(6);
        for (int i = 1; i < 4; i++) {
            click(HIT);
            rest(6);
            check(i + " times on the same place, and nothing is in the mix", mix().equals(List.of(Blocks.MOSS_BLOCK)), mix());
        }
        check("and it was all taken back", drawn() == 0, drawn());

        page(Page.SEED);
        server(() -> {
            data().plants.clear();
            data().plants.add(Blocks.DANDELION.defaultBlockState());
            data().changed();
        });
        rest(4);
        at(-3.5, 1.5, 6);
        button(USE, true);
        at(1.5, 2.5, 8);
        button(USE, false);
        rest(8);
        check("the seed sows", drawn() > 3, drawn());
        all = drawn();
        put(6, 3, Blocks.POPPY);
        click(HIT);
        rest(6);
        check("beside what was sown nothing is put in either", mix().equals(List.of(Blocks.DANDELION)), mix());
        check("and it is taken back too", drawn() < all, drawn() + " of " + all);
        tap(code("key.runo.clear"));
        rest(4);

        page(Page.COMPASS);
        rest(4);
        CompassScene.choose(Shape.Kind.BOX);
        mix(Blocks.STONE_BRICKS);
        at(-3.5, -3.5, 6);
        button(USE, true);
        at(0.5, 0.5, 8);
        button(USE, false);
        rest(8);
        all = drawn();
        check("the compass draws", all > 3, all);
        put(2, -1, Blocks.OAK_STAIRS);
        shot("mask-button-1-compass");
        click(HIT);
        rest(6);
        check("beside a shape nothing is put in", mix().equals(List.of(Blocks.STONE_BRICKS)), mix() + ", " + drawn() + " of " + all);
        tap(code("key.runo.clear"));
        rest(4);

        page(Page.TRAIL);
        rest(4);
        post(-8.5, -6.5);
        post(2.5, -6.5);
        click(USE);
        rest(8);
        all = drawn();
        check("the trail is drawn", all > 6, all);
        put(-3, -4, Blocks.OAK_STAIRS);
        click(HIT);
        rest(6);
        check("beside a trail nothing is put in", mix().equals(List.of(Blocks.STONE_BRICKS)), mix() + ", " + drawn() + " of " + all);
        tap(code("key.runo.clear"));
        rest(4);
    }

    // ---- a village

    private static final List<Block> GROUND = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.COARSE_DIRT, Blocks.PODZOL);

    /** Puts one of the game's own there, on level land, and gives the houses of it: the nearest first. */
    private static List<BoundingBox> village(String kind, int x, int z) {
        return server(() -> {
            var l = level();
            l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(0, l.getServer()); // grass that spreads by itself would be taken for paint
            var s = l.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, new net.minecraft.resources.ResourceLocation("village_" + kind)));
            var gen = l.getChunkSource().getGenerator();
            net.minecraft.world.level.levelgen.structure.StructureStart start = null;
            for (int seed = 11; seed < 40; seed++) { // one that people live in, with houses enough
                start = s.generate(l.registryAccess(), gen, gen.getBiomeSource(), l.getChunkSource().randomState(), l.getStructureManager(), seed, new ChunkPos(new BlockPos(x, 0, z)), 0, l, b -> true);
                if (houses(start, x, z).size() > 2 && start.getPieces().stream().noneMatch(p -> p.toString().contains("zombie") || p instanceof PoolElementStructurePiece q && q.getElement().toString().contains("zombie"))) break;
            }
            var all = start.getBoundingBox();
            for (int cx = all.minX() >> 4; cx <= all.maxX() >> 4; cx++) for (int cz = all.minZ() >> 4; cz <= all.maxZ() >> 4; cz++) l.getChunk(cx, cz);
            for (int cx = all.minX() >> 4; cx <= all.maxX() >> 4; cx++) for (int cz = all.minZ() >> 4; cz <= all.maxZ() >> 4; cz++) {
                var c = new ChunkPos(cx, cz);
                start.placeInChunk(l, l.structureManager(), gen, l.random, new BoundingBox(c.getMinBlockX(), l.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), l.getMaxBuildHeight(), c.getMaxBlockZ()), c);
            }
            for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, net.minecraft.world.phys.AABB.of(all).inflate(20), e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            return houses(start, x, z);
        });
    }

    private static List<BoundingBox> houses(net.minecraft.world.level.levelgen.structure.StructureStart start, int x, int z) {
        return start.getPieces().stream().filter(p -> p instanceof PoolElementStructurePiece q && q.getElement().toString().contains("/houses/")).map(p -> p.getBoundingBox())
                .filter(b -> b.getXSpan() > 6 && b.getZSpan() > 6 && b.getXSpan() < 16 && b.getZSpan() < 16 && b.getYSpan() > 4).sorted(Comparator.comparingInt(b -> b.getCenter().distManhattan(new BlockPos(x, b.getCenter().getY(), z)))).toList();
    }

    /** Where the land is bare beside a house: what a stroke begins on says what it is of. */
    private static BlockPos bare(BoundingBox b) {
        return server(() -> {
            for (int far = 2; far < 8; far++) for (int dz = 0; dz < b.getZSpan(); dz++) {
                var p = level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, new BlockPos(b.minX() - far, 0, b.minZ() + dz)).below();
                if (GROUND.contains(level().getBlockState(p).getBlock())) return p;
            }
            return new BlockPos(b.minX() - 3, b.minY(), b.minZ());
        });
    }

    private static Map<BlockPos, BlockState> land(BoundingBox b, int more) {
        return server(() -> {
            var m = new HashMap<BlockPos, BlockState>();
            for (var p : BlockPos.betweenClosed(b.minX() - more, b.minY() - 4, b.minZ() - more, b.maxX() + more, b.maxY() + 8, b.maxZ() + more)) m.put(p.immutable(), level().getBlockState(p));
            return m;
        });
    }

    /** The stones of a square lie even with the land and are walked on. */
    private static boolean paved(Map<BlockPos, BlockState> before, BlockPos p) {
        var air = Blocks.AIR.defaultBlockState();
        int n = 0;
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (before.getOrDefault(p.relative(d), air).blocksMotion()) n++;
        return n > 2 && before.get(p).is(runo.core.Terrain.NATURAL) && !before.getOrDefault(p.above(), air).blocksMotion();
    }

    /** Everything that is drawn, by what is there now: how many of the ground, and what else. */
    private static int[] over(String what, Map<BlockPos, BlockState> before) {
        var bad = new java.util.TreeMap<String, Integer>();
        int n = 0;
        for (var e : drawing().entrySet()) {
            var was = before.get(BlockPos.of(e.getKey()));
            if (was == null || GROUND.contains(was.getBlock()) || paved(before, BlockPos.of(e.getKey()))) n++;
            else bad.merge(was.getBlock().toString(), 1, Integer::sum);
        }
        check(what + ": nothing but the ground is painted", bad.isEmpty() && n > 60, n + " of the ground, and " + bad);
        return new int[]{n, bad.size()};
    }

    /** Goes around a house with the button down, and over its roof as well, as a hand does that is in no hurry to be careful. */
    private static void around(BoundingBox b) {
        double x = (b.minX() + b.maxX() + 1) / 2.0, z = (b.minZ() + b.maxZ() + 1) / 2.0, y = b.minY() + 0.9;
        var from = bare(b);
        hover(x, b.maxY() + 17, z - 0.6, from.getX() + 0.5, from.getY() + 0.9, from.getZ() + 0.5);
        rest(4);
        button(USE, true);
        double[][] ring = {{b.minX() - 2, b.minZ() - 2}, {x, b.minZ() - 2}, {b.maxX() + 3, b.minZ() - 2}, {b.maxX() + 3, z}, {b.maxX() + 3, b.maxZ() + 3}, {x, b.maxZ() + 3}, {b.minX() - 2, b.maxZ() + 3}, {b.minX() - 2, z}, {x, z}, {b.maxX() - 1, b.maxZ() - 1}};
        for (var p : ring) look(p[0], y, p[1], 12);
        button(USE, false);
        rest(12);
    }

    /** From a corner, a little over the roof, where all of it is seen. */
    private static void corner(BoundingBox b, double far) {
        hover(b.minX() - far, b.maxY() + far * 0.75, b.minZ() - far, b.getCenter().getX() + 0.5, b.minY() + 1, b.getCenter().getZ() + 0.5);
        rest(6);
    }

    private static void clean() {
        game(() -> {
            MC.getToasts().clear();
            MC.gui.getChat().clearMessages(true);
        });
        rest(2);
    }

    static void run() {
        fresh(BAR);
        var houses = village("plains", 400, 400);
        check("a village stands", houses.size() > 2, houses.size());
        var b = houses.stream().max(Comparator.comparingLong(h -> land(h, 0).values().stream().filter(s -> s.getBlock() instanceof StairBlock).count())).get(); // the one with the most of a roof
        var before = land(b, 14);
        long roof = before.values().stream().filter(s -> s.getBlock() instanceof StairBlock || s.getBlock() instanceof SlabBlock).count();
        check("with roofs of stairs", roof > 20, roof);
        page(Page.MOSS);
        mix(Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT);
        hover(b.minX() - 3, b.minY() + 9, b.minZ() - 9, b.minX() - 0.5, b.minY() + 1, b.minZ() + 1.5);
        rest(6);
        clean();
        shot("mask-0-hover");
        check("what stays has a line around it", ((java.util.Collection<?>) WaysScene.kept("Masks", "SPARED")).size() > 3, ((java.util.Collection<?>) WaysScene.kept("Masks", "SPARED")).size());
        var seen = shown();
        click(USE);
        rest(8);
        same("one click paints what was seen", seen);
        undo();

        around(b);
        over("around a house", before);
        corner(b, 9);
        clean();
        shot("mask-1-drawn");
        look(b.getCenter().getX() + 0.5, b.maxY() - 1, b.getCenter().getZ() + 0.5, 8);
        rest(3);
        var mixed = mix();
        click(HIT);
        rest(6);
        check("the eaves over the paint are not picked by a click that missed", mix().equals(mixed), mix() + ", said " + said());
        // As much as anybody would paint at once.
        int[] much = server(() -> {
            var wide = new BoundingBox(b.minX() - 45, b.minY() - 6, b.minZ() - 45, b.maxX() + 45, b.maxY() + 12, b.maxZ() + 45);
            var from = bare(b);
            var v = new runo.core.View(level(), null);
            long t = 0, u = 0;
            var op = new runo.core.Op(runo.core.Op.Type.MOSS, from, from, net.minecraft.core.Direction.UP, 0, 3, runo.core.Op.MIXED, false, wide, List.of(Blocks.MOSS_BLOCK.defaultBlockState()), false, List.of(), null, null, runo.core.Line.PLAIN);
            int all = 0, some = 0;
            for (int i = 0; i < 3; i++) { // the third time says what it costs, and the first what it costs to begin
                t = System.nanoTime();
                all = op.apply(v).cells.size();
                u = System.nanoTime();
                some = op.with(new runo.core.Mask(runo.core.Mask.AUTO, runo.core.Soil.Of.LAND, Pairs.NONE, null)).apply(v).cells.size();
                runo.Runo.LOG.info("[mask] time {}: {} us", i, (System.nanoTime() - u) / 1000);
            }
            return new int[]{all, (int) ((u - t) / 1000), some, (int) ((System.nanoTime() - u) / 1000)};
        });
        runo.Runo.LOG.info("[mask] a hundred by a hundred of a village: {} blocks in {} us with all of it, {} in {} us with the land only", much[0], much[1], much[2], much[3]);

        // It is made, and block by block nothing of the house is another one.
        server(() -> {
            for (int i = 1; i < 30; i++) me().getInventory().setItem(i, new ItemStack(i % 2 == 0 ? Items.MOSS_BLOCK : Items.COARSE_DIRT, 64));
        });
        speed(1, 400);
        int asked = drawn();
        tap(code("key.runo.execute"));
        check("the work is done", finish(1200) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(10);
        var after = land(b, 14);
        int changed = 0;
        var wrong = new java.util.TreeMap<String, Integer>();
        for (var e : before.entrySet()) if (after.get(e.getKey()).getBlock() != e.getValue().getBlock() && e.getValue().blocksMotion()) {
            changed++;
            if (!GROUND.contains(e.getValue().getBlock()) && !paved(before, e.getKey())) wrong.merge(e.getValue() + " is " + after.get(e.getKey()), 1, Integer::sum);
        }
        check("all of it was painted", changed >= asked * 9 / 10, changed + " of " + asked);
        check("no stair, slab or wall was changed", wrong.isEmpty() && roof == after.values().stream().filter(s -> s.getBlock() instanceof StairBlock || s.getBlock() instanceof SlabBlock).count(), wrong);
        clean();
        shot("mask-2-done");
        undo();
        check("one step back", until(40, () -> !queue().isEmpty()) && finish(1200), "still working");
        rest(6);
        var off = new java.util.TreeMap<String, Integer>();
        var again = land(b, 14);
        for (var e : before.entrySet()) if (e.getValue().blocksMotion() && again.get(e.getKey()).getBlock() != e.getValue().getBlock()) off.merge(e.getValue() + " is " + again.get(e.getKey()) + " at " + e.getKey().toShortString(), 1, Integer::sum);
        check("and the village is as it was", off.isEmpty(), off);
        speed(1, -1);

        // The other way round: begun on the roof, the house and not the garden.
        mix(Blocks.STONE_BRICKS);
        hover(b.minX() - 6, b.maxY() + 8, b.minZ() - 6, b.getCenter().getX() + 0.5, b.maxY() - 1, b.getCenter().getZ() + 0.5);
        click(USE);
        rest(8);
        int land = 0;
        for (var k : drawing().keySet()) if (GROUND.contains(before.getOrDefault(BlockPos.of(k), Blocks.AIR.defaultBlockState()).getBlock())) land++;
        check("begun on the roof, only the house", land == 0 && drawn() > 10, land + " of " + drawn());
        clean();
        shot("mask-3-roof");
        tap(code("key.runo.clear"));
        rest(6);
        pairs(b, before);
        slopes();
        other();
        others();
    }

    // ---- this turns into that

    private static Object pairing() {
        return ((Object) field(MC.screen, "pairing"));
    }

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = of.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of);
        });
    }

    private static void leaf() {
        tap(code("key.runo.blocks"));
        check("the key opens the leaf", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(20);
    }

    private static void close() {
        for (int i = 0; i < 3 && MC.screen != null; i++) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(6);
        }
        rest(4);
    }

    /** Clicks on the row of that block. */
    @SuppressWarnings("unchecked")
    private static void row(Block b, int button) {
        int i = ((List<Block>) field(pairing(), "rows")).indexOf(b), from = (int) field(pairing(), "from");
        if (i >= from + 6) {
            aim(((BookScreen) MC.screen).getGuiLeft() + 157 + 50, ((BookScreen) MC.screen).getGuiTop() + 43 + 40);
            for (int k = from + 5; k < i; k++) wheel(-1);
            rest(3);
            from = (int) field(pairing(), "from");
        }
        check("there is a row for " + b, i >= from && i < from + 6, i + " of " + field(pairing(), "rows"));
        aim(((BookScreen) MC.screen).getGuiLeft() + 157 + 50, ((BookScreen) MC.screen).getGuiTop() + 43 + (i - from) * 19 + 8);
        click(button);
        rest(4);
    }

    /** Two pairs and a block without one, by hand, and all that is marked in one click. */
    private static void pairs(BoundingBox b, Map<BlockPos, BlockState> before) {
        mix(Blocks.MOSS_BLOCK);
        server(() -> Grimoire.select(me(), new BoundingBox(b.minX() - 10, b.minY() - 3, b.minZ() - 10, b.maxX() + 10, b.maxY() + 4, b.maxZ() + 10)));
        hover(b.minX() - 9, b.minY() + 10, b.minZ() - 9, b.minX() - 4.5, b.minY() + 1, b.minZ() - 3.5);
        rest(6);
        leaf();
        clean();
        point(4, 4);
        rest(2);
        shot("mask-4-leaf");
        var grass = Blocks.GRASS_BLOCK;
        var stairs = before.values().stream().filter(s -> s.getBlock() instanceof StairBlock).map(BlockState::getBlock).findFirst().orElse(Blocks.OAK_STAIRS);
        row(grass, HIT);
        shot("mask-5-choose");
        press(16 + 57 + 8, 28 + 8); // the mix
        rest(8);
        check("the grass becomes some of the mix", server(() -> data().pairs.to().get(grass)) == Pairs.MIX, server(() -> data().pairs));
        row(stairs, HIT);
        press(40, 56);
        type("deepslate brick");
        rest(4);
        shot("mask-6-stairs");
        press(16 + 8, 67 + 8);
        rest(8);
        var into = server(() -> data().pairs.to().get(stairs));
        check("stairs are only offered stairs", into instanceof StairBlock && into != stairs, into);
        point(4, 4);
        rest(2);
        shot("mask-7-pairs");
        close();
        shot("mask-8-shown");
        click(USE);
        rest(12);
        var bad = new java.util.TreeMap<String, Integer>();
        int[] n = {0, 0};
        for (var e : drawing().entrySet()) {
            var was = before.get(BlockPos.of(e.getKey()));
            if (was != null && was.is(grass) && e.getValue().is(Blocks.MOSS_BLOCK)) n[0]++;
            else if (was != null && was.is(stairs) && e.getValue().is(into) && was.getValue(StairBlock.FACING) == e.getValue().getValue(StairBlock.FACING) && was.getValue(StairBlock.HALF) == e.getValue().getValue(StairBlock.HALF)) n[1]++;
            else bad.merge(was + " to " + e.getValue(), 1, Integer::sum);
        }
        check("one click paints all that is marked, by the pairs and nothing else", n[0] > 150 && n[1] > 20 && bad.isEmpty(), n[0] + " of grass, " + n[1] + " stairs, " + bad);
        corner(b, 9);
        clean();
        shot("mask-9-all-of-it");
        tap(code("key.runo.clear"));
        rest(6);

        // Set aside with the fan, taken out one by one, and forgotten.
        pick("pairs");
        check("the fan sets them aside", !server(() -> data().pairs.on()) && server(() -> data().pairs.to().size()) == 2, server(() -> data().pairs));
        pick("pairs");
        check("and takes them up again", server(() -> data().pairs.on()), server(() -> data().pairs));
        leaf();
        row(stairs, USE);
        rest(4);
        check("the right button takes one out", server(() -> data().pairs.to().size()) == 1, server(() -> data().pairs));
        press(157 + 117 - 6, 27 + 3);
        rest(6);
        check("and the cross all of them", server(() -> data().pairs.equals(Pairs.NONE)), server(() -> data().pairs));
        press(157 + 24 + 10, 177 + 10);
        rest(4);
        check("a click says where it paints", WaysScene.kept("Masks", "where").equals(1), WaysScene.kept("Masks", "where"));
        press(157 + 10, 177 + 10);
        rest(4);
        close();
        server(() -> Grimoire.select(me(), null));
        rest(4);
    }

    // ---- where it paints

    private static void slopes() {
        fresh(BAR);
        mix(Blocks.MOSS_BLOCK);
        page(Page.MOSS);
        int g = Land.height(4, 4);
        server(() -> { // a cliff of five, with land on top of it
            for (int x = 3; x < 12; x++) for (int z = 3; z < 12; z++) for (int y = Land.height(x, z) - 1; y <= g + 5; y++) level().setBlock(new BlockPos(x, y, z), (y == g + 5 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), 2);
        });
        hover(-7, g + 10, -7, 4.5, g + 4.5, 3.2);
        for (var way : List.of("mask_floor_only", "mask_cliff_only", "mask_all_of_it", "mask_auto")) {
            pick(way);
            rest(4);
            var seen = shown();
            click(USE);
            rest(8);
            same(way + ": what was seen is what is drawn", seen);
            clean();
            shot("mask-10-" + way);
            tap(code("key.runo.clear"));
            rest(4);
        }
    }

    // ---- the other button

    private static String said() {
        return String.valueOf(game(() -> {
            var m = Class.forName("runo.client.Deed").getDeclaredMethod("kind");
            m.setAccessible(true);
            return m.invoke(null);
        }));
    }

    private static void other() {
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) for (int y = Land.height(x, z) + 2; y > Land.height(x, z); y--) level().setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        });
        hover(-6, g + 8, -12, 0.5, g, -4.5);
        at(0.5, -4.5, 6);
        click(USE);
        rest(6);
        put(4, -5, Blocks.OAK_STAIRS);
        check("beside the paint it says that it takes back", said().equals("RUB"), said());
        KeysScene.anew();
        check("with something drawn the key of the blocks is for that, and the panel says it only once", !KeysScene.rows(false).contains("pairs") && KeysScene.rows(false).contains("rub"), KeysScene.rows(false));
        clean();
        shot("mask-11-rub");
        click(HIT);
        rest(6);
        check("and nothing is put in", mix().equals(List.of(Blocks.MOSS_BLOCK)), mix());
        put(-6, 0, Blocks.OAK_STAIRS);
        check("far from it, that it picks", said().equals("PICK"), said());
        shot("mask-12-pick");
        click(HIT);
        rest(6);
        check("and it does", mix().equals(List.of(Blocks.MOSS_BLOCK, Blocks.OAK_STAIRS)), mix());
        check("then it says that it takes it out", said().equals("DROP"), said());
        shot("mask-13-drop");
        int n = drawn();
        undo();
        check("one step back takes out only that", mix().equals(List.of(Blocks.MOSS_BLOCK)) && drawn() == n, mix() + ", " + drawn() + " of " + n);
        tap(code("key.runo.clear"));
        rest(4);
        KeysScene.anew();
        check("with nothing drawn it opens what turns into what", KeysScene.rows(false).contains("pairs"), KeysScene.rows(false));
    }

    /** The same hand around a house of every other kind of village. */
    private static void others() {
        int i = 1;
        for (var kind : List.of("desert", "savanna", "taiga", "snowy")) {
            var houses = village(kind, 400 + 300 * i++, 400);
            check("a village of the " + kind, houses.size() > 1, houses.size());
            page(Page.MOSS);
            mix(Blocks.MOSS_BLOCK);
            for (int k = 0; k < Math.min(2, houses.size()); k++) {
                var b = houses.get(k);
                var before = land(b, 16);
                around(b);
                over(kind + " " + k, before);
                corner(b, 9);
                clean();
                shot("mask-14-" + kind + "-" + k);
                tap(code("key.runo.clear"));
                rest(6);
            }
        }
    }

    // ---- in every language

    static void words() {
        fresh(BAR);
        int g = Land.height(0, 0), was = game(() -> MC.options.guiScale().get());
        scale(4);
        mix(Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT);
        server(() -> {
            data().pairs = Pairs.NONE.with(Blocks.GRASS_BLOCK, Pairs.MIX).with(Blocks.OAK_STAIRS, Blocks.STONE_BRICK_STAIRS).with(Blocks.SAND, Blocks.GRAVEL);
            Grimoire.act(me(), runo.net.ToServer.Action.PAIRS, 0);
        });
        page(Page.MOSS);
        hover(-6, g + 8, -12, 0.5, g, -4.5);
        at(0.5, -4.5, 6);
        click(USE);
        rest(6);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            put(-6, 0, Blocks.OAK_STAIRS);
            clean();
            shot("mask-w0-" + code);
            put(4, -5, Blocks.OAK_STAIRS);
            shot("mask-w1-" + code);
            put(-6, 0, Blocks.OAK_STAIRS);
            down(code("key.runo.mode"));
            for (int i = 0; i < 9; i++) again(code("key.runo.mode"));
            wheel(-6);
            rest(5);
            shot("mask-w2-" + code);
            wheel(6);
            up(code("key.runo.mode"));
            rest(4);
            leaf();
            game(() -> { // the slip of what is in the hand: the drawing comes first
                var m = BookScreen.class.getDeclaredMethod("go", Class.forName("runo.client.Slips$Slip"));
                m.setAccessible(true);
                for (var s : (List<?>) field(MC.screen, "slip")) if (field(s, "kind").toString().equals("TOOL")) m.invoke(MC.screen, s);
                return null;
            });
            rest(16);
            point(4, 4);
            rest(2);
            shot("mask-w3-" + code);
            row(Blocks.GRASS_BLOCK, HIT);
            shot("mask-w4-" + code);
            press(157 + 10, 12 + 4); // the title leads to where the guide tells it
            rest(50);
            shot("mask-w5-" + code);
            close();
        }
        game(() -> Words.choose("game"));
        scale(was);
        tap(code("key.runo.clear"));
        rest(4);
    }

    private static void scale(int s) {
        game(() -> {
            MC.options.guiScale().set(s);
            MC.resizeDisplay();
        });
        rest(6);
    }
}
