package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The rain, with the mouse: gullies on a hill, and a wall of earth that comes down. */
final class RainScene {
    private static final Page[] BAR = {Page.RAIN, Page.WIND, Page.MOUNTAIN};

    private RainScene() {}

    private static int[] sides() {
        return server(() -> {
            var m = data().drafts[0] == null ? null : data().drafts[0].map;
            if (m == null) return new int[2];
            int out = 0, in = 0;
            for (var e : m.cells.long2ObjectEntrySet()) {
                boolean was = !level().getBlockState(BlockPos.of(e.getLongKey())).canBeReplaced(), is = !e.getValue().isAir();
                if (was && !is) out++;
                if (!was && is) in++;
            }
            return new int[]{out, in};
        });
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        // A steep hill of its own, bare, so that what the water does can be seen.
        server(() -> {
            for (int x = -14; x <= 22; x++)
                for (int z = -14; z <= 22; z++) {
                    int top = g - 2 + (int) Math.round(15 * Math.exp(-(Math.pow(x - 4, 2) + Math.pow(z - 4, 2)) / 75.0));
                    for (int y = g - 6; y <= g + 22; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : y > top - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), 2 | 16);
                }
        });
        int peak = g + 13;
        hover(-14, g + 17, -14, 4, g + 7, 4);
        page(Page.RAIN);
        rest(24);
        shot("rain-0-in-hand");
        look(4, peak - 2, 3, 5);
        button(USE, true);
        rest(40);
        shot("rain-1-raining");
        rest(30);
        button(USE, false);
        rest(10);
        var s = sides();
        check("it carves", s[0] > 40, s[0]);
        check("and what goes is what comes", s[0] == s[1], s[0] + " and " + s[1]);
        shot("rain-2-drawn");
        // To the storm with a tap.
        tap(code("key.runo.mode"));
        rest(4);
        check("the key makes it a storm", (int) kept("Gesture", "rain") == 2, kept("Gesture", "rain"));
        button(USE, true);
        rest(50);
        shot("rain-3-storm");
        button(USE, false);
        rest(10);
        var more = sides();
        check("which carves deeper", more[0] > s[0] && more[0] == more[1], more[0] + " and " + more[1]);
        down(code("key.runo.mode"));
        rest(12);
        shot("rain-4-fan");
        up(code("key.runo.mode"));
        rest(4);
        tap(code("key.runo.execute"));
        rest(40);
        shot("rain-5-working");
        check("it is done", finish(2400), "still working");
        check("all of it", drawn() == 0, drawn());
        rest(40);
        shot("rain-6-gullies");

        // A cliff, and a landslide.
        server(() -> {
            for (int x = -14; x <= 22; x++)
                for (int z = -14; z <= 22; z++) {
                    int top = x + z > 8 ? g + 8 : g - 2;
                    for (int y = g - 6; y <= g + 22; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                }
        });
        tap(code("key.runo.mode"));
        rest(4);
        look(5, g + 9, 5, 5);
        button(USE, true);
        rest(30);
        shot("rain-7-landslide");
        rest(60);
        button(USE, false);
        rest(10);
        s = sides();
        check("the wall comes down", s[0] > 60 && s[0] == s[1], s[0] + " and " + s[1]);
        shot("rain-8-slope");
        tap(code("key.runo.undo"));
        rest(5);
        check("one step back", drawn() == 0, drawn());
        for (int i = 0; i < 2; i++) {
            tap(code("key.runo.mode"));
            rest(3);
        }
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("rain-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(2);
    }
}
