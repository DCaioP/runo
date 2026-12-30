package runo.playtest;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import runo.block.MonolithBlock;
import runo.block.MonolithMenu;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.GuideScreen;
import runo.client.MonolithScreen;
import runo.client.Words;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LessonScene.call;
import static runo.playtest.LessonScene.field;
import static runo.playtest.Playtest.*;

/** Presses every question mark of the screens where things are done, and looks at whether the guide opens where that is explained. */
final class HelpScene {
    private HelpScene() {}

    record Mark(int x, int y, int w, String place) {}

    static List<Mark> marks() {
        return game(() -> {
            var all = new ArrayList<Mark>();
            var s = MC.screen;
            for (var m : (List<?>) (s instanceof BookScreen ? field(s, "seals") : call(s, "seals")))
                all.add(new Mark((int) field(m, "x"), (int) field(m, "y"), (int) field(m, "w"), (String) field(m, "place")));
            return all;
        });
    }

    private static String tab() {
        return game(() -> field(MC.screen, "tab").toString());
    }

    private static void show(String tab) {
        game(() -> {
            for (var t : field(MC.screen, "tab").getClass().getEnumConstants()) if (t.toString().equals(tab)) call(MC.screen, "show", t, false);
        });
        rest(3);
    }

    /** Whether the open leaves are those where that is said. */
    private static boolean shown(String place) {
        return game(() -> {
            var r = guide();
            var leaf = (Integer) ((Map<?, ?>) field(r, "places")).get(place);
            return leaf != null && leaf / 2 == (int) field(r, "spread");
        });
    }

    private static Object guide() {
        return MC.screen instanceof GuideScreen ? field(MC.screen, "guide") : ((Map<?, ?>) field(MC.screen, "readings")).entrySet().stream().filter(e -> e.getKey().toString().equals("GUIDE")).findFirst().orElseThrow().getValue();
    }

    private static int spread() {
        return game(() -> (int) field(guide(), "spread"));
    }

    /** The middle of the button that leads back. */
    private static void back() {
        int left = game(() -> MC.screen instanceof GuideScreen ? (int) field(MC.screen, "left") : (int) call(MC.screen, "getGuiLeft"));
        int top = game(() -> MC.screen instanceof GuideScreen ? (int) field(MC.screen, "top") : (int) call(MC.screen, "getGuiTop"));
        aim(left + 72, top + 210);
        rest(1);
    }

    private static void read(String shot) {
        rest(14);
        aim(MC.screen.width / 2.0, MC.screen.height / 2.0);
        Hands.click(HIT);
        rest(16);
        shot(shot);
    }

    private static void leaf(String tab, int least) {
        show(tab);
        aim(4, 4);
        shot("help-" + tab.toLowerCase());
        var all = marks();
        int before = spread();
        check(tab + " has its question marks", all.size() >= least, all.size());
        for (int i = 0; i < all.size(); i++) {
            var m = all.get(i);
            aim(m.x + m.w - 6, m.y + 4);
            rest(1);
            if (i == 0) shot("help-" + tab.toLowerCase() + "-over");
            Hands.click(HIT);
            rest(1);
            check(m.place + " opens the guide", tab().equals("GUIDE"), tab());
            check(m.place + " is what is read", shown(m.place), "another leaf");
            if (i == 0) {
                rest(4);
                shot("help-" + tab.toLowerCase() + "-turning");
            }
            read("help-" + m.place.substring(11));
            // The button, on the leaf it opened at and on others; Escape; and the bookmark one came from.
            var how = List.of("the button", "the button, leaves later,", "Escape", "the bookmark").get(i % 4);
            if (i % 4 == 1) for (int n = 0; n < 2; n++) wheel(-1);
            if (i % 4 < 2) {
                back();
                if (i == 0) shot("help-" + tab.toLowerCase() + "-back");
                Hands.click(HIT);
            } else if (i % 4 == 2) tap(GLFW.GLFW_KEY_ESCAPE);
            else {
                var from = game(() -> ((Enum<?>) field(MC.screen, "back")).ordinal());
                int left = game(() -> (int) call(MC.screen, "getGuiLeft")), top = game(() -> (int) call(MC.screen, "getGuiTop"));
                aim(left - 10, top + 20 + from * 24);
                Hands.click(HIT);
            }
            rest(2);
            check(how + " leads back to " + tab, MC.screen instanceof BookScreen && tab().equals(tab), MC.screen);
            check("the guide is left where it was", spread() == before, spread());
        }
    }

    private static void click(Mark m) {
        aim(m.x + m.w - 6, m.y + 4);
        Hands.click(HIT);
        rest(1);
    }

    static void run() {
        game(() -> Words.choose("pt_br"));
        fresh(BAR);
        look(0, Land.GROUND + 30, 30);
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(6);
        var had = server(() -> me().getInventory().items.stream().mapToInt(ItemStack::getCount).sum());
        leaf("PAGES", 4);
        leaf("DRAFTS", 4);
        leaf("PLANS", 2);
        show("PAGES");
        var title = marks().get(0);
        aim(title.x + 5, title.y + 4);
        Hands.click(HIT);
        rest(1);
        check("the title itself leads there too", tab().equals("GUIDE") && shown(title.place), tab());
        // Whoever cannot read it changes the language on the way, and still finds the way back.
        show("LANGUAGE");
        game(() -> call(MC.screen, "write"));
        game(() -> Words.choose("de_de"));
        game(() -> call(MC.screen, "write"));
        show("GUIDE");
        check("in another language it is the same that is read", shown(title.place), "another leaf");
        read("help-german");
        back();
        Hands.click(HIT);
        rest(2);
        check("and the button is still there", tab().equals("PAGES"), tab());
        game(() -> Words.choose("pt_br"));
        game(() -> call(MC.screen, "write"));
        // Closing the book while reading: next time it opens where the work was.
        click(marks().get(0));
        check("reading again", tab().equals("GUIDE"), tab());
        tap(code("key.runo.book"));
        rest(6);
        check("the key of the book closes it", MC.screen == null, MC.screen);
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(6);
        check("and it opens where the work was", tab().equals("PAGES"), tab());
        // The bookmark of the guide is for reading: there is nowhere to go back to.
        show("GUIDE");
        check("no way back for who came to read", game(() -> field(guide(), "from")) == null, "a button");
        shot("help-reading");
        show("PAGES");
        check("nothing was taken from the bag", server(() -> me().getInventory().items.stream().mapToInt(ItemStack::getCount).sum()).equals(had), "items");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        stone();
        blocks();
        molds();
        game(() -> Words.choose("game"));
    }

    /** The list of blocks and the queue, which are leaves of their own over the drafts. */
    private static void blocks() {
        BlocksScene.gale(new ItemStack(Items.DIRT, 6), new ItemStack(Items.STONE_BRICKS, 64));
        lookup("blocks.0");
        server(() -> {
            for (int i = 1; i < 9; i++) me().getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        });
        QueueScene.speed(1);
        try {
            tap(code("key.runo.execute"));
            check("a work goes on", until(20, () -> server(() -> runo.book.Works.busy(me()))), queue());
            lookup("queue.1");
        } finally {
            QueueScene.speed(24);
        }
    }

    /** Presses that one on what the key of the blocks opens, and comes back. */
    private static void lookup(String place) {
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(12);
        var m = marks().stream().filter(x -> x.place.equals("runo.guide." + place)).findFirst();
        check(place + " has its question mark", m.isPresent(), marks());
        if (m.isPresent()) {
            click(m.get());
            check(place + " opens the guide", tab().equals("GUIDE") && shown(m.get().place), tab());
            read("help-" + place);
            back();
            Hands.click(HIT);
            rest(6);
            check("the button leads back to the list", tab().equals("DRAFTS"), tab());
        }
        while (MC.screen != null) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
    }

    /** The one over the molds has a screen of its own. */
    private static void molds() {
        fresh(Page.TRAIL);
        page(Page.TRAIL);
        MoldScene.enter();
        var s = game(() -> call(MC.screen, "help", net.minecraft.network.chat.Component.translatable("runo.screen.molds")));
        var m = new Mark((int) field(s, "x"), (int) field(s, "y"), (int) field(s, "w"), (String) field(s, "place"));
        click(m);
        check(m.place + " opens the guide over the molds", MC.screen instanceof GuideScreen && shown(m.place), MC.screen);
        read("help-molds");
        back();
        Hands.click(HIT);
        rest(3);
        check("closing it goes back to the molds", MC.screen != null && MC.screen.getClass().getSimpleName().equals("MoldScreen"), MC.screen);
        while (MC.screen != null) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
    }

    private static void stone() {
        var c = new BlockPos(-4, Land.height(-4, -6) + 1, -6);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(c.above(i), ModRegistry.MONOLITH.get().defaultBlockState().setValue(MonolithBlock.PART, i), 3);
        });
        stand(-6.5, -8, -3.5, c.getY() + 1.4, -5.5);
        if (data().open) tap(code("key.runo.book"));
        rest(6);
        Hands.click(USE);
        if (!until(30, () -> MC.screen instanceof MonolithScreen)) {
            check("the stone opens", false, MC.screen);
            return;
        }
        rest(4);
        shot("help-stone");
        for (int i = 0; i < 2; i++) {
            var m = marks().get(i);
            aim(m.x + m.w - 6, m.y + 4);
            Hands.click(HIT);
            rest(1);
            check(m.place + " opens the guide over the stone", MC.screen instanceof GuideScreen && shown(m.place), MC.screen);
            read("help-" + m.place.substring(11));
            if (i == 0) {
                back();
                Hands.click(HIT);
            } else tap(GLFW.GLFW_KEY_ESCAPE);
            rest(2);
            check("closing it goes back to the stone", MC.screen instanceof MonolithScreen && MC.player.containerMenu instanceof MonolithMenu, MC.screen);
            check("which is still open for the server", server(() -> me().containerMenu instanceof MonolithMenu), "closed");
        }
        shot("help-stone-again");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(2);
        Screen now = MC.screen;
        check("and then it closes", now == null, now);
    }
}
