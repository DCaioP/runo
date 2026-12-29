package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import runo.book.Page;
import runo.net.Net;
import runo.net.ToServer;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The Memory Plate as a brush: a tree of one's own all over the hills, thick and thin, and made. */
final class GroveScene {
    private static final Page[] BAR = {Page.PLATE, Page.STAKE, Page.SEED};

    private GroveScene() {}

    private static void put(int x, int y, int z, Block b) {
        level().setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2 | 16);
    }

    private static int sown() {
        return ((List<?>) kept("Gesture", "spots")).size();
    }

    private static void way(int i) {
        game(() -> {
            var f = Class.forName("runo.client.Gesture").getDeclaredField("grove");
            f.setAccessible(true);
            f.setInt(null, i);
            return 0;
        });
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -34; x <= 34; x++)
                for (int z = -26; z <= 34; z++) {
                    int h = g + Math.max(0, (int) Math.round(2.6 * Math.sin((x + 20) * 0.16) + 1.5 * Math.cos(z * 0.2)));
                    for (int y = g - 6; y <= g + 24; y++) put(x, y, z, y > h ? Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                }
            for (int x = -26; x <= -18; x++) for (int z = -14; z <= -6; z++) for (int y = g - 1; y <= g + 24; y++) put(x, y, z, y > g ? Blocks.AIR : Blocks.GRASS_BLOCK);
            // A fir nobody grows from a sapling: seven high, five wide.
            for (int y = 1; y <= 6; y++) put(-22, g + y, -10, Blocks.SPRUCE_LOG);
            for (int y = 3; y <= 7; y++) {
                int r = y == 7 ? 0 : y % 2 == 1 ? 2 : 1;
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if ((x != 0 || z != 0 || y == 7) && Math.abs(x) + Math.abs(z) <= r + (r == 2 ? 1 : 0)) put(-22 + x, g + y, -10 + z, Blocks.MOSS_BLOCK);
            }
            for (int x = 6; x <= 12; x++) for (int z = 8; z <= 14; z++) for (int y = g - 1; y <= g + 9; y++) put(x, y, z, y <= g + 3 ? Blocks.OAK_PLANKS : Blocks.AIR); // a house stands there
            me().getInventory().setItem(0, book(2));
            for (int i = 9; i < 14; i++) me().getInventory().setItem(i, new ItemStack(i < 11 ? Items.SPRUCE_LOG : Items.MOSS_BLOCK, 64));
        });
        hover(-10, g + 17, -20, -8, g, 6);
        Net.toServer(new ToServer.Select(new BoundingBox(-24, g + 1, -12, -20, g + 7, -8)));
        page(Page.PLATE);
        rest(8);
        click(HIT);
        check("the fir is remembered", until(20, () -> data().plan != null && data().plan.blocks.size() > 30), data().plan);
        int one = data().plan.blocks.size();
        // The key goes past the turns, to the wood.
        for (int i = 0; i < 4; i++) {
            tap(code("key.runo.mode"));
            rest(3);
        }
        check("after the turns comes the wood", (int) kept("Gesture", "grove") == 1, kept("Gesture", "grove"));
        look(2, g + 1, 6, 6);
        rest(8);
        int[] n = new int[3];
        for (int i = 0; i < 3; i++) {
            rest(10);
            n[i] = sown();
            shot("grove-" + i + "-way");
            tap(code("key.runo.mode"));
            rest(4);
        }
        check("fewer and fewer", n[0] > n[1] && n[1] > n[2] && n[2] >= 1, n[0] + ", " + n[1] + ", " + n[2]);
        check("and round again", (int) kept("Gesture", "grove") == 0, kept("Gesture", "grove"));
        way(2);
        rest(4);
        int was = sown();
        down(sneak());
        rest(3);
        for (int i = 0; i < 4; i++) wheel(1);
        rest(2);
        up(sneak());
        hover(-10, g + 17, -20, 2, g + 1, 6);
        rest(6);
        check("the wheel makes the brush wider", sown() > was, was + " to " + sown());
        for (int i = 0; i < 4; i++) {
            down(sneak());
            rest(3);
            wheel(-1);
            up(sneak());
        }
        hover(-10, g + 17, -20, -6, g + 1, 0);
        rest(4);
        // Held and moved over the land.
        button(USE, true);
        rest(3);
        look(10, g + 1, 2, 14);
        shot("grove-3-brush");
        look(8, g + 1, 18, 14);
        look(-6, g + 1, 16, 14);
        button(USE, false);
        rest(10);
        shot("grove-4-drawn");
        int all = drawn();
        check("a wood is drawn", all >= 5 * one * 0.8, all + " blocks, of " + one + " each");
        check("nothing in the house", server(() -> data().drafts[0].map.cells.keySet().stream().noneMatch(k -> {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            return x >= 6 && x <= 12 && z >= 8 && z <= 14 && y <= g + 3;
        })), "a tree in it");
        tap(code("key.runo.undo"));
        rest(5);
        check("one sweep is one step", drawn() == 0, drawn());
        look(-4, g + 1, 4, 6);
        rest(6);
        click(USE);
        rest(8);
        int few = drawn();
        check("a click sows where the brush is", few > 0 && few <= all, few);
        server(() -> {
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, new ItemStack(i < 16 ? Items.SPRUCE_LOG : Items.MOSS_BLOCK, 64));
        });
        tap(code("key.runo.execute"));
        check("they are made", finish(1200) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(10);
        shot("grove-5-made");
        way(0);
        rest(2);
    }
}
