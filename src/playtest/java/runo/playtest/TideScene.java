package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;
import runo.core.Tide;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The tide, with the mouse: a valley is filled as far as its rim, raised, dried, and half of it walled off. */
final class TideScene {
    private static final Page[] BAR = {Page.TIDE, Page.STAKE, Page.WELL};
    private static final int R = 20;

    private TideScene() {}

    private static Tide tide() {
        return (Tide) kept("Gesture", "tide");
    }

    /** Blocks of water in the valley, and how many of them would run. */
    private static int[] wet(int g) {
        return server(() -> {
            int all = 0, moving = 0;
            for (var p : BlockPos.betweenClosed(4 - R, g - 14, 4 - R, 4 + R, g + 6, 4 + R)) {
                var f = level().getBlockState(p).getFluidState();
                if (f.isEmpty()) continue;
                all++;
                if (!f.isSource()) moving++;
            }
            return new int[]{all, moving};
        });
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0), rim = g + 1, low = g - 2;
        // A valley with uneven sides and one place in its rim that is lower.
        server(() -> {
            for (int x = 4 - R; x <= 4 + R; x++)
                for (int z = 4 - R; z <= 4 + R; z++) {
                    double a = Math.atan2(z - 4, x - 4), r = Math.hypot(x - 4, z - 4) / (1 + 0.12 * Math.sin(3 * a) + 0.07 * Math.sin(5 * a + 1));
                    int top = r > 15 ? rim : (int) Math.round(g - 11 + 12 * Math.pow(r / 15, 2.2));
                    if (x > 4 && Math.abs(z - 6) <= 1) top = Math.min(top, low);
                    for (int y = g - 16; y <= g + 22; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : y > top - 3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), 2 | 16);
                }
            me().getInventory().setItem(0, book(2)); // the fast one
            me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
        });
        hover(4, g + 13, -17, 4, g - 6, 5);
        page(Page.TIDE);
        rest(24);
        shot("tide-0-in-hand");
        // The far side of the valley, well under the rim: from here nothing has to be held down to see what would happen.
        int z = 4;
        while (server(() -> level().getBlockState(new BlockPos(4, g - 6, 4)).isAir()) && z < 4 + R && level().getBlockState(new BlockPos(4, g - 6, z)).isAir()) z++;
        look(4, g - 6, z, 5);
        rest(12);
        var t = tide();
        check("it is seen before a click", t != null && t.level == g - 6 && t.gate == null && size() > 60, t == null ? null : t.level - g + ", " + size());
        shot("tide-1-seen");
        // Held, and looked up: higher, until it would run out.
        button(USE, true);
        rest(3);
        wheel(5);
        rest(8);
        t = tide();
        check("the wheel raises it, as far as the lower place of the rim", t != null && t.level == low && t.asked == g - 1 && t.gate != null, t == null ? null : t.level - g + " of " + (t.asked - g) + ", " + t.gate);
        check("which is where it is marked", t != null && t.gate != null && t.gate.getX() > 14 && Math.abs(t.gate.getZ() - 6) <= 1, t == null ? null : t.gate);
        shot("tide-2-raised");
        int seen = size();
        button(USE, false);
        rest(12);
        int all = drawn();
        check("it is drawn as high as it was seen", all > 300 && all == seen, all + " of " + seen);
        shot("tide-3-drawn");
        // The other button takes all of it back.
        look(4, g - 11, 4, 5);
        button(HIT, true);
        rest(6);
        button(HIT, false);
        rest(8);
        check("the other button takes it back whole", drawn() == 0, drawn());
        look(4, g - 6, z, 5);
        rest(6);
        button(USE, true);
        rest(3);
        wheel(5);
        rest(6);
        button(USE, false);
        rest(12);
        check("and it is drawn again", drawn() == all, drawn());
        tap(code("key.runo.execute"));
        rest(40);
        shot("tide-4-rising");
        check("it is done", finish(2400), "still working");
        check("all of it", drawn() == 0, drawn());
        rest(30);
        var w = wet(g);
        check("water where it was drawn, and still", w[0] == all && w[1] == 0, w[0] + " of " + all + ", " + w[1] + " moving");
        shot("tide-5-lake");

        // Pointed at the bottom, through the water: it goes.
        look(4, g - 11, 4, 5);
        rest(10);
        t = tide();
        check("under water it dries", t != null && t.falls && t.dam.isEmpty() && size() == all, t == null ? null : t.falls + ", " + size());
        shot("tide-6-dries");
        // Only the half between the stakes, with a wall.
        server(() -> {
            data().selection = new net.minecraft.world.level.levelgen.structure.BoundingBox(4, g - 14, 4 - R, 4 + R, g + 6, 4 + R);
            data().selectionDim = level().dimension().location().toString();
            data().changed();
        });
        rest(8);
        look(5, g - 11, 4, 5);
        rest(10);
        t = tide();
        check("between the stakes only that much, and a wall", t != null && t.falls && t.dam.size() > 30, t == null ? null : t.falls + ", " + t.dam.size());
        click(USE);
        rest(12);
        shot("tide-7-half");
        tap(code("key.runo.execute"));
        check("it is done", finish(2400), "still working");
        check("all of it", drawn() == 0, drawn());
        rest(40);
        var half = wet(g);
        check("half of the lake is dry, and the other half stays", half[0] < all * 0.7 && half[0] > all * 0.3 && half[1] == 0, half[0] + " of " + all + ", " + half[1] + " moving");
        shot("tide-8-wall");
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("tide-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        // Undone: the lake is whole again.
        tap(code("key.runo.undo"));
        rest(5);
        tap(code("key.runo.undo"));
        check("it is undone", finish(2400), "still working");
        rest(30);
        w = wet(g);
        check("and the lake is whole again", w[0] == all && w[1] == 0, w[0] + " of " + all + ", " + w[1] + " moving");
    }

    private static int size() {
        return ((runo.core.BlockMap) kept("Gesture", "ghost")).size();
    }
}
