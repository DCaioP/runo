package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import runo.core.Rack;
import runo.net.ToClient;

import static runo.client.Motion.beat;

/** The tool of the book that this player breaks blocks with: the real one, in the same hand that holds the runes. */
final class Wielded {
    /** Blocks from one end of its picture to the other, and how far up its handle it is held. */
    private static final float SIZE = 0.56f, GRIP = 0.155f;
    /** Seconds from one blow to the next while a block is being broken, and ticks something else has to be looked at before the hand changes tools. */
    private static final float BLOW = 0.36f;
    private static final int STEADY = 4;

    private static ItemStack shown = ItemStack.EMPTY;
    private static int place = Rack.HAND, other;
    private static float form, formBefore, blow;

    private Wielded() {}

    /** What is in the hand, even if it is only on its way in or out. */
    static ItemStack shown() {
        return shown;
    }

    static boolean about() {
        return !shown.isEmpty();
    }

    static void clear() {
        shown = ItemStack.EMPTY;
        place = Rack.HAND;
        form = formBefore = blow = 0;
        other = 0;
    }

    /** Once a tick, after the runes: one thing leaves the hand before the next one comes. */
    static void tick() {
        formBefore = form;
        int want = ClientBook.inHand();
        var s = want < 0 ? ItemStack.EMPTY : ClientBook.book.tools().get(want);
        if (about() && want == place && s.is(shown.getItem())) {
            other = 0;
            shown = s;
            form = Math.min(1, form + 0.2f);
            return;
        }
        if (about() && want >= 0 && ClientBook.book.wield() == Rack.ANY && ++other < STEADY) return; // the eyes only went by
        form = Math.max(0, form - 0.34f);
        if (form > 0) return;
        other = 0;
        shown = Tools.MINE.showing == null ? s : ItemStack.EMPTY;
        place = want;
    }

    /** How much of the tool in that place is in the hand of whoever has that book, and so not beside it. */
    static float gone(ToClient.Holder h, int i, float partial) {
        var me = Minecraft.getInstance().player;
        return me != null && h.entity() == me.getId() ? about() && place == i ? whole(partial) : 0 : h.open() && h.wield() == i ? 1 : 0;
    }

    static float whole(float partial) {
        float k = Mth.lerp(partial, formBefore, form);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    static void frame(float dt) {
        var mc = Minecraft.getInstance();
        boolean strikes = mc.player != null && about() && (mc.player.swinging || mc.gameMode != null && mc.gameMode.isDestroying());
        if (!strikes && blow == 0) return;
        blow += dt / BLOW;
        if (blow >= 1) blow = strikes ? blow - Mth.floor(blow) : 0;
    }

    /** Where it wants to be, as for {@link Tools#pose}: it goes back over the shoulder, comes down, and springs back a little from what it hit. */
    static float[] pose() {
        float back = beat(blow, 0, 0, 0.32f, 1, 0.52f, 0), hit = beat(blow, 0.3f, 0, 0.54f, 1, 0.68f, 0.8f, 1, 0);
        return new float[]{0.56f + 0.02f * back - 0.10f * hit, -0.42f + 0.07f * back + 0.01f * hit, -0.86f + 0.04f * back - 0.16f * hit, -16 + 26 * back - 48 * hit, 8 + 10 * hit, 8 - 4 * hit};
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, int light, Matrix4f at, boolean right, float in) {
        if (in < 0.02f) return;
        // Its picture lies across: stood on its handle and turned until its edge looks ahead.
        float size = SIZE * (0.25f + 0.75f * in) * Math.min(1, in * 4);
        var m = new Matrix4f(at).translate(0, GRIP * in, 0).rotateY((1 - in) * 5 - 60 * Mth.DEG_TO_RAD).rotateZ(Mth.PI / 4);
        if (!right) m = new Matrix4f().scale(-1, 1, 1).mul(m).scale(1, 1, -1);
        light = LightTexture.pack(Math.max(LightTexture.block(light), 6), LightTexture.sky(light));
        ps.pushPose();
        ps.last().pose().mul(m).scale(size);
        ps.last().normal().mul(new Matrix3f(m));
        var mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(mc.player, shown, ItemDisplayContext.NONE, false, ps, buffers, mc.level, light, OverlayTexture.NO_OVERLAY, 0);
        ps.popPose();
    }
}
