package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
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
 * A drawing over the world, kept in the video card by 16-block sections and only made again where it changed. What comes in is the block itself in blue
 * light. What goes away is the hole that it leaves: the ground around and under it as it will be seen once it is open, with the block that is still there
 * over it like a glass with a little red in it, and a thread along every edge of it.
 */
final class Mesh implements AutoCloseable {
    /** Of a section: what comes in and its net, what goes away, the hole behind it, the edges of that, and the marks of its depth. */
    private static final int FILL = 0, NET = 1, SKIN = 2, HOLE = 3, EDGE = 4, MARK = 5, KINDS = 6;

    private static final class Part {
        final VertexBuffer[] of = new VertexBuffer[KINDS];
        AABB box;

        void close() {
            for (var b : of) if (b != null) b.close();
        }
    }

    private final Long2ObjectOpenHashMap<Part> parts = new Long2ObjectOpenHashMap<>();
    private final LongLinkedOpenHashSet stale = new LongLinkedOpenHashSet();
    /** With no world under it: a remembered plan, whose positions are its own. */
    private final boolean loose;
    private final RandomSource random = RandomSource.create();
    /** The blocks as they are, with only a little of the blue light: for when it matters which of them goes where. */
    boolean telling;

    Mesh(boolean loose) {
        this.loose = loose;
    }

    void touch(long pos) {
        int x = BlockPos.getX(pos), y = BlockPos.getY(pos), z = BlockPos.getZ(pos);
        // A block on the edge of a section also changes what its neighbours show.
        int x0 = (x & 15) == 0 ? -1 : 0, x1 = (x & 15) == 15 ? 1 : 0, y0 = (y & 15) == 0 ? -1 : 0, y1 = (y & 15) == 15 ? 1 : 0, z0 = (z & 15) == 0 ? -1 : 0, z1 = (z & 15) == 15 ? 1 : 0;
        for (int i = x0; i <= x1; i++) for (int j = y0; j <= y1; j++) for (int k = z0; k <= z1; k++) stale.add(SectionPos.asLong((x >> 4) + i, (y >> 4) + j, (z >> 4) + k));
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
        build(level, map, new View(level, null), nanos);
    }

    /** @param land what is there before it: that is what this one changes */
    void build(Level level, BlockMap map, View land, long nanos) {
        if (stale.isEmpty()) return;
        long until = System.nanoTime() + nanos;
        while (!stale.isEmpty()) {
            long s = stale.removeFirstLong();
            var old = parts.remove(s);
            if (old != null) old.close();
            var made = make(level, land, map, s);
            if (made != null) parts.put(s, made);
            if (System.nanoTime() > until) return;
        }
    }

    /** How many blocks of each column were taken away so far, going down. */
    private final int[] run = new int[256];

    @Nullable
    private Part make(Level level, View land, BlockMap map, long section) {
        int x0 = SectionPos.x(section) << 4, y0 = SectionPos.y(section) << 4, z0 = SectionPos.z(section) << 4;
        var b = new BufferBuilder[KINDS];
        var at = new BlockPos.MutableBlockPos();
        var next = new BlockPos.MutableBlockPos();
        if (!loose) {
            for (int y = -1; y < 17; y++) for (int z = -1; z < 17; z++) for (int x = -1; x < 17; x++) gone[spot(x, y, z)] = leaves(land, map, x0 + x, y0 + y, z0 + z);
            for (int i = 0; i < 256; i++) {
                run[i] = 0;
                while (run[i] < DEEP && leaves(land, map, x0 + (i & 15), y0 + 16 + run[i], z0 + (i >> 4))) run[i]++;
            }
        }
        for (int y = y0 + 15; y >= y0; y--)
            for (int z = z0; z < z0 + 16; z++)
                for (int x = x0; x < x0 + 16; x++) {
                    int column = z - z0 << 4 | x - x0;
                    var want = map.get(BlockPos.asLong(x, y, z));
                    if (want == null || want == BlockMap.HOLLOW) {
                        run[column] = 0;
                        continue;
                    }
                    at.set(x, y, z);
                    var there = loose ? BlockMap.AIR : land.seen(x, y, z);
                    boolean solid = !loose && gone[spot(x - x0, y - y0, z - z0)];
                    run[column] = solid ? run[column] + 1 : 0;
                    if (want.isAir()) {
                        if (loose || there.isAir() || there.getBlock() instanceof LiquidBlock && want != BlockMap.DRY) continue;
                        skin(b, level, land, there, at, x - x0, y - y0, z - z0, RED);
                        if (!solid) continue;
                        hole(b, level, land, map, at, next, x - x0, y - y0, z - z0, run[column]);
                        edges(b, land, map, x, y, z, x - x0, y - y0, z - z0);
                        continue;
                    }
                    if (there == want) continue;
                    if (!loose && !want.isSolidRender(level, at) && there.isSolidRender(level, at)) { // smaller than what is there, which would hide it: a path in the grass
                        skin(b, level, land, there, at, x - x0, y - y0, z - z0, BLUE);
                        hole(b, level, land, map, at, next, x - x0, y - y0, z - z0, 1);
                    }
                    boolean over = !Terrain.isOpen(there) || !loose && !Terrain.isOpen(land.now(x, y, z));
                    block(begin(b, FILL), level, land, map, want, at, x - x0, y - y0, z - z0, over);
                    if (want.canOcclude()) cage(begin(b, NET), land, map, x - x0, y - y0, z - z0, at);
                }
        var p = new Part();
        boolean any = false;
        for (int i = 0; i < KINDS; i++) any |= (p.of[i] = upload(b[i])) != null;
        p.box = new AABB(x0, y0, z0, x0 + 16, y0 + 16, z0 + 16);
        return any ? p : null;
    }

    /** How far down a hole is counted. */
    private static final int DEEP = 64;
    private static final int RED = 0xFFFF7060, BLUE = 0xFF78B4FF;
    /** The ground around a hole: a little red in it says that what stood before it goes away, and it can still be told what it is made of. */
    private static final int WALL = 0xE6FFBCA8;

    /** Whether that place becomes a part of a hole: what stood there had a body, or was water that has to go. A flower leaves none. */
    private static boolean hollow(BlockState want, BlockState there) {
        return want.isAir() && !there.isAir() && (want == BlockMap.DRY || !there.canBeReplaced() && there.blocksMotion());
    }

    private static boolean leaves(View land, BlockMap map, int x, int y, int z) {
        var want = map.get(BlockPos.asLong(x, y, z));
        return want != null && want.isAir() && want != BlockMap.HOLLOW && hollow(want, land.seen(x, y, z));
    }

    /** Of the section being made and one place more around it: whether it becomes a part of a hole. */
    private static final boolean[] gone = new boolean[18 * 18 * 18];

    private static int spot(int x, int y, int z) {
        return ((y + 1) * 18 + z + 1) * 18 + x + 1;
    }

    /** Kept, because a builder never gives its memory back. */
    private static final BufferBuilder[] BUILDERS = new BufferBuilder[KINDS];

    /** The one for that kind of thing, begun when the first of them comes. */
    private static BufferBuilder begin(BufferBuilder[] b, int kind) {
        if (b[kind] != null) return b[kind];
        if (BUILDERS[kind] == null) BUILDERS[kind] = new BufferBuilder(64 * 1024);
        if (kind == EDGE || kind == MARK) Late.begin(BUILDERS[kind], VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        else Late.begin(BUILDERS[kind]);
        return b[kind] = BUILDERS[kind];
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

    /** Whether the block on that side hides this face of what comes in. */
    private boolean hidden(View land, BlockMap map, BlockPos at, Direction d) {
        int x = at.getX() + d.getStepX(), y = at.getY() + d.getStepY(), z = at.getZ() + d.getStepZ();
        var next = map.get(BlockPos.asLong(x, y, z));
        if (next != null) return next == BlockMap.HOLLOW || next.canOcclude(); // nobody sees the inside of what is hollow
        return !loose && land.get(x, y, z).canOcclude();
    }

    private static final Direction[] SIDES = Direction.values();
    private static final float[] SHADE = {0.55f, 1, 0.8f, 0.8f, 0.65f, 0.65f};

    /** The block that goes away, as it is seen now. */
    private void skin(BufferBuilder[] b, Level level, View land, BlockState s, BlockPos at, int x, int y, int z, int argb) {
        if (s.getBlock() instanceof LiquidBlock) {
            if (!(land.get(at.getX(), at.getY() + 1, at.getZ()).getBlock() instanceof LiquidBlock)) level(begin(b, NET), Light.SOLID, x, y + 0.9f, z, 0x40FF8070);
            return;
        }
        if (s.getRenderShape() != RenderShape.MODEL) return;
        int seen = 0;
        for (var d : SIDES) if (!land.get(at.getX() + d.getStepX(), at.getY() + d.getStepY(), at.getZ() + d.getStepZ()).canOcclude()) seen |= 1 << d.ordinal();
        if (seen == 0) return;
        var by = s.getOffset(level, at);
        for (int i = 0; i < 7; i++) {
            var d = i == 6 ? null : SIDES[i];
            if (d != null && (seen >> i & 1) == 0) continue;
            side(begin(b, SKIN), level, s, at, d, x + (float) by.x, y + (float) by.y, z + (float) by.z, argb, 1);
        }
    }

    /** The ground that stays around it, which will be seen from the place where this block is. */
    private void hole(BufferBuilder[] b, Level level, View land, BlockMap map, BlockPos at, BlockPos.MutableBlockPos next, int x, int y, int z, int deep) {
        for (var d : SIDES) {
            next.setWithOffset(at, d);
            var over = map.get(next.asLong());
            if (over != null) continue; // it goes too, or something comes there and shows itself
            var s = land.get(next.getX(), next.getY(), next.getZ());
            if (!s.canOcclude() || s.getRenderShape() != RenderShape.MODEL) continue;
            // Darker with every block down, and every other layer a little more, so that they can be told one from the other.
            float k = Math.max(0.55f, 1 - 0.022f * deep) * (d.getAxis() != Direction.Axis.Y && (deep & 1) == 0 ? 0.88f : 1);
            side(begin(b, HOLE), level, s, next, d.getOpposite(), x + d.getStepX(), y + d.getStepY(), z + d.getStepZ(), WALL, k);
            if (d.getAxis() == Direction.Axis.Y || deep % 5 != 0 || !gone[spot(x, y - 1, z)]) continue;
            // A mark on the wall at each fifth block.
            float px = x + 0.5f + d.getStepX() * 0.5f, pz = z + 0.5f + d.getStepZ() * 0.5f, ax = d.getStepZ() == 0 ? 0 : 0.5f, az = 0.5f - ax;
            line(begin(b, MARK), px - ax, y, pz - az, px + ax, y, pz + az, 0xA0FFC0A8);
        }
    }

    /** One side of a block, or, without a side, what of it belongs to none. */
    private void side(BufferBuilder b, Level level, BlockState s, BlockPos at, @Nullable Direction d, float x, float y, float z, int argb, float k) {
        var mc = Minecraft.getInstance();
        random.setSeed(s.getSeed(at));
        for (BakedQuad q : mc.getBlockRenderer().getBlockModel(s).getQuads(s, d, random, ModelData.EMPTY, null)) {
            int tint = q.isTinted() ? mc.getBlockColors().getColor(s, level, at, q.getTintIndex()) : 0xFFFFFF;
            if (tint == -1) tint = 0xFFFFFF;
            float dark = k * SHADE[q.getDirection().ordinal()] / 255;
            int color = argb & 0xFF000000 | (int) ((tint >> 16 & 255) * (argb >> 16 & 255) * dark) << 16 | (int) ((tint >> 8 & 255) * (argb >> 8 & 255) * dark) << 8 | (int) ((tint & 255) * (argb & 255) * dark);
            int[] raw = q.getVertices();
            for (int j = 0; j < 4; j++) {
                int o = j * IQuadTransformer.STRIDE;
                corner(b, x + Float.intBitsToFloat(raw[o]), y + Float.intBitsToFloat(raw[o + 1]), z + Float.intBitsToFloat(raw[o + 2]), Float.intBitsToFloat(raw[o + IQuadTransformer.UV0]), Float.intBitsToFloat(raw[o + IQuadTransformer.UV0 + 1]), color);
            }
        }
    }

    /** The edges of the hole against what stays. Four places meet at each: the first of them that goes away draws it. */
    private static void edges(BufferBuilder[] b, View land, BlockMap map, int wx, int wy, int wz, int x, int y, int z) {
        for (int i = 0; i < 12; i++) {
            int axis = i >> 2, u = (i & 1) * 2 - 1, w = (i & 2) - 1;
            int ax = axis == 0 ? 0 : u, ay = axis == 0 ? u : axis == 1 ? 0 : w, az = axis == 2 ? 0 : w; // to the place across the edge
            int px = axis == 0 ? 0 : u, py = axis == 0 ? u : 0, pz = 0, qx = 0, qy = axis == 2 ? w : 0, qz = axis == 2 ? 0 : w; // and to the two beside it
            boolean p = gone[spot(x + px, y + py, z + pz)], q = gone[spot(x + qx, y + qy, z + qz)], r = gone[spot(x + ax, y + ay, z + az)];
            int n = 1 + (p ? 1 : 0) + (q ? 1 : 0) + (r ? 1 : 0);
            if (n == 4 || n == 2 && !r) continue; // nothing ends here, or it is flat
            if (p && first(px, py, pz) || q && first(qx, qy, qz) || r && first(ax, ay, az)) continue;
            int stays = (p ? 0 : body(land, map, wx + px, wy + py, wz + pz)) + (q ? 0 : body(land, map, wx + qx, wy + qy, wz + qz)) + (r ? 0 : body(land, map, wx + ax, wy + ay, wz + az));
            if (stays == 0) continue; // a step of the land that goes away with it
            boolean rim = stays < 4 - n; // some of it is open: it is where the hole begins
            float cx = x + 0.5f + ax * 0.5f, cy = y + 0.5f + ay * 0.5f, cz = z + 0.5f + az * 0.5f;
            line(begin(b, EDGE), cx - (axis == 0 ? 0.5f : 0), cy - (axis == 1 ? 0.5f : 0), cz - (axis == 2 ? 0.5f : 0), cx + (axis == 0 ? 0.5f : 0), cy + (axis == 1 ? 0.5f : 0), cz + (axis == 2 ? 0.5f : 0), rim ? 0xF0FF8A70 : n == 1 ? 0xC0FFA890 : 0x70FFA890);
        }
    }

    private static boolean first(int x, int y, int z) {
        return y != 0 ? y < 0 : z != 0 ? z < 0 : x < 0;
    }

    private static int body(View land, BlockMap map, int x, int y, int z) {
        var s = map.get(BlockPos.asLong(x, y, z));
        if (s == null || s.isAir()) s = land.get(x, y, z);
        return s.blocksMotion() ? 1 : 0;
    }

    private static void line(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, c = argb & 255, a = argb >>> 24;
        b.vertex(x0, y0, z0).color(r, g, c, a).normal(x1 - x0, y1 - y0, z1 - z0).endVertex();
        b.vertex(x1, y1, z1).color(r, g, c, a).normal(x1 - x0, y1 - y0, z1 - z0).endVertex();
    }

    /** Lying flat, with a cell of the sheet of light. */
    private static void level(BufferBuilder b, int cell, float x, float y, float z, int argb) {
        float e = 0.002f, u0 = Light.u(cell) + e, v0 = Light.v(cell) + e, u1 = u0 + 0.125f - 2 * e, v1 = v0 + 0.125f - 2 * e;
        corner(b, x, y, z, u0, v0, argb);
        corner(b, x, y, z + 1, u0, v1, argb);
        corner(b, x + 1, y, z + 1, u1, v1, argb);
        corner(b, x + 1, y, z, u1, v0, argb);
    }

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
            var d = i == 6 ? null : SIDES[i];
            if (d != null && hidden(view, map, at, d)) continue;
            random.setSeed(seed);
            for (BakedQuad q : model.getQuads(s, d, random, ModelData.EMPTY, null)) {
                int tint = q.isTinted() ? mc.getBlockColors().getColor(s, loose ? null : level, loose ? null : at, q.getTintIndex()) : 0xFFFFFF;
                if (tint == -1) tint = 0xFFFFFF;
                float k = SHADE[q.getDirection().ordinal()];
                // The block's own colour, leaning to blue light.
                int r = (int) (((tint >> 16 & 255) * (telling ? 0.86f : 0.72f) + (telling ? 6 : 40)) * k), g = (int) (((tint >> 8 & 255) * (telling ? 0.93f : 0.82f) + (telling ? 10 : 45)) * k), c = (int) (((tint & 255) * (telling ? 1 : 0.9f) + (telling ? 24 : 70)) * k);
                int color = (telling ? 0xEC : 0xC0) << 24 | Math.min(r, 255) << 16 | Math.min(g, 255) << 8 | Math.min(c, 255);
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

    private void cage(BufferBuilder b, View view, BlockMap map, int x, int y, int z, BlockPos at) {
        int argb = 0x588FD4FF;
        float e = 0.002f, u0 = Light.u(Light.FILL) + e, v0 = Light.v(Light.FILL) + e, u1 = u0 + 0.125f - 2 * e, v1 = v0 + 0.125f - 2 * e, i = -0.007f, j = 1.007f;
        for (var d : SIDES) {
            if (hidden(view, map, at, d)) continue;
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

    /**
     * In the picture that {@link Veil} keeps. {@code place} takes a loose drawing to where it goes, counted from the camera.
     * One after the other: each opens its holes in the land that the ones before it have left.
     */
    void draw(Matrix4f view, Matrix4f projection, Vec3 cam, @Nullable Frustum frustum, @Nullable Matrix4f place, float r, float g, float b, float alpha) {
        if (parts.isEmpty() || !Veil.on()) return;
        var eye = new Eye(view, projection, cam, frustum, place);
        var blocks = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        blocks.setFilter(false, Minecraft.getInstance().options.mipmapLevels().get() > 0);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enablePolygonOffset();
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        if (has(eye, SKIN)) {
            RenderSystem.polygonOffset(-2, -8);
            Runnable skin = () -> pass(eye, SKIN, GameRenderer.getPositionTexColorShader(), false);
            Veil.dig(skin);
            // The nearest side of it leaves its colour, and only that; then it opens again. It is what is seen where nothing stays behind it:
            // lighter than the block itself, or on green it would only be a shadow.
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
            RenderSystem.setShaderColor(r * 2, g * 1.35f, b * 1.35f, alpha * 0.55f);
            skin.run();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            Veil.dig(skin);
        }
        // Only the closest side of it is mixed with the world behind it.
        RenderSystem.polygonOffset(-1, -4);
        RenderSystem.depthMask(true);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        RenderSystem.setShaderColor(r, g, b, alpha);
        pass(eye, HOLE, GameRenderer.getPositionTexColorShader(), false);
        pass(eye, FILL, GameRenderer.getPositionTexColorShader(), false);
        RenderSystem.depthMask(false);
        RenderSystem.polygonOffset(-2, -8);
        RenderSystem.setShaderTexture(0, Light.SHEET);
        pass(eye, NET, GameRenderer.getPositionTexColorShader(), true);
        RenderSystem.disablePolygonOffset();
        RenderSystem.polygonOffset(0, 0);
        threads(eye, r, g, b, Math.min(1, alpha * 1.25f));
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        VertexBuffer.unbind();
    }

    /** The edges and the marks: as thin from near as from far, and a hint of the edges through the ground that covers them, for whoever looks from the side. */
    private void threads(Eye eye, float r, float g, float b, float alpha) {
        if (!has(eye, EDGE)) return;
        float from = RenderSystem.getShaderFogStart(), wide = Math.max(1, Minecraft.getInstance().getWindow().getWidth() / 1920f);
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderColor(r, g, b, alpha);
        RenderSystem.lineWidth(1.6f * wide);
        pass(eye, MARK, GameRenderer.getRendertypeLinesShader(), true);
        RenderSystem.lineWidth(2.2f * wide);
        pass(eye, EDGE, GameRenderer.getRendertypeLinesShader(), true);
        RenderSystem.depthFunc(GL11.GL_GREATER);
        RenderSystem.setShaderColor(r, g, b, alpha * 0.3f);
        pass(eye, EDGE, GameRenderer.getRendertypeLinesShader(), true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.lineWidth(1);
        RenderSystem.setShaderFogStart(from);
    }

    /** From where it is looked at. */
    private record Eye(Matrix4f view, Matrix4f projection, Vec3 cam, @Nullable Frustum frustum, @Nullable Matrix4f place) {
        boolean sees(Part p) {
            return frustum == null || place != null || frustum.isVisible(p.box);
        }

        Matrix4f to(Part p, Matrix4f m) {
            m.set(view);
            if (place == null) return m.translate((float) (p.box.minX - cam.x), (float) (p.box.minY - cam.y), (float) (p.box.minZ - cam.z));
            return m.mul(place).translate((float) p.box.minX, (float) p.box.minY, (float) p.box.minZ);
        }
    }

    private boolean has(Eye eye, int kind) {
        for (var p : parts.values()) if (p.of[kind] != null && eye.sees(p)) return true;
        return false;
    }

    /** All of one kind. What is the same for every section is told to the video card only once. */
    private void pass(Eye eye, int kind, @Nullable ShaderInstance shader, boolean over) {
        if (shader == null || !has(eye, kind)) return;
        shader.setSampler("Sampler0", RenderSystem.getShaderTexture(0));
        var m = new Matrix4f();
        if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(eye.projection);
        if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        if (shader.FOG_START != null) shader.FOG_START.set(RenderSystem.getShaderFogStart());
        if (shader.FOG_END != null) shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        if (shader.FOG_COLOR != null) shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        if (shader.FOG_SHAPE != null) shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        if (shader.LINE_WIDTH != null) shader.LINE_WIDTH.set(RenderSystem.getShaderLineWidth());
        var window = Minecraft.getInstance().getWindow();
        if (shader.SCREEN_SIZE != null) shader.SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        shader.apply();
        // Only now: the shader brings its own way of mixing.
        if (over) Veil.blend();
        else RenderSystem.disableBlend();
        for (var p : parts.values()) {
            var vb = p.of[kind];
            if (vb == null || !eye.sees(p)) continue;
            if (shader.MODEL_VIEW_MATRIX != null) {
                shader.MODEL_VIEW_MATRIX.set(eye.to(p, m));
                shader.MODEL_VIEW_MATRIX.upload();
            }
            vb.bind();
            vb.draw();
        }
        shader.clear();
    }

    /** Tells the world itself how near what comes in is, so that the light behind it is hidden by it. */
    void stand(Matrix4f view, Matrix4f projection, Vec3 cam, @Nullable Frustum frustum) {
        var eye = new Eye(view, projection, cam, frustum, null);
        if (!has(eye, FILL)) return;
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        for (var p : parts.values()) {
            var vb = p.of[FILL];
            if (vb == null || !eye.sees(p)) continue;
            vb.bind();
            vb.drawWithShader(eye.to(p, new Matrix4f()), projection, RenderSystem.getShader());
        }
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableCull();
        VertexBuffer.unbind();
    }

    @Override
    public void close() {
        clear();
    }
}
