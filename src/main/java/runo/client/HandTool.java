package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.client.event.RenderHandEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import runo.book.BookItem;
import runo.book.Page;
import runo.client.Arm.Grip;
import runo.client.Motion.Act;
import runo.client.Motion.Spring;

/** The player's hands while the grimoire is about: the tool a page turns into, the book over the palm, or the hand it has just left. */
final class HandTool {
    @Nullable private static Page showing;
    private static float form, formBefore;
    private static final Spring[] POSE = {new Spring(), new Spring(), new Spring(), new Spring(), new Spring(), new Spring()};
    /** The hand the book flew out of. */
    private static final float[] EMPTY = {0.58f, -0.47f, -0.84f, -24, 16, 14};
    private static boolean seen;

    private HandTool() {}

    /** Mining still belongs to the real tool, so it comes back while a block is being broken. */
    @Nullable
    private static Page wanted() {
        var mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.gameMode.isDestroying()) return null;
        return ClientBook.page();
    }

    static void tick() {
        formBefore = form;
        var want = wanted();
        if (want == showing) form = Math.min(1, form + 0.11f);
        else {
            form = Math.max(0, form - 0.34f);
            if (form > 0) return;
            showing = want;
        }
    }

    static void clear() {
        showing = null;
        form = formBefore = 0;
        seen = false;
        Tools.clear();
        HeldBook.clear();
        Motion.forget();
    }

    /** Once a frame: everything that has weight moves on. */
    static void frame() {
        Motion.frame();
        HeldBook.frame();
        if (Motion.dt <= 0) return;
        float[] want = showing == null ? EMPTY : Tools.pose(showing);
        for (int i = 0; i < 6; i++) {
            if (!seen) POSE[i].set(want[i] - (i == 1 ? 0.5f : 0));
            POSE[i].to(want[i], 25, 0.62f, Motion.dt);
        }
        seen = true;
        if (showing != null) Tools.frame(showing, POSE[0].v, POSE[2].v);
    }

    static void render(RenderHandEvent e) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isScoping()) return;
        boolean main = e.getHand() == InteractionHand.MAIN_HAND, right = mc.player.getMainArm() == HumanoidArm.RIGHT == main;
        boolean away = ClientBook.book != null && ClientBook.book.floating(); // the book left the hand to float; it is not in two places
        var book = e.getItemStack().getItem() instanceof BookItem b ? b : null;
        if (main && (showing != null || book != null && away)) {
            e.setCanceled(true);
            if (Late.solid()) tool(e, right);
        } else if (book != null) {
            e.setCanceled(true);
            if (away || !Late.solid()) return;
            var held = main ? null : Floating.HOLDERS.get(mc.player.getId());
            HeldBook.draw(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), right, book.cover, held, e.getEquipProgress(), e.getSwingProgress());
        }
    }

    private static void tool(RenderHandEvent e, boolean right) {
        float k = Mth.lerp(e.getPartialTick(), formBefore, form), in = showing == null ? 0 : 1 - (1 - k) * (1 - k) * (1 - k), much = Motion.much(), hit = showing == null ? Mth.sin(e.getSwingProgress() * Mth.PI) : 0;
        double t = Light.time();
        float[] a = new float[6];
        for (int i = 0; i < 6; i++) a[i] = POSE[i].x;
        // On top of what the tool is doing: the chest, the weight of the arm, and never being quite still.
        a[0] += -Motion.LAG_X.x * (right ? 1 : -1) + 0.004f * (float) Math.sin(t * 0.7) * much - 0.18f * hit;
        a[1] += Motion.breath() * Motion.depth() + Motion.LAG_Y.x + Motion.DROP.x + 0.12f * hit;
        a[2] -= 0.24f * hit;
        a[3] += (Motion.breath() * 1.3f + (float) Math.sin(t * 0.9 + 1) * 0.6f) * much - 25 * hit;
        a[5] += (float) Math.sin(t * 0.63) * 1.1f * much;

        var at = Tools.at(a);
        // The hand closes around the tool as it takes shape.
        var grip = showing == null ? Grip.LOOSE.alive(t, much).to(Grip.FIST, hit) : Grip.LOOSE.to(Tools.grip(showing), Motion.ease(in * 1.1f));
        var hand = new Matrix4f(at).mul(showing == null ? Tools.held(Page.STAKE) : Tools.held(showing));
        var elbow = new Vector3f(0.86f + (a[0] - 0.55f) * 0.5f, -1.3f + (a[1] + 0.44f) * 0.35f, -0.02f);
        PoseStack ps = e.getPoseStack();
        var buffers = e.getMultiBufferSource();
        if (!right) elbow.x = -elbow.x;
        Arm.draw(ps, buffers, e.getPackedLight(), right, right ? hand : HeldBook.mirror(hand), elbow, grip);
        if (showing == null || in < 0.02f) return;

        var page = showing;
        int light = LightTexture.pack(Math.max(LightTexture.block(e.getPackedLight()), 8), LightTexture.sky(e.getPackedLight()));
        float glow = Tools.glow();
        var whole = new Matrix4f(ps.last().pose());
        if (!right) whole.scale(-1, 1, 1);
        // It gathers out of the air, turning.
        whole.mul(at).scale(Tools.SIZE * (0.25f + 0.75f * in) * Math.min(1, in * 4)).rotateY((1 - in) * 5);
        Kit.draw(whole, buffers, light, glow, kit -> Tools.build(page, kit));
        if (page == Page.PLUMB) {
            var hung = new Matrix4f().translate(Tools.HEAD).rotateX(Minecraft.getInstance().player.getViewXRot(e.getPartialTick()) * 0.7f * Mth.DEG_TO_RAD).scale(Tools.SIZE * in);
            Kit.draw(hung, buffers, light, glow, Tools::weight);
        }
        lights(buffers, page, in, glow, (float) t);
    }

    /** The air around the head of the tool: a glow, a few motes, and a ring that leaves it at every stroke. */
    private static void lights(MultiBufferSource buffers, Page p, float in, float glow, float t) {
        var m = new Matrix4f();
        var c = Tools.HEAD;
        Kit.halo(m, buffers, c, 0.15f + 0.05f * Tools.hold(), Light.DOT, Light.GOLD, in * glow * 0.6f);
        for (int i = 0; i < 4; i++) {
            float g = t * (1.1f + 1.8f * Tools.hold()) + i * Mth.HALF_PI, r = 0.075f + 0.02f * Mth.sin(t * 1.7f + i * 2);
            Kit.halo(m, buffers, new Vector3f(c).add(Mth.cos(g) * r, Mth.sin(g * 1.3f + i) * 0.05f, Mth.sin(g) * r * 0.6f), 0.007f + 0.004f * (i & 1), i % 2 == 0 ? Light.GEM : Light.DOT, Light.PALE, in * (0.45f + 0.5f * glow));
        }
        for (var act : new Act[]{Act.USE, Act.STROKE, Act.HIT, Act.EXECUTE, Act.DONE}) {
            float s = Motion.since(act) / (act == Act.STROKE ? 0.35f : 0.55f);
            if (s < 1) Kit.halo(m, buffers, c, 0.04f + 0.26f * Motion.ease(s), Light.RING, act == Act.EXECUTE ? Light.PALE : Light.GOLD, in * (1 - s) * (act == Act.STROKE ? 0.35f : 0.8f));
        }
        if (p == Page.MOUNTAIN && Tools.hold() > 0.2f) for (int i = 0; i < 3; i++) { // the sound of the horn
            float s = (t * 1.5f + i / 3f) % 1;
            Kit.halo(m, buffers, c, 0.06f + (0.2f + 0.2f * Tools.amount()) * s, Light.RING, Light.GOLD, Tools.hold() * (1 - s) * (0.25f + 0.6f * Tools.amount()));
        }
        if (p == Page.LINK) {
            float s = Motion.since(Act.USE);
            if (s > 0.2f && s < 0.7f) for (int i = 0; i < 8; i++) {
                float q = (s - 0.2f) / 0.5f, g = i * Mth.PI / 4 + 0.3f;
                Kit.halo(m, buffers, new Vector3f(c).add(Mth.cos(g) * 0.22f * q, Mth.sin(g) * 0.22f * q - 0.08f * q * q, 0), 0.016f * (1 - q), Light.GEM, Light.PALE, 1 - q);
            }
        }
    }
}
