package runo.playtest;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.Words;
import runo.core.Mold;
import runo.core.Op;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static runo.playtest.Hands.*;
import static runo.playtest.LessonScene.field;
import static runo.playtest.MoldScene.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The molds at the foot of the leaf that the key of the blocks opens: chosen there with one click, whether something is missing or not, and the next trail is made by them. */
final class ShelfScene {
    private static final Page[] BAR = {Page.TRAIL, Page.PLAIN, Page.MOSS, Page.WIND, Page.STAKE};

    private ShelfScene() {}

    private static int of(String name) {
        return (int) kept("Shelf", name);
    }

    private static int top() {
        return game(() -> {
            var f = Class.forName("runo.client.Shelf").getDeclaredMethod("top");
            f.setAccessible(true);
            return (int) f.invoke(null);
        });
    }

    private static Object molds() {
        return field(field(MC.screen, "shelf"), "molds");
    }

    private static List<String> names() {
        return game(() -> {
            var f = Class.forName("runo.client.Molds").getDeclaredMethod("cards");
            f.setAccessible(true);
            var l = new ArrayList<String>();
            for (var c : (List<?>) f.invoke(molds())) l.add(((Component) field(c, "name")).getString());
            return l;
        });
    }

    /** With the key, as whoever plays does. */
    static void list() {
        tap(code("key.runo.blocks"));
        check("the key opens the leaf of the blocks", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(14);
    }

    private static void close() {
        tap(code("key.runo.blocks"));
        check("and the same key closes it", until(10, () -> MC.screen == null), MC.screen);
        rest(4);
    }

    private static boolean choosing() {
        return MC.screen instanceof BookScreen && field(MC.screen, "choosing") != null;
    }

    /** Points at the small model of that name. */
    private static void over(String key) {
        var want = game(() -> Component.translatable(key).getString());
        int i = names().indexOf(want), n = of("IN_ROW");
        check("there is one for " + want, i >= 0, names());
        for (int k = 0; k < 6 && i / n - (int) field(field(MC.screen, "shelf"), "from") >= of("ROWS"); k++) turn(-1);
        for (int k = 0; k < 6 && i / n < (int) field(field(MC.screen, "shelf"), "from"); k++) turn(1);
        at(i % n, i / n - (int) field(field(MC.screen, "shelf"), "from"));
        rest(2);
    }

    private static void at(int column, int row) {
        var s = (BookScreen) MC.screen;
        aim(s.getGuiLeft() + of("X") + (column + 0.5) * of("STEP"), s.getGuiTop() + top() + of("CARDS") + (row + 0.5) * of("STEP"));
    }

    private static void turn(int by) {
        at(1, 1);
        wheel(by);
        rest(2);
    }

    static void take(String key) {
        over(key);
        click(HIT);
        rest(3);
    }

    private static int way() {
        return (int) kept("Gesture", "way");
    }

    private static String used() {
        var m = mold();
        return m == null ? "none" : m.name;
    }

    /** Two posts over the flat land, and the drawing is what was seen before, of the blocks of that mold. */
    private static void draw(String what, double z) {
        for (int i = 0; i < 2; i++) {
            look(i == 0 ? -7.5 : 5.5, Land.height(i == 0 ? -8 : 5, (int) Math.floor(z)) + 1, z, 6);
            rest(3);
            click(USE);
            rest(3);
        }
        var seen = ghost();
        click(USE);
        rest(12);
        MoldScene.same(what, seen);
        var m = mold();
        Set<Block> drawn = server(() -> {
            var all = new HashSet<Block>();
            for (var s : data().drafts[0].map.cells.values()) all.add(s.getBlock());
            return all;
        });
        check(what + ": it is made by the mold that was chosen", m != null && drawn.containsAll(m.kinds()), m + ", " + drawn);
    }

    private static void erase() {
        tap(code("key.runo.clear"));
        rest(8);
    }

    static void run() {
        fresh(BAR);
        int g = Land.height(0, 0);
        hover(-1, g + 13, -22, -1, g, -6);
        page(Page.TRAIL);
        rest(8);

        // Nothing is drawn yet, and nothing is missing.
        list();
        point(4, 4);
        rest(6);
        shot("shelf-0-nothing-drawn");
        check("a plain path is made of the mix, and that is there beside them", choosing(), "it is not");
        over("runo.mold.street");
        rest(6);
        shot("shelf-1-pointed-at");
        click(HIT);
        rest(3);
        shot("shelf-1-taken");
        check("a mold has its own blocks, so the mix goes away", !choosing(), "it does not");
        rest(20);
        check("one click and it is the one", used().equals("runo.mold.street") && MC.screen instanceof BookScreen, used());
        close();
        shot("shelf-2-said");
        check("the trail stays on the ground", way() == Op.GROUND, way());
        draw("street", -5.5);
        shot("shelf-3-street");

        // There is nothing to build it with: the leaf opens where a block is changed, and they are there all the same.
        give(book(1), new ItemStack(Items.DIRT, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64));
        rest(6);
        list();
        check("something is missing, and the leaf opens on it", choosing(), "nothing is");
        point(4, 4);
        rest(4);
        shot("shelf-4-missing");
        take("runo.mold.wood");
        shot("shelf-5-another");
        check("one click there too", used().equals("runo.mold.wood") && choosing(), used());
        var was = drawnBlocks();
        close();
        check("what has pillars is a bridge", way() == Op.BRIDGE, way());
        check("what was drawn before stays as it is", drawnBlocks().equals(was), "it does not");
        erase();
        draw("wooden bridge", -5.5);
        shot("shelf-6-bridge");

        // While a trail is being marked, that one is made by it.
        erase();
        for (double x : new double[]{-7.5, 5.5}) {
            look(x, Land.height((int) Math.floor(x), -6) + 1, -5.5, 6);
            rest(3);
            click(USE);
            rest(3);
        }
        list();
        take("runo.mold.stone");
        close();
        check("the posts are still there", ((List<?>) kept("Gesture", "path")).size() == 2, kept("Gesture", "path"));
        click(USE);
        rest(12);
        var stone = mold();
        check("and the line in the hand is made by the new one", stone.name.equals("runo.mold.stone") && kinds().containsAll(List.of(Blocks.STONE_BRICK_WALL, Blocks.POLISHED_ANDESITE, Blocks.CHISELED_STONE_BRICKS)) && !kinds().contains(Blocks.SPRUCE_FENCE), kinds());
        shot("shelf-7-line-in-hand");
        erase();

        // One that is ready made and not in the book: only what is chosen at the end takes a place in it.
        int had = server(() -> data().molds.size());
        list();
        take("runo.mold.garden");
        take("runo.mold.wall");
        rest(4);
        check("looking at them takes no place in the book", server(() -> data().molds.size()) == had, server(() -> data().molds.size()));
        close();
        check("the one that was left chosen does", until(20, () -> server(() -> data().molds.size() == had + 1 && data().molds.get(data().mold).name.equals("runo.mold.wall"))), server(() -> data().molds.size()));
        check("and it is used", used().equals("runo.mold.wall") && way() == Op.GROUND, used() + ", " + way());

        // The door, and the way back.
        list();
        take("runo.mold.lane");
        door();
        check("it shows the one that was chosen on the leaf", ((Component) call(field(MC.screen, "molds"), "mold")).getString().equals("runo.mold.lane"), "another");
        rest(6);
        shot("shelf-8-door");
        MoldScene.card("runo.mold.stone");
        tap(GLFW.GLFW_KEY_ESCAPE);
        check("back on the leaf", until(20, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(6);
        point(4, 4);
        shot("shelf-8-back");
        check("with the one that was chosen there", used().equals("runo.mold.stone") && way() == Op.BRIDGE, used() + ", " + way());
        take("runo.screen.molds.without");
        close();
        check("the first one is the plain path again, on the ground", used().equals("none") && way() == Op.GROUND, used() + ", " + way());

        // With works in the queue, it is under what they take.
        list();
        take("runo.mold.street");
        close();
        draw("the street once more", -5.5);
        server(() -> {
            for (var b : List.of(Blocks.STONE_BRICKS)) me().getInventory().add(new ItemStack(b, 5));
        });
        tap(code("key.runo.execute"));
        quiet(400);
        rest(10);
        list();
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(10, () -> MC.screen == null);
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(12);
        point(4, 4);
        rest(4);
        shot("shelf-9-queue");
        take("runo.mold.mine");
        shot("shelf-9-queue-taken");
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(10, () -> MC.screen == null);
        rest(4);
        check("a mine is a tunnel", used().equals("runo.mold.mine") && way() == Op.TUNNEL, used() + ", " + way());

        // A book with as many as it keeps: they do not all fit, and there is no place for one more.
        server(() -> {
            var d = data();
            for (int i = d.molds.size(); i < Mold.MOST; i++) d.molds.add(d.molds.get(i % 5).named("Way " + i));
            runo.net.Net.to(me(), new runo.net.ToClient.Molds(List.copyOf(d.molds), d.mold));
        });
        rest(6);
        list();
        shot("shelf-10-full");
        take("runo.mold.garden");
        shot("shelf-10-full-one-more");
        close();
        check("no place for another: the trail goes on as it was", used().equals("runo.mold.mine") && server(() -> data().molds.size()) == Mold.MOST, used());
        shot("shelf-10-full-said");

        // With another rune they are not in the way.
        page(Page.PLAIN);
        list();
        point(4, 4);
        rest(2);
        shot("shelf-11-another-rune");
        check("they are only there for the trail", !game(() -> {
            var f = Class.forName("runo.client.Shelf").getDeclaredMethod("there");
            f.setAccessible(true);
            return (boolean) f.invoke(null);
        }), "they are");
        close();
        page(Page.TRAIL);
        list();
        take("runo.screen.molds.without");
        close();
        while (way() != Op.GROUND) {
            tap(code("key.runo.mode"));
            rest(2);
        }
    }

    private static HashMap<Long, BlockState> drawnBlocks() {
        return server(() -> new HashMap<>(data().drafts[0].map.cells));
    }

    private static Set<Block> kinds() {
        var all = new HashSet<Block>();
        for (var s : drawnBlocks().values()) all.add(s.getBlock());
        return all;
    }

    private static Object call(Object of, String name) {
        return game(() -> {
            var f = of.getClass().getDeclaredMethod(name);
            f.setAccessible(true);
            var m = f.invoke(of);
            return m instanceof Mold x ? Component.literal(x.name) : m;
        });
    }

    /** The word under them. */
    static void door() {
        press(of("X") + 20, top() + of("DOOR") + 4);
        check("the word under them leads to where they are painted", until(20, MoldScene::open), MC.screen);
        rest(4);
    }

    /** In every language, as large as it gets, with something missing and with nothing. */
    static void words() {
        fresh(BAR);
        int g = Land.height(0, 0), was = game(() -> MC.options.guiScale().get());
        hover(-1, g + 13, -22, -1, g, -6);
        page(Page.TRAIL);
        scale(4);
        try {
            for (int round = 0; round < 2; round++) {
                for (var code : Words.all()) {
                    game(() -> Words.choose(code));
                    rest(2);
                    list();
                    var tight = game(() -> {
                        var no = new ArrayList<String>();
                        int wide = of("WIDE");
                        if (MC.font.width(Component.translatable("runo.screen.molds.open")) > wide) no.add(Component.translatable("runo.screen.molds.open").getString());
                        for (var n : names()) {
                            var title = Component.translatable("runo.screen.molds.now", n);
                            if (MC.font.width(title) > (wide - 14) / 0.62f) no.add(title.getString() + " " + MC.font.width(title));
                        }
                        return no;
                    });
                    check("the words have room in " + code, tight.isEmpty(), tight);
                    if (round == 0) over("runo.mold.covered");
                    else point(4, 4);
                    rest(3);
                    shot("shelf-tongue-" + round + "-" + code);
                    close();
                }
                if (round > 0) break;
                game(() -> Words.choose("en_us"));
                list();
                take("runo.mold.street");
                close();
                draw("street", -5.5);
                give(book(1), new ItemStack(Items.DIRT, 5));
            }
        } finally {
            if (MC.screen != null) tap(GLFW.GLFW_KEY_ESCAPE);
            game(() -> Words.choose("game"));
            scale(was);
        }
        erase();
        list();
        take("runo.screen.molds.without");
        close();
    }

    private static void scale(int s) {
        game(() -> {
            MC.options.guiScale().set(s);
            MC.resizeDisplay();
        });
        rest(6);
    }
}
