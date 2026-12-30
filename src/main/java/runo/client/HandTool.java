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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import runo.book.BookItem;
import runo.book.Page;
import runo.client.Arm.Grip;
import runo.client.Motion.Act;

import java.util.List;

/** The player's hands while the grimoire is about: the tool a page turns into, the book over the palm, or the hand it has just left. */
final class HandTool {
    private static final Tools MINE = Tools.MINE;
    /** How the hand is on what it holds, on its way from one thing to the next. */
    private static final Quaternionf TURNED = new Quaternionf();
    private static final Vector3f MOVED = new Vector3f();
    private static boolean seen;

    private HandTool() {}

    /** Mining still belongs to the real tool, so it comes back while a block is being broken. */
    @Nullable
    private static Page wanted() {
        var mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.gameMode.isDestroying() || Wielded.about()) return null;
        return ClientBook.page();
    }

    static void tick() {
        MINE.tick(wanted());
    }

    static void clear() {
        MINE.clear();
        Wielded.clear();
        HeldBook.clear();
        seen = false;
        Motion.forget();
    }

    /** Once a frame: everything that has weight moves on. */
    static void frame() {
        Motion.frame();
        HeldBook.frame();
        if (Motion.dt <= 0) return;
        MINE.busy = Gesture.busy();
        MINE.pulled = Gesture.pulled();
        MINE.steep = Gesture.steep();
        MINE.turn = Gesture.posture();
        MINE.mirror = Gesture.mirror;
        MINE.dry = Gesture.turned();
        MINE.tied = ClientBook.book != null && ClientBook.book.link() != null;
        MINE.palette = ClientBook.mix();
        Wielded.frame(Motion.dt);
        MINE.frame(Motion.dt, Motion.turning, Motion.nodding);
        var to = Tools.held(MINE.showing != null ? MINE.showing : Wielded.about() ? Page.STAKE : null);
        float k = seen ? 1 - (float) Math.exp(-Motion.dt * 20) : 1;
        TURNED.slerp(to.getNormalizedRotation(new Quaternionf()), k);
        MOVED.lerp(to.getTranslation(new Vector3f()), k);
        seen = true;
    }

    static void render(RenderHandEvent e) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isScoping()) return;
        boolean main = e.getHand() == InteractionHand.MAIN_HAND, right = mc.player.getMainArm() == HumanoidArm.RIGHT == main;
        boolean away = ClientBook.book != null && ClientBook.book.floating(); // the book left the hand to float; it is not in two places
        int cover = BookItemRenderer.cover(e.getItemStack());
        away &= e.getItemStack().getItem() instanceof BookItem;
        if (main && (MINE.showing != null || Wielded.about() || away || ClientBook.open() && e.getItemStack().isEmpty())) {
            e.setCanceled(true);
            if (Late.solid()) tool(e, right);
        } else if (cover >= 0) {
            e.setCanceled(true);
            if (away || !Late.solid()) return;
            var held = main ? null : Floating.HOLDERS.get(mc.player.getId());
            HeldBook.draw(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), right, cover, held, e.getEquipProgress(), e.getSwingProgress());
        }
    }

    private static void tool(RenderHandEvent e, boolean right) {
        var showing = MINE.showing;
        boolean real = showing == null && Wielded.about(), empty = showing == null && !real;
        float in = real ? Wielded.whole(e.getPartialTick()) : MINE.whole(e.getPartialTick()), much = Motion.much(), hit = empty ? Mth.sin(e.getSwingProgress() * Mth.PI) : 0;
        double t = Light.time();
        float[] a = new float[6];
        for (int i = 0; i < 6; i++) a[i] = MINE.place[i].x;
        // On top of what the tool is doing: the chest, the weight of the arm, and never being quite still.
        a[0] += -Motion.LAG_X.x * (right ? 1 : -1) + 0.004f * (float) Math.sin(t * 0.7) * much - 0.18f * hit;
        a[1] += Motion.breath() * Motion.depth() + Motion.LAG_Y.x + Motion.DROP.x + 0.12f * hit;
        a[2] -= 0.24f * hit;
        a[3] += (Motion.breath() * 1.3f + (float) Math.sin(t * 0.9 + 1) * 0.6f) * much - 25 * hit;
        a[5] += (float) Math.sin(t * 0.63) * 1.1f * much;

        var at = Tools.at(a);
        // The hand closes around the tool as it takes shape.
        var grip = empty ? Grip.READY.alive(t, much).to(Grip.FIST, hit) : (real ? Grip.READY : Grip.LOOSE).to(real ? Grip.FIST.alive(t, 0.3f * much) : MINE.grip(showing), Motion.ease(in * 1.1f));
        var hand = new Matrix4f(at).translate(MOVED).rotate(TURNED);
        var elbow = new Vector3f(0.86f + (a[0] - 0.55f) * 0.5f, -1.3f + (a[1] + 0.44f) * 0.35f, -0.02f);
        PoseStack ps = e.getPoseStack();
        var buffers = e.getMultiBufferSource();
        if (!right) elbow.x = -elbow.x;
        Arm.draw(ps, buffers, e.getPackedLight(), right, right ? hand : HeldBook.mirror(hand), elbow, grip);
        if (real) Wielded.draw(ps, buffers, e.getPackedLight(), at, right, in);
        if (showing == null || in < 0.02f) return;

        int light = LightTexture.pack(Math.max(LightTexture.block(e.getPackedLight()), 8), LightTexture.sky(e.getPackedLight()));
        float glow = MINE.glow();
        var whole = new Matrix4f(ps.last().pose());
        if (!right) whole.scale(-1, 1, 1);
        // It gathers out of the air, turning.
        whole.mul(at).scale(Tools.SIZE * (0.25f + 0.75f * in) * Math.min(1, in * 4)).rotateY((1 - in) * 5);
        Kit.draw(whole, buffers, light, glow, kit -> MINE.build(showing, kit));
        if (showing == Page.PLUMB) {
            var hung = new Matrix4f().translate(MINE.head).rotateX(Minecraft.getInstance().player.getViewXRot(e.getPartialTick()) * 0.7f * Mth.DEG_TO_RAD).scale(Tools.SIZE * in);
            Kit.draw(hung, buffers, light, glow, MINE::weight);
        }
        lights(buffers, MINE, in, glow, 1);
    }

    /** The air around the head of a tool: a glow, a few motes, and a ring that leaves it at every stroke. {@code u} is how large it is drawn. */
    static void lights(MultiBufferSource buffers, Tools tool, float in, float glow, float u) {
        var m = new Matrix4f();
        var c = tool.head;
        float t = (float) Light.time(), hold = tool.hold(), amount = tool.amount();
        Kit.halo(m, buffers, c, (0.15f + 0.05f * hold) * u, Light.DOT, Light.GOLD, in * glow * 0.6f);
        for (int i = 0; i < 4; i++) {
            float g = t * (1.1f + 1.8f * hold) + i * Mth.HALF_PI, r = (0.075f + 0.02f * Mth.sin(t * 1.7f + i * 2)) * u;
            Kit.halo(m, buffers, new Vector3f(c).add(Mth.cos(g) * r, Mth.sin(g * 1.3f + i) * 0.05f * u, Mth.sin(g) * r * 0.6f), (0.007f + 0.004f * (i & 1)) * u, i % 2 == 0 ? Light.GEM : Light.DOT, Light.PALE, in * (0.45f + 0.5f * glow));
        }
        for (var act : new Act[]{Act.USE, Act.STROKE, Act.HIT, Act.EXECUTE, Act.DONE}) {
            float s = tool.since(act) / (act == Act.STROKE ? 0.35f : 0.55f);
            if (s < 1) Kit.halo(m, buffers, c, (0.04f + 0.26f * Motion.ease(s)) * u, Light.RING, act == Act.EXECUTE ? Light.PALE : Light.GOLD, in * (1 - s) * (act == Act.STROKE ? 0.35f : 0.8f));
        }
        if (tool.showing == Page.MOUNTAIN && hold > 0.2f) for (int i = 0; i < 3; i++) { // the sound of the horn
            float s = (t * 1.5f + i / 3f) % 1;
            Kit.halo(m, buffers, c, (0.06f + (0.2f + 0.2f * amount) * s) * u, Light.RING, Light.GOLD, hold * (1 - s) * (0.25f + 0.6f * amount));
        }
        if (tool.showing == Page.LINK) {
            float s = tool.since(Act.USE);
            if (s > 0.2f && s < 0.7f) for (int i = 0; i < 8; i++) {
                float q = (s - 0.2f) / 0.5f, g = i * Mth.PI / 4 + 0.3f;
                Kit.halo(m, buffers, new Vector3f(c).add(Mth.cos(g) * 0.22f * q * u, (Mth.sin(g) * 0.22f * q - 0.08f * q * q) * u, 0), 0.016f * (1 - q) * u, Light.GEM, Light.PALE, 1 - q);
            }
        }
    }
}
