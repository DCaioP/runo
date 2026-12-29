package runo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import runo.Runo;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * Builds small things out of boxes, each of one material, with parts that move: the tools in the hand and the miniatures on the pages.
 * Whatever is made of telurite is drawn a second time as light.
 */
final class Kit {
    static final ResourceLocation TEXTURE = Runo.id("textures/entity/tools.png");
    static final RenderType BODY = RenderType.entityCutoutNoCull(TEXTURE);
    static final int WOOD = 0, PALE_WOOD = 1, LEATHER = 2, COPPER = 3, GREEN_COPPER = 4, TELURITE = 5, HEART = 6, IRON = 7, CLOTH = 8, ROPE = 9, BRISTLE = 10, HORN = 11, STONE = 12, GRASS = 13, GRASS_SIDE = 14, EARTH = 15,
            WATER = 16, SNOW = 17, LEAF = 18, PLANK = 19, ROOF = 20, GLASS = 21, RULER = 22, CARVED = 23, PETAL = 24, MOSS = 25, WHITE = 26;

    private final ArrayDeque<Matrix4f> below = new ArrayDeque<>();
    private Matrix4f m;
    private VertexConsumer vc;
    private int light;
    /** Zero while the body is drawn; how strong the light is while the light is. */
    private float glow;
    private int tint = 0xFFFFFF;
    /** Pixels of the texture to one unit: two to each pixel of a tool, so that the grain is as fine as the book's. */
    private float fine = 2;
    private final Vector3f v = new Vector3f(), n = new Vector3f();

    private Kit(Matrix4f m) {
        this.m = m;
    }

    /** Draws it twice, once for the body and once for the light in it. {@code at} is where the kit's origin goes. */
    static void draw(PoseStack ps, Matrix4f at, MultiBufferSource buffers, int light, float glow, Consumer<Kit> what) {
        draw(new Matrix4f(ps.last().pose()).mul(at), buffers, light, glow, what);
    }

    static void draw(Matrix4f at, MultiBufferSource buffers, int light, float glow, Consumer<Kit> what) {
        var k = new Kit(new Matrix4f(at));
        k.vc = buffers.getBuffer(BODY);
        k.light = light;
        what.accept(k);
        if (glow <= 0.01f) return;
        k = new Kit(new Matrix4f(at));
        k.vc = Late.light(buffers, TEXTURE);
        k.light = LightTexture.FULL_BRIGHT;
        k.glow = glow;
        what.accept(k);
    }

    // ---- where

    Kit push() {
        below.push(new Matrix4f(m));
        return this;
    }

    /** Where it is now, and which way up. */
    Matrix4f now() {
        return new Matrix4f(m);
    }

    /** Stays where it is, and stands the way it did then. */
    Kit like(Matrix4f then) {
        m = new Matrix4f(then).setTranslation(m.getTranslation(new org.joml.Vector3f()));
        return this;
    }

    Kit pop() {
        m = below.pop();
        return this;
    }

    Kit move(double x, double y, double z) {
        m.translate((float) x, (float) y, (float) z);
        return this;
    }

    Kit scale(double s) {
        m.scale((float) s);
        return this;
    }

    Kit turnX(double degrees) {
        m.rotateX((float) Math.toRadians(degrees));
        return this;
    }

    Kit turnY(double degrees) {
        m.rotateY((float) Math.toRadians(degrees));
        return this;
    }

    Kit turnZ(double degrees) {
        m.rotateZ((float) Math.toRadians(degrees));
        return this;
    }

    /** Where a point of the part being built is, for whoever has to hang something from it. */
    Vector3f where(float x, float y, float z) {
        return m.transformPosition(new Vector3f(x, y, z));
    }

    Kit fine(double pixels) {
        fine = (float) pixels;
        return this;
    }

    Kit scale(double x, double y, double z) {
        m.scale((float) x, (float) y, (float) z);
        return this;
    }

    Kit tint(int rgb) {
        tint = rgb;
        return this;
    }

    // ---- what

    private static boolean shines(int tile) {
        return tile == TELURITE || tile == HEART || tile == GLASS;
    }

    Kit box(int tile, double x0, double y0, double z0, double x1, double y1, double z1) {
        return box(tile, tile, x0, y0, z0, x1, y1, z1, 0x3F, !shines(tile) ? 0 : tile == HEART ? 0.6f : 0.9f);
    }

    /** A box centred on its own axis: width, from, to, depth. */
    Kit rod(int tile, double w, double y0, double y1) {
        return box(tile, -w / 2, y0, -w / 2, w / 2, y1, w / 2);
    }

    /** Lit from inside, whatever it is made of. */
    Kit lit(int tile, double strength, double x0, double y0, double z0, double x1, double y1, double z1) {
        return box(tile, tile, x0, y0, z0, x1, y1, z1, 0x3F, (float) strength);
    }

    /** {@code faces}: bits for down, up, north, south, west, east. {@code top} may be another material. */
    Kit box(int tile, int top, double ax, double ay, double az, double bx, double by, double bz, int faces, float lit) {
        if (glow > 0 && lit <= 0) return this;
        float e = glow > 0 ? 0.12f / fine : 0;
        float x0 = (float) ax - e, y0 = (float) ay - e, z0 = (float) az - e, x1 = (float) bx + e, y1 = (float) by + e, z1 = (float) bz + e;
        float w = x1 - x0, h = y1 - y0, d = z1 - z0;
        int rgb = tint;
        if (glow > 0) rgb = Light.mix(0, tint, Math.min(1, glow * lit));
        int l = lit > 0 ? LightTexture.pack(Math.max(LightTexture.block(light), (int) (15 * Math.min(1, lit))), LightTexture.sky(light)) : light;
        if ((faces & 1) != 0) face(tile, rgb, l, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, w, d, 0, -1, 0);
        if ((faces & 2) != 0) face(top, rgb, l, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, w, d, 0, 1, 0);
        if ((faces & 4) != 0) face(tile, rgb, l, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, w, h, 0, 0, -1);
        if ((faces & 8) != 0) face(tile, rgb, l, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, w, h, 0, 0, 1);
        if ((faces & 16) != 0) face(tile, rgb, l, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, d, h, -1, 0, 0);
        if ((faces & 32) != 0) face(tile, rgb, l, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, d, h, 1, 0, 0);
        return this;
    }

    private void face(int tile, int rgb, int l, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float w, float h, float nx, float ny, float nz) {
        float u = tile % 8 / 8f, t = tile / 8 / 4f, us = Mth.clamp(w * fine, 1, 16) / 128f, ts = Mth.clamp(h * fine, 1, 16) / 64f, e = 0.0004f;
        m.transformDirection(n.set(nx, ny, nz)).normalize();
        put(rgb, l, ax, ay, az, u + e, t + e);
        put(rgb, l, bx, by, bz, u + us - e, t + e);
        put(rgb, l, cx, cy, cz, u + us - e, t + ts - e);
        put(rgb, l, dx, dy, dz, u + e, t + ts - e);
    }

    private void put(int rgb, int l, float x, float y, float z, float u, float t) {
        m.transformPosition(v.set(x, y, z));
        vc.vertex(v.x, v.y, v.z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(l).normal(n.x, n.y, n.z).endVertex();
    }

    /** A flat glow facing whoever looks, at a point of the view. */
    static void halo(Matrix4f m, MultiBufferSource buffers, Vector3f at, float size, int cell, int rgb, float k) {
        if (k <= 0.004f) return;
        // Shader packs cut faint pixels off, which leaves a wide glow with a hard edge; they put one of their own around what is bright.
        if (cell == Light.DOT && size > 0.05f && Late.shaders()) return;
        var vc = Late.light(buffers, Light.SHEET);
        float u0 = Light.u(cell) + 0.002f, v0 = Light.v(cell) + 0.002f, u1 = u0 + 0.121f, v1 = v0 + 0.121f;
        int r = (int) ((rgb >> 16 & 255) * Math.min(1, k)), g = (int) ((rgb >> 8 & 255) * Math.min(1, k)), b = (int) ((rgb & 255) * Math.min(1, k));
        float[][] c = {{-size, size, u0, v0}, {size, size, u1, v0}, {size, -size, u1, v1}, {-size, -size, u0, v1}};
        for (var q : c) vc.vertex(m, at.x + q[0], at.y + q[1], at.z).color(r, g, b, 255).uv(q[2], q[3]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }

    /**
     * The game's own "eyes" light, except that it minds the alpha: Sodium and Embeddium give a colour to the invisible pixels of every
     * texture, and plain addition would light the whole square around a thing.
     */
    static final class Shine extends RenderType {
        private static final java.util.Map<ResourceLocation, RenderType> TYPES = new java.util.HashMap<>();

        static RenderType of(ResourceLocation texture) {
            return TYPES.computeIfAbsent(texture, t -> create("runo_shine", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER).setTextureState(new TextureStateShard(t, false, false)).setCullState(NO_CULL)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));
        }

        private Shine(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbles, boolean sorts, Runnable on, Runnable off) {
            super(name, format, mode, size, crumbles, sorts, on, off);
        }
    }
}
