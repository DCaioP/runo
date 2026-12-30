package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The moss with a reason for each block: a hill is painted by height, by slope, and in place of one kind of block, with the brush and between the stakes. */
final class BandScene {
    private static final Page[] BAR = {Page.MOSS, Page.STAKE, Page.MOUNTAIN};
    private static final Block[] MIX = {Blocks.MOSS_BLOCK, Blocks.STONE, Blocks.SNOW_BLOCK};

    private BandScene() {}

    private static Map<Long, BlockState> all() {
        return server(() -> {
            var m = new HashMap<Long, BlockState>();
            for (var d : data().drafts) if (d != null) m.putAll(d.map.cells);
            return m;
        });
    }

    private static double mean(Map<Long, BlockState> m, Block b) {
        return m.entrySet().stream().filter(e -> e.getValue().is(b)).mapToInt(e -> BlockPos.getY(e.getKey())).average().orElse(Double.NaN);
    }

    private static void mode() {
        tap(code("key.runo.mode"));
        rest(10);
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(4, 8);
        // A hill that is steep on one side and gentle on the other.
        server(() -> {
            for (int x = -22; x <= 30; x++)
                for (int z = -14; z <= 34; z++) {
                    double r = Math.hypot((x - 4) / (x < 4 ? 1.7 : 0.8), z - 10) + Math.sin(x * 0.6) + Math.cos(z * 0.5);
                    int top = (int) Math.round(g + 24 * Math.exp(-r * r / 90));
                    for (int y = g - 14; y <= g + 34; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                }
            me().getInventory().setItem(0, book(2)); // the fast one
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, i < 9 ? ItemStack.EMPTY : new ItemStack(i < 25 ? Items.SNOW_BLOCK : i < 29 ? Items.MOSS_BLOCK : Items.STONE, 64));
            data().palette.clear();
            for (var b : MIX) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        hover(4, g + 21, -24, 4, g + 11, 6);
        page(Page.MOSS);
        rest(20);
        shot("bands-0-mixed");
        down(sneak());
        rest(3);
        wheel(6);
        up(sneak());
        hover(4, g + 21, -24, 4, g + 11, 6);
        mode();
        look(4, g + 14, 5, 5);
        rest(10);
        check("a tap of the mode key goes on to height", (int) kept("Gesture", "moss") == 1, kept("Gesture", "moss"));
        int[] range = (int[]) kept("Gesture", "range");
        check("the foot and the top are found", range[1] - range[0] >= 20 && range[0] >= g - 9, range[0] + " to " + range[1]);
        shot("bands-1-height");
        button(USE, true);
        look(-8, g + 6, 6, 10);
        look(14, g + 4, 4, 14);
        look(6, g + 20, 8, 10);
        button(USE, false);
        rest(10);
        var m = all();
        check("one over the other", mean(m, MIX[0]) + 3 < mean(m, MIX[1]) && mean(m, MIX[1]) + 3 < mean(m, MIX[2]), mean(m, MIX[0]) + ", " + mean(m, MIX[1]) + ", " + mean(m, MIX[2]));
        shot("bands-2-swept");
        // The other button takes it back, and the whole hill is marked: one click.
        tap(code("key.runo.clear"));
        rest(6);
        server(() -> {
            data().selection = new net.minecraft.world.level.levelgen.structure.BoundingBox(-8, g - 3, 0, 16, g + 28, 16);
            data().selectionDim = level().dimension().location().toString();
            data().changed();
        });
        rest(6);
        look(4, g + 14, 5, 5);
        rest(12);
        shot("bands-3-marked");
        click(USE);
        rest(12);
        check("all of it at once", drawn() > 600, drawn());
        shot("bands-4-hill");
        tap(code("key.runo.clear"));
        rest(6);
        mode();
        look(12, g + 9, 6, 5);
        rest(12);
        shot("bands-5-slope");
        click(USE);
        rest(12);
        shot("bands-6-cliffs");
        m = all();
        long flat = m.entrySet().stream().filter(e -> e.getValue().is(MIX[0])).count(), wall = m.entrySet().stream().filter(e -> e.getValue().is(MIX[2])).count();
        check("the flat and the walls", flat > 15 && wall > 40, flat + ", " + wall);
        tap(code("key.runo.execute"));
        check("it gets painted", finish(1600), "working");
        rest(16);
        shot("bands-7-done");
        check("all of it", drawn() == 0, drawn());
        // Only one kind turns to podzol: what is touched first says which.
        server(() -> {
            data().palette.clear();
            data().palette.add(Blocks.PODZOL.defaultBlockState());
            me().getInventory().add(new ItemStack(Items.PODZOL, 64));
            data().changed();
        });
        mode();
        hover(0, g + 12, -16, 14, g, 2);
        rest(10);
        shot("bands-8-only");
        var kind = ((BlockState) kept("Gesture", "touched")).getBlock();
        click(USE);
        rest(12);
        m = all();
        long other = m.keySet().stream().filter(k -> !server(() -> level().getBlockState(BlockPos.of(k)).is(kind))).count();
        check("in place of that kind and of nothing else", m.size() > 30 && other == 0, m.size() + ", " + other);
        shot("bands-9-podzol");
        tap(code("key.runo.clear"));
        mode();
        check("then comes the gradient", (int) kept("Gesture", "moss") == 4, kept("Gesture", "moss"));
        mode();
        check("and round again it is mixed", (int) kept("Gesture", "moss") == 0, kept("Gesture", "moss"));
        // The list is behind the sneak key.
        down(sneak());
        rest(3);
        mode();
        up(sneak());
        check("with sneak the list opens", MC.screen != null, MC.screen);
        shot("bands-10-list");
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(40, () -> MC.screen == null);
        for (int i = 0; i < 4; i++) brush(i);
    }

    /** One picture of the brush in each of its ways. */
    private static void brush(int i) {
        server(() -> {
            data().palette.clear();
            for (var b : List.of(Blocks.MOSS_BLOCK, Blocks.STONE, Blocks.SNOW_BLOCK, Blocks.TERRACOTTA)) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        rest(12);
        shot("bands-11-brush-" + i);
        mode();
    }
}
