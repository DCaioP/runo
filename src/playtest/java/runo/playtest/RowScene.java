package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.net.Net;
import runo.net.ToServer;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The Memory Plate held and dragged: a row, a field of them, over uneven land, all level, and up a wall. */
final class RowScene {
    private static final Page[] BAR = {Page.PLATE, Page.STAKE, Page.PLAIN};

    private RowScene() {}

    private static void put(int x, int y, int z, Block b) {
        level().setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2 | 16);
    }

    private static int laid() {
        return ((List<?>) kept("Gesture", "spots")).size();
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -34; x <= 34; x++)
                for (int z = -26; z <= 34; z++) {
                    int h = g + (z > 10 ? 0 : Math.max(0, (int) Math.round(2.4 * Math.sin((x + 20) * 0.22))) * (z < 4 ? 1 : 0));
                    for (int y = g - 6; y <= g + 24; y++) put(x, y, z, y > h ? Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                }
            for (int x = -20; x <= 20; x++) for (int y = 1; y <= 14; y++) put(x, g + y, 30, Blocks.STONE_BRICKS); // a wall to put windows on
            // A lamp post on a foot, three wide.
            for (int x = -23; x <= -21; x++) for (int z = 5; z <= 7; z++) put(x, g + 1, z, x == -22 && z == 6 ? Blocks.COBBLESTONE : Blocks.COBBLESTONE_SLAB);
            for (int y = 2; y <= 4; y++) put(-22, g + y, 6, Blocks.OAK_FENCE);
            put(-22, g + 5, 6, Blocks.GLOWSTONE);
            me().getInventory().setItem(0, book(2));
            for (int i = 9; i < 14; i++) me().getInventory().setItem(i, new ItemStack(List.of(Items.COBBLESTONE, Items.COBBLESTONE_SLAB, Items.OAK_FENCE, Items.GLOWSTONE, Items.COBBLESTONE_SLAB).get(i - 9), 64));
        });
        hover(-4, g + 12, -14, -4, g, 6);
        Net.toServer(new ToServer.Select(new BoundingBox(-23, g + 1, 5, -21, g + 5, 7)));
        page(Page.PLATE);
        rest(8);
        click(HIT);
        check("the lamp post is remembered", until(20, () -> data().plan != null && data().plan.blocks.size() == 13), data().plan);
        // One click is still one.
        look(-16.5, g + 1, 6.5, 6);
        rest(6);
        click(USE);
        rest(6);
        check("a click draws one", drawn() == 13, drawn());
        tap(code("key.runo.undo"));
        rest(4);
        // Held and dragged, there are more of them.
        button(USE, true);
        rest(2);
        look(8.5, g + 1, 7.2, 16);
        rest(4);
        int close = laid();
        check("they stand side by side", close == 9, close);
        shot("row-0-close");
        wheel(1);
        wheel(1);
        wheel(1);
        rest(4);
        check("the wheel sets them apart", laid() == 5 && (int) kept("Gesture", "gap") == 3, laid() + ", " + kept("Gesture", "gap"));
        check("and turns no page", server(() -> data().page) == 0, server(() -> data().page));
        shot("row-1-apart");
        button(USE, false);
        rest(8);
        check("what is let go is drawn", drawn() == 5 * 13, drawn());
        shot("row-2-drawn");
        tap(code("key.runo.undo"));
        rest(4);
        check("and is one step", drawn() == 0, drawn());
        // To the side too, over the hills.
        look(-18.5, g + 1, -5.5, 8);
        button(USE, true);
        rest(2);
        look(7.5, g + 1, 7.5, 16);
        rest(4);
        shot("row-3-field");
        int[] n = game(() -> {
            var m = Class.forName("runo.client.Gesture").getDeclaredMethod("rowCount");
            m.setAccessible(true);
            return (int[]) m.invoke(null);
        });
        check("several rows", n[0] >= 4 && n[1] >= 3 && laid() == n[0] * n[1], n[0] + " by " + n[1]);
        button(USE, false);
        rest(8);
        int high = server(() -> data().drafts[0].map.cells.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0)), low = server(() -> data().drafts[0].map.cells.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0));
        check("each on the land under it", high > g + 5 && low == g + 1, (low - g) + " to " + (high - g));
        shot("row-4-hills");
        tap(code("key.runo.undo"));
        rest(4);
        look(-18.5, g + 1, 0.5, 8);
        button(USE, true);
        rest(2);
        down(sneak());
        look(7.5, g + 1, 0.5, 16);
        rest(4);
        shot("row-5-level");
        button(USE, false);
        rest(3);
        up(sneak());
        rest(6);
        int feet = server(() -> (int) data().drafts[0].map.cells.entrySet().stream().filter(e -> e.getValue() == Blocks.GLOWSTONE.defaultBlockState()).map(e -> BlockPos.getY(e.getKey())).distinct().count());
        check("with the sneak key all as high as the first", feet == 1, feet);
        tap(code("key.runo.clear"));
        rest(6);
        // Up a wall.
        hover(0, g + 9, 14, 0, g + 7, 30);
        rest(4);
        look(-9.5, g + 3.5, 30, 6);
        button(USE, true);
        rest(2);
        look(9.5, g + 11.5, 30, 14);
        rest(4);
        shot("row-6-wall");
        check("on a wall they go along it and up", laid() >= 6, laid());
        button(USE, false);
        rest(6);
        check("all of them on it", server(() -> data().drafts[0] != null && data().drafts[0].map.cells.keySet().stream().allMatch(k -> BlockPos.getZ(k) >= 28)), "no");
        tap(code("key.runo.clear"));
        rest(6);
        // And made.
        hover(-4, g + 12, -14, -4, g, 6);
        look(-16.5, g + 1, 6.5, 6);
        button(USE, true);
        rest(2);
        look(8.5, g + 1, 6.5, 10);
        button(USE, false);
        rest(8);
        tap(code("key.runo.execute"));
        check("it is made", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(10);
        shot("row-7-made");
        var lamps = server(() -> {
            var all = new java.util.ArrayList<BlockPos>();
            for (int x = -20; x <= 20; x++) for (int y = g; y <= g + 12; y++) for (int z = 0; z <= 12; z++) if (level().getBlockState(new BlockPos(x, y, z)).is(Blocks.GLOWSTONE)) all.add(new BlockPos(x, y, z));
            return all;
        });
        check("five lamps in the street", lamps.size() == 5 && lamps.stream().mapToInt(BlockPos::getZ).distinct().count() == 1, lamps);
    }
}
