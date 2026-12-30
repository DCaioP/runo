package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import runo.Config;
import runo.Runo;

import java.util.Arrays;

/**
 * Everything made of light: threads, sparks, runes, auras. One texture and one draw, after the world, with the plain
 * textured program, because that is the only kind of see-through drawing shader packs blend at that point.
 */
final class Light {
    static final ResourceLocation SHEET = Runo.id("textures/misc/light.png");
    /** Cells of the sheet. The runes start at GLYPH, in the order of the pages. */
    static final int SOLID = 0, BEAM = 1, DOT = 2, RING = 3, CUT = 4, FILL = 5, CRACK = 6, FACE = 10, GEM = 11, PUFF = 12, CURTAIN = 13, ARROW = 14, FEATHER = 15, GLYPH = 16;
    /** The ten digits, one after the other, and a cross. */
    static final int DIGIT = 40, PLUS = 50;
    static final int GOLD = 0xFFC94A, PALE = 0xFFF0C0, RED = 0xFF4B3A, BLUE = 0x6FC3FF, GREEN = 0x8FE88A, VIOLET = 0xB893DC, AMETHYST = 0xC45CFF;

    private static final int PER = 9;
    private static float[] v = new float[PER * 4 * 256];
    private static int n;
    /** What has to be found even behind the land. */
    private static float[] bold = new float[PER * 4 * 64];
    private static int m;
    private static boolean through;
    private static Vec3 cam = Vec3.ZERO;
    private static final Vector3f LEFT = new Vector3f(), UP = new Vector3f(), LOOK = new Vector3f();

    private Light() {}

    static void look(Camera c) {
        cam = c.getPosition();
        n = m = 0; // with shaders the world is also drawn for the shadows, and that light must not count twice
        LEFT.set(c.getLeftVector());
        UP.set(c.getUpVector());
        LOOK.set(c.getLookVector());
    }

    static float u(int cell) {
        return (cell & 7) / 8f;
    }

    static float v(int cell) {
        return (cell >> 3) / 8f;
    }

    /** Opacity in the top byte of a colour. */
    static int fade(int rgb, float alpha) {
        return Mth.clamp((int) (alpha * 255), 0, 255) << 24 | rgb & 0xFFFFFF;
    }

    static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), c = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | c;
    }

    /** Between 0 and 1, breathing; steady for whoever asked for no pulsing light. */
    static float pulse(double speed, double phase) {
        return Config.STEADY_LIGHT.get() ? 0.6f : (float) (Math.sin(time() * speed + phase) * 0.5 + 0.5);
    }

    /** Seconds, smooth, that only move while the game does. */
    static double time() {
        return ClientBook.seconds;
    }

    /** Whether a wide, faint glow can be drawn: shader packs cut its edge, so that a solid disc is left of it, and have a bloom of their own. */
    static boolean soft() {
        return !Late.shaders();
    }

    /** Everything drawn in there shows through whatever covers it. */
    static void through(Runnable r) {
        boolean was = through;
        through = true;
        try {
            r.run();
        } finally {
            through = was;
        }
    }

    private static void vertex(double x, double y, double z, float u, float w, int argb) {
        if (through) {
            if (m + PER > bold.length) bold = Arrays.copyOf(bold, bold.length * 2);
            m = put(bold, m, x, y, z, u, w, argb);
        } else {
            if (n + PER > v.length) v = Arrays.copyOf(v, v.length * 2);
            n = put(v, n, x, y, z, u, w, argb);
        }
    }

    private static int put(float[] v, int n, double x, double y, double z, float u, float w, int argb) {
        v[n++] = (float) (x - cam.x);
        v[n++] = (float) (y - cam.y);
        v[n++] = (float) (z - cam.z);
        v[n++] = u;
        v[n++] = w;
        v[n++] = (argb >> 16 & 255) / 255f;
        v[n++] = (argb >> 8 & 255) / 255f;
        v[n++] = (argb & 255) / 255f;
        v[n++] = (argb >>> 24) / 255f;
        return n;
    }

    /** Corners in order around the quad; the first is the top left of the cell. */
    static void quad(int cell, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argbTop, int argbBottom) {
        quad(cell, a, b, c, d, argbTop, argbTop, argbBottom, argbBottom);
    }

    /** With a colour of its own in each corner. */
    static void quad(int cell, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int atA, int atB, int atC, int atD) {
        if ((atA | atB | atC | atD) >>> 24 == 0) return;
        float e = 0.002f, u0 = u(cell) + e, v0 = v(cell) + e, u1 = u0 + 0.125f - 2 * e, v1 = v0 + 0.125f - 2 * e;
        vertex(a.x, a.y, a.z, u0, v0, atA);
        vertex(b.x, b.y, b.z, u1, v0, atB);
        vertex(c.x, c.y, c.z, u1, v1, atC);
        vertex(d.x, d.y, d.z, u0, v1, atD);
    }

    static void quad(int cell, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb) {
        quad(cell, a, b, c, d, argb, argb);
    }

    /** A thread of light that always shows its wide side. */
    static void line(Vec3 a, Vec3 b, float width, int argb) {
        var mid = a.add(b).scale(0.5).subtract(cam);
        var side = b.subtract(a).cross(mid);
        double l = side.length();
        if (l < 1e-6) return;
        // Far threads keep a minimum width on the screen, or they would flicker.
        side = side.scale(Math.max(width, mid.length() * 0.0035) / l);
        quad(BEAM, a.add(side), b.add(side), b.subtract(side), a.subtract(side), argb);
    }

    /** An arrow that lies along a direction and turns its wide side to the viewer. */
    static void arrow(Vec3 foot, Vec3 dir, double length, double width, int argb) {
        var tip = foot.add(dir.scale(length));
        var side = dir.cross(foot.add(tip).scale(0.5).subtract(cam));
        double l = side.length();
        if (l < 1e-6) return;
        side = side.scale(width / 2 / l);
        quad(ARROW, tip.subtract(side), tip.add(side), foot.add(side), foot.subtract(side), argb);
    }

    /** How far a place is from the eye. */
    static double far(Vec3 at) {
        return at.distanceTo(cam);
    }

    static void billboard(Vec3 c, float size, float roll, int cell, int argb) {
        float s = Mth.sin(roll) * size, k = Mth.cos(roll) * size;
        var r = new Vec3(-LEFT.x, -LEFT.y, -LEFT.z);
        var up = new Vec3(UP.x, UP.y, UP.z);
        var x = r.scale(k).add(up.scale(s));
        var y = up.scale(k).add(r.scale(-s));
        quad(cell, c.subtract(x).add(y), c.add(x).add(y), c.add(x).subtract(y), c.subtract(x).subtract(y), argb);
    }

    /** A number that is always turned to the viewer; {@code size} is half as high as it is. */
    static void number(Vec3 c, String n, float size, int argb) {
        var r = new Vec3(-LEFT.x, -LEFT.y, -LEFT.z);
        for (int i = 0; i < n.length(); i++) if (Character.isDigit(n.charAt(i))) billboard(c.add(r.scale((i - (n.length() - 1) / 2.0) * size * 1.5)), size, 0, DIGIT + n.charAt(i) - '0', argb);
    }

    /** Lying on the ground. */
    static void flat(Vec3 c, float size, float roll, int cell, int argb) {
        double s = Math.sin(roll) * size, k = Math.cos(roll) * size;
        quad(cell, c.add(-k + s, 0, -s - k), c.add(k + s, 0, s - k), c.add(k - s, 0, s + k), c.add(-k - s, 0, -s + k), argb);
    }

    /** Standing, turned to the viewer but never lying down. */
    static void upright(Vec3 foot, float width, float height, int cell, int argb) {
        var r = new Vec3(-LEFT.x, 0, -LEFT.z).normalize().scale(width);
        var top = foot.add(0, height, 0);
        quad(cell, top.subtract(r), top.add(r), foot.add(r), foot.subtract(r), argb);
    }

    static void box(AABB b, float width, int argb) {
        double[] x = {b.minX, b.maxX}, y = {b.minY, b.maxY}, z = {b.minZ, b.maxZ};
        for (int i = 0; i < 2; i++)
            for (int k = 0; k < 2; k++) {
                line(new Vec3(x[i], y[k], z[0]), new Vec3(x[i], y[k], z[1]), width, argb);
                line(new Vec3(x[i], y[0], z[k]), new Vec3(x[i], y[1], z[k]), width, argb);
                line(new Vec3(x[0], y[i], z[k]), new Vec3(x[1], y[i], z[k]), width, argb);
            }
    }

    /** One side of a box, filled. */
    static void side(AABB b, net.minecraft.core.Direction d, int cell, int argb) {
        var c = corners(b, d);
        quad(cell, c[0], c[1], c[2], c[3], argb);
    }

    /** Those of one side of a box, in the order in which a quad takes them. */
    static Vec3[] corners(AABB b, net.minecraft.core.Direction d) {
        double x0 = b.minX, y0 = b.minY, z0 = b.minZ, x1 = b.maxX, y1 = b.maxY, z1 = b.maxZ;
        return switch (d) {
            case UP -> new Vec3[]{new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
            case DOWN -> new Vec3[]{new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1)};
            case NORTH -> new Vec3[]{new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y0, z0), new Vec3(x0, y0, z0)};
            case SOUTH -> new Vec3[]{new Vec3(x0, y1, z1), new Vec3(x1, y1, z1), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1)};
            case WEST -> new Vec3[]{new Vec3(x0, y1, z0), new Vec3(x0, y1, z1), new Vec3(x0, y0, z1), new Vec3(x0, y0, z0)};
            case EAST -> new Vec3[]{new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x1, y0, z1), new Vec3(x1, y0, z0)};
        };
    }

    /** Draws everything collected in this frame: full where it can be seen, a hint of it where something covers it. */
    static void flush(Matrix4f view) {
        if (n == 0 && m == 0) return;
        var stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        stack.mulPoseMatrix(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SHEET);
        RenderSystem.depthFunc(GL11.GL_GREATER);
        if (n > 0) Late.upload(v, n, 0.16f);
        if (m > 0) Late.upload(bold, m, 0.55f, 0.13f);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        if (n > 0) Late.upload(v, n, 1);
        if (m > 0) Late.upload(bold, m, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popPose();
        RenderSystem.applyModelViewMatrix();
        n = m = 0;
    }
}
