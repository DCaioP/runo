package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;
import runo.core.Op;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The five mountains, pulled up one by one with the mouse; and the crater, dug for good. */
final class HeapScene {
    private static final Page[] BAR = {Page.MOUNTAIN, Page.MOSS, Page.WIND};
    private static final String[] NAMES = {"peak", "range", "mesa", "dune", "crater"};

    private HeapScene() {}

    /** The top of the land as it is drawn, over the height it was made with. */
    private static int over(int x, int z, int g) {
        return server(() -> {
            for (int y = g + 60; y > g - 40; y--) {
                var at = new BlockPos(x, y, z);
                net.minecraft.world.level.block.state.BlockState s = null;
                for (var d : data().drafts) if (d != null && d.map.get(at.asLong()) != null) s = d.map.get(at.asLong());
                if (!(s == null ? level().getBlockState(at) : s).isAir()) return y - g;
            }
            return -99;
        });
    }

    /** The highest near the line of a range that goes through the middle, for it winds. */
    private static int crest(int x, int g) {
        int top = -99;
        for (int z = 2; z <= 6; z++) top = Math.max(top, over(x, z, g));
        return top;
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -34; x <= 34; x++)
                for (int z = -26; z <= 34; z++)
                    for (int y = g - 14; y <= g + 30; y++) level().setBlock(new BlockPos(x, y, z), (y > g ? Blocks.AIR : y == g ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
            me().getInventory().setItem(0, book(2)); // the fast one
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, new ItemStack(i < 23 ? Items.COBBLESTONE : Items.DIRT, 64));
        });
        hover(0, g + 17, -30, 0, g, 4);
        page(Page.MOUNTAIN);
        rest(16);
        for (int i = 0; i < 5; i++) {
            check("the way of the " + NAMES[i], (int) kept("Gesture", "heap") == i, kept("Gesture", "heap"));
            look(0.5, g + 1, 4.5, 5);
            rest(6);
            shot("heaps-" + i + "-aim");
            button(USE, true);
            rest(2);
            look(0.5, g + 15, 4.5, 14);
            rest(4);
            shot("heaps-" + i + "-pull");
            var high = kept("Gesture", "pull");
            button(USE, false);
            rest(14);
            shot("heaps-" + i + "-drawn");
            int mid = over(0, 4, g), left = crest(9, g), right = crest(-9, g), far = over(0, 13, g), close = over(0, -5, g);
            String all = "middle " + mid + ", sides " + left + " and " + right + ", ahead " + far + ", behind " + close + ", pulled " + high;
            check("the " + NAMES[i] + " is drawn", drawn() > 200, drawn());
            check("and the shape of a " + NAMES[i], switch (i) {
                case Op.RANGE -> mid > 6 && left + right > far + close + 4;
                case Op.MESA -> mid > 6 && over(4, 4, g) >= mid - 1 && over(-4, 4, g) >= mid - 1 && far < mid / 2;
                case Op.DUNE -> mid > 6 && over(0, 8, g) < over(0, 0, g) - 1 && over(0, 1, g) >= mid - 5;
                case Op.CRATER -> mid < 0 && over(7, 4, g) > 3 && over(-7, 4, g) > 3;
                default -> mid > 6 && Math.abs(mid - over(0, 5, g)) < 5;
            }, all);
            if (i < 4) {
                tap(code("key.runo.clear"));
                rest(6);
                tap(code("key.runo.mode"));
                rest(12);
            }
        }
        // From another side the range lies another way.
        tap(code("key.runo.execute"));
        check("the crater gets dug", finish(3000) && until(20, () -> drawn() == 0), drawn() + " left");
        rest(12);
        shot("heaps-5-dug");
        for (int i = 0; i < 2; i++) tap(code("key.runo.mode"));
        check("round again", (int) kept("Gesture", "heap") == 1, kept("Gesture", "heap"));
        hover(-32, g + 17, 22, -14, g, 22);
        rest(6);
        shot("heaps-6-turned");
        button(USE, true);
        rest(2);
        look(-14, g + 12, 22, 12);
        rest(4);
        button(USE, false);
        rest(14);
        int across = over(-14, 14, g) + over(-14, 30, g), along = over(-22, 22, g) + over(-6, 22, g);
        check("it lies across the way one looks", across > along + 3, across + " and " + along);
        shot("heaps-7-range");
        tap(code("key.runo.clear"));
        while ((int) kept("Gesture", "heap") != 0) tap(code("key.runo.mode"));
    }
}
