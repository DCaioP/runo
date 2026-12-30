package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** Ramp, path and bridge in half steps, and somebody who walks up without a jump. */
final class StepScene {
    private static final Page[] BAR = {Page.SLOPE, Page.TRAIL, Page.MOSS};

    private StepScene() {}

    private static void put(int x, int y, int z, Block b) {
        level().setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2 | 16);
    }

    private static int of(Block b) {
        return server(() -> data().drafts[0] == null ? 0 : (int) data().drafts[0].map.cells.values().stream().filter(s -> s.is(b)).count());
    }

    /** On foot along x from one place to another, the jump key left alone. How high it came. */
    private static double walk(double x, double y, double z, double to) {
        server(() -> {
            me().getAbilities().flying = false;
            me().onUpdateAbilities();
            me().teleportTo(level(), x, y, z, -90, 25);
        });
        rest(12);
        game(() -> {
            MC.player.setYRot(-90);
            MC.player.setXRot(25);
            return 0;
        });
        MC.options.autoJump().set(false);
        down(MC.options.keyUp.getKey().getValue());
        until(140, () -> MC.player.getX() >= to);
        up(MC.options.keyUp.getKey().getValue());
        rest(4);
        return game(() -> MC.player.getY());
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -34; x <= 34; x++)
                for (int z = -26; z <= 34; z++) {
                    boolean canyon = z > 14 && z < 28 && x > -9 && x < 9;
                    int h = canyon ? g - 7 : z > 14 ? g : x > 8 ? g + 6 : g + (z > 6 ? (int) Math.round(Math.max(0, 1.6 * Math.sin((x + 30) * 0.3))) : 0);
                    for (int y = g - 9; y <= g + 26; y++) put(x, y, z, y > h ? canyon && y < g - 5 ? Blocks.WATER : Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                }
            put(-12, g + 1, -7, Blocks.STONE_BRICKS); // something to choose
            me().getInventory().setItem(0, book(2));
            var kit = List.of(Items.STONE_BRICKS, Items.STONE_BRICK_SLAB, Items.STONE_BRICK_STAIRS, Items.DIRT);
            for (int i = 9; i < 33; i++) me().getInventory().setItem(i, new ItemStack(kit.get(i % 4), 64));
        });
        hover(-8, g + 9, -17, -2, g + 1, 0);
        page(Page.SLOPE);
        rest(6);
        tap(code("key.runo.mode"));
        rest(4);
        check("the mode key makes the steps", (int) kept("Gesture", "ramp") == 1, kept("Gesture", "ramp"));
        look(-11.5, g + 1.5, -6.5, 6);
        click(HIT);
        check("the other button picks the block", until(20, () -> data().palette.size() == 1), data().palette);
        look(-6.5, g + 1, 0.5, 6);
        button(USE, true);
        rest(3);
        look(9.6, g + 7, 0.5, 12);
        rest(6);
        shot("steps-0-ramp");
        button(USE, false);
        rest(10);
        check("slabs are drawn", of(Blocks.STONE_BRICK_SLAB) > 10, of(Blocks.STONE_BRICK_SLAB));
        // Steep, there are stairs.
        look(3.5, g + 1, -8.5, 6);
        button(USE, true);
        rest(3);
        look(9.6, g + 7, -8.5, 12);
        rest(6);
        shot("steps-1-steep");
        button(USE, false);
        rest(10);
        check("and stairs where it is steep", of(Blocks.STONE_BRICK_STAIRS) >= 9, of(Blocks.STONE_BRICK_STAIRS));
        shot("steps-2-drawn");
        // The path and the bridge.
        page(Page.TRAIL);
        rest(6);
        game(() -> {
            var f = Class.forName("runo.client.Gesture").getDeclaredField("way");
            f.setAccessible(true);
            f.setInt(null, 3);
            return 0;
        });
        hover(-8, g + 14, -6, -4, g + 1, 10);
        look(-24.5, g + 1, 10.5, 6);
        click(USE);
        look(-8.5, g + 1, 10.5, 8);
        click(USE);
        look(5.5, g + 1, 10.5, 8);
        rest(4);
        shot("steps-3-path");
        click(USE);
        rest(3);
        click(USE);
        rest(10);
        hover(-4, g + 12, 5, 0, g, 21);
        look(-11.5, g + 1, 21.5, 6);
        tap(code("key.runo.mode")); // away from the path, or it would be the path that becomes a bridge
        rest(4);
        check("the next one is a bridge", (int) kept("Gesture", "way") == 4, kept("Gesture", "way"));
        click(USE);
        look(11.5, g + 1, 21.5, 8);
        for (int i = 0; i < 4; i++) wheel(1);
        rest(4);
        shot("steps-4-bridge");
        click(USE);
        rest(3);
        click(USE);
        rest(10);
        int all = drawn();
        tap(code("key.runo.execute"));
        check("they are made", finish(2400) && until(20, () -> drawn() == 0), "still working, " + drawn() + " of " + all);
        rest(10);
        shot("steps-5-bridge-made");
        hover(-8, g + 9, -17, 0, g + 2, -2);
        rest(10);
        shot("steps-6-made");
        double up = walk(-8.5, g + 1, 0.5, 10.5);
        check("one walks up the ramp without a jump", up > g + 6.9, up - g);
        shot("steps-7-walked");
        up = walk(1.5, g + 1, -8.5, 10.5);
        check("and up the steep one", up > g + 6.9, up - g);
        up = walk(-12.5, g + 1, 21.5, 0.5);
        check("and to the top of the bridge", up > g + 4, up - g);
        shot("steps-8-on-the-bridge");
        up = walk(0.5, up, 21.5, 11.5);
        check("and down again", up > g + 0.9 && up < g + 1.6, up - g);
        // As it was.
        game(() -> {
            for (var n : List.of("way", "ramp")) {
                var f = Class.forName("runo.client.Gesture").getDeclaredField(n);
                f.setAccessible(true);
                f.setInt(null, 0);
            }
            return 0;
        });
    }
}
