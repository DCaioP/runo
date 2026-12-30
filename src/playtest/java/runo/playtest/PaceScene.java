package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import runo.book.BookData;
import runo.book.BookMenu;
import runo.book.Page;
import runo.book.Works;
import runo.client.BookScreen;
import runo.client.Words;
import runo.core.Rack;
import runo.registry.ModRegistry;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The five places for tools, hourglasses and gifts, filled with the pointer: three tools against one that does for all of them, and what of the same work goes faster. */
final class PaceScene {
    private PaceScene() {}

    /** Where that is in the bag, among all the slots of the screen. */
    private static int bag(Item what) {
        return game(() -> {
            var all = menu().slots;
            for (int i = BookMenu.OWN; i < all.size(); i++) if (all.get(i).getItem().is(what)) return i;
            return -1;
        });
    }

    /** From the bag to one of the places, with two clicks. */
    private static void carry(Item what, int place) {
        slot(bag(what), false);
        rest(2);
        slot(BookData.PAGES + place, false);
        rest(3);
    }

    /** Over the places, or over the number. */
    private static void over(int x, int y) {
        var on = (BookScreen) MC.screen;
        aim(on.getGuiLeft() + x, on.getGuiTop() + y);
        rest(2);
    }

    /** Blocks placed a second. */
    private static long pace() {
        return Math.round(server(() -> runo.book.Grimoire.worker(me(), false).tempo().placing()));
    }

    private static void open() {
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(4);
        press(-10, 18); // the bookmark of the pages: the book opens where it was closed
        rest(12);
    }

    private static void shut() {
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        rest(6);
    }

    /** How many ticks the last well took to be filled again. */
    private static int back;

    /** The same wide well, dug and given back: ticks for the first. */
    private static int dig(String name) {
        server(() -> {
            for (int i = 0; i < Rack.SLOTS; i++) if (Rack.isTool(data().tools.getStackInSlot(i))) data().tools.getStackInSlot(i).setDamageValue(0);
        });
        int g = Land.height(2, 2);
        hover(-14, g + 14, -14, 2.5, g + 1, 2.5);
        page(Page.WELL);
        if (name.startsWith("4")) { // the brush stays as it was left
            down(sneak());
            rest(3);
            for (int i = 0; i < 5; i++) wheel(1);
            up(sneak());
            rest(3);
        }
        hover(-14, g + 14, -14, 2.5, g + 1, 2.5);
        button(USE, true);
        rest(2);
        look(2.5, g - 6, 2.5, 12);
        button(USE, false);
        rest(12);
        int most = drawn();
        check(name + ": there is a lot to dig, and room for it", most > 1000 && most < 1700, most);
        long t = level().getGameTime();
        tap(code("key.runo.execute"));
        check(name + ": it begins", until(40, () -> server(() -> Works.of(level().getServer()).byBook(me().getUUID()) != null)), "no work");
        rest(8);
        film("pace-" + name, 3, 4); // over before the work is, or it would be what is measured
        check(name + ": it ends", finish(1200), "still working");
        int took = (int) (level().getGameTime() - t);
        check(name + ": all of it is dug", drawn() == 0, drawn() + " left of " + most); // a work that gave up ends as well, and hands back what it did not do
        System.out.println("[playtest] " + name + ": " + most + " blocks in " + took + " ticks, " + Math.round(most * 20.0 / took) + " a second");
        rest(20);
        t = level().getGameTime();
        tap(code("key.runo.undo"));
        check(name + ": it is given back", until(40, () -> server(() -> Works.of(level().getServer()).byBook(me().getUUID()) != null)) && finish(1200), "still working");
        back = (int) (level().getGameTime() - t);
        System.out.println("[playtest] " + name + ": given back in " + back + " ticks");
        rest(10);
        return took;
    }

    private static net.minecraft.server.level.ServerLevel level() {
        return Playtest.level();
    }

    static void run() {
        fresh(BAR);
        server(() -> {
            for (int i = 0; i < Rack.SLOTS; i++) data().tools.setStackInSlot(i, ItemStack.EMPTY);
            data().changed();
        });
        var glass = ModRegistry.HOURGLASS.get();
        give(book(2), new ItemStack(Items.DIRT, 64), new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.NETHERITE_SHOVEL), new ItemStack(Items.NETHERITE_AXE), new ItemStack(PlaytestMod.PAXEL.get()),
                new ItemStack(PlaytestMod.FEATHER.get()), new ItemStack(PlaytestMod.LENS.get()), new ItemStack(glass, 16), new ItemStack(glass, 16));
        rest(6);
        open();
        over(4, 4);
        film("pace-0-empty", 3, 12);
        over(208 + 8, 28 + 8);
        shot("pace-0-tip");

        // Three tools, and what is left for hourglasses.
        carry(Items.NETHERITE_PICKAXE, 0);
        carry(Items.NETHERITE_SHOVEL, 1);
        carry(Items.NETHERITE_AXE, 2);
        check("three tools with the pointer", server(() -> data().tools.getStackInSlot(0).is(Items.NETHERITE_PICKAXE) && data().tools.getStackInSlot(1).is(Items.NETHERITE_SHOVEL) && data().tools.getStackInSlot(2).is(Items.NETHERITE_AXE)), "no");
        check("at the pace of the cover", pace() == 120, pace());
        slot(bag(glass), false);
        rest(3);
        shot("pace-1-carrying");
        slot(BookData.PAGES + 3, false);
        rest(3);
        check("five of sixteen stay", server(() -> data().tools.getStackInSlot(3).getCount()) == 5 && game(() -> menu().getCarried().getCount()) == 11, game(() -> menu().getCarried().getCount()));
        shot("pace-1-running");
        slot(BookData.PAGES + 4, false);
        rest(3);
        slot(BookMenu.OWN + 26, false); // the others go back to the bag
        rest(3);
        check("three tools and ten", pace() == 960, pace());
        over(270, 16);
        rest(16);
        shot("pace-2-three");
        shut();
        look(0, Land.GROUND + 14, 30);
        rest(20);
        film("pace-3-floating", 3, 8);
        int three = dig("4-three"), threeBack = back;

        // One tool for all, and four places for hourglasses.
        open();
        for (int i = 0; i < 3; i++) slot(BookData.PAGES + i, true);
        carry(PlaytestMod.PAXEL.get(), 0);
        for (int k = 0; k < 6 && bag(glass) >= 0 && server(() -> data().rack().glasses()) < 20; k++) slot(bag(glass), true);
        check("one tool and twenty", pace() == 1800, pace());
        over(4, 4);
        rest(16);
        shot("pace-5-one");
        over(270, 16);
        shot("pace-5-why");
        int scale = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        over(270, 16);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(3);
            shot("pace-6-why-" + code);
        }
        for (var code : new String[]{"pt_br", "de_de", "ru_ru", "ja_jp"}) {
            game(() -> Words.choose(code));
            server(() -> data().tools.setStackInSlot(4, ItemStack.EMPTY));
            rest(3);
            over(256 + 8, 28 + 8);
            shot("pace-6-tip-" + code);
        }
        server(() -> data().tools.setStackInSlot(4, new ItemStack(glass, 5)));
        game(() -> {
            Words.choose("game");
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        rest(6);
        shut();
        look(0, Land.GROUND + 14, 30);
        rest(20);
        film("pace-7-floating", 3, 8);
        int one = dig("8-one");
        check("one tool for all digs as fast as three: the hourglasses have no part in it", Math.abs(one - three) <= 8, one + " against " + three);
        check("and with twice the hourglasses it fills faster", back < threeBack, back + " against " + threeBack);

        // What gives a power takes the place of five of them.
        open();
        slot(BookData.PAGES + 3, true);
        slot(BookData.PAGES + 4, true);
        slot(bag(PlaytestMod.FEATHER.get()), true);
        carry(PlaytestMod.LENS.get(), 4);
        check("two gifts leave room for ten", pace() == 960, pace());
        over(4, 4);
        rest(16);
        shot("pace-9-gifts");
        shut();
        look(0, Land.GROUND + 14, 30);
        rest(20);
        film("pace-9-floating", 3, 8);
        for (var code : new String[]{"pt_br", "de_de", "ru_ru"}) {
            game(() -> Words.choose(code));
            page(Page.STAKE);
            rest(14);
            shot("pace-9-strip-" + code);
        }
        // As full as the strip can be: five things that are no hourglass, and then four and some hourglasses.
        for (int n = 0; n < 2; n++) {
            boolean hurry = n == 1;
            server(() -> {
                data().tools.setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
                data().tools.setStackInSlot(1, new ItemStack(Items.NETHERITE_SHOVEL));
                data().tools.setStackInSlot(2, hurry ? new ItemStack(glass, 5) : new ItemStack(Items.NETHERITE_AXE));
                data().changed();
            });
            for (int s : new int[]{3, 4}) {
                game(() -> {
                    MC.options.guiScale().set(s);
                    MC.resizeDisplay();
                });
                game(() -> Words.choose("de_de"));
                page(Page.SPROUT);
                rest(14);
                shot("pace-9-strip-full-" + n + "-" + s);
            }
        }
        server(() -> {
            data().tools.setStackInSlot(0, new ItemStack(PlaytestMod.PAXEL.get()));
            for (int i = 1; i < 3; i++) data().tools.setStackInSlot(i, new ItemStack(glass, 5));
            data().changed();
        });
        game(() -> {
            Words.choose("game");
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        rest(6);
        dig("9-gifts");
        down(sneak()); // the brush as the other scenes expect it
        rest(3);
        for (int i = 0; i < 5; i++) wheel(-1);
        up(sneak());
        rest(3);

        // The book in the other hand, open: they go round it there too.
        down(sneak());
        rest(2);
        tap(code("key.runo.book"));
        up(sneak());
        rest(16);
        server(() -> {
            var book = me().getInventory().getItem(0).copy();
            me().getInventory().setItem(0, ItemStack.EMPTY);
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, book);
        });
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        check("in the other hand it opens there", until(20, () -> data().open && data().inHand), "no");
        rest(16);
        film("pace-10-hand", 3, 9);
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(4);
        shot("pace-10-hand-front");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        server(() -> me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY));
        rest(4);
    }
}
