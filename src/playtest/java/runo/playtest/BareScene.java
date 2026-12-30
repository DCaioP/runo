package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import runo.book.Page;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The hand with nothing in it while the grimoire is about, wherever it can be seen: with either arm, from the eyes and from outside, at the widest view the game has. */
final class BareScene {
    private BareScene() {}

    private static void camera(CameraType c) {
        game(() -> MC.options.setCameraType(c));
        rest(3);
    }

    private static void select(int slot) {
        server(() -> {
            me().getInventory().selected = slot;
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(slot));
        });
        rest(24);
    }

    static void run() {
        int fov = game(() -> MC.options.fov().get());
        // One page only: on every other place of the bar the hand has no tool.
        fresh(Page.STAKE);
        server(() -> {
            me().getInventory().clearContent();
            me().getInventory().setItem(0, book(1));
            me().getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
        });
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        for (var arm : new HumanoidArm[]{HumanoidArm.RIGHT, HumanoidArm.LEFT}) {
            var n = "empty-" + (arm == HumanoidArm.RIGHT ? "r" : "l") + "-";
            game(() -> {
                MC.options.fov().set(110);
                MC.options.mainHand().set(arm);
                MC.options.broadcastOptions();
            });
            rest(4);
            // The book beside one, a page with no rune, and the book itself in the chosen place.
            select(0);
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_3);
            rest(30);
            film(n + "0-no-rune", 3, 13);
            look(-10, MC.player.getEyeY() - 5, -13, 6);
            shot(n + "1-down");
            look(-6, MC.player.getEyeY() + 4, -8, 6);
            shot(n + "2-up");
            look(0.5, Land.height(0, 0) + 1, 0.5);
            // An empty place of the common bar.
            select(5);
            shot(n + "3-empty-place");
            // From the tool to nothing, and what is in between.
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_1);
            rest(24);
            shot(n + "4-rune");
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_3);
            film(n + "5-leaves", 4, 2);
            // Closed, it floats still.
            rest(16);
            for (int slot : new int[]{0, 5}) {
                select(slot);
                game(() -> MC.options.fov().set(38));
                camera(CameraType.THIRD_PERSON_FRONT);
                shot(n + "6-front-" + slot);
                camera(CameraType.THIRD_PERSON_BACK);
                shot(n + "7-back-" + slot);
                camera(CameraType.FIRST_PERSON);
                game(() -> MC.options.fov().set(110));
            }
            // A blow with it, and the hand comes back.
            select(0);
            look(-10, MC.player.getEyeY() - 5, -12.4, 4);
            button(HIT, true);
            film(n + "8-hits", 4, 2);
            button(HIT, false);
            rest(10);
            look(0.5, Land.height(0, 0) + 1, 0.5);
        }
        game(() -> {
            MC.options.fov().set(fov);
            MC.options.mainHand().set(HumanoidArm.RIGHT);
            MC.options.broadcastOptions();
        });
    }
}
