package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** A hill goes to terraces under the hand, of each height there is, and then all of it at once between the stakes. */
final class TerraceScene {
    private static final Page[] BAR = {Page.PLAIN, Page.STAKE, Page.MOSS, Page.PLATE};

    private TerraceScene() {}

    /** The top of the land as it is drawn. */
    private static int top(int x, int z, int from) {
        for (int y = from; y > from - 80; y--) {
            var at = new BlockPos(x, y, z);
            net.minecraft.world.level.block.state.BlockState s = null;
            for (var d : data().drafts) if (d != null && d.map.get(at.asLong()) != null) s = d.map.get(at.asLong());
            if (!(s == null ? level().getBlockState(at) : s).isAir()) return y;
        }
        return from - 80;
    }

    private static int loose(int g, int from, int step, int r) {
        return server(() -> {
            int n = 0;
            for (int x = 4 - r; x <= 4 + r; x++) for (int z = 10 - r; z <= 10 + r; z++) if (Math.hypot(x - 4, z - 10) <= r && Math.floorMod(top(x, z, g + 40) - from, step) != 0) n++;
            return n;
        });
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(4, 8);
        server(() -> {
            for (int x = -22; x <= 30; x++)
                for (int z = -14; z <= 34; z++) {
                    double r = Math.hypot((x - 4) / 1.25, z - 10) + 1.2 * Math.sin(x * 0.35) + 1.2 * Math.cos(z * 0.3);
                    int top = (int) Math.round(g + 17 * Math.exp(-r * r / 110));
                    for (int y = g - 14; y <= g + 34; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                }
            me().getInventory().setItem(0, book(2)); // the fast one
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, i > 24 ? ItemStack.EMPTY : new ItemStack(i < 18 ? Items.DIRT : Items.GRASS_BLOCK, 64));
        });
        hover(4, g + 22, -20, 4, g + 7, 6);
        page(Page.PLAIN);
        while ((int) kept("Gesture", "plain") != 0) tap(code("key.runo.mode")); // whatever way the scene before left it in
        rest(20);
        shot("terrace-0-level");
        down(sneak());
        rest(3);
        wheel(5);
        up(sneak());
        hover(4, g + 22, -20, 4, g + 7, 6);
        for (int i = 1; i <= 6; i++) {
            tap(code("key.runo.mode"));
            rest(12);
            check("a tap goes on, " + i, (int) kept("Gesture", "plain") == i, kept("Gesture", "plain"));
            shot("terrace-1-way-" + i);
        }
        for (int i = 0; i < 5; i++) tap(code("key.runo.mode")); // round to the steps of 4
        tap(code("key.runo.mode"));
        rest(6);
        check("and round again", (int) kept("Gesture", "plain") == 5, kept("Gesture", "plain"));
        down(sneak());
        rest(3);
        tap(code("key.runo.mode"));
        rest(3);
        up(sneak());
        check("with sneak it goes back", (int) kept("Gesture", "plain") == 4, kept("Gesture", "plain"));
        hover(4, g + 22, -20, 4, g + 7, 4);
        int from = aim().getY();
        button(USE, true);
        look(-3, g + 6, 7, 10);
        look(10, g + 6, 8, 12);
        look(4, g + 16, 10, 10);
        button(USE, false);
        rest(12);
        int bad = loose(g, from, 3, 6);
        check("everything under the hand is on a step", drawn() > 100 && bad == 0, drawn() + ", loose " + bad);
        shot("terrace-2-swept");
        int once = drawn();
        look(4, g + 7, 6, 6);
        click(USE);
        rest(12);
        tap(code("key.runo.undo"));
        check("one undo takes one sweep", until(30, () -> drawn() == once), drawn() + " of " + once);
        tap(code("key.runo.clear"));
        rest(6);
        // Between the stakes, the whole hill with one click.
        server(() -> {
            data().selection = new net.minecraft.world.level.levelgen.structure.BoundingBox(-18, g - 3, -10, 26, g + 28, 30);
            data().selectionDim = level().dimension().location().toString();
            data().changed();
        });
        look(4, g + 7, 6, 6);
        rest(12);
        from = aim().getY();
        shot("terrace-3-marked");
        click(USE);
        rest(14);
        bad = loose(g, from, 3, 14);
        check("the whole hill at once", drawn() > 400 && bad == 0, drawn() + ", loose " + bad);
        shot("terrace-4-hill");
        tap(code("key.runo.execute"));
        check("it gets built", finish(2400) && until(20, () -> drawn() == 0), drawn() + " left");
        rest(16);
        shot("terrace-5-done");
        hover(-16, g + 12, -8, 4, g + 6, 8);
        rest(10);
        shot("terrace-6-side");
        MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        rest(16);
        shot("terrace-7-seen");
        MC.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        down(sneak());
        rest(3);
        wheel(-5); // as it was, for the next scene
        up(sneak());
        while ((int) kept("Gesture", "plain") != 0) tap(code("key.runo.mode"));
    }
}
