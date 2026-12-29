package runo.playtest;

import runo.book.Page;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The fan of ways that the mode key opens. */
final class WaysScene {
    private static final Page[] BAR = {Page.PEBBLE, Page.WIND, Page.SPROUT, Page.RIVER, Page.PLATE, Page.MOSS, Page.PLAIN, Page.TRAIL, Page.SEED, Page.RAIN, Page.SLOPE, Page.MOUNTAIN};

    private WaysScene() {}

    /** Something the client keeps to itself. */
    static Object kept(String type, String name) {
        return game(() -> {
            var f = Class.forName("runo.client." + type).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        });
    }

    static void fan() {
        fresh(BAR);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PEBBLE);
        rest(6);
        int mode = code("key.runo.mode"), book = server(() -> data().page);
        // A tap goes on by one, and opens nothing.
        tap(mode);
        rest(3);
        check("a tap goes on to the next way", (int) kept("Gesture", "sculpt") == 1 && !(boolean) kept("Modes", "open"), kept("Gesture", "sculpt"));
        // Another mod with something on the same key, which looks at it as soon as it goes down: only without the book is it its turn.
        var other = MC.options.keyAdvancements;
        var own = other.getKey();
        var heard = new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Consumer<net.minecraftforge.client.event.InputEvent.Key> mod = e -> {
            while (other.consumeClick()) heard.incrementAndGet();
        };
        game(() -> {
            other.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(mode));
            net.minecraft.client.KeyMapping.resetMapping();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, net.minecraftforge.client.event.InputEvent.Key.class, mod);
        });
        tap(mode);
        rest(3);
        check("the key is only the book's while it is open", heard.get() == 0 && (int) kept("Gesture", "sculpt") == 2, heard + ", " + kept("Gesture", "sculpt"));
        tap(code("key.runo.book"));
        rest(14);
        tap(mode);
        check("and everybody's once it is closed", heard.get() == 1, heard);
        tap(code("key.runo.book"));
        rest(20);
        game(() -> {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(mod);
            other.setKey(own);
            net.minecraft.client.KeyMapping.resetMapping();
        });
        for (int i = 0; i < 2; i++) tap(mode);
        // Held, it opens them all, also while the keyboard says it again and again.
        down(mode);
        for (int i = 0; i < 4; i++) again(mode);
        shot("fan-0-opening");
        for (int i = 0; i < 6; i++) again(mode);
        check("held, it opens the fan", (boolean) kept("Modes", "open"), "closed");
        check("and that alone changes nothing", (int) kept("Gesture", "sculpt") == 1, kept("Gesture", "sculpt"));
        shot("fan-1-pebble");
        wheel(-1);
        rest(6);
        shot("fan-2-next");
        check("the wheel goes over them", (int) kept("Gesture", "sculpt") == 2, kept("Gesture", "sculpt"));
        check("and turns no page meanwhile", server(() -> data().page) == book, server(() -> data().page));
        up(mode);
        rest(8);
        check("letting go closes it with that one", !(boolean) kept("Modes", "open") && (int) kept("Gesture", "sculpt") == 2, kept("Gesture", "sculpt"));
        shot("fan-3-closed");
        wheel(-1);
        rest(3);
        check("then the wheel turns pages again", server(() -> data().page) != book, server(() -> data().page));
        // The numbers pick, and the most there are fit.
        page(Page.WIND);
        rest(8);
        down(mode);
        rest(12);
        tap(MC.options.keyHotbarSlots[4]);
        rest(6);
        shot("fan-4-wind");
        check("a number picks one", (int) kept("Gesture", "wind") == 5 && server(() -> data().pages.getStackInSlot(data().page)).getItem() == runo.registry.ModRegistry.PAGES.get(Page.WIND).get(), kept("Gesture", "wind"));
        up(mode);
        for (var p : List.of(Page.PLAIN, Page.SPROUT, Page.MOSS, Page.RIVER, Page.PLATE, Page.TRAIL, Page.SEED, Page.RAIN, Page.MOUNTAIN)) {
            page(p);
            rest(8);
            down(mode);
            rest(12);
            shot("fan-5-" + p.name().toLowerCase(java.util.Locale.ROOT));
            check("the fan of the " + p, (boolean) kept("Modes", "open") && server(() -> Page.of(data().pages.getStackInSlot(data().page))) == p, server(() -> data().page));
            up(mode);
            rest(3);
        }
        // Pages with one way only have none to open.
        page(Page.SLOPE);
        rest(6);
        down(mode);
        rest(12);
        check("no fan where there is one way", !(boolean) kept("Modes", "open"), "open");
        up(mode);
        rest(3);
        page(Page.WIND);
        rest(4);
        down(sneak());
        rest(2);
        tap(mode);
        up(sneak());
        rest(3);
        check("with the sneak key it goes back", (int) kept("Gesture", "wind") == 4, kept("Gesture", "wind"));
        // Right after a picture is taken the game runs many ticks at once to catch up: a tap is still a tap.
        int lost = 0;
        for (int i = 0; i < 14; i++) {
            int was = (int) kept("Gesture", "wind");
            rest(20);
            shot("fan-6-tap");
            tap(mode);
            rest(3);
            if ((int) kept("Gesture", "wind") != was % 5 + 1) lost++;
        }
        check("no tap is lost when the game lags", lost == 0, lost);
    }
}
