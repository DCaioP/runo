package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.core.Shape;

import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LinesScene.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** From one block to another: over the land, up a wall that is only drawn, and along lines; with the wheel while the button is down, and what is made is what was seen. */
final class GradientScene {
    private static final Page[] BAR = {Page.MOSS, Page.COMPASS, Page.TRAIL, Page.STAKE, Page.PLAIN};
    private static final Block[] MIX = {Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.DEEPSLATE};

    private GradientScene() {}

    private static int blend() {
        return (int) kept("Gesture", "blend");
    }

    private static int tall() {
        return game(() -> {
            var m = Class.forName("runo.client.Gesture").getDeclaredMethod("tall");
            m.setAccessible(true);
            return (int) m.invoke(null);
        });
    }

    /** What is seen where the button went down, or where the pointer is. */
    private static BlockState end(Map<Long, BlockState> all, String which) {
        var op = kept("Gesture", "op");
        return op == null ? null : all.get(((BlockPos) part(op, which)).asLong());
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(new BlockPos(-9 + i * 2, Land.height(-9 + i * 2, -10) + 1, -10), MIX[i].defaultBlockState(), 2);
            for (int i = 0; i < 18; i++) me().getInventory().setItem(9 + i, new ItemStack(List.of(Items.SNOW_BLOCK, Items.STONE, Items.DEEPSLATE).get(i % 3), 64));
        });
        hover(-7, g + 9, -17, -7, g, -8);
        page(Page.MOSS);
        rest(8);
        for (int i = 0; i < 3; i++) {
            int x = -9 + i * 2;
            look(x + 0.5, Land.height(x, -10) + 1.6, -9.5, 6);
            rest(2);
            click(HIT);
            rest(5);
        }
        var picked = server(() -> data().palette.stream().map(BlockState::getBlock).toList());
        check("picked in that order", picked.equals(List.of(MIX)), picked);
        pick("fade");
        check("the moss goes from one to the other", (int) kept("Gesture", "moss") == runo.core.Op.FADE, kept("Gesture", "moss"));
        land(g);
        wall(g);
        lines(g);
    }

    private static void land(int g) {
        hover(4, g + 16, -14, 0, g, 0.5);
        at(-9.5, -4.5, 6);
        rest(4);
        shot("gradient-0-aim");
        button(USE, true);
        rest(3);
        at(0.5, 1.5, 6);
        at(9.5, 7.5, 6);
        rest(4);
        var seen = shown();
        check("where it began is the first", end(seen, "a") != null && end(seen, "a").is(MIX[0]), end(seen, "a"));
        check("where the pointer is, the last", end(seen, "b") != null && end(seen, "b").is(MIX[2]), end(seen, "b"));
        shot("gradient-1-drag");
        int was = blend();
        for (int i = 0; i < 3; i++) wheel(1);
        rest(4);
        var more = shown();
        check("the wheel mixes them more, and the page stays", blend() == was + 3 && !more.equals(seen) && server(() -> data().page) == 0, was + " to " + blend());
        shot("gradient-2-more");
        for (int i = 0; i < 9; i++) wheel(-1);
        rest(4);
        check("and less, down to where they meet", blend() == 1, blend());
        shot("gradient-3-less");
        for (int i = 0; i < 4; i++) wheel(1);
        rest(4);
        seen = shown();
        button(USE, false);
        rest(8);
        same("let go, it is as it was seen", seen);
        shot("gradient-4-drawn");
        var plan = drawing();
        tap(code("key.runo.execute"));
        check("it is made", finish(1500), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> level().getBlockState(BlockPos.of(e.getKey())) != e.getValue()).count());
        check("of real blocks, as it was drawn", off == 0 && drawn() == 0, off + " of " + plan.size() + " are not, " + drawn() + " left");
        rest(30);
        clean("gradient-5-made", 5, g + 15, -13, 0, g, 3);
    }

    /** What is only drawn takes it too: from the foot of a wall to its top. */
    private static void wall(int g) {
        hover(0.5, g + 12, -14, 0.5, g + 3, 6.5);
        page(Page.COMPASS);
        rest(6);
        CompassScene.choose(Shape.Kind.WALL);
        post(-7.5, 5.5);
        check("the wall is begun", ((List<?>) kept("Gesture", "path")).size() == 1, kept("Gesture", "path"));
        at(6.5, 5.5, 6);
        for (int i = tall(); i < 9; i++) wheel(1);
        rest(3);
        shot("gradient-6-tall");
        click(USE);
        rest(4);
        check("and it has two ends", ((List<?>) kept("Gesture", "path")).size() == 2, kept("Gesture", "path") + ", " + lit());
        click(USE);
        rest(10);
        var bare = drawing();
        check("a wall is drawn", bare.size() > 60, bare.size());
        page(Page.MOSS);
        rest(4);
        for (int i = 0; i < 5; i++) wide(1);
        var foot = bare.keySet().stream().map(BlockPos::of).filter(p -> p.getX() == 0).min(java.util.Comparator.comparingInt(BlockPos::getY)).orElse(BlockPos.ZERO);
        int top = bare.keySet().stream().filter(k -> BlockPos.getX(k) == 0).mapToInt(BlockPos::getY).max().orElse(0);
        hover(0.5, g + 7, -8, 0.5, foot.getY() + 1.5, foot.getZ() + 0.1);
        look(0.5, foot.getY() + 1.4, foot.getZ(), 6);
        rest(3);
        button(USE, true);
        rest(3);
        look(0.5, top + 0.5, foot.getZ(), 8);
        rest(4);
        var seen = shown();
        shot("gradient-6-wall");
        button(USE, false);
        rest(8);
        same("up a wall that is only drawn", seen);
        var now = drawing();
        check("it is still that wall", now.keySet().containsAll(bare.keySet()), now.size() + " of " + bare.size());
        check("its top is of the last", now.get(new BlockPos(0, top, foot.getZ()).asLong()).is(MIX[2]), now.get(new BlockPos(0, top, foot.getZ()).asLong()));
        long low = now.entrySet().stream().filter(e -> BlockPos.getY(e.getKey()) <= foot.getY() + 1 && e.getValue().is(MIX[0])).count();
        check("its foot of the first", low > 3, low);
        shot("gradient-7-wall");
        tap(code("key.runo.clear"));
        rest(6);
    }

    /** Along a trail and along a line of the compass, while they are marked and after. */
    private static void lines(int g) {
        hover(-13, g + 15, -13, 0.5, g, 0.5);
        page(Page.TRAIL);
        rest(6);
        pick("blend");
        check("the trail goes from one to the other", (boolean) kept("Lines", "fades"), "no");
        post(-8.5, -7.5);
        post(1.5, -8.5);
        post(8.5, 6.5);
        toPoint(2);
        var seen = shown();
        check("it begins with the first and ends with the last", seen.containsValue(MIX[0].defaultBlockState()) && seen.containsValue(MIX[2].defaultBlockState()), seen.size());
        shot("gradient-8-trail");
        click(USE);
        rest(8);
        same("the trail is as it was seen", seen);
        toPoint(1);
        button(USE, true);
        rest(3);
        at(3.5, -2.5, 6);
        rest(3);
        seen = shown();
        button(USE, false);
        rest(8);
        same("and so it is with a point elsewhere", seen);
        check("still from one to the other", seen.containsValue(MIX[0].defaultBlockState()) && seen.containsValue(MIX[2].defaultBlockState()), seen.size());
        var before = drawing();
        toPoint(0);
        pick("mixed");
        rest(20);
        check("one line goes back to chance, and the next one stays as it was set", !drawing().equals(before) && (boolean) kept("Lines", "fades"), kept("Lines", "fades"));
        undo();
        check("a step back", drawing().equals(before), "not as before");
        tap(code("key.runo.clear"));
        rest(6);

        page(Page.COMPASS);
        rest(4);
        CompassScene.choose(Shape.Kind.LINE);
        post(-8.5, -4.5);
        post(1.5, 2.5);
        post(8.5, -4.5);
        for (int i = 0; i < 3; i++) {
            toPoint(i);
            for (int k = 0; k < 6; k++) wheel(1);
            rest(3);
        }
        var l = (List<?>) kept("Gesture", "middle");
        var m = (net.minecraft.world.phys.Vec3) l.get(l.size() / 4);
        look(m.x, m.y, m.z, 6);
        rest(20); // for a moment the wheel still belongs to the point it was just on
        int was = blend();
        wheel(-1);
        wheel(-1);
        rest(4);
        check("the wheel on the line itself says how much they mix", blend() == was - 2 && lit() != null && lit() < 0, was + " to " + blend() + ", " + lit());
        shot("gradient-9-line");
        toPoint(2);
        seen = shown();
        click(USE);
        rest(8);
        same("in the air, too", seen);
        check("and it is all of them", List.of(MIX).stream().allMatch(b -> drawing().containsValue(b.defaultBlockState())), drawing().size());
        shot("gradient-10-line");
        server(() -> data().palette.clear());
        server(() -> data().changed());
        rest(6);
    }

    /** A picture of the land alone. */
    private static void clean(String name, double x, double y, double z, double lx, double ly, double lz) {
        hover(x, y, z, lx, ly, lz);
        game(() -> MC.options.hideGui = true);
        rest(4);
        shot(name);
        game(() -> MC.options.hideGui = false);
        rest(2);
    }

    private static void wide(int by) {
        down(sneak());
        rest(2);
        wheel(by);
        up(sneak());
        rest(2);
    }
}
