package runo.playtest;

import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Shaping with both buttons, back and forth with the keys of any editor; and a work that waits for who cannot see it. */
final class ModelScene {
    private static final int CTRL = GLFW.GLFW_MOD_CONTROL, SHIFT = GLFW.GLFW_MOD_SHIFT;

    private ModelScene() {}

    /** Presses a button and sweeps to a place. */
    private static void sweep(int button, double x, double z, int ticks, String half) {
        button(button, true);
        rest(3);
        look(x, Land.height((int) x, (int) z) + 1, z, ticks);
        if (half != null) shot(half);
        button(button, false);
        rest(8);
    }

    static void run() {
        fresh(Page.PLAIN, Page.WIND, Page.SPROUT, Page.WELL, Page.MOSS, Page.RIVER, Page.MOUNTAIN);
        int undo = code("key.runo.undo");
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PLAIN);
        rest(6);
        sweep(USE, 8.5, 3.5, 12, null);
        int all = drawn();
        check("the use button draws", all > 40, all);
        look(0.5, Land.height(0, 0) + 1, 0.5);
        rest(10);
        shot("model-0-drawn");
        sweep(HIT, 3.5, 1.5, 8, "model-1-rubbing");
        int less = drawn();
        check("the attack button takes some of it back", less < all && less > 0, all + " to " + less);
        check("one sweep is one step", server(() -> data().undo.size()) == 2, server(() -> data().undo.size()));
        shot("model-2-rubbed");
        tap(undo, CTRL);
        rest(4);
        check("Ctrl and the undo key go back", drawn() == all, drawn());
        tap(undo, CTRL | SHIFT);
        rest(4);
        check("with Shift too, forward again", drawn() == less, drawn());
        tap(undo);
        rest(4);
        check("the key alone goes back as always", drawn() == all, drawn());
        tap(undo);
        rest(4);
        check("twice", drawn() == 0, drawn());
        for (int i = 0; i < 2; i++) tap(undo, CTRL | SHIFT);
        rest(4);
        check("and forward twice", drawn() == less, drawn());
        tap(undo, CTRL | SHIFT);
        rest(4);
        shot("model-3-nothing-ahead");
        check("there is nothing beyond", drawn() == less, drawn());

        // Held still, it takes what is under the brush and no more, though the land comes back under the pointer.
        look(6.5, Land.height(6, 3) + 1, 3.5);
        rest(4);
        button(HIT, true);
        rest(6);
        int one = drawn();
        rest(30);
        check("held still it does not creep", drawn() == one, one + " to " + drawn());
        button(HIT, false);
        rest(4);

        // Off the drawing the button is the one of the game.
        var foot = MC.player.blockPosition().offset(-3, 0, -3);
        int before = drawn();
        look(foot.getX() + 0.5, Land.height(foot.getX(), foot.getZ()) + 0.9, foot.getZ() + 0.5);
        rest(4);
        var dug = aim();
        button(HIT, true);
        boolean gone = until(100, () -> MC.level.getBlockState(dug).isAir());
        button(HIT, false);
        rest(6);
        check("off the drawing it mines", gone && drawn() == before, dug + " " + gone + " " + drawn());

        // A wall pulled out, and a part of it pushed back; paint, and the paint taken off.
        tap(code("key.runo.clear"));
        rest(4);
        int y = Land.height(0, 0) + 1;
        server(() -> {
            for (int x = -5; x < 6; x++) for (int h = -3; h < 7; h++) level().setBlock(new net.minecraft.core.BlockPos(x, y + h, 6), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        });
        stand(0, -8, 0.5, y + 4.9, 6.5);
        page(Page.SPROUT);
        rest(4);
        button(USE, true);
        rest(2);
        wheel(1);
        wheel(1);
        wheel(1);
        rest(2);
        button(USE, false);
        rest(10);
        int pulled = drawn();
        check("the wall is pulled out", pulled >= 50, pulled);
        down(sneak());
        rest(1);
        wheel(-1);
        up(sneak());
        rest(2);
        button(HIT, true);
        rest(3);
        shot("model-4-wall");
        button(HIT, false);
        rest(6);
        check("and pushed back in the middle", drawn() == pulled - 27, pulled + " to " + drawn());
        shot("model-5-wall-rubbed");
        tap(code("key.runo.clear"));
        rest(4);
        page(Page.MOSS);
        click(HIT);
        rest(6);
        check("over plain blocks it still picks", server(() -> data().palette.size()) == 1, server(() -> data().palette));
        server(() -> {
            data().palette.clear();
            data().palette.add(Blocks.MOSS_BLOCK.defaultBlockState());
            data().changed();
        });
        rest(4);
        click(USE);
        rest(8);
        int painted = drawn();
        click(HIT);
        rest(8);
        check("over the paint it takes it off", painted > 0 && drawn() < painted && server(() -> data().palette.size()) == 1, painted + " to " + drawn());
        shot("model-6-paint");
        server(() -> {
            for (int x = -5; x < 6; x++) for (int h = -3; h < 7; h++) {
                var at = new net.minecraft.core.BlockPos(x, y + h, 6);
                level().setBlock(at, at.getY() > Land.height(x, 6) ? Blocks.AIR.defaultBlockState() : at.getY() == Land.height(x, 6) ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 2);
            }
        });

        // The screen of the book has both too.
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        rest(10);
        shot("model-7-screen");
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
    }

    /** A wall, whole: chosen with the mode key, pulled out with one rune and pushed in with the other. */
    static void face() {
        fresh(Page.SPROUT, Page.WELL);
        int y = Land.height(0, 0) + 1, mode = code("key.runo.mode");
        server(() -> {
            for (int x = -7; x < 8; x++) for (int h = 0; h < 9; h++)
                if (Math.abs(x) < 6 || h < 5) level().setBlock(new net.minecraft.core.BlockPos(x, y + h, 6), (Math.abs(x) == 3 && h > 3 && h < 7 ? Blocks.GLASS : Blocks.STONE_BRICKS).defaultBlockState(), 2);
        });
        stand(-4, -9, 0.5, y + 6.5, 6.5);
        page(Page.SPROUT);
        rest(10);
        shot("face-0-brush");
        tap(mode);
        rest(10);
        shot("face-1-whole");
        button(USE, true);
        rest(2);
        for (int i = 0; i < 3; i++) wheel(1);
        rest(4);
        shot("face-2-pulling");
        button(USE, false);
        rest(10);
        int all = drawn();
        check("the whole face comes out", all > 200, all);
        shot("face-3-pulled");
        tap(code("key.runo.clear"));
        rest(4);
        page(Page.WELL);
        rest(6);
        shot("face-4-well");
        button(USE, true);
        rest(2);
        wheel(1);
        rest(4);
        button(USE, false);
        rest(10);
        check("and goes in", drawn() > 60 && drawn() < all, drawn());
        shot("face-5-pushed");
        tap(code("key.runo.clear"));
        rest(4);
        look(-4, Land.height(-4, -4) + 1, -4);
        rest(12);
        shot("face-6-ground");
        // Asking for a size goes back to the brush.
        down(sneak());
        rest(3);
        for (int i = 0; i < 12; i++) wheel(-1); // whatever size another scene left it at
        up(sneak());
        rest(8);
        shot("face-7-brush-again");
        look(0.5, y + 6.5, 6.5);
        rest(4);
        button(USE, true);
        rest(2);
        wheel(1);
        rest(2);
        button(USE, false);
        rest(8);
        check("the wheel brings the brush back", drawn() > 0 && drawn() <= 25, drawn());
    }
}
