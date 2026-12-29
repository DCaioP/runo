package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.item.ItemStack;
import runo.book.Page;
import runo.client.Seen;
import runo.registry.ModRegistry;

import java.util.Locale;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** What others see: the twelve tools in the hand of somebody who uses them, from the front and from behind. */
final class SeenScene {
    private SeenScene() {}

    private static void camera(CameraType c) {
        game(() -> MC.options.setCameraType(c));
        rest(2);
    }

    /** Degrees the arm is turned to, or null when it is left alone. */
    private static float[] arm(boolean right) {
        return game(() -> Seen.arm(MC.player, right, 0, 0, 0));
    }

    static void run() {
        int fov = game(() -> MC.options.fov().get());
        game(() -> MC.options.fov().set(38));
        check("the tool has its layer", game(() -> ((PlayerRenderer) MC.getEntityRenderDispatcher().getRenderer(MC.player)).layers.stream().filter(l -> l.getClass().getSimpleName().equals("SeenLayer")).count()) == 1, "missing");
        for (var bar : HandsScene.BARS) {
            fresh(bar);
            stand(-10, -14, -5.5, Land.height(-6, -8) + 1, -7.5);
            for (var p : bar) {
                var name = "seen-" + p.name().toLowerCase(Locale.ROOT);
                page(p);
                rest(24);
                look(-5.5, Land.height(-6, -8) + 1, -7.5, 2);
                camera(CameraType.THIRD_PERSON_FRONT);
                shot(name + "-0-front");
                camera(CameraType.THIRD_PERSON_BACK);
                shot(name + "-1-back");
                camera(CameraType.THIRD_PERSON_FRONT);
                var before = arm(true);
                check("the arm holds " + name, before != null && arm(false) == null, "it does not");
                button(USE, true);
                float most = 0;
                for (int i = 0; i < 8; i++) {
                    if (i == 3) shot(name + "-2-used");
                    var a = arm(true);
                    for (int j = 0; j < 3 && before != null && a != null; j++) most = Math.max(most, Math.abs(a[j] - before[j]) * 57.3f);
                    rest(1);
                }
                look(-3.5, Land.height(-4, -5) + (p.pulls() ? p == Page.WELL ? -3 : 7 : 1), -4.5, 8);
                shot(name + "-3-drag");
                button(USE, false);
                check("using " + name + " is seen", most > 2, most);
                rest(6);
            }
        }
        // The book in the other hand, and the tool still there.
        server(() -> {
            var s = me().getInventory().getItem(0).copy();
            me().getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, s);
        });
        down(sneak());
        rest(2);
        tap(code("key.runo.book"));
        up(sneak());
        rest(10);
        if (!data().open) tap(code("key.runo.book"));
        rest(24);
        look(-5.5, MC.player.getEyeY() - 0.3, -7.5, 3);
        check("both arms are busy", arm(true) != null && arm(false) != null, "no");
        shot("seen-both-0-front");
        camera(CameraType.THIRD_PERSON_BACK);
        shot("seen-both-1-back");
        // In the inventory, the same.
        camera(CameraType.FIRST_PERSON);
        tap(MC.options.keyInventory);
        until(60, () -> MC.screen != null);
        rest(8);
        shot("seen-inventory");
        if (MC.screen != null) tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        rest(4);
        tap(code("key.runo.book"));
        until(60, () -> !data().open);
        rest(20);
        check("closed, the arm is let go", arm(true) == null, "still held");
        game(() -> MC.options.fov().set(fov));
    }

    /** Two bars of pages: the key, the numbers, the wheel, and how both look in the book. */
    static void bars() {
        fresh(BAR);
        stand(-10, -14, -5.5, Land.height(-6, -8) + 1, -7.5);
        page(Page.STAKE);
        shot("bars-0-one");
        int sprint = MC.options.keySprint.getKey().getValue();
        down(sprint);
        rest(2);
        wheel(-1);
        up(sprint);
        rest(3);
        check("with nothing on the other bar the wheel turns pages, sprinting or not", data().page == 2, data().page);
        server(() -> {
            int i = runo.book.BookData.BAR;
            for (var p : new Page[]{Page.RIVER, Page.MOUNTAIN, Page.LINK}) data().pages.setStackInSlot(i++, new ItemStack(ModRegistry.PAGES.get(p).get()));
            data().changed();
        });
        rest(6);
        shot("bars-1-two");
        int key = code("key.runo.bar");
        tap(key);
        check("the key goes to the page in the same place of the other bar", until(10, () -> data().page == 11), data().page);
        film("bars-2-swap", 2, 5);
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_2);
        check("the numbers are of the bar in use", until(10, () -> data().page == 10), data().page);
        rest(20);
        shot("bars-3-mountain");
        wheel(1);
        wheel(1);
        check("and so is the wheel", until(10, () -> data().page == 17), data().page);
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_1);
        check("back to the first of the second bar", until(20, () -> data().page == 9), data().page);
        down(sprint);
        rest(2);
        wheel(-1);
        check("sprinting, the wheel goes to the other bar", until(10, () -> data().page == 0), data().page);
        wheel(1);
        check("and back", until(10, () -> data().page == 9), data().page);
        up(sprint);
        rest(40);
        // A slow server: what it said before the last turn comes after it, and the next key must still count.
        var late = game(() -> (runo.net.ToClient.Book) LessonScene.field(runo.client.ClientBook.class, "book"));
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_2);
        game(() -> runo.client.ClientBook.receive(late));
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_1);
        rest(10);
        check("a late answer does not swallow a key", data().page == 9 && game(() -> ((runo.net.ToClient.Book) LessonScene.field(runo.client.ClientBook.class, "book")).page()) == 9, data().page);
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_9);
        rest(2);
        tap(key);
        rest(2);
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_9);
        rest(2);
        tap(key);
        check("where there is no page in that place, it goes to the first one", until(10, () -> data().page == 9), data().page);
        // In the book: both bars, and the link beside them.
        for (var code : new String[]{"pt_br", "en_us", "de_de", "ru_ru", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            pages();
            until(30, () -> MC.screen instanceof runo.client.BookScreen);
            rest(8);
            point(4, 4);
            rest(2);
            shot("bars-4-" + code);
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            until(60, () -> MC.screen == null);
        }
        game(() -> runo.client.Words.choose("pt_br"));
        int scale = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        shot("bars-5-scale-4");
        pages();
        rest(8);
        shot("bars-6-scale-4-book");
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        game(() -> {
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
            runo.client.Words.choose("game");
        });
    }

    /** A tool on every page: the mouse is theirs, and the bar tells how to get into the book. */
    static void way() {
        fresh(BAR);
        stand(-10, -14, -5.5, Land.height(-6, -8) + 1, -7.5);
        for (var code : new String[]{"pt_br", "en_us", "fr_fr", "ru_ru", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            rest(4);
            shot("way-0-" + code);
        }
        game(() -> runo.client.Words.choose("pt_br"));
        for (int i = 0; i < 9; i++) {
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_1 + i);
            rest(2);
            click(USE);
            rest(3);
            if (MC.screen != null) check("the mouse is for the tools", false, MC.screen);
        }
        pages();
        check("the middle button opens the book with a tool on every page", until(30, () -> MC.screen instanceof runo.client.BookScreen), MC.screen);
        rest(8);
        shot("way-1-inside");
        point(4, 4);
        pages();
        check("and closes it", until(30, () -> MC.screen == null), MC.screen);
        rest(4);
        // The key of the book, held down, is one press: it closes and stays closed.
        int book = code("key.runo.book");
        down(book);
        for (int i = 0; i < 20; i++) again(book);
        check("the key closes the book, once", until(20, () -> !data().open) && MC.screen == null, data().open);
        up(book);
        rest(4);
        tap(book);
        check("and opens it", until(20, () -> data().open), data().open);
        rest(20);
        // The same in the bag, where the book is looked at.
        game(() -> MC.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(MC.player)));
        rest(4);
        var bag = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen;
        var at = bag.getMenu().slots.get(36);
        point(bag.getGuiLeft() + at.x + 8, bag.getGuiTop() + at.y + 8);
        rest(4);
        shot("way-2-tooltip");
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        int scale = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        shot("way-3-scale-4");
        game(() -> {
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
            runo.client.Words.choose("game");
        });
    }

    /** Degrees both arms had each time a body was drawn, while somebody looks. */
    private static java.util.List<float[]> drawn;

    static void drew(net.minecraftforge.client.event.RenderPlayerEvent.Post e) {
        if (drawn == null || e.getEntity() != MC.player || e.getPartialTick() != 1) return; // with a shader the shadow of the player is drawn too, and that one moves
        var m = e.getRenderer().getModel();
        drawn.add(new float[]{m.rightArm.xRot * 57.3f, m.rightArm.yRot * 57.3f, m.leftArm.xRot * 57.3f, m.leftArm.yRot * 57.3f});
    }

    /** The little figure of the inventory stands still, whichever way the player looks in the world: a book open in one hand, a tool in the other. */
    static void doll() {
        fresh(Page.PLAIN);
        server(() -> {
            var s = me().getInventory().getItem(0).copy();
            me().getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, s);
        });
        rest(10);
        if (!data().open) tap(code("key.runo.book"));
        rest(20);
        for (var side : new double[][]{{0, 30}, {30, 0}, {0, -60}}) {
            stand(-10, -14, -10 + side[0], Land.height(-10, -14) - 3, -14 + side[1]);
            rest(10);
            game(() -> MC.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(MC.player))); // its key may need a real Shift, which there is not here
            check("the inventory is open", until(60, () -> MC.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen), MC.screen);
            rest(6);
            var seen = new java.util.ArrayList<float[]>();
            game(() -> drawn = seen);
            rest(24);
            game(() -> drawn = null);
            float jump = 0;
            for (int i = 1; i < seen.size(); i++) for (int j = 0; j < 4; j++) jump = Math.max(jump, Math.abs(seen.get(i)[j] - seen.get(i - 1)[j]));
            System.out.printf("[playtest] looking to %.0f %.0f: %d pictures, the arms jump up to %.1f degrees between two%n", side[0], side[1], seen.size(), jump);
            check("the figure of the inventory does not tremble", seen.size() > 20 && jump < 2, jump);
            shot("doll-" + (int) side[0] + "-" + (int) side[1]);
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            until(60, () -> MC.screen == null);
            rest(4);
        }
    }
}
