package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import runo.book.Page;
import runo.client.Seen;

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
}
