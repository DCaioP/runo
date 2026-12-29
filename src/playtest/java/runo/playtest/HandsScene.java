package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.world.item.ItemStack;
import runo.book.Page;

import java.util.Locale;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** What is seen of the player's own hands: the book over either palm, each of the tools, and that every action moves them. */
final class HandsScene {
    static final Page[][] BARS = {{Page.PLUMB, Page.STAKE, Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.PLATE}, {Page.LINK, Page.RIVER, Page.MOUNTAIN, Page.PEBBLE, Page.COMPASS, Page.TRAIL, Page.SEED, Page.RAIN, Page.TIDE}};

    private HandsScene() {}

    /** Where the hand is right now, in blocks and degrees. */
    private static float[] pose() {
        return game(() -> {
            var mine = Class.forName("runo.client.Tools").getDeclaredField("MINE");
            mine.setAccessible(true);
            var f = mine.getType().getDeclaredField("place");
            f.setAccessible(true);
            var all = (Object[]) f.get(mine.get(null));
            var r = new float[all.length];
            for (int i = 0; i < r.length; i++) {
                var x = all[i].getClass().getDeclaredField("x");
                x.setAccessible(true);
                r[i] = x.getFloat(all[i]);
            }
            return r;
        });
    }

    /** The farthest the hand goes from where it was in the next ticks; a degree counts as a millimetre. */
    private static float moves(Runnable act) {
        rest(14);
        var a = pose();
        act.run();
        float most = 0;
        for (int i = 0; i < 12; i++) {
            var b = pose();
            for (int j = 0; j < a.length; j++) most = Math.max(most, Math.abs(a[j] - b[j]) * (j < 3 ? 1 : 0.004f));
            rest(1);
        }
        return most;
    }

    static void book() {
        give(Playtest.book(0));
        server(() -> me().getInventory().selected = 0);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        rest(16);
        film("hands-book-main", 3, 9);
        server(() -> {
            me().getInventory().clearContent();
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, Playtest.book(1));
        });
        rest(30);
        film("hands-book-off", 2, 9);
    }

    static void run() {
        for (var bar : BARS) {
            fresh(bar);
            stand(-10, -14, -5.5, Land.height(-6, -8) + 1, -7.5);
            for (var p : bar) {
                var name = p.name().toLowerCase(Locale.ROOT);
                page(p);
                rest(26);
                look(-5.5, Land.height(-6, -8) + 1, -7.5, 2);
                rest(8);
                shot("hands-" + name + "-0");
                float used = moves(() -> button(USE, true));
                look(-3.5, Land.height(-4, -5) + (p.pulls() ? p == Page.WELL ? -3 : 7 : 1), -4.5, 8);
                shot("hands-" + name + "-1");
                rest(3);
                shot("hands-" + name + "-2");
                button(USE, false);
                check("using " + name + " moves the hand", used > 0.012f, used);
                rest(6);
            }
            // The answers all tools share.
            for (var key : new String[]{"execute", "undo", "clear"}) {
                float m = moves(() -> tap(code("key.runo." + key)));
                check(key + " moves the hand", m > 0.02f, m);
            }
            down(sneak());
            rest(2);
            float m = moves(() -> wheel(1));
            up(sneak());
            if (bar.length > 4) continue;
            check("so does the wheel", m > 0.01f, m);
        }
    }

    /** With the book in the other hand, both are seen at once. */
    static void both() {
        fresh(BARS[0]);
        down(sneak());
        rest(2);
        tap(code("key.runo.book"));
        up(sneak());
        rest(16);
        server(() -> {
            var s = me().getInventory().getItem(0).copy();
            me().getInventory().setItem(0, ItemStack.EMPTY);
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, s);
        });
        rest(6);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        rest(20);
        for (var p : BARS[0]) {
            page(p);
            rest(40);
            film("both-" + p.name().toLowerCase(Locale.ROOT), 2, 14);
        }
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(6);
        shot("both-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
    }
}
