package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import runo.core.BlockMap;
import runo.core.Terrain;
import runo.core.View;

/**
 * A drawing over the world, kept in the video card by 16-block sections and only made again where it changed:
 * what comes in is the block itself in blue light, what goes away wears a red net.
 */
final class Mesh implements AutoCloseable {
    private static final class Part {
        @Nullable VertexBuffer fill, net;
        AABB box;

        void close() {
            if (fill != null) fill.close();
            if (net != null) net.close();
        }
    }

    private final Long2ObjectOpenHashMap<Part> parts = new Long2ObjectOpenHashMap<>();
    private final LongLinkedOpenHashSet stale = new LongLinkedOpenHashSet();
    /** With no world under it: a remembered plan, whose positions are its own. */
    private final boolean loose;
    private final RandomSource random = RandomSource.create();

    Mesh(boolean loose) {
        this.loose = loose;
    }

    void touch(long pos) {
        int x = BlockPos.getX(pos), y = BlockPos.getY(pos), z = BlockPos.getZ(pos);
        stale.add(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        // A block on the edge of a section also changes which sides its neighbour shows.
        if ((x & 15) == 0) stale.add(SectionPos.asLong((x >> 4) - 1, y >> 4, z >> 4));
        if ((x & 15) == 15) stale.add(SectionPos.asLong((x >> 4) + 1, y >> 4, z >> 4));
        if ((y & 15) == 0) stale.add(SectionPos.asLong(x >> 4, (y >> 4) - 1, z >> 4));
        if ((y & 15) == 15) stale.add(SectionPos.asLong(x >> 4, (y >> 4) + 1, z >> 4));
        if ((z & 15) == 0) stale.add(SectionPos.asLong(x >> 4, y >> 4, (z >> 4) - 1));
        if ((z & 15) == 15) stale.add(SectionPos.asLong(x >> 4, y >> 4, (z >> 4) + 1));
    }

    void touchAll(BlockMap map) {
        for (var it = map.cells.keySet().iterator(); it.hasNext(); ) touch(it.nextLong());
    }

    void clear() {
        parts.values().forEach(Part::close);
        parts.clear();
        stale.clear();
    }

    /** Makes stale sections again, the ones asked first, for at most this long. */
    void build(Level level, BlockMap map, long nanos) {
        build(level, map, runo.core.Layers.NONE, nanos);
    }

    /** @param under what is to be done before it: it is the land that this one changes */
    void build(Level level, BlockMap map, runo.core.Layers under, long nanos) {
        if (stale.isEmpty()) return;
        long until = System.nanoTime() + nanos;
        var view = new View(level, null, under);
        while (!stale.isEmpty()) {
            long s = stale.removeFirstLong();
            var old = parts.remove(s);
            if (old != null) old.close();
            var made = make(level, view, map, s);
            if (made != null) parts.put(s, made);
            if (System.nanoTime() > until) return;
        }
    }

    @Nullable
    private Part make(Level level, View view, BlockMap map, long section) {
        int x0 = SectionPos.x(section) << 4, y0 = SectionPos.y(section) << 4, z0 = SectionPos.z(section) << 4;
        BufferBuilder fill = null, net = null;
        var at = new BlockPos.MutableBlockPos();
        for (int y = y0; y < y0 + 16; y++)
            for (int z = z0; z < z0 + 16; z++)
                for (int x = x0; x < x0 + 16; x++) {
                    var want = map.get(BlockPos.asLong(x, y, z));
                    if (want == null) continue;
                    at.set(x, y, z);
                    if (want.isAir()) {
                        var there = view.real(x, y, z);
                        if (loose || there.isAir() || there.canBeReplaced() && want != BlockMap.DRY) continue;
                        if (net == null) net = begin(NET);
                        cage(net, view, map, x - x0, y - y0, z - z0, at, Light.CUT, 0xD0FF4030, true);
                        continue;
                    }
                    var there = loose ? BlockMap.AIR : view.real(x, y, z);
                    if (there == want) continue;
                    if (fill == null) fill = begin(FILL);
                    boolean over = !Terrain.isOpen(there) || !loose && !Terrain.isOpen(view.now(x, y, z));
                    block(fill, level, view, map, want, at, x - x0, y - y0, z - z0, over);
                    if (want.canOcclude()) {
                        if (net == null) net = begin(NET);
                        cage(net, view, map, x - x0, y - y0, z - z0, at, Light.FILL, 0x588FD4FF, false);
                    }
                }
        var p = new Part();
        p.fill = upload(fill);
        p.net = upload(net);
        p.box = new AABB(x0, y0, z0, x0 + 16, y0 + 16, z0 + 16);
        return p.fill == null && p.net == null ? null : p;
    }

    /** Kept, because a builder never gives its memory back. */
    private static final BufferBuilder FILL = new BufferBuilder(64 * 1024), NET = new BufferBuilder(64 * 1024);

    private static BufferBuilder begin(BufferBuilder b) {
        Late.begin(b);
        return b;
    }

    @Nullable
    private static VertexBuffer upload(@Nullable BufferBuilder b) {
        var r = b == null ? null : b.endOrDiscardIfEmpty();
        if (r == null) return null;
        var vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vb.bind();
        vb.upload(r);
        VertexBuffer.unbind();
        return vb;
    }

    /** Whether the block on that side hides this face. */
    private boolean hidden(View view, BlockMap map, BlockPos at, Direction d, boolean cut) {
        int x = at.getX() + d.getStepX(), y = at.getY() + d.getStepY(), z = at.getZ() + d.getStepZ();
        var next = map.get(BlockPos.asLong(x, y, z));
        if (cut) return next != null && next.isAir() && (next == BlockMap.DRY || !Terrain.isOpen(view.real(x, y, z))) || view.real(x, y, z).canOcclude();
        if (next != null) return next.canOcclude();
        return !loose && view.real(x, y, z).canOcclude();
    }

    private static final float[] SHADE = {0.55f, 1, 0.8f, 0.8f, 0.65f, 0.65f};

    private void block(BufferBuilder b, Level level, View view, BlockMap map, BlockState s, BlockPos at, int x, int y, int z, boolean over) {
        var mc = Minecraft.getInstance();
        if (s.getBlock() instanceof LiquidBlock) {
            var up = map.get(at.above().asLong());
            if (up != null && up.getBlock() instanceof LiquidBlock) return;
            var icon = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(s);
            float u0 = icon.getU0(), v0 = icon.getV0(), u1 = icon.getU1(), v1 = icon.getV1(), h = y + 0.875f;
            int c = s.is(Blocks.WATER) ? 0xB04C8CFF : 0xE0FF8030;
            corner(b, x, h, z, u0, v0, c);
            corner(b, x, h, z + 1, u0, v1, c);
            corner(b, x + 1, h, z + 1, u1, v1, c);
            corner(b, x + 1, h, z, u1, v0, c);
            return;
        }
        if (s.getRenderShape() != RenderShape.MODEL) return;
        var model = mc.getBlockRenderer().getBlockModel(s);
        long seed = s.getSeed(at);
        for (int i = 0; i < 7; i++) {
            var d = i == 6 ? null : Direction.values()[i];
            if (d != null && hidden(view, map, at, d, false)) continue;
            random.setSeed(seed);
            for (BakedQuad q : model.getQuads(s, d, random, ModelData.EMPTY, null)) {
                int tint = q.isTinted() ? mc.getBlockColors().getColor(s, loose ? null : level, loose ? null : at, q.getTintIndex()) : 0xFFFFFF;
                if (tint == -1) tint = 0xFFFFFF;
                float k = SHADE[q.getDirection().ordinal()];
                // The block's own colour, leaning to blue light.
                int r = (int) (((tint >> 16 & 255) * 0.72f + 40) * k), g = (int) (((tint >> 8 & 255) * 0.82f + 45) * k), c = (int) (((tint & 255) * 0.9f + 70) * k);
                int color = 0xC0 << 24 | Math.min(r, 255) << 16 | Math.min(g, 255) << 8 | Math.min(c, 255);
                int[] raw = q.getVertices();
                for (int j = 0; j < 4; j++) {
                    int o = j * IQuadTransformer.STRIDE;
                    float px = Float.intBitsToFloat(raw[o]), py = Float.intBitsToFloat(raw[o + 1]), pz = Float.intBitsToFloat(raw[o + 2]);
                    if (over) { // drawn over a block that is still there
                        px = (px - 0.5f) * 1.006f + 0.5f;
                        py = (py - 0.5f) * 1.006f + 0.5f;
                        pz = (pz - 0.5f) * 1.006f + 0.5f;
                    }
                    corner(b, x + px, y + py, z + pz, Float.intBitsToFloat(raw[o + IQuadTransformer.UV0]), Float.intBitsToFloat(raw[o + IQuadTransformer.UV0 + 1]), color);
                }
            }
        }
    }

    private static void corner(BufferBuilder b, float x, float y, float z, float u, float v, int argb) {
        b.vertex(x, y, z).uv(u, v).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).endVertex();
    }

    private void cage(BufferBuilder b, View view, BlockMap map, int x, int y, int z, BlockPos at, int cell, int argb, boolean cut) {
        float e = 0.002f, u0 = Light.u(cell) + e, v0 = Light.v(cell) + e, u1 = u0 + 0.125f - 2 * e, v1 = v0 + 0.125f - 2 * e, o = cut ? 0.004f : 0.007f, i = -o, j = 1 + o;
        for (var d : Direction.values()) {
            if (hidden(view, map, at, d, cut)) continue;
            float[] p = switch (d) {
                case UP -> new float[]{i, j, i, j, j, i, j, j, j, i, j, j};
                case DOWN -> new float[]{i, i, i, j, i, i, j, i, j, i, i, j};
                case NORTH -> new float[]{i, j, i, j, j, i, j, i, i, i, i, i};
                case SOUTH -> new float[]{i, j, j, j, j, j, j, i, j, i, i, j};
                case WEST -> new float[]{i, j, i, i, j, j, i, i, j, i, i, i};
                case EAST -> new float[]{j, j, i, j, j, j, j, i, j, j, i, i};
            };
            corner(b, x + p[0], y + p[1], z + p[2], u0, v0, argb);
            corner(b, x + p[3], y + p[4], z + p[5], u1, v0, argb);
            corner(b, x + p[6], y + p[7], z + p[8], u1, v1, argb);
            corner(b, x + p[9], y + p[10], z + p[11], u0, v1, argb);
        }
    }

    // ---- drawing

    /** In the world. {@code place} takes a loose drawing to where it goes, counted from the camera. */
    void draw(Matrix4f view, Matrix4f projection, Vec3 cam, @Nullable Frustum frustum, @Nullable Matrix4f place, float r, float g, float b, float alpha) {
        if (parts.isEmpty()) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        // First only the depth, so that only the closest side of the drawing is mixed with the world behind it.
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        pass(view, projection, cam, frustum, place, true);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(r, g, b, alpha);
        pass(view, projection, cam, frustum, place, true);
        RenderSystem.setShaderTexture(0, Light.SHEET);
        pass(view, projection, cam, frustum, place, false);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        VertexBuffer.unbind();
    }

    private void pass(Matrix4f view, Matrix4f projection, Vec3 cam, @Nullable Frustum frustum, @Nullable Matrix4f place, boolean fills) {
        for (var p : parts.values()) {
            var vb = fills ? p.fill : p.net;
            if (vb == null || frustum != null && place == null && !frustum.isVisible(p.box)) continue;
            var m = new Matrix4f(view);
            if (place == null) m.translate((float) (p.box.minX - cam.x), (float) (p.box.minY - cam.y), (float) (p.box.minZ - cam.z));
            else m.mul(place).translate((float) p.box.minX, (float) p.box.minY, (float) p.box.minZ);
            vb.bind();
            vb.drawWithShader(m, projection, RenderSystem.getShader());
        }
    }

    @Override
    public void close() {
        clear();
    }
}
