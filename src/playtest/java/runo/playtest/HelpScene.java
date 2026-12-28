package runo.playtest;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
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

    private record Mark(int x, int y, int w, String place) {}

    private static List<Mark> marks() {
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
        down(code("key.runo.book"));
        until(40, () -> MC.screen instanceof BookScreen);
        up(code("key.runo.book"));
        rest(6);
        var had = server(() -> me().getInventory().items.stream().mapToInt(ItemStack::getCount).sum());
        leaf("PAGES", 5);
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
        int book = code("key.runo.book");
        down(book);
        until(40, () -> MC.screen instanceof BookScreen);
        up(book);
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
        game(() -> Words.choose("game"));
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
