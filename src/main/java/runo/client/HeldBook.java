package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import runo.client.Arm.Grip;
import runo.client.Motion.Act;
import runo.client.Motion.Spring;
import runo.core.Rack;

import static runo.client.Motion.beat;
import static runo.client.Motion.since;

/** The grimoire in either hand, in first person: it does not touch the palm, it hangs over it, and both of them breathe. */
final class HeldBook {
    /** Closed it stands, its cover to the eyes; open it lies, its pages up. */
    private static final Quaternionf CLOSED = new Quaternionf().setFromNormalized(new Matrix3f(0, 0, -1, 1, 0, 0, 0, -1, 0)), OPEN = new Quaternionf();
    private static final Spring UP = new Spring(), TILT = new Spring(), TURN = new Spring(), SIDE = new Spring(), FINGERS = new Spring();

    private HeldBook() {}

    static void frame() {
        float dt = Motion.dt;
        if (dt <= 0) return;
        float go = beat(since(Act.EXECUTE), 0, 0, 0.1f, -0.5f, 0.26f, 1, 0.6f, 0.8f, 1, 0), no = since(Act.REFUSED), wipe = since(Act.CLEAR);
        boolean busy = ClientBook.working();
        UP.to(0.075f * go + (busy ? 0.02f : 0) + 0.05f * beat(since(Act.DONE), 0, 0, 0.15f, 1, 0.45f, 0) - 0.02f * beat(since(Act.USE), 0, 0, 0.08f, 1, 0.3f, 0), 13, 0.42f, dt);
        TILT.to(-14 * go + 12 * beat(Math.min(since(Act.UNDO), since(Act.REDO)), 0, 0, 0.12f, 1, 0.4f, 0) + 4 * beat(since(Act.STROKE), 0, 1, 0.2f, 0), 13, 0.42f, dt);
        TURN.to(Tools.MINE.way * 13 * beat(since(Act.TURN), 0, 0, 0.07f, 1, 0.24f, 0) - 16 * beat(since(Act.UNDO), 0, 0, 0.14f, 1, 0.42f, 0) + 16 * beat(since(Act.REDO), 0, 0, 0.14f, 1, 0.42f, 0) + Mth.clamp(Motion.turning * 0.022f, -10, 10), 14, 0.4f, dt);
        SIDE.to(0.02f * Mth.sin(no * 40) * (float) Math.exp(-no * 5) + 0.05f * beat(wipe, 0, 0, 0.1f, 1, 0.26f, -1, 0.42f, 0.4f, 0.6f, 0), 22, 0.6f, dt);
        FINGERS.to(go + (busy ? 0.35f : 0), 14, 0.4f, dt);
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, int packed, boolean right, int cover, @Nullable Floating.Held held, float equip, float swing) {
        float partial = Minecraft.getInstance().getFrameTime(), much = Motion.much();
        float open = held == null ? 0 : Mth.lerp(partial, held.openBefore, held.open), e = Motion.ease(open);
        double t = Light.time();
        float breath = Motion.breath() * Motion.depth(), in = 1 - (1 - equip) * (1 - equip), hit = Mth.sin(swing * Mth.PI);
        float bob = (float) (Math.sin(t * 1.55) * 0.011 + Math.sin(t * 0.63 + 1) * 0.005) * much;

        // Everything is worked out for the right hand and turned over for the left.
        float x = Mth.lerp(e, 0.52f, 0.55f) - Motion.LAG_X.x * (right ? 1 : -1) + SIDE.x, y = Mth.lerp(e, -0.40f, -0.40f) + breath + Motion.LAG_Y.x + Motion.DROP.x - in * 0.65f, z = -0.88f - 0.12f * hit;
        var palm = new Matrix4f().translate(x, y - 0.012f * FINGERS.x, z)
                .rotateY(rad(16 + (float) Math.sin(t * 0.5) * 2 * much)).rotateX(rad(24 + Motion.breath() * 1.6f * much)).rotateZ(rad(-7))
                .mul(new Matrix4f(1, 0, 0, 0, 0, 0, -1, 0, 0, 1, 0, 0, 0, 0, 0, 1)).translate(0, -1.4f * Arm.PX, 0);
        var grip = Grip.OFFER.alive(t, much).to(Grip.FLAT, Mth.clamp(FINGERS.x, 0, 1));
        // The index finger flicks the page over.
        grip = grip.lift(0, 24 * beat(since(Act.TURN), 0, 0, 0.07f, 1, 0.24f, 0), 20 * beat(since(Act.TURN), 0, 0, 0.07f, 1, 0.24f, 0));
        var elbow = new Vector3f(0.80f, -1.35f + breath * 0.3f, 0.05f);

        var book = new Matrix4f().translate(x - Mth.lerp(e, 0.02f, 0.01f), y + Mth.lerp(e, 0.25f, 0.215f) + bob + UP.x, z - Mth.lerp(e, 0.03f, 0.05f))
                .rotateY(rad(-14 + Mth.lerp(e, (float) Math.sin(t * 0.8) * 11, (float) Math.sin(t * 0.8) * 3) * much + TURN.x))
                .rotateX(rad(Mth.lerp(e, -9, 43) + (float) Math.sin(t * 1.1 + 0.6) * 2 * much + TILT.x)).rotateZ(rad((float) Math.sin(t * 0.95) * 2.2f * much + Mth.lerp(e, -3, 3)));
        if (!right) {
            palm = mirror(palm);
            book = mirror(book);
            elbow.x = -elbow.x;
        }
        Arm.draw(ps, buffers, packed, right, palm, elbow, grip);

        var under = new Vector3f(book.m30(), y + 0.055f, z + 0.03f);
        if (!right) under.x = -x;
        else under.x = x;
        float s = 0.68f, pulse = Light.pulse(2.2, 0), strong = 0.30f + 0.14f * pulse + 0.35f * Math.max(0, FINGERS.x);
        book.rotate(new Quaternionf(CLOSED).slerp(OPEN, e)).scale(s).translate(0, -0.21f * (1 - e), 0);
        ps.pushPose();
        ps.last().pose().mul(book);
        ps.last().normal().mul(new Matrix3f(book).scale(1 / s));
        int light = LightTexture.pack(Math.max(LightTexture.block(packed), 8), LightTexture.sky(packed));
        float phase = right ? 0 : 1.7f, lies = BookModel.breathe(open, phase);
        float[] flips = new float[5];
        if (held != null) for (int i = 0; i < 5; i++) flips[i] = Mth.lerp(partial, held.flipBefore[i], held.flip[i]);
        flips = BookModel.pages(flips, open, phase);
        BookModel.draw(ps, buffers.getBuffer(BookModel.type(cover)), light, lies, flips);
        BookModel.shine(ps, buffers, cover, lies, flips, strong);
        if (held != null && held.page != null) Diorama.draw(ps, buffers, light, held.page, held.shownAt, held.standing(partial));
        ps.popPose();

        lights(ps, buffers, under, new Vector3f(book.m30(), book.m31(), book.m32()), strong, e, t);
        if (held != null && open > 0.05f) tools(ps, buffers, light, held, new Vector3f(under.x, y + 0.27f + bob + UP.x, z - 0.05f), e, t);
    }

    /** What holds it up: a glow in the hollow of the hand, and motes that climb from there to the spine. */
    private static void lights(PoseStack ps, MultiBufferSource buffers, Vector3f from, Vector3f to, float k, float open, double t) {
        var m = ps.last().pose();
        Kit.halo(m, buffers, from, 0.15f, Light.DOT, Light.GOLD, k * 0.75f);
        Kit.halo(m, buffers, new Vector3f(from).lerp(to, 0.5f), 0.24f, Light.DOT, Light.GOLD, k * 0.35f);
        for (int i = 0; i < 6; i++) {
            float c = (float) ((t * (0.42 + 0.5 * Math.max(0, FINGERS.x)) + i / 6.0) % 1), g = (float) (i * 2.4 + t * 0.9), r = 0.075f * (1 - c * 0.6f);
            var at = new Vector3f(from).lerp(to, c * 0.8f).add(Mth.cos(g) * r, 0, Mth.sin(g) * r);
            Kit.halo(m, buffers, at, 0.009f + 0.006f * (i % 3), i % 2 == 0 ? Light.GEM : Light.DOT, Light.PALE, Mth.sin(c * Mth.PI) * (0.5f + k));
        }
    }

    /** The tools go round it, each at its own work, and over them the hourglasses: one for each place that has some, larger and with more grains of light the more there are. */
    private static void tools(PoseStack ps, MultiBufferSource buffers, int light, Floating.Held held, Vector3f c, float open, double t) {
        var mc = Minecraft.getInstance();
        int[] all = Floating.places(held.h.tools(), Rack::isTool), glasses = Floating.places(held.h.tools(), Rack::isGlass);
        for (int k = 0; k < all.length; k++) {
            int i = all[k];
            var s = held.h.tools().get(i);
            if (held.h.working()) continue; // it is out, at the work
            double g = t * 0.8 + k * Math.PI * 2 / all.length;
            ps.pushPose();
            ps.translate(c.x + Math.cos(g) * 0.33 * open, c.y - 0.01 + Math.sin(g) * -0.045 + Math.sin(t * 1.9 + i * 2) * 0.012, c.z + Math.sin(g) * 0.17 * open);
            Floating.dance(ps, s, i, t);
            float size = 0.135f * open;
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, i);
            ps.popPose();
        }
        if (Spyglass.in(held.h.tools())) {
            double g = -Math.PI / 2 + Math.sin(t * 0.31) * 1.2; // behind the book, not to hide the page
            ps.pushPose();
            ps.translate(c.x + Math.cos(g) * 0.34 * open, c.y + 0.1 + Math.sin(t * 1.3) * 0.01, c.z + Math.sin(g) * 0.15 * open);
            Spyglass.peer(ps, held.h.entity(), t);
            float size = 0.125f * open;
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(Spyglass.ITEM, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0);
            ps.popPose();
        }
        if (Plumes.in(held.h)) {
            boolean aloft = (held.h.wings() & runo.book.Wings.ALOFT) != 0;
            ps.pushPose();
            ps.translate(c.x + Math.cos(t * 0.35) * 0.3 * open, c.y + 0.12, c.z + Math.sin(t * 0.35) * 0.13 * open);
            Plumes.waft(ps, t, aloft);
            float size = 0.12f * open;
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(Plumes.ITEM, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0);
            ps.popPose();
        }
        for (int i = 0; i < glasses.length; i++) {
            var s = held.h.tools().get(glasses[i]);
            double g = -t * 0.5 + i * Math.PI * 2 / glasses.length;
            var at = new Vector3f((float) (c.x + Math.cos(g) * 0.22 * open), (float) (c.y + 0.075 + Math.sin(t * 1.4 + i) * 0.01), (float) (c.z + Math.sin(g) * 0.11 * open));
            int n = Math.min(Rack.GLASSES, s.getCount());
            for (int j = 0; j < n; j++) {
                double a = t * (held.h.working() ? 3.4 : 1.3) + j * Math.PI * 2 / n + i;
                Kit.halo(ps.last().pose(), buffers, new Vector3f(at).add((float) Math.cos(a) * 0.05f, (float) Math.sin(a * 2 + i) * 0.014f, (float) Math.sin(a) * 0.03f), 0.007f, Light.DOT, Light.PALE, 0.85f * open);
            }
            ps.pushPose();
            ps.translate(at.x, at.y, at.z);
            Floating.pour(ps, i, t, held.h.working());
            float size = 0.085f * open * Floating.full(s);
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(Floating.GLASS, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, i);
            ps.popPose();
        }
    }

    /** The same place and turn seen in a mirror that stands between the hands. */
    static Matrix4f mirror(Matrix4f m) {
        return new Matrix4f().scale(-1, 1, 1).mul(m).scale(-1, 1, 1);
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }

    static void clear() {
        for (var s : new Spring[]{UP, TILT, TURN, SIDE, FINGERS}) s.set(0);
    }
}
