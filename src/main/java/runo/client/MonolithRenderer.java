package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import runo.Runo;
import runo.block.MonolithBlockEntity;
import runo.core.Job;
import runo.registry.ModRegistry;

import java.util.Map;
import java.util.WeakHashMap;

/** Three rings that turn with the energy, and the work in miniature above the stone, being finished as you watch. */
final class MonolithRenderer implements BlockEntityRenderer<MonolithBlockEntity> {
    /** Angle and speed of the rings of each monolith, so they speed up and slow down instead of jumping. */
    private static final class Turning {
        double angle, last;
        float speed, model;
    }

    private static final Map<MonolithBlockEntity, Turning> TURNING = new WeakHashMap<>();
    private static final int SIDES = 24;

    @Override
    public void render(@NotNull MonolithBlockEntity m, float partial, @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light, int overlay) {
        var o = TURNING.computeIfAbsent(m, k -> new Turning());
        double t = Light.time(), dt = Mth.clamp(t - o.last, 0, 0.1);
        o.last = t;
        boolean stuck = m.working && m.status != Job.Status.WORKING.ordinal();
        float want = m.working ? stuck ? 0.15f : (m.heart ? 3.4f : 2.2f) * (1 + 0.04f * m.glasses) : m.charge > 0 ? 0.35f : 0;
        if (m.working) Chime.hum(m);
        o.speed += (float) ((want - o.speed) * Math.min(1, dt * 1.5));
        o.model += (float) (((m.working ? 1 : 0) - o.model) * Math.min(1, dt * 2.5));
        o.angle += o.speed * dt;
        var copper = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(Runo.id("block/monolith_copper"));
        var vc = buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            ps.translate(0.5, 0.95 + i * 0.6 + Math.sin(t * 1.3 + i) * 0.02 * Math.min(1, o.speed * 3), 0.5);
            ps.mulPose(Axis.YP.rotation((float) o.angle * (i % 2 == 0 ? 1 : -1.35f)));
            ps.mulPose(Axis.ZP.rotationDegrees((i - 1) * 7 * Math.min(1, o.speed * 2)));
            ring(ps, vc, copper, 0.62f + (i == 1 ? 0.08f : 0), 0.07f, 0.055f, light);
            ps.popPose();
        }
        var at = Vec3.atLowerCornerOf(m.getBlockPos());
        var top = at.add(0.5, 2.98, 0.5);
        int rgb = stuck ? Light.RED : Light.GOLD;
        float glow = 0.25f + 0.55f * m.charge;
        Light.billboard(top, 0.5f + 0.1f * Light.pulse(2, 0), 0, Light.DOT, Light.fade(rgb, glow));
        for (int i = 0; i < 3 && o.speed > 0.02f; i++) { // beads of light on the rings
            for (int k = 0; k < 2; k++) {
                double g = -o.angle * (i % 2 == 0 ? 1 : -1.35) + k * Math.PI, r = 0.66 + (i == 1 ? 0.08 : 0);
                Light.billboard(at.add(0.5 + Math.cos(g) * r, 0.95 + i * 0.6, 0.5 + Math.sin(g) * r), 0.13f, 0, Light.DOT, Light.fade(Light.PALE, Math.min(1, o.speed)));
            }
        }
        if (m.heart) {
            ps.pushPose();
            float beat = 1 + 0.08f * (float) Math.pow(Light.pulse(3.2, 0), 6);
            ps.translate(0.5, 2.98 + Math.sin(t * 1.4) * 0.03, 0.5);
            ps.mulPose(Axis.YP.rotation((float) t * 0.9f));
            ps.scale(0.55f * beat, 0.55f * beat, 0.55f * beat);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(ModRegistry.HEART.get()), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, m.getLevel(), 0);
            ps.popPose();
        }
        if (o.model > 0.02f && m.dots.length > 0) model(m, o, ps, buffers, top, stuck);
    }

    private static void ring(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float r, float h, float w, int light) {
        var m = ps.last().pose();
        var n = ps.last().normal();
        for (int i = 0; i < SIDES; i++) {
            float a = i * Mth.TWO_PI / SIDES, b = (i + 1) * Mth.TWO_PI / SIDES, ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b), q = r - w;
            float u0 = s.getU(i % 4 * 4), u1 = s.getU(i % 4 * 4 + 4), v0 = s.getV(2), v1 = s.getV(4), v2 = s.getV(6);
            float mx = (ca + cb) / 2, mz = (sa + sb) / 2;
            put(m, n, vc, r * ca, h / 2, r * sa, u0, v0, light, mx, 0, mz);
            put(m, n, vc, r * cb, h / 2, r * sb, u1, v0, light, mx, 0, mz);
            put(m, n, vc, r * cb, -h / 2, r * sb, u1, v1, light, mx, 0, mz);
            put(m, n, vc, r * ca, -h / 2, r * sa, u0, v1, light, mx, 0, mz);
            put(m, n, vc, q * cb, h / 2, q * sb, u1, v0, light, -mx, 0, -mz);
            put(m, n, vc, q * ca, h / 2, q * sa, u0, v0, light, -mx, 0, -mz);
            put(m, n, vc, q * ca, -h / 2, q * sa, u0, v1, light, -mx, 0, -mz);
            put(m, n, vc, q * cb, -h / 2, q * sb, u1, v1, light, -mx, 0, -mz);
            for (int k = -1; k <= 1; k += 2) {
                float y = h / 2 * k;
                float x0 = k > 0 ? r : q, x1 = k > 0 ? q : r;
                put(m, n, vc, x1 * ca, y, x1 * sa, u0, v0, light, 0, k, 0);
                put(m, n, vc, x1 * cb, y, x1 * sb, u1, v0, light, 0, k, 0);
                put(m, n, vc, x0 * cb, y, x0 * sb, u1, v2, light, 0, k, 0);
                put(m, n, vc, x0 * ca, y, x0 * sa, u0, v2, light, 0, k, 0);
            }
        }
    }

    private static void put(org.joml.Matrix4f m, org.joml.Matrix3f n, VertexConsumer vc, float x, float y, float z, float u, float v, int light, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** What is done stands solid; what is still to be done is only light. */
    private static void model(MonolithBlockEntity m, Turning o, PoseStack ps, MultiBufferSource buffers, Vec3 top, boolean stuck) {
        var mc = Minecraft.getInstance();
        var gold = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(Runo.id("block/telurite_block"));
        int done = (int) (m.dots.length * m.progress), span = MonolithBlockEntity.SPAN;
        float cell = 1.5f / span * o.model, spin = (float) (Light.time() * 0.35);
        ps.pushPose();
        ps.translate(0.5, 3.35, 0.5);
        ps.mulPose(Axis.YP.rotation(spin));
        var vc = buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        double s = Math.sin(-spin), c = Math.cos(-spin);
        for (int i = 0; i < m.dots.length; i++) {
            int d = m.dots[i];
            float y = (d >> 13) * cell, x = ((d >> 7 & 63) - span / 2f + 0.5f) * cell, z = ((d >> 1 & 63) - span / 2f + 0.5f) * cell;
            boolean cut = (d & 1) == 1;
            if (i < done && !cut) cube(ps, vc, gold, x, y, z, cell * 0.5f);
            else if (i >= done && (i % 3 == 0 || i - done < 6)) {
                var at = top.add(x * c - z * s, 0.4 + y, x * s + z * c);
                Light.billboard(at, i - done < 6 ? 0.12f : cell * 0.75f, 0, Light.DOT, Light.fade(i - done < 6 ? Light.PALE : cut ? Light.RED : Light.BLUE, stuck ? 0.4f : 0.8f));
            }
        }
        ps.popPose();
        Light.flat(top.add(0, 0.32, 0), 1.05f * o.model, spin, Light.RING, Light.fade(stuck ? Light.RED : Light.GOLD, 0.7f));
        Light.upright(top.add(0, 0.1, 0), 0.5f * o.model, 0.5f, Light.CURTAIN, Light.fade(Light.GOLD, 0.5f * o.model));
    }

    private static final int[][] CUBE = {{0, 1, 0}, {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}};

    private static void cube(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x, float y, float z, float r) {
        var m = ps.last().pose();
        var n = ps.last().normal();
        float u0 = s.getU(4), u1 = s.getU(8), v0 = s.getV(4), v1 = s.getV(8);
        for (var d : CUBE) {
            float ax = d[1] != 0 ? 1 : d[2] != 0 ? 1 : 0, az = d[1] != 0 ? 0 : d[0] != 0 ? 1 : 0; // first side of the face
            float by = d[1] != 0 ? 0 : 1, bz = d[1] != 0 ? 1 : 0;
            float cx = x + d[0] * r, cy = y + d[1] * r, cz = z + d[2] * r;
            float[][] q = {{-1, 1}, {1, 1}, {1, -1}, {-1, -1}};
            for (int i = 0; i < 4; i++) put(m, n, vc, cx + ax * q[i][0] * r, cy + by * q[i][1] * r, cz + (az * q[i][0] + bz * q[i][1]) * r, i == 0 || i == 3 ? u0 : u1, i < 2 ? v0 : v1, LightTexture.FULL_BRIGHT, d[0], d[1], d[2]);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(@NotNull MonolithBlockEntity m) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
