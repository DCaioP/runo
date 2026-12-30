package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Mold;
import runo.core.Op;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.LessonScene.field;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** A way of one's own: painted with the mouse, kept in the book, seen before it is drawn, and walked over. */
final class MoldScene {
    private static final Page[] BAR = {Page.TRAIL, Page.STAKE, Page.PLAIN, Page.WIND};

    private MoldScene() {}

    static int n(String name) {
        return (int) kept("MoldScreen", name);
    }

    /** Moves the pointer to a place of the open leaves, counted from the corner of the book. */
    static void to(double x, double y) {
        aim((int) field(MC.screen, "left") + x, (int) field(MC.screen, "top") + y);
    }

    static void at(int side, int up) {
        to(n("GRID_X") + (side + Mold.HALF + 0.5) * n("CELL"), n("GRID_Y") + (Mold.UP - up + 0.5) * n("CELL"));
    }

    static boolean open() {
        return MC.screen != null && MC.screen.getClass().getSimpleName().equals("MoldScreen");
    }

    static void enter() {
        down(sneak());
        rest(2);
        tap(code("key.runo.mode"));
        up(sneak());
        check("sneaking and the mode key open the molds", until(20, MoldScene::open), MC.screen);
        rest(6);
    }

    /** A word on the leaves, by the name of its text. */
    static void word(String key) {
        var want = game(() -> Component.translatable("runo.screen." + key).getString());
        for (var w : List.copyOf((List<?>) field(MC.screen, "words")))
            if (((Component) field(w, "text")).getString().equals(want)) {
                int wide = Math.min((int) field(w, "room"), MC.font.width(want)), x = (int) field(w, "x");
                to((boolean) field(w, "right") ? x + (int) field(w, "room") - wide / 2.0 : x + wide / 2.0, (int) field(w, "y") + 4);
                click(HIT);
                rest(2);
                return;
            }
        check("there is a word for it", false, key);
    }

    /** Clicks the small model that is called so: the name of its text. */
    static void card(String key) {
        var want = game(() -> Component.translatable(key).getString());
        var names = game(() -> {
            var f = MC.screen.getClass().getDeclaredMethod("cards");
            f.setAccessible(true);
            var l = new ArrayList<String>();
            for (var c : (List<?>) f.invoke(MC.screen)) l.add(((Component) field(c, "name")).getString());
            return l;
        });
        int i = names.indexOf(want), row = i / n("IN_ROW");
        check("there is a card for " + want, i >= 0, names);
        to(n("RIGHT") + 40, n("CARDS_Y") + 20);
        for (int j = 0; j < 9 && row < (int) field(MC.screen, "from"); j++) wheel(1);
        for (int j = 0; j < 9 && row >= (int) field(MC.screen, "from") + n("CARD_ROWS"); j++) wheel(-1);
        rest(2);
        to(n("RIGHT") + (i % n("IN_ROW") + 0.5) * n("CARD_W"), n("CARDS_Y") + (row - (int) field(MC.screen, "from") + 0.5) * n("CARD_H"));
        rest(2);
        click(HIT);
        rest(3);
    }

    /** The large button. */
    static void use() {
        to(n("RIGHT") + n("WIDE") / 2.0, n("USE_Y") + 7);
        rest(2);
        click(HIT);
        check("the button leads back to the world", until(20, () -> MC.screen == null), MC.screen);
        rest(4);
    }

    static void slice(int j) {
        to(n("LEFT") + (j + 0.5) * Math.min(11, (double) n("WIDE") / mold().length), n("SLICES_Y") + 4);
        click(HIT);
        rest(2);
    }

    static void take(Block b, String text) {
        to(n("LEFT") + (n("PAINTS") + 0.5) * n("PAINT"), n("PAINTS_Y") + 8);
        click(HIT);
        rest(3);
        type(text);
        rest(3);
        var found = (List<?>) field(MC.screen, "found");
        int i = found.indexOf(b);
        check("the search finds " + text, i >= 0 && i < 48, i + " of " + found.size());
        to(n("RIGHT") + 9 + i % 6 * n("PAINT"), n("FOUND_Y") + 8 + i / 6 * n("PAINT"));
        rest(2);
        if (b == Blocks.POLISHED_ANDESITE) shot("mold-2-search");
        click(HIT);
        rest(3);
        check("and it is what is painted with", ((BlockState) kept("MoldScreen", "paint")).is(b), kept("MoldScreen", "paint"));
    }

    static Mold mold() {
        return (Mold) game(() -> {
            var f = Class.forName("runo.client.ClientBook").getDeclaredMethod("mold");
            f.setAccessible(true);
            return f.invoke(null);
        });
    }

    /** The server has the same, once the hand is still. */
    static void saved() {
        check("the book has it as it is on the leaf", until(40, () -> server(() -> data().mold >= 0 && data().molds.get(data().mold).equals(mold()))), server(() -> data().mold));
    }

    private static void canyon(int g) {
        server(() -> {
            for (int x = -9; x <= 9; x++) for (int z = -16; z <= 16; z++) {
                for (int y = g - 9; y <= g + 12; y++) level().setBlock(new BlockPos(x, y, z), (Math.abs(x) >= 7 && y <= g + 2 || y < g - 8 ? Blocks.STONE : y < g - 6 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2);
            }
        });
    }

    /** What the light shows between two posts is what gets drawn. */
    static void same(String what, HashMap<Long, BlockState> seen) {
        var drawn = server(() -> new HashMap<>(data().drafts[0] == null ? new java.util.HashMap<Long, BlockState>() : data().drafts[0].map.cells));
        int other = 0;
        for (var e : drawn.entrySet()) if (seen.get(e.getKey()) != e.getValue()) other++;
        for (var k : seen.keySet()) if (!drawn.containsKey(k)) other++;
        check(what + ": drawn as it was seen", other == 0 && drawn.size() > 100, other + " others, " + seen.size() + " seen, " + drawn.size() + " drawn");
    }

    static HashMap<Long, BlockState> ghost() {
        return game(() -> new HashMap<>(((BlockMap) kept0("ghost")).cells));
    }

    private static Object kept0(String name) throws Exception {
        var f = Class.forName("runo.client.Gesture").getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        canyon(g);
        rest(10);
        hover(-4, g + 13, -19, 0, g + 2, 0);
        page(Page.TRAIL);
        rest(10);
        shot("mold-0-hint");
        enter();
        point(4, 4);
        rest(4);
        shot("mold-1-none");
        check("a book begins with some that are ready", game(() -> ((List<?>) field(kind("ClientBook"), "molds")).size()) == Mold.ready().size(), "no");
        card("runo.mold.wood");
        saved();
        point(4, 4);
        rest(6);
        shot("mold-1-ready");

        // One of one's own.
        card("runo.screen.molds.add");
        check("a new one is in use", mold() != null && mold().half() == 1, mold());
        to(n("LEFT") + 40, 31);
        click(HIT);
        rest(1);
        type("Viaduct");
        tap(GLFW.GLFW_KEY_ENTER);
        check("its name is written over the old one", mold().name.equals("Viaduct"), mold().name);
        take(Blocks.POLISHED_ANDESITE, "polished andesite");
        at(-3, 0);
        button(HIT, true);
        rest(2);
        for (int s = -2; s <= 0; s++) at(s, 0);
        button(HIT, false);
        rest(3);
        boolean all = true;
        for (int s = -3; s <= 3; s++) all &= mold().at(s, 0, 0) == Blocks.POLISHED_ANDESITE.defaultBlockState();
        check("one sweep paints both sides", all && mold().half() == 3, mold().half());
        take(Blocks.STONE_BRICK_WALL, "brick wall");
        at(3, 1);
        click(HIT);
        for (int i = 0; i < 5; i++) { // six blocks long
            to(n("LEFT") + n("WIDE") - 3, 149);
            click(HIT);
        }
        check("it is longer, and the wall goes on", mold().length == 6 && mold().at(-3, 1, 5) != null, mold().length);
        slice(0);
        take(Blocks.LANTERN, "lantern");
        at(3, 2);
        click(HIT);
        rest(2);
        check("in one slice only", mold().at(3, 2, 0) != null && mold().at(-3, 2, 0) != null && mold().at(3, 2, 1) == null, "no");
        wheel(1);
        rest(2);
        check("the wheel turns what is there", mold().at(3, 2, 0).getValue(LanternBlock.HANGING), mold().at(3, 2, 0));
        tap(code("key.runo.undo"), GLFW.GLFW_MOD_CONTROL);
        check("and the undo key takes it back", !mold().at(3, 2, 0).getValue(LanternBlock.HANGING), mold().at(3, 2, 0));
        take(Blocks.STONE_BRICKS, "stone bricks");
        for (int s = 0; s < 3; s++) {
            at(s, -1);
            click(HIT);
            to(n("GRID_X") + (s + Mold.HALF + 0.5) * n("CELL"), n("FEET_Y") + 3);
            click(HIT);
        }
        check("pillars on both sides", mold().foot(-2, 0) && mold().foot(2, 0) && mold().foot(0, 0) && !mold().foot(0, 1), "no");
        rest(4);
        shot("mold-3-slice");
        at(2, -1);
        click(USE);
        check("the other button rubs", mold().at(2, -1, 0) == null && mold().at(-2, -1, 0) == null, "no");
        tap(code("key.runo.undo"), GLFW.GLFW_MOD_CONTROL);
        slice(0); // the same one again: all of them
        at(3, 1);
        rest(4);
        shot("mold-4-all");
        point(4, 4);
        to(n("RIGHT") + 60, n("SHOWN_Y") + 40);
        button(HIT, true);
        rest(2);
        to(n("RIGHT") + 100, n("SHOWN_Y") + 40);
        rest(2);
        shot("mold-5-turned");
        button(HIT, false);
        saved();
        tap(GLFW.GLFW_KEY_ESCAPE);
        check("escape closes it", until(20, () -> MC.screen == null), MC.screen);

        // Over the canyon. What has pillars is a bridge, without another word.
        check("a mold with pillars makes the trail a bridge", (int) kept("Gesture", "way") == Op.BRIDGE, kept("Gesture", "way"));
        look(-8, g + 3, 0.5, 6);
        rest(2);
        click(USE);
        rest(3);
        look(8.5, g + 3, 2.5, 6);
        rest(6);
        shot("mold-6-seen");
        var seen = ghost();
        click(USE);
        rest(3);
        click(USE);
        rest(12);
        same("bridge", seen);
        server(() -> {
            var need = new HashMap<Block, Integer>();
            for (var s : data().drafts[0].map.cells.values()) if (!s.isAir()) need.merge(s.getBlock(), 1, Integer::sum);
            for (var e : need.entrySet()) for (int left = e.getValue(); left > 0; left -= 64) me().getInventory().add(new ItemStack(e.getKey(), Math.min(64, left)));
        });
        tap(code("key.runo.execute"));
        check("the bridge is made", finish(1500), "still working");
        rest(20);
        hover(-1, g + 8, -13, 0, g + 2, 1.5);
        rest(60);
        shot("mold-7-made");
        hover(-14, g, -9, 0, g - 1, 1.5);
        rest(30);
        shot("mold-7-below");
        check("its pillars stand on the bed", server(() -> {
            int feet = 0;
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 8; z++) if (level().getBlockState(new BlockPos(x, g - 7, z)).is(Blocks.STONE_BRICKS)) feet++;
            return feet;
        }) >= 5, "no");

        // On the ground, with the wheel: wider, but with the same edges.
        hover(-22, g + 15, -30, -14, g, -22);
        for (int i = 0; i < 4; i++) {
            tap(code("key.runo.mode"));
            rest(4);
        }
        check("back on the ground", (int) kept("Gesture", "way") == Op.GROUND, kept("Gesture", "way"));
        down(sneak());
        rest(2);
        wheel(1);
        up(sneak());
        rest(2);
        hover(-22, g + 15, -30, -14, g, -22);
        check("the wheel makes it wider than its mold", (int) kept("Gesture", "wider") == 1, kept("Gesture", "wider"));
        for (var p : new double[][]{{-24.5, -20.5}, {-14.5, -22.5}, {-9.5, -13.5}}) {
            look(p[0], Land.height((int) Math.floor(p[0]), (int) Math.floor(p[1])) + 1, p[1], 6);
            rest(3);
            if (p[0] > -10) {
                shot("mold-8-bend");
                seen = ghost();
            }
            click(USE);
            rest(3);
        }
        click(USE);
        rest(12);
        same("bend", seen);
        shot("mold-8-drawn");
        tap(code("key.runo.clear"));
        rest(6);

        // The book leads to it as well, and it leads back to the book. With a mold the other button picks nothing: it digs, as with most runes.
        int mixed = server(() -> data().palette.size());
        click(HIT);
        rest(6);
        check("no block is picked while a mold is in use", server(() -> data().palette.size()) == mixed, server(() -> data().palette.size()));
        pages();
        until(40, () -> MC.screen instanceof runo.client.BookScreen);
        press(-10, 44);
        rest(12);
        point(4, 4);
        rest(2);
        shot("mold-8-book");
        press(14 + 10, 149 + 4);
        check("the leaf of the drafts leads to the molds", until(20, MoldScene::open), MC.screen);
        rest(4);
        shot("mold-8-over");
        tap(GLFW.GLFW_KEY_ESCAPE);
        check("and escape back to the book", until(20, () -> MC.screen instanceof runo.client.BookScreen), MC.screen);
        rest(4);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(20, () -> MC.screen == null);

        // Read from the world, and thrown away.
        server(() -> {
            for (int x = 0; x < 4; x++) for (int z = 0; z < 3; z++) {
                level().setBlock(new BlockPos(20 + x, g + 9, z), Blocks.BIRCH_PLANKS.defaultBlockState(), 3);
                if (z != 1) level().setBlock(new BlockPos(20 + x, g + 10, z), Blocks.BIRCH_FENCE.defaultBlockState(), 3);
            }
            runo.book.Grimoire.select(me(), BoundingBox.fromCorners(new BlockPos(20, g + 9, 0), new BlockPos(23, g + 10, 2)));
        });
        rest(6);
        hover(14, g + 9, 1.5, 22, g + 9, 1.5);
        page(Page.TRAIL);
        enter();
        card("runo.screen.molds.world");
        rest(3);
        check("what is marked is read", mold() != null && mold().length == 4 && mold().half() == 1 && mold().at(1, 1, 2) != null && mold().at(0, 0, 0).is(Blocks.BIRCH_PLANKS), mold());
        point(4, 4);
        rest(4);
        shot("mold-9-world");
        int had = server(() -> data().molds.size());
        word("erase");
        check("it asks first", server(() -> data().molds.size()) == had, "gone");
        word("molds.sure");
        check("and then it is gone", until(20, () -> server(() -> data().molds.size()) == had - 1 && data().mold == -1), server(() -> data().molds.size()));
        card("runo.mold.mine");
        for (var code : runo.client.Words.all()) {
            game(() -> runo.client.Words.choose(code));
            rest(6);
            var tight = game(() -> {
                var no = new ArrayList<String>();
                for (var w : (List<?>) field(MC.screen, "words")) {
                    var c = (Component) field(w, "text");
                    float k = (float) (int) field(w, "room") / MC.font.width(c);
                    if (k < 0.7f) no.add(c.getString() + " " + k);
                }
                for (var k : List.of("molds.use", "molds.use.plain")) if (MC.font.width(Component.translatable("runo.screen." + k)) > (117 - 8) / 0.7f) no.add(k);
                for (var k : List.of("no_area", "full")) if (MC.font.split(Component.translatable("runo.screen.molds." + k, 12), 117 * 4 / 3).size() > 2) no.add(k + " has too many rows");
                int rows = MC.font.split(Component.translatable("runo.screen.molds.none"), 117).size();
                for (int i = 1; i <= 3; i++) rows += MC.font.split(Component.translatable("runo.screen.molds.step." + i), 105).size();
                if (30 + rows * 10 + 18 > 182) no.add("what to do: " + rows + " rows");
                for (var k : List.of("molds", "molds.mine", "molds.pick")) if (MC.font.width(Component.translatable("runo.screen." + k)) > (117 - 14) / 0.75f) no.add(k);
                if (MC.font.split(Component.translatable("runo.screen.molds.how"), 117 * 4 / 3).size() > 2) no.add("how: " + MC.font.split(Component.translatable("runo.screen.molds.how"), 117 * 4 / 3).size() + " rows");
                return no;
            });
            check("the words have room in " + code, tight.isEmpty(), tight);
            point(4, 4);
            rest(2);
            shot("mold-10-" + code);
        }
        game(() -> runo.client.Words.choose("en_us"));
        card("runo.screen.molds.without"); // as the other scenes find it
        tap(GLFW.GLFW_KEY_ESCAPE);
    }

    private static Class<?> kind(String type) {
        try {
            return Class.forName("runo.client." + type);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
