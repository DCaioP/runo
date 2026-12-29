package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The trail, with the mouse: post by post, by hand, taken back, paved, and walked on. */
final class TrailScene {
    private static final Page[] BAR = {Page.TRAIL, Page.MOSS, Page.PLAIN, Page.WIND};

    private TrailScene() {}

    private static int posts() {
        return ((List<?>) kept("Gesture", "path")).size();
    }

    private static void at(double x, double z, int ticks) {
        look(x, Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1, z, ticks);
    }

    private static void post(double x, double z) {
        at(x, z, 6);
        rest(2);
        click(USE);
        rest(3);
    }

    /** Whether each block of what is drawn that is trodden on is a step away from the ones beside it, at most. */
    private static boolean easy() {
        return server(() -> {
            var top = new java.util.HashMap<Long, Integer>();
            data().drafts[0].map.cells.forEach((k, s) -> {
                if (s.is(Blocks.DIRT_PATH)) top.put(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)), BlockPos.getY(k));
            });
            for (var e : top.entrySet())
                for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    var n = top.get(BlockPos.of(e.getKey()).relative(d).asLong());
                    if (n != null && Math.abs(n - e.getValue()) > 1) return false;
                }
            return top.size() > 30;
        });
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        hover(-14, g + 15, -14, 0.5, g, 0.5);
        page(Page.TRAIL);
        rest(20);
        shot("trail-0-in-hand");
        post(-7.5, -7.5);
        check("a click sets a post", posts() == 1, posts());
        at(-1.5, -8.5, 8);
        shot("trail-1-from-the-first");
        post(-0.5, -8.5);
        post(3.5, -1.5);
        shot("trail-2-three-posts");
        check("three posts", posts() == 3 && drawn() == 0, posts() + ", " + drawn());
        post(9.5, 6.5);
        click(HIT);
        rest(3);
        check("the other button takes the last one back", posts() == 3, posts());
        post(-3.5, 8.5);
        tap(code("key.runo.undo"));
        rest(3);
        check("and so does undo", posts() == 3, posts());
        post(2.5, 6.5);
        at(2.5, 6.5, 2);
        rest(4);
        shot("trail-3-about-to-end");
        click(USE);
        rest(10);
        int all = drawn();
        check("the last one again ends it", posts() == 0 && all > 60, posts() + ", " + all);
        check("it is easy to walk", easy(), null);
        shot("trail-4-drawn");
        tap(code("key.runo.undo"));
        rest(5);
        check("it is one step", drawn() == 0, drawn());
        tap(code("key.runo.undo"), org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL | org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT);
        rest(5);
        check("that can be done again", drawn() == all, drawn());
        var plan = server(() -> new java.util.HashMap<>(data().drafts[0].map.cells));
        tap(code("key.runo.execute"));
        rest(40);
        shot("trail-5-building");
        check("the trail is made", finish(1500), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> !runo.core.Cost.sameGround(level().getBlockState(BlockPos.of(e.getKey())), e.getValue())).count());
        check("as it was drawn", off == 0 && drawn() == 0, off + " are not, " + drawn() + " left");
        rest(20);
        shot("trail-6-made");

        // By hand, wider, and paved with what is picked.
        server(() -> {
            for (int i = 0; i < 2; i++) level().setBlock(new BlockPos(-8 + i, Land.height(-8 + i, 2) + 1, 2), (i == 0 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState(), 2);
            for (int i = 0; i < 3; i++) me().getInventory().setItem(20 + i, new ItemStack(Items.GRAVEL, 64));
        });
        down(sneak());
        rest(3);
        wheel(1);
        rest(2);
        up(sneak());
        rest(2);
        hover(-14, g + 15, -14, -7, g, 2);
        for (int i = 0; i < 2; i++) {
            look(-7.5 + i, Land.height(-8 + i, 2) + 1.6, 2.01);
            rest(3);
            click(HIT);
            rest(4);
        }
        check("two blocks were picked", server(() -> data().palette.size()) == 2, server(() -> data().palette));
        at(-9.5, 6.5, 6);
        button(USE, true);
        rest(6);
        double[][] way = {{-5, 9}, {0, 12}, {5, 11}, {9, 7}, {13, 3}, {15, -3}};
        for (var w : way) at(w[0] + 0.5, w[1] + 0.5, 6);
        shot("trail-7-by-hand");
        check("held, it follows the pointer", posts() >= 5, posts());
        button(USE, false);
        rest(10);
        shot("trail-8-by-hand-drawn");
        check("letting go ends it", posts() == 0 && drawn() > 60, posts() + ", " + drawn());
        int paved = server(() -> (int) data().drafts[0].map.cells.values().stream().filter(s -> s.is(Blocks.GRAVEL) || s.is(Blocks.COBBLESTONE)).count());
        check("it is paved", paved > 60, paved);
        // Another page gives up what was only marked.
        post(-3.5, -3.5);
        post(3.5, -3.5);
        page(Page.PLAIN);
        rest(4);
        check("another page forgets the posts", posts() == 0, posts());
        page(Page.TRAIL);
        rest(12);
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("trail-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(2);
    }
}
