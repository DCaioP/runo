package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import runo.book.Page;
import runo.core.Shape;

import java.util.Locale;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The compass, with the mouse: all it draws, how tall, how thick and of what, and a tower that is really built. */
final class CompassScene {
    private static final Page[] BAR = {Page.COMPASS, Page.MOSS, Page.PLAIN, Page.PEBBLE};

    private CompassScene() {}

    private static Shape.Kind shape() {
        return Shape.Kind.of((int) kept("Gesture", "shape"));
    }

    /** With the key held and a number, as anybody would. */
    static void choose(Shape.Kind k) {
        down(code("key.runo.mode"));
        rest(9);
        tap(MC.options.keyHotbarSlots[k.ordinal()]);
        rest(2);
        up(code("key.runo.mode"));
        rest(5);
        check("the fan gives the " + k.name().toLowerCase(Locale.ROOT), shape() == k, shape());
    }

    /** From one place on the ground to another, with some turns of the wheel on the way. */
    private static void draw(double x, double z, double tx, double tz, int wheel, String name) {
        double y = Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1;
        look(x, y, z);
        rest(3);
        button(USE, true);
        rest(3);
        look(tx, y, tz, 10);
        for (int i = 0; i < Math.abs(wheel); i++) wheel(wheel > 0 ? 1 : -1);
        rest(4);
        shot("compass-" + name + "-0-drawing");
        button(USE, false);
        rest(9);
        shot("compass-" + name + "-1");
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        hover(-13, g + 13, -13, 0.5, g, 0.5);
        page(Page.COMPASS);
        rest(20);
        shot("compass-0-in-hand");
        down(code("key.runo.mode"));
        rest(10);
        shot("compass-1-fan");
        up(code("key.runo.mode"));
        rest(4);
        for (var k : Shape.Kind.values()) {
            if (k == Shape.Kind.SHEET) break; // it takes two lines, and has a scene of its own: loft
            choose(k);
            var name = k.name().toLowerCase(Locale.ROOT);
            draw(-2.5, -2.5, 3.5, 0.5, k == Shape.Kind.LINE ? 4 : 0, name);
            int n = drawn();
            check(name + " is drawn", n > (k == Shape.Kind.LINE ? 6 : 12), n);
            tap(code("key.runo.undo"));
            rest(4);
            check(name + " is one step", drawn() == 0, drawn());
        }

        // The wheel makes it taller, and the next one is born as tall.
        choose(Shape.Kind.TOWER);
        draw(-2.5, -2.5, 1.5, -2.5, 3, "taller");
        int tall = server(() -> data().drafts[0].map.bounds().getYSpan());
        check("the wheel changed the height", tall >= 9, tall);
        tap(code("key.runo.undo"));
        rest(4);
        draw(-2.5, -2.5, 1.5, -2.5, 0, "as-tall");
        int again = server(() -> data().drafts[0].map.bounds().getYSpan());
        check("and it is remembered", again == tall, again + " and " + tall);
        int hollow = drawn();
        tap(code("key.runo.undo"));
        rest(4);

        // Full, with the sneak key and the wheel.
        down(sneak());
        rest(3);
        wheel(-1);
        rest(2);
        up(sneak());
        rest(3);
        hover(-13, g + 13, -13, 0.5, g, 0.5);
        shot("compass-2-full");
        check("the shape is full now", (int) kept("Gesture", "shape") == Shape.Kind.TOWER.ordinal() && ((int[]) kept("Gesture", "THICK"))[Shape.Kind.TOWER.ordinal()] == 0, null);
        draw(-2.5, -2.5, 1.5, -2.5, 0, "full");
        check("full has more blocks than hollow", drawn() > hollow * 1.4, hollow + " and " + drawn());
        tap(code("key.runo.undo"));
        rest(4);
        down(sneak());
        rest(3);
        wheel(1);
        rest(2);
        up(sneak());

        // Of the blocks that are picked with the other button, and then built.
        server(() -> {
            for (int i = 0; i < 2; i++) level().setBlock(new BlockPos(-7 + i, Land.height(-7 + i, -7) + 1, -7), (i == 0 ? Blocks.STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState(), 2);
            for (int i = 0; i < 6; i++) me().getInventory().setItem(20 + i, new ItemStack(i % 2 == 0 ? Items.STONE_BRICKS : Items.MOSSY_STONE_BRICKS, 64));
        });
        hover(-13, g + 13, -13, 0.5, g, 0.5);
        for (int i = 0; i < 2; i++) {
            look(-6.5 + i, Land.height(-7 + i, -7) + 1.6, -6.5);
            rest(3);
            click(HIT);
            rest(5);
        }
        check("two blocks were picked", server(() -> data().palette.size()) == 2, server(() -> data().palette));
        shot("compass-3-picked");
        draw(1.5, 1.5, 5.5, 1.5, 0, "of-both");
        var plan = server(() -> new java.util.HashMap<>(data().drafts[0].map.cells));
        check("it is made of them", plan.values().stream().allMatch(s -> s.is(Blocks.STONE_BRICKS) || s.is(Blocks.MOSSY_STONE_BRICKS)), plan.values());
        tap(code("key.runo.execute"));
        rest(50);
        shot("compass-4-building");
        check("the tower is built", finish(900), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> level().getBlockState(BlockPos.of(e.getKey())) != e.getValue()).count());
        check("as it was drawn", off == 0, off + " are not");
        rest(20);
        shot("compass-5-built");
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(10);
        shot("compass-6-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(2);
    }
}
