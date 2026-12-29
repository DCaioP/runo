package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;
import runo.core.Plants;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The seed, with the mouse: a meadow, plants picked by hand and from the list, and saplings. */
final class SeedScene {
    private static final Page[] BAR = {Page.SEED, Page.MOSS, Page.PLAIN, Page.WIND};

    private SeedScene() {}

    private static void at(double x, double z, int ticks) {
        look(x, Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1, z, ticks);
    }

    private static int sown() {
        return server(() -> (int) data().drafts[0].map.cells.values().stream().filter(Plants::isPlant).count());
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) for (int y = Land.height(x, z) + 2; y > Land.height(x, z); y--) if (Plants.isPlant(level().getBlockState(new BlockPos(x, y, z)))) level().setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            for (int i = 0; i < 4; i++) me().getInventory().setItem(20 + i, new ItemStack(Items.BONE_MEAL, 64));
            me().getInventory().setItem(24, new ItemStack(Items.OAK_SAPLING, 32));
            level().setBlock(new BlockPos(-6, Land.height(-6, -7) + 1, -7), Blocks.ALLIUM.defaultBlockState(), 2);
            level().setBlock(new BlockPos(-4, Land.height(-4, -7) + 1, -7), Blocks.GRASS.defaultBlockState(), 2);
        });
        hover(-12, g + 11, -12, 0.5, g, 0.5);
        page(Page.SEED);
        rest(20);
        shot("seed-0-in-hand");
        at(-3.5, 1.5, 6);
        button(USE, true);
        for (double[] w : new double[][]{{1, 0}, {4, 3}, {7, -1}}) at(w[0], w[1], 6);
        shot("seed-1-sowing");
        button(USE, false);
        rest(8);
        int some = sown();
        check("a meadow comes up", some > 25 && some == drawn(), some + " of " + drawn());
        shot("seed-2-drawn");
        at(1, 0.5, 5);
        rest(3);
        click(HIT);
        rest(6);
        // The button takes back what was drawn only where something was; the pointer may be between two plants.
        for (int i = 0; i < 4 && sown() == some; i++) {
            at(1 + i, 1.5, 4);
            click(HIT);
            rest(5);
        }
        check("the other button takes some of it back", sown() < some, sown() + " of " + some);
        server(() -> {
            data().plants.clear();
            data().changed();
        });
        int all = sown();
        tap(code("key.runo.execute"));
        rest(30);
        shot("seed-3-growing");
        check("it is planted", finish(1200), "still working");
        check("all of it", all > 0 && drawn() == 0, all + ", " + drawn());
        rest(50);
        shot("seed-4-grown");

        // Picked by hand: a flower, and short grass, which other tools go through.
        look(-5.5, Land.height(-6, -7) + 1.4, -6.5, 6);
        rest(3);
        click(HIT);
        rest(5);
        check("a flower is picked", server(() -> data().plants.size() == 1 && data().plants.get(0).is(Blocks.ALLIUM)), server(() -> data().plants));
        look(-3.5, Land.height(-4, -7) + 1.4, -6.5, 6);
        rest(3);
        click(HIT);
        rest(5);
        check("and so is grass", server(() -> data().plants.size() == 2 && data().plants.get(1).is(Blocks.GRASS)), server(() -> data().plants));
        shot("seed-5-picked");
        // How much: the key goes on, and sowing thicker gives more.
        tap(code("key.runo.mode"));
        rest(4);
        check("the key sows thicker", (int) kept("Gesture", "sown") == 2, kept("Gesture", "sown"));
        down(code("key.runo.mode"));
        rest(12);
        shot("seed-6-fan");
        up(code("key.runo.mode"));
        rest(4);
        // From the list.
        down(sneak());
        rest(2);
        tap(code("key.runo.mode"));
        up(sneak());
        rest(14);
        check("the list of plants opens", game(() -> MC.screen != null), null);
        shot("seed-7-list");
        check("with everything that can be sown", ((java.util.List<?>) game(() -> {
            try {
                var c = MC.screen.getClass().getDeclaredField("choosing");
                c.setAccessible(true);
                var f = c.get(MC.screen).getClass().getDeclaredField("found");
                f.setAccessible(true);
                return f.get(c.get(MC.screen));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        })).size() > 30, null);
        game(() -> MC.setScreen(null));
        rest(10);
        server(() -> {
            data().plants.clear();
            data().plants.add(Blocks.OAK_SAPLING.defaultBlockState());
            data().changed();
        });
        hover(-12, g + 13, -12, 3, g, 3);
        rest(4);
        at(4, 5, 5);
        down(sneak());
        rest(3);
        for (int i = 0; i < 4; i++) wheel(1);
        rest(2);
        up(sneak());
        hover(-12, g + 13, -12, 4, g, 5);
        rest(4);
        click(USE);
        rest(8);
        int trees = sown();
        check("saplings keep their distance", trees >= 3 && trees < 25, trees);
        shot("seed-8-saplings");
        tap(code("key.runo.undo"));
        rest(5);
        check("one step back", drawn() == 0, drawn());
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("seed-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(2);
    }

    /** The other side of it: the blade. */
    static void reap() {
        fresh(BAR);
        int g = Land.height(0, 0);
        int[][] trees = {{2, 2}, {5, -2}, {-2, 4}};
        server(() -> {
            for (var t : trees) {
                int y = Land.height(t[0], t[1]);
                var p = new BlockPos(t[0], y, t[1]);
                for (var q : BlockPos.betweenClosed(p.offset(-2, 4, -2), p.offset(2, 6, 2)))
                    level().setBlock(q, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, Math.max(1, Math.abs(q.getX() - t[0]) + Math.abs(q.getZ() - t[1]))), 2);
                for (int i = 1; i < 6; i++) level().setBlock(p.above(i), Blocks.OAK_LOG.defaultBlockState(), 2);
            }
            for (int x = -4; x < 9; x++) for (int z = -4; z < 9; z++) {
                var p = new BlockPos(x, Land.height(x, z) + 1, z);
                if ((x * 5 + z * 3) % 4 == 0 && level().getBlockState(p).isAir()) level().setBlock(p, ((x + z) % 3 == 0 ? Blocks.POPPY : Blocks.GRASS).defaultBlockState(), 2);
            }
        });
        hover(-12, g + 13, -12, 2.5, g, 2.5);
        page(Page.SEED);
        rest(10);
        // To the fourth way with the fan, as a number.
        down(code("key.runo.mode"));
        rest(12);
        tap(MC.options.keyHotbarSlots[3]);
        rest(6);
        shot("reap-0-fan");
        up(code("key.runo.mode"));
        rest(12);
        check("the fourth way cuts", (int) kept("Gesture", "sown") == 3, kept("Gesture", "sown"));
        for (int i = 0; i < 4; i++) {
            down(sneak());
            rest(3);
            wheel(1);
            up(sneak());
        }
        rest(12);
        hover(-12, g + 13, -12, 2.5, g, 2.5);
        shot("reap-1-in-hand");
        at(-1, -1, 5);
        button(USE, true);
        at(2.5, 0, 6);
        shot("reap-2-cutting");
        at(1, 3, 6);
        button(USE, false);
        rest(8);
        int plants = drawn();
        check("the plants are to go, and no tree", plants > 6 && server(() -> data().drafts[0].map.cells.keySet().longStream().noneMatch(k -> level().getBlockState(BlockPos.of(k)).is(Blocks.OAK_LOG))), plants);
        shot("reap-3-plants");
        tap(code("key.runo.mode"));
        rest(6);
        at(2.5, 1, 5);
        click(USE);
        rest(8);
        int all = drawn();
        check("and now the trees", all > plants + 60, plants + " to " + all);
        shot("reap-4-trees");
        tap(code("key.runo.execute"));
        rest(40);
        shot("reap-5-falling");
        check("it is done", finish(1600), "still working");
        check("nothing stands there", server(() -> level().getBlockState(new BlockPos(2, Land.height(2, 2) + 1, 2)).isAir()), null);
        check("the wood is in the bag", server(() -> me().getInventory().countItem(Items.OAK_LOG)) >= 5, server(() -> me().getInventory().countItem(Items.OAK_LOG)));
        rest(40);
        shot("reap-6-done");
        tap(code("key.runo.mode")); // round to the first, and the blade goes in
        rest(20);
        check("round to sowing", (int) kept("Gesture", "sown") == 0, kept("Gesture", "sown"));
        shot("reap-7-folded");
        tap(code("key.runo.mode")); // as it was, for the next scene
        rest(2);
    }
}
