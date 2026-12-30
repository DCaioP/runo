package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;
import runo.book.BookData;
import runo.book.BookMenu;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.ClientBook;
import runo.core.Rack;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** In creative: a new book, a rune that nobody had to make, a drawing that asks for nothing; and from there to survival and back, whatever is on the screen. */
final class CreativeScene {
    /** The leaf of the runes: where each of the two bars begins, and the first line of them. */
    private static final int[] BAR_AT = {14, 157};
    private static final int FIRST = 28, ROW = 19;

    private CreativeScene() {}

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of instanceof Class<?> ? null : of);
        });
    }

    private static ToClient.Book book() {
        return (ToClient.Book) field(ClientBook.class, "book");
    }

    private static ToClient.Bills bills() {
        return (ToClient.Bills) field(ClientBook.class, "bills");
    }

    private static List<ToClient.Task> tasks() {
        return ((ToClient.Queue) field(ClientBook.class, "queue")).tasks();
    }

    private static long missing() {
        var b = bills();
        long n = b == null ? 0 : b.lines().stream().mapToLong(ToClient.Line::missing).sum() + Math.max(0, b.energy() - b.power());
        for (var t : tasks()) n += t.lacks() + (t.tired() ? 1 : 0);
        return n;
    }

    private static int said() {
        return ((List<?>) field(ClientBook.class, "said")).size();
    }

    /** As a player does it, by the command that F3 + F4 also gives. */
    private static void mode(String to) {
        game(() -> MC.player.connection.sendCommand("gamemode " + to));
        boolean free = to.equals("creative");
        check("the book goes to " + to + " at once", until(20, () -> book().free() == free), book().free());
        rest(3);
    }

    private static long runes() {
        return book().pages().stream().filter(s -> !s.isEmpty()).count();
    }

    /** All that the player has, in the bag and really in the book. */
    private static Map<String, Integer> things() {
        return server(() -> {
            var all = new TreeMap<String, Integer>();
            var stacks = new ArrayList<ItemStack>();
            for (int i = 0; i < me().getInventory().getContainerSize(); i++) stacks.add(me().getInventory().getItem(i));
            for (int i = 0; i < BookData.PAGES; i++) stacks.add(data().pages.getStackInSlot(i));
            for (int i = 0; i < Rack.SLOTS; i++) stacks.add(data().tools.getStackInSlot(i));
            for (var s : stacks) if (!s.isEmpty()) all.merge(s.getItem().toString(), s.getCount(), Integer::sum);
            return all;
        });
    }

    private static List<Block> land() {
        return server(() -> {
            var all = new ArrayList<Block>();
            for (var p : BlockPos.betweenClosed(-22, Land.GROUND, -22, 12, Land.height(-6, -6) + 14, 12)) {
                BlockState s = level().getBlockState(p);
                all.add(s.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT : s.blocksMotion() ? s.getBlock() : Blocks.AIR);
            }
            return all;
        });
    }

    private static int x(Page p) {
        return BAR_AT[BookData.LENT.indexOf(p) / BookData.BAR] + 60;
    }

    private static int y(Page p) {
        return FIRST + BookData.LENT.indexOf(p) % BookData.BAR * ROW + 8;
    }

    private static void open() {
        pages();
        check("the key opens the book", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        game(() -> MC.getToasts().clear());
        rest(16);
    }

    private static void over() {
        hover(-6, Land.height(-6, -6) + 10, -17, -6, Land.height(-6, -6), -5.5);
        rest(4);
    }

    /** The Plain, with a brush twice as wide, over the hill. */
    private static void sweep() {
        tap(GLFW.GLFW_KEY_1);
        rest(4);
        button(USE, true);
        for (int[] p : new int[][]{{-10, -8}, {-2, -8}, {-1, -1}, {-10, -1}}) look(p[0], Land.height(p[0], p[1]), p[1], 10);
        button(USE, false);
        rest(12);
        game(() -> MC.getToasts().clear());
    }

    static void run() {
        fresh();
        server(() -> { // nobody ever opened it, and there is nothing in it
            var d = data();
            for (int i = 0; i < Rack.SLOTS; i++) d.tools.setStackInSlot(i, ItemStack.EMPTY);
            d.floating = d.open = false;
            d.page = 0;
            d.changed();
            me().getInventory().clearContent();
            me().getInventory().selected = 0;
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        });
        mode("creative");
        server(() -> me().getInventory().setItem(0, new ItemStack(ModRegistry.GRIMOIRE.get())));
        stand(-10, -14, 0, Land.GROUND + 60, 60);
        rest(8);

        // ---- a new book, and the runes
        click(HIT);
        check("a blow in the air opens a new book", until(20, () -> data().open && ClientBook.open()), data().open);
        look(-6, Land.height(-6, -6) + 1, -6);
        rest(30);
        game(() -> MC.getToasts().clear());
        check("every rune is there", runes() == Page.values().length, runes());
        check("and none of them is in the book", things().keySet().stream().allMatch("grimoire"::equals), things());
        shot("creative-0-open");
        int told = said();
        tap(code("key.runo.tools"));
        rest(6);
        check("the key of the tools does nothing", data().wield == Rack.HAND && said() == told, data().wield + ", " + said());
        open();
        point(4, 4);
        rest(2);
        shot("creative-1-pages");
        var s = (BookScreen) MC.screen;
        aim(s.getGuiLeft() + x(Page.TIDE), s.getGuiTop() + y(Page.TIDE));
        rest(3);
        shot("creative-2-over-one");
        press(x(Page.SPROUT), y(Page.SPROUT));
        check("a click takes the rune, and the book gets out of the way", until(20, () -> MC.screen == null && server(() -> data().current()) == Page.SPROUT), MC.screen + ", " + data().current());

        // ---- drawn, done and taken back
        var had = things();
        var was = land();
        over();
        sweep();
        int size = drawn();
        check("it draws", size > 200, size);
        check("nothing is asked for", missing() == 0 && bills().energy() == 0, bills());
        shot("creative-3-drawn");
        tap(code("key.runo.execute"));
        film("creative-4-work", 6, 3);
        check("it is soon done", finish(120), "still working");
        rest(4);
        check("all of it", drawn() == 0 && !land().equals(was), drawn() + " of " + size);
        check("nothing was spent, and nothing came", things().equals(had), had + " to " + things());
        rest(30);
        shot("creative-5-done");
        tap(code("key.runo.undo"));
        check("it is taken back", finish(200), "still undoing");
        rest(10);
        check("the land is as it was", land().equals(was), "not the same");
        check("and so is all that one has", things().equals(had), had + " to " + things());
        shot("creative-6-undone");

        // ---- to survival and back, with nothing at hand and with the book open
        mode("survival");
        rest(12);
        check("the runes are gone", runes() == 0, runes());
        shot("creative-7-survival");
        server(() -> {
            data().pages.setStackInSlot(0, new ItemStack(ModRegistry.PAGES.get(Page.PLAIN).get()));
            data().tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
            data().tools.setStackInSlot(1, new ItemStack(Items.IRON_SHOVEL));
            data().changed();
            me().getInventory().setItem(9, new ItemStack(Items.DIRT, 5));
        });
        rest(6);
        open();
        shot("creative-8-survival-pages");
        boolean places = game(() -> menu().slots.get(0).isActive());
        mode("creative");
        rest(6);
        check("the places of the book give way to the runes", places && !game(() -> menu().slots.get(0).isActive()) && MC.screen instanceof BookScreen, MC.screen);
        point(4, 4);
        rest(2);
        shot("creative-9-changed-while-open");
        mode("survival");
        rest(6);
        check("and come back", game(() -> menu().slots.get(0).isActive() && menu().slots.get(0).hasItem() && menu().slots.get(BookMenu.OWN - Rack.SLOTS).hasItem()), "not there");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(6);

        // ---- a drawing that lacks blocks, and a work that goes from one mode to the other
        had = things();
        over();
        sweep();
        check("in survival it asks", missing() > 0, bills());
        shot("creative-10-survival-asks");
        mode("creative");
        rest(6);
        check("and in creative it no longer does", missing() == 0 && bills().slot() >= 0, bills());
        shot("creative-11-asks-nothing");
        server(() -> runo.Config.CREATIVE_PACE.set(200)); // or it would be over before anybody changed the mode
        tap(code("key.runo.execute"));
        until(40, () -> server(() -> queue().stream().anyMatch(j -> j.placed + j.cut > 40)));
        mode("survival");
        check("half way, it stands still for want of blocks", until(60, () -> !tasks().isEmpty() && missing() > 0), tasks());
        rest(16);
        shot("creative-12-half-way");
        server(() -> runo.Config.CREATIVE_PACE.set(runo.Config.CREATIVE_PACE.getDefault()));
        mode("creative");
        check("and goes on by itself", finish(200), "still working");
        rest(6);
        check("to the end", drawn() == 0, drawn());
        mode("survival");
        tap(code("key.runo.undo"));
        check("taken back in survival", finish(600), "still undoing");
        rest(10);
        check("the land is as it was", land().equals(was), "not the same");
        check("and so is all that one has", things().equals(had), had + " to " + things());

        // ---- another block, and the guide
        mode("creative");
        over();
        sweep();
        tap(code("key.runo.blocks"));
        check("the list opens", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(16);
        shot("creative-13-list");
        press(BAR_AT[1] + 40, 46);
        rest(10);
        shot("creative-14-any-block");
        press(24, SlipScene.place(field(MC.screen, "choosing"), "top") + 8);
        rest(10);
        check("it is changed, and not left out", server(() -> data().drafts[0].left.size() == 0 && data().drafts[0].map.cells.values().stream().noneMatch(b -> b.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))), drawn());
        point(4, 4);
        rest(2);
        shot("creative-15-changed");
        check("nothing is asked for the other block either", missing() == 0, bills());
        press(-10, 20);
        rest(12);
        var mark = HelpScene.marks().get(0);
        aim(mark.x() + mark.w() - 5, mark.y() + 3);
        click(HIT);
        rest(30);
        point(4, 4);
        rest(30);
        shot("creative-16-guide");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(20, () -> MC.screen == null);
        tap(code("key.runo.clear"));
        mode("survival");
    }

    /** The same leaf and the same corner in every language, to be looked at side by side. */
    static void words() {
        fresh();
        mode("creative");
        over();
        sweep();
        for (var code : runo.client.Words.all()) {
            game(() -> runo.client.Words.choose(code));
            rest(4);
            game(() -> MC.getToasts().clear());
            shot("creative-words-" + code + "-0");
            open();
            point(4, 4);
            rest(2);
            shot("creative-words-" + code + "-1");
            tap(GLFW.GLFW_KEY_ESCAPE);
            until(20, () -> MC.screen == null);
        }
        game(() -> runo.client.Words.choose("game"));
        tap(code("key.runo.clear"));
        mode("survival");
    }
}
