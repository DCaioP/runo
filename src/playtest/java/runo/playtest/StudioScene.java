package runo.playtest;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import runo.block.MonolithBlock;
import runo.block.MonolithBlockEntity;
import runo.book.Page;
import runo.core.BlockMap;
import runo.registry.ModRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.check;

/**
 * Films the book, the tools and the rest one by one, on nothing at all, with the mod's own drawing code. {@code tools/readme.py} makes the moving
 * pictures of the README out of it. Not a test: it is only played when asked for by name.
 */
final class StudioScene {
    private StudioScene() {}

    // ---- the mod's drawing code, which it keeps to itself

    private static final Map<String, Method> METHODS = new HashMap<>();
    private static final Map<String, Field> FIELDS = new HashMap<>();

    private static Class<?> of(String name) {
        try {
            return Class.forName("runo.client." + name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code on} is a thing, or a class for what is static. Methods are told apart by how many things they take. */
    private static Object call(Object on, String name, Object... with) {
        var c = on instanceof Class<?> k ? k : on.getClass();
        var m = METHODS.computeIfAbsent(c.getName() + name + with.length, k -> {
            for (var one : c.getDeclaredMethods())
                if (one.getName().equals(name) && one.getParameterCount() == with.length) {
                    one.setAccessible(true);
                    return one;
                }
            throw new IllegalStateException("no " + k);
        });
        try {
            return m.invoke(on instanceof Class<?> ? null : on, with);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field field(Object on, String name) {
        var c = on instanceof Class<?> k ? k : on.getClass();
        return FIELDS.computeIfAbsent(c.getName() + "." + name, k -> {
            try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static Object get(Object on, String name) {
        try {
            return field(on, name).get(on instanceof Class<?> ? null : on);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(Object on, String name, Object to) {
        try {
            field(on, name).set(on instanceof Class<?> ? null : on, to);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final Class<?> KIT = of("Kit"), TOOLS = of("Tools"), BOOK = of("BookModel"), CLOCK = of("ClientBook");

    /** The mod's box builder, as far as it is needed here. */
    private record Kit(Object k) {
        static int tile(String name) {
            return (int) get(KIT, name);
        }

        Kit push() {
            call(k, "push");
            return this;
        }

        Kit pop() {
            call(k, "pop");
            return this;
        }

        Kit move(double x, double y, double z) {
            call(k, "move", x, y, z);
            return this;
        }

        Kit scale(double s) {
            call(k, "scale", s);
            return this;
        }

        Kit turn(double x, double y, double z) {
            call(k, "turnY", y);
            call(k, "turnX", x);
            call(k, "turnZ", z);
            return this;
        }

        Kit fine(double pixels) {
            call(k, "fine", pixels);
            return this;
        }

        Kit tint(int rgb) {
            call(k, "tint", rgb);
            return this;
        }

        Kit box(int tile, double x0, double y0, double z0, double x1, double y1, double z1) {
            call(k, "box", tile, x0, y0, z0, x1, y1, z1);
            return this;
        }

        Kit lit(int tile, double strength, double x0, double y0, double z0, double x1, double y1, double z1) {
            call(k, "lit", tile, strength, x0, y0, z0, x1, y1, z1);
            return this;
        }

        /** A cube around a point. */
        Kit cube(int tile, double x, double y, double z, double half) {
            return half <= 0.001 ? this : box(tile, x - half, y - half, z - half, x + half, y + half, z + half);
        }

        /** Only the edges of one: a block of the hologram, which is not there yet or not for long. */
        Kit wire(int rgb, double x, double y, double z, double half) {
            if (half <= 0.02) return this;
            double w = 0.055;
            tint(rgb);
            for (int a = -1; a <= 1; a += 2)
                for (int b = -1; b <= 1; b += 2) {
                    double p = a * (half - w), q = b * (half - w);
                    lit(WHITE, 0.9, x - half, y + p - w, z + q - w, x + half, y + p + w, z + q + w);
                    lit(WHITE, 0.9, x + p - w, y - half, z + q - w, x + p + w, y + half, z + q + w);
                    lit(WHITE, 0.9, x + p - w, y + q - w, z - half, x + p + w, y + q + w, z + half);
                }
            return tint(0xFFFFFF);
        }
    }

    private static final int WOOD = Kit.tile("WOOD"), COPPER = Kit.tile("COPPER"), GREEN = Kit.tile("GREEN_COPPER"), TELURITE = Kit.tile("TELURITE"), HEART = Kit.tile("HEART"), IRON = Kit.tile("IRON"),
            GRASS = Kit.tile("GRASS"), GRASS_SIDE = Kit.tile("GRASS_SIDE"), EARTH = Kit.tile("EARTH"), STONE = Kit.tile("STONE"), LEAF = Kit.tile("LEAF"), PLANK = Kit.tile("PLANK"), SNOW = Kit.tile("SNOW"),
            WHITE = Kit.tile("WHITE");
    private static final int IN = 0x6FC3FF, OUT_ = 0xFF4B3A;

    private static void kit(PoseStack ps, MultiBufferSource buffers, Consumer<Kit> what) {
        call(KIT, "draw", ps, new Matrix4f(), buffers, LightTexture.FULL_BRIGHT, 0.55f, (Consumer<Object>) k -> what.accept(new Kit(k)));
    }

    // ---- the camera

    private interface Shot {
        /** @param u how far through the round it is, 0 to 1, @param t the same in seconds */
        void draw(PoseStack ps, MultiBufferSource.BufferSource buffers, float u, float t);
    }

    /** Beside the game's folder, so that one can be filmed again without the others. */
    private static final Path FILMS = Path.of("../build/studio");
    private static int filmed;
    /** Frames of the round before that are kept, to melt the end of one into the start of the next. */
    private static final int LEAD = 5;
    private static final double START = 400;
    /** Names of what to film, separated by commas, when it is not everything. */
    private static final String ONLY = java.util.Objects.requireNonNullElse(System.getenv("FILMS"), "");
    /** Seconds between two frames of what is being filmed. */
    private static float step;

    /**
     * One round of something, in pictures with nothing behind it. A round before it is played without a camera, for whatever swings to have settled.
     *
     * @param delay hundredths of a second between pictures
     * @param size how much of the picture one unit takes: 1 goes from the middle to the edge
     */
    private static void film(String name, int px, double seconds, int delay, float size, Shot what) {
        if (!ONLY.isEmpty() && !List.of(ONLY.split(",")).contains(name)) return;
        int frames = (int) Math.round(seconds * 100 / delay);
        step = delay / 100f;
        game(() -> {
            var dir = FILMS.resolve(name);
            Files.createDirectories(dir);
            try (var old = Files.newDirectoryStream(dir, "*.png")) {
                for (var f : old) Files.delete(f);
            }
            var target = new TextureTarget(px, px, true, Minecraft.ON_OSX);
            target.setClearColor(0, 0, 0, 0);
            var buffers = MC.renderBuffers().bufferSource();
            buffers.endBatch();
            RenderSystem.backupProjectionMatrix();
            var view = RenderSystem.getModelViewStack();
            view.pushPose();
            view.setIdentity();
            RenderSystem.applyModelViewMatrix();
            try (var im = new NativeImage(px, px, false)) {
                for (int i = -frames; i < frames; i++) {
                    set(CLOCK, "seconds", START + i * step);
                    target.clear(Minecraft.ON_OSX);
                    target.bindWrite(true);
                    RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-1, 1, -1, 1, -20, 20), VertexSorting.ORTHOGRAPHIC_Z);
                    RenderSystem.setShaderLights(new Vector3f(-0.41f, 0.5f, 0.76f).normalize(), new Vector3f(0.8f, 0.6f, 0.6f).normalize());
                    RenderSystem.enableDepthTest();
                    FogRenderer.setupNoFog();
                    var ps = new PoseStack();
                    ps.scale(size, size, size);
                    int at = Math.floorMod(i, frames);
                    what.draw(ps, buffers, (float) at / frames, at * step);
                    buffers.endBatch();
                    if (i < -LEAD) continue;
                    RenderSystem.bindTexture(target.getColorTextureId());
                    im.downloadTexture(0, false);
                    im.flipY();
                    im.writeToFile(dir.resolve(String.format("%03d.png", i + LEAD)));
                }
            } finally {
                target.destroyBuffers();
                view.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
                MC.getMainRenderTarget().bindWrite(true);
            }
            return Files.writeString(dir.resolve("film.txt"), frames + " " + LEAD + " " + delay + "\n");
        });
        filmed++;
        rest(1);
    }

    private static float beat(float t, float... keys) {
        return (float) call(of("Motion"), "beat", t, keys);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float sin(double turns) {
        return (float) Math.sin(turns * Math.PI * 2);
    }

    /** From above, and turned. */
    private static void view(PoseStack ps, double down, double round) {
        ps.mulPose(Axis.XP.rotationDegrees((float) down));
        ps.mulPose(Axis.YP.rotationDegrees((float) round));
    }

    /** Crumbs of light that go up around something and burn out. */
    private static void motes(Kit k, float u, int many, double wide, double from, double to, double big) {
        for (int i = 0; i < many; i++) {
            double c = (u * 2 + i * 0.618) % 1, g = i * 2.4 + c * 1.6;
            k.cube(i % 2 == 0 ? HEART : TELURITE, Math.cos(g) * wide, Mth.lerp(c, from, to), Math.sin(g) * wide, big * Math.sin(Math.PI * c));
        }
    }

    // ---- what is filmed

    private static final Quaternionf CLOSED = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(0, 0, -1, 1, 0, 0, 0, -1, 0)), OPEN = new Quaternionf().rotationX(62 * Mth.DEG_TO_RAD);

    /** The book, from the front when closed and from above when open. */
    private static void book(PoseStack ps, MultiBufferSource buffers, int cover, float open, float glow, float... flips) {
        ps.mulPose(new Quaternionf(CLOSED).slerp(OPEN, ease(open)));
        ps.translate(0, -0.21f * (1 - open), 0);
        float lies = (float) call(BOOK, "breathe", open, 0f);
        var pages = (float[]) call(BOOK, "pages", flips, open, 0f);
        call(BOOK, "draw", ps, buffers.getBuffer((net.minecraft.client.renderer.RenderType) call(BOOK, "type", cover)), LightTexture.FULL_BRIGHT, lies, pages);
        call(BOOK, "shine", ps, buffers, cover, lies, pages, glow);
    }

    /** It wakes, turns its pages, and closes again. */
    private static void opens(PoseStack ps, MultiBufferSource buffers, int cover, float u) {
        float open = beat(u, 0.1f, 0, 0.24f, 1, 0.84f, 1, 0.97f, 0);
        var flips = new float[4];
        for (int i = 0; i < flips.length; i++) flips[i] = Mth.clamp((u - 0.28f - i * 0.12f) / 0.16f, 0, 1);
        ps.pushPose();
        ps.translate(0, 0.05 * sin(u * 2), 0);
        ps.mulPose(Axis.YP.rotationDegrees(-24 * (1 - open) * sin(u) - 16 * open));
        ps.pushPose();
        book(ps, buffers, cover, open, 0.35f + 0.25f * open, flips);
        ps.popPose();
        kit(ps, buffers, k -> motes(k.fine(160), u, 6, 0.34, -0.1, 0.62, 0.024 * open));
        ps.popPose();
    }

    private static void item(PoseStack ps, MultiBufferSource buffers, ItemStack s) {
        MC.getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, MC.level, 0);
    }

    private static void block(PoseStack ps, MultiBufferSource buffers, BlockState s) {
        MC.getBlockRenderer().renderSingleBlock(s, ps, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, net.minecraftforge.client.model.data.ModelData.EMPTY, null);
    }

    /** The open book with the three real tools around it, each at its own exercise. */
    private static void orbit(PoseStack ps, MultiBufferSource buffers, float u) {
        ps.pushPose();
        ps.translate(0, 0.03 * sin(u * 2), 0);
        ps.mulPose(Axis.YP.rotationDegrees(-14 + 5 * sin(u)));
        ps.pushPose();
        book(ps, buffers, 0, 1, 0.5f, Mth.clamp((u - 0.15f) / 0.14f, 0, 1), Mth.clamp((u - 0.55f) / 0.14f, 0, 1), Mth.clamp((u - 0.63f) / 0.14f, 0, 1));
        ps.popPose();
        var all = new ItemStack[]{new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.DIAMOND_SHOVEL), new ItemStack(Items.DIAMOND_AXE)};
        ps.mulPose(Axis.XP.rotationDegrees(24));
        for (int i = 0; i < 3; i++) {
            double g = (u + i / 3.0) * Math.PI * 2;
            ps.pushPose();
            ps.translate(Math.cos(g) * 0.62, 0.2 + 0.05 * sin(u * 2 + i / 3.0), Math.sin(g) * 0.62);
            ps.mulPose(Axis.YP.rotation((float) -g));
            call(of("Floating"), "dance", ps, i, u * 2 / 0.42);
            ps.scale(0.56f, 0.56f, 0.56f);
            item(ps, buffers, all[i]);
            ps.popPose();
        }
        kit(ps, buffers, k -> motes(k.fine(160), u, 5, 0.3, 0.1, 0.8, 0.022));
        ps.popPose();
    }

    /** How each tool is best seen: down, round, and rolled over; how far it sways; and how large a pixel of it is. */
    private static float[] pose(Page p) {
        return switch (p) {
            case PLUMB -> new float[]{10, 14, 0, 34, 0.062f};
            case STAKE -> new float[]{12, 20, -18, 40, 0.078f};
            case PLAIN -> new float[]{32, 24, -8, 42, 0.076f};
            case WIND -> new float[]{8, 12, -22, 34, 0.070f};
            case SLOPE -> new float[]{8, 8, -10, 26, 0.072f};
            case SPROUT -> new float[]{16, 0, -14, 46, 0.092f};
            case WELL -> new float[]{16, 112, 0, 30, 0.088f};
            case MOSS -> new float[]{10, 14, -24, 36, 0.086f};
            case PLATE -> new float[]{10, 10, 0, 26, 0.076f};
            case LINK -> new float[]{8, 14, 0, 34, 0.090f};
            case RIVER -> new float[]{10, 10, -26, 34, 0.062f};
            case MOUNTAIN -> new float[]{14, 40, -6, 36, 0.080f};
            case PEBBLE -> new float[]{12, 20, -14, 34, 0.071f};
            case TIDE -> new float[]{8, 14, -14, 28, 0.066f};
            case RAIN -> new float[]{8, 10, -18, 30, 0.068f};
            case SEED -> new float[]{10, 20, -16, 36, 0.066f};
            case TRAIL -> new float[]{10, 24, -14, 36, 0.056f};
            case COMPASS -> new float[]{10, 16, -14, 36, 0.056f};
        };
    }

    /** A tool of the book, held by nobody: at rest, put to use for a while, and at rest again. */
    private static Shot tool(Page p) {
        var plan = house();
        var tool = p == Page.PLATE ? get(TOOLS, "MINE") : make(TOOLS); // only one's own plate remembers a building
        call(tool, "clear");
        set(tool, "tied", true);
        set(tool, "steep", 38);
        set(tool, "palette", List.of(Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.SAND.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()));
        var acts = of("Motion$Act").getEnumConstants();
        float[] a = pose(p);
        return (ps, buffers, u, t) -> {
            hold(tool, p);
            if (p == Page.PLATE) set(CLOCK, "plan", plan); // the game itself knows of none
            boolean busy = u >= 0.22f && u < 0.72f && p != Page.PLATE && p != Page.LINK && p != Page.PLUMB;
            set(tool, "busy", busy);
            set(tool, "pulled", busy ? (int) (16 * ease((u - 0.24f) / 0.36f)) : 0);
            set(tool, "turn", p != Page.PLATE || u < 0.28f ? 0 : u < 0.5f ? 1 : u < 0.72f ? 2 : 3);
            set(tool, "dry", p == Page.RIVER && u > 0.5f && u < 0.86f || p == Page.TIDE && u > 0.5f && u < 0.72f || p == Page.PLUMB && u > 0.42f && u < 0.86f);
            if (p == Page.PLATE) set(tool, "pulled", u < 0.46f ? 1 : u < 0.78f ? Math.min(4, 2 + (int) ((u - 0.46f) / 0.07f)) : 1); // the others of the row
            if (p == Page.PLATE && u >= 0.8f) set(tool, "turn", 4); // and all over the land
            if (p == Page.SLOPE) set(tool, "turn", u > 0.4f && u < 0.9f ? 1 : 0); // its steps
            if (p == Page.TRAIL) set(tool, "turn", u > 0.4f && u < 0.9f ? 3 : 0);
            if (p == Page.PLAIN) set(tool, "turn", u < 0.24f ? 0 : u < 0.42f ? 1 : u < 0.6f ? 2 : u < 0.78f ? 4 : 6); // a blade, a load of earth, and the steps under its board
            if (p == Page.MOUNTAIN) set(tool, "turn", (int) (u * 5) % 5); // what it calls
            if (p == Page.PEBBLE) set(tool, "pulled", u < 0.3f ? 0 : u < 0.5f ? 1 : u < 0.7f ? 2 : 3); // each of its ways
            if (p == Page.MOSS) set(tool, "turn", u < 0.25f ? 0 : u < 0.5f ? 1 : u < 0.75f ? 2 : 3); // each of its ways
            if (p == Page.PLUMB) set(tool, "turn", u > 0.64f && u < 0.86f ? 2 : 1);
            if (Math.abs(t - 0.22f * 3.9f) < step / 2) call(tool, "did", acts[p == Page.PLATE ? 6 : 0]); // a mode, or a use
            call(tool, "frame", step, 120 * sin(u + 0.25), 0f);
            ps.pushPose();
            ps.translate(0, 0.03 * sin(u * 2), 0);
            view(ps, a[0], a[1] + a[3] * sin(u));
            ps.mulPose(Axis.ZP.rotationDegrees(a[2] + (busy ? 1.2f * sin(t * 6) : 0)));
            ps.scale(a[4], a[4], a[4]);
            float glow = (float) call(tool, "glow");
            call(KIT, "draw", ps, new Matrix4f(), buffers, LightTexture.FULL_BRIGHT, glow, (Consumer<Object>) k -> call(tool, "build", p, k));
            if (p == Page.PLUMB) { // its weight hangs from it, and points to the real ground
                var hung = new Matrix4f().translate((Vector3f) get(tool, "head")).rotateX(a[0] * Mth.DEG_TO_RAD).scale(a[4] * ps.last().pose().getScale(new Vector3f()).x / a[4]);
                call(KIT, "draw", hung, buffers, LightTexture.FULL_BRIGHT, glow, (Consumer<Object>) k -> call(tool, "weight", k));
            }
            ps.popPose();
        };
    }

    /** All of it there. Between two ticks the game takes this player's own back, because no book is open. */
    private static void hold(Object tool, Page p) {
        set(tool, "showing", p);
        set(tool, "form", 1f);
        set(tool, "formBefore", 1f);
    }

    private static Object make(Class<?> c) {
        try {
            var made = c.getDeclaredConstructor();
            made.setAccessible(true);
            return made.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A small house, for the plate to remember. */
    private static BlockMap house() {
        var m = new BlockMap();
        for (int x = 0; x < 7; x++)
            for (int z = 0; z < 6; z++) {
                for (int y = 0; y < 4; y++) {
                    boolean wall = x == 0 || x == 6 || z == 0 || z == 5, post = (x == 0 || x == 6) && (z == 0 || z == 5);
                    if (y == 0 || wall && !(y > 0 && y < 3 && x == 3 && z == 5)) m.put(x, y, z, (post ? Blocks.DARK_OAK_LOG : y == 0 ? Blocks.STONE : y == 2 && (x == 2 || x == 4) ? Blocks.GOLD_BLOCK : Blocks.OAK_PLANKS).defaultBlockState(), false);
                }
                for (int y = 0; y < 3; y++) if (z >= y && z < 6 - y) m.put(x, 4 + y, z, Blocks.RED_WOOL.defaultBlockState(), false);
            }
        return m;
    }

    // ---- land in blocks, one unit to a block

    /** The ground of a small island, with earth hanging under it. */
    private static void island(Kit k, int w, int d, double[][] high) {
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                double cx = x - (w - 1) / 2.0, cz = z - (d - 1) / 2.0, edge = Math.min(Math.min(x, w - 1 - x), Math.min(z, d - 1 - z)), h = high == null ? 0 : high[x][z];
                k.box((x + 2 * z) % 5 == 0 ? STONE : EARTH, cx - 0.5, -2.2 - 0.6 * Math.min(edge, 2) - 0.35 * ((x * 5 + z * 3) % 3), cz - 0.5, cx + 0.5, h - 1, cz + 0.5);
                k.box(GRASS_SIDE, cx - 0.5, h - 1, cz - 0.5, cx + 0.5, h - 0.02, cz + 0.5).box(GRASS, cx - 0.5, h - 0.02, cz - 0.5, cx + 0.5, h, cz + 0.5);
            }
    }

    private static final int[][] HILL = {{0, 0, 0, 1, 1}, {-1, 0, 1, 2, 1}, {-1, -1, 0, 1, 0}, {0, -1, -1, 0, 0}, {1, 1, 0, 0, -1}, {1, 2, 1, -1, -1}, {0, 1, 0, 0, -1}};

    /** The whole idea in one picture: red leaves, blue comes in, and the blocks go from the one to the other. */
    private static void works(PoseStack ps, MultiBufferSource buffers, float u) {
        int w = HILL.length, d = HILL[0].length;
        var cut = new ArrayList<int[]>();
        var fill = new ArrayList<int[]>();
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                for (int y = HILL[x][z]; y > 0; y--) cut.add(new int[]{x, y, z});
                for (int y = HILL[x][z] + 1; y <= 0; y++) fill.add(new int[]{x, y, z});
            }
        cut.sort(java.util.Comparator.comparingInt(c -> -c[1] * 100 + c[0]));
        int n = Math.min(cut.size(), fill.size());
        // At the end everything goes back at once, to be shown again.
        float back = ease((u - 0.88f) / 0.1f), drawn = u > 0.85f ? 0 : Mth.clamp((u - 0.06f) / 0.16f, 0, 1), work = (u - 0.32f) / 0.38f;
        kit(ps, buffers, k -> {
            k.fine(5);
            var high = new double[w][d];
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) high[x][z] = Math.min(0, HILL[x][z]);
            island(k, w, d, high);
            for (int i = 0; i < Math.max(cut.size(), fill.size()); i++) {
                float c = Math.min(Mth.clamp((work * (n + 5) - i) / 5, 0, 1), 1 - back), e = ease(c);
                int[] a = i < cut.size() ? cut.get(i) : null, b = i < fill.size() ? fill.get(i) : null;
                double ax = 0, ay = 0, az = 0, bx = 0, by = 0, bz = 0;
                if (a != null) {
                    ax = a[0] - (w - 1) / 2.0;
                    ay = a[1] - 0.5;
                    az = a[2] - (d - 1) / 2.0;
                }
                if (b != null) {
                    bx = b[0] - (w - 1) / 2.0;
                    by = b[1] - 0.5;
                    bz = b[2] - (d - 1) / 2.0;
                }
                if (a != null) {
                    float shown = Mth.clamp((drawn * (w + 2) - a[0]) / 2, 0, 1) * (c > 0 ? 0 : 1);
                    if (b != null) { // it flies there, turning
                        k.push().move(Mth.lerp(e, ax, bx), Mth.lerp(e, ay, by) + 2.4 * Math.sin(Math.PI * e), Mth.lerp(e, az, bz)).turn(0, 180 * e, 90 * Math.sin(Math.PI * e)).scale(1 - 0.25 * Math.sin(Math.PI * e));
                        k.box(GRASS_SIDE, -0.5, -0.5, -0.5, 0.5, 0.48, 0.5).box(GRASS, -0.5, 0.48, -0.5, 0.5, 0.5, 0.5).pop();
                    } else if (c < 1) k.box(GRASS_SIDE, ax - 0.5 * (1 - e), ay - 0.5, az - 0.5 * (1 - e), ax + 0.5 * (1 - e), ay + 0.48 - e, az + 0.5 * (1 - e));
                    k.wire(OUT_, ax, ay, az, 0.56 * shown);
                }
                if (b != null) k.wire(IN, bx, by, bz, c >= 1 ? 0 : 0.5 * Mth.clamp((drawn * (w + 2) - b[0]) / 2, 0, 1));
                if (a == null && b != null && c > 0) k.box(GRASS_SIDE, bx - 0.5 * e, by - 0.5, bz - 0.5 * e, bx + 0.5 * e, by - 0.5 + e, bz + 0.5 * e);
            }
            if (u > 0.72f && u < 0.88f) motes(k, (u - 0.72f) * 3, 9, 2.2, 0.2, 2.6, 0.14 * Math.sin(Math.PI * (u - 0.72) / 0.16));
        });
    }

    /** Two pieces of land, each with a draft that waits. */
    private static void drafts(PoseStack ps, MultiBufferSource buffers, float u) {
        kit(ps, buffers, k -> {
            k.fine(5);
            for (int s = 0; s < 2; s++) {
                float mine = (u + s * 0.5f) % 1, grow = beat(mine, 0, 0.35f, 0.18f, 1, 0.75f, 1, 1, 0.35f);
                k.push().move(s == 0 ? -2.3 : 2.3, 0.18 * sin(u + s * 0.5) + (s == 0 ? 0.5 : -0.5), s == 0 ? -1.2 : 1.2);
                var high = new double[3][3];
                island(k, 3, 3, high);
                for (int x = -1; x <= 1; x++)
                    for (int z = -1; z <= 1; z++) {
                        if (s == 0) {
                            k.wire(IN, x, 0.5, z, 0.5 * grow);
                            if (x == 0 && z == 0) k.wire(IN, x, 1.5, z, 0.5 * grow);
                        } else if (x == 0 || z == 0) k.wire(OUT_, x, -0.48, z, 0.54 * grow);
                    }
                k.pop();
            }
        });
    }

    private static final int[][] PILE = {{-1, 0, -1}, {0, 0, -1}, {1, 0, -1}, {-1, 0, 0}, {0, 0, 0}, {1, 0, 0}, {-1, 0, 1}, {0, 0, 1}, {1, 0, 1}, {0, 1, 0}, {0, 1, -1}, {-1, 1, 0}, {0, 2, 0}};

    /** A pile that was built and goes back to where it came from, last block first, under an arrow that turns the wrong way round. */
    private static void undo(PoseStack ps, MultiBufferSource buffers, float u) {
        float built = u < 0.45f ? ease(u / 0.38f) : 1 - ease((u - 0.52f) / 0.4f), back = beat(u, 0.42f, 0, 0.5f, 1, 0.92f, 1, 1, 0);
        kit(ps, buffers, k -> {
            k.fine(5);
            island(k, 5, 5, null);
            for (int i = 0; i < PILE.length; i++) {
                float c = ease(built * (PILE.length + 2) / 3f - i / 3f);
                if (c <= 0.01f) continue;
                int[] b = PILE[i];
                k.push().move(b[0], b[1] + 0.5 + 1.6 * (1 - c), b[2]).turn(0, 120 * (1 - c), 0).scale(c);
                k.box(b[1] == 2 ? GRASS : STONE, -0.5, -0.5, -0.5, 0.5, 0.5, 0.5).pop();
            }
            if (back > 0.02f) {
                k.push().move(0, 1.4, 0).turn(0, 720 * ease((u - 0.44f) / 0.52f), 0).scale(back);
                for (int i = 0; i < 20; i++) k.push().turn(0, i * 15, 0).move(3, 0, 0).box(i % 2 == 0 ? TELURITE : HEART, -0.17, -0.17, -0.42, 0.17, 0.17, 0.42).pop();
                k.push().turn(0, 20 * 15 - 2, 0).move(3, 0, 0);
                for (int i = 0; i < 4; i++) k.box(HEART, -0.8 + i * 0.22, -0.2, -0.2 - i * 0.26, 0.8 - i * 0.22, 0.2, 0.08 - i * 0.26);
                k.pop().pop();
            }
        });
    }

    private static final String[] MARK = {".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."};

    /** The question mark of the titles, with its ring. */
    private static void help(PoseStack ps, MultiBufferSource buffers, float u) {
        kit(ps, buffers, k -> {
            k.fine(6);
            for (int y = 0; y < 7; y++)
                for (int x = 0; x < 5; x++)
                    if (MARK[y].charAt(x) == '#') {
                        double pop = 1 + 0.16 * Math.max(0, Math.sin((u * 2 - y * 0.05) * Math.PI * 2));
                        k.push().move(x - 2, 3 - y, 0).box(TELURITE, -0.5, -0.5, -0.5 * pop, 0.5, 0.5, 0.5 * pop).pop();
                    }
            for (int i = 0; i < 24; i++) {
                double wave = Math.max(0, Math.cos((i / 24.0 - u) * Math.PI * 2)) * 0.35;
                k.push().turn(0, 0, i * 15).move(5.4, 0, 0).box(i % 6 == 0 ? HEART : COPPER, -0.3 - wave, -0.72, -0.3, 0.3 + wave, 0.72, 0.3).pop();
            }
        });
    }

    /** A small world that turns in its copper arc. */
    private static void globe(PoseStack ps, MultiBufferSource buffers, float u) {
        kit(ps, buffers, k -> {
            k.fine(4);
            k.push().turn(0, 0, -20);
            for (int i = 1; i < 24; i++) k.push().turn(0, 0, i * 7.5 - 90).move(6.4, 0, 0).box(i % 4 == 0 ? GREEN : COPPER, -0.35, -0.46, -0.5, 0.35, 0.46, 0.5).pop();
            k.box(HEART, -0.45, 5.4, -0.45, 0.45, 7, 0.45).box(HEART, -0.45, -7, -0.45, 0.45, -5.4, 0.45);
            k.push().turn(0, u * 360, 0);
            int r = 5;
            for (int x = -r; x <= r; x++)
                for (int y = -r; y <= r; y++)
                    for (int z = -r; z <= r; z++) {
                        double far = Math.sqrt(x * x + y * y + z * z);
                        if (far > 5.35 || far < 4.2) continue;
                        double land = Math.sin(x * 0.62 + 1.3) + Math.sin(z * 0.7 - y * 0.35 + 0.4) + Math.cos(y * 0.55 + x * 0.3 + 2);
                        double up = land > 0.55 ? 0.62 : 0.5;
                        if (Math.abs(y) < r && land <= 0.55) k.tint(new int[]{0x3E8FDC, 0x4A9BE6, 0x3784CF}[Math.floorMod(x * 7 + y * 5 + z * 3, 3)]).cube(WHITE, x, y, z, up).tint(0xFFFFFF);
                        else k.cube(land > 0.55 && Math.abs(y) < r ? GRASS : SNOW, x, y, z, up);
                    }
            k.pop().pop();
        });
    }

    /** The crystal goes through its four ages on the nest, breaks into a shard, and starts again. */
    private static void farm(PoseStack ps, MultiBufferSource buffers, float u) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(u * 90));
        ps.pushPose();
        ps.translate(-0.5, -1, -0.5);
        block(ps, buffers, ModRegistry.NEST.get().defaultBlockState());
        ps.popPose();
        int age = (int) (u / 0.17f);
        if (age < 4) {
            float c = u / 0.17f - age, pop = beat(c, 0, 0.55f, 0.35f, 1.12f, 0.6f, 1, 1, 1);
            ps.pushPose();
            ps.scale(pop, pop, pop);
            ps.translate(-0.5, 0, -0.5);
            block(ps, buffers, ModRegistry.BUDS[age].get().defaultBlockState());
            ps.popPose();
        } else {
            float c = (u - 0.68f) / 0.32f, up = beat(c, 0, 0.35f, 0.3f, 0.75f, 0.75f, 0.7f, 1, 1.1f), size = beat(c, 0, 0.5f, 0.2f, 0.85f, 0.8f, 0.85f, 1, 0);
            ps.pushPose();
            ps.translate(0, up, 0);
            ps.mulPose(Axis.YP.rotationDegrees(c * 360));
            ps.scale(size, size, size);
            item(ps, buffers, new ItemStack(ModRegistry.SHARD.get()));
            ps.popPose();
            kit(ps, buffers, k -> {
                k.fine(160);
                for (int i = 0; i < 9; i++) {
                    double g = i * 0.7, far = 0.15 + 0.75 * ease(c * 2);
                    k.cube(i % 2 == 0 ? HEART : TELURITE, Math.cos(g) * far, 0.35 + 0.5 * Math.sin(Math.PI * Math.min(1, c * 2)) * (0.5 + i % 3 * 0.35), Math.sin(g) * far, 0.055 * Math.max(0, 1 - c * 2));
                }
            });
        }
        ps.popPose();
    }

    /** The first law: a block leaves here and arrives there, and there is always one. */
    private static void matter(PoseStack ps, MultiBufferSource buffers, float u) {
        float c = u * 2 % 1, e = ease((c - 0.2f) / 0.6f), way = u < 0.5f ? 1 : -1;
        kit(ps, buffers, k -> {
            k.fine(8);
            for (int s = -1; s <= 1; s += 2) {
                k.push().move(s * 1.25, 0, 0);
                k.box(STONE, -0.75, -1.15, -0.75, 0.75, -0.75, 0.75);
                k.pop();
                boolean from = s == -way;
                if (c > 0.08f && c < 0.86f) k.wire(from ? OUT_ : IN, s * 1.25, -0.2, 0, 0.56);
            }
            k.push().move(Mth.lerp(e, -1.25, 1.25) * way, -0.25 + 1.5 * Math.sin(Math.PI * e), 0).turn(0, 0, -90 * e * way);
            k.box(GRASS_SIDE, -0.5, -0.5, -0.5, 0.5, 0.46, 0.5).box(GRASS, -0.5, 0.46, -0.5, 0.5, 0.5, 0.5).pop();
        });
    }

    /** The second: a crystal in its copper claw, filling up and spending itself. */
    private static void strength(PoseStack ps, MultiBufferSource buffers, float u) {
        float full = beat(u, 0, 0, 0.55f, 1, 0.66f, 1, 0.95f, 0);
        kit(ps, buffers, k -> {
            k.fine(8);
            k.box(COPPER, -1, -1.5, -1, 1, -1.1, 1).box(GREEN, -0.8, -1.1, -0.8, 0.8, -0.95, 0.8).box(COPPER, -1, 1.1, -1, 1, 1.5, 1).box(IRON, -0.4, 1.5, -0.4, 0.4, 1.75, 0.4);
            for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) k.box(COPPER, x * 0.86 - 0.12, -1.1, z * 0.86 - 0.12, x * 0.86 + 0.12, 1.1, z * 0.86 + 0.12);
            for (int i = 0; i < 5; i++) {
                double c = Mth.clamp(full * 5 - i, 0, 1);
                k.box(STONE, -0.3, -0.93 + i * 0.41, -0.3, 0.3, -0.6 + i * 0.41, 0.3);
                if (c > 0.02) k.box(i % 2 == 0 ? TELURITE : HEART, -0.62 * c, -0.95 + i * 0.41, -0.62 * c, 0.62 * c, -0.58 + i * 0.41, 0.62 * c);
            }
            for (int i = 0; i < 5; i++) { // what comes in, and then what goes out
                double c = (u * 4 + i * 0.2) % 1, g = i * 2.513 + 0.4, far = u < 0.6f ? 2.1 - 1.4 * c : 0.7 + 1.4 * c;
                k.cube(HEART, Math.cos(g) * far, 0.7 * Math.sin(i * 1.9), Math.sin(g) * far, 0.11 * Math.sin(Math.PI * c));
            }
        });
    }

    /** The third: a chest that a red draft tries to take, and does not. */
    private static void owner(PoseStack ps, MultiBufferSource buffers, float u) {
        float near = beat(u, 0, 0, 0.12f, 0, 0.3f, 1, 0.36f, 1, 0.5f, 0, 1, 0), no = u > 0.32f && u < 0.62f ? (float) Math.exp(-(u - 0.32f) * 14) * sin((u - 0.32f) * 11) : 0;
        kit(ps, buffers, k -> {
            k.fine(8);
            k.push().move(0.1 * no, 0, 0).turn(0, 9 * no, 0);
            k.box(PLANK, -0.9, -0.9, -0.9, 0.9, 0.15, 0.9).box(WOOD, -0.94, -0.94, -0.94, 0.94, -0.76, 0.94).box(WOOD, -0.94, 0.02, -0.94, 0.94, 0.2, 0.94).box(PLANK, -0.9, 0.22, -0.9, 0.9, 0.62, 0.9).box(WOOD, -0.94, 0.6, -0.94, 0.94, 0.76, 0.94);
            for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) k.box(WOOD, x * 0.86 - 0.1, -0.9, z * 0.86 - 0.1, x * 0.86 + 0.1, 0.7, z * 0.86 + 0.1);
            double shine = Math.max(0, 1 - Math.abs(u - 0.36) * 8);
            k.box(IRON, -0.2, -0.16, 0.88, 0.2, 0.36, 1.08).box(HEART, -0.09 - 0.05 * shine, 0 - 0.05 * shine, 1.06, 0.09 + 0.05 * shine, 0.18 + 0.05 * shine, 1.12 + 0.04 * shine).pop();
            if (near > 0.02f) k.push().move(0, -0.09, 0).scale(1).wire(OUT_, 0, 0, 0, 1.7 - 0.5 * near).pop();
            else if (u > 0.5f && u < 0.7f) for (int i = 0; i < 8; i++) {
                double c = (u - 0.5) * 5, far = 1.55 + 0.6 * c;
                k.tint(OUT_).lit(WHITE, 0.9, corner(i, 0) * far - 0.1 * (1 - c), corner(i, 1) * far - 0.1 * (1 - c), corner(i, 2) * far - 0.1 * (1 - c), corner(i, 0) * far + 0.1 * (1 - c), corner(i, 1) * far + 0.1 * (1 - c), corner(i, 2) * far + 0.1 * (1 - c)).tint(0xFFFFFF);
            }
        });
    }

    private static int corner(int i, int axis) {
        return (i >> axis & 1) * 2 - 1;
    }

    /** The fourth: a tree that is taken and comes back. */
    private static void again(PoseStack ps, MultiBufferSource buffers, float u) {
        float grown = beat(u, 0, 0.12f, 0.45f, 1, 0.76f, 1, 0.84f, 0, 0.9f, 0, 1, 0.12f);
        kit(ps, buffers, k -> {
            k.fine(6);
            island(k, 3, 3, null);
            double h = 2.4 * grown, r = 1.25 * grown;
            if (grown > 0.02f) {
                k.push().turn(0, 0, 2 * sin(u * 2));
                k.box(WOOD, -0.26 * (0.4 + 0.6 * grown), 0, -0.26 * (0.4 + 0.6 * grown), 0.26 * (0.4 + 0.6 * grown), h, 0.26 * (0.4 + 0.6 * grown));
                k.box(LEAF, -r, h - 0.5 * grown, -r, r, h + 0.6 * grown, r).box(LEAF, -r * 0.66, h + 0.6 * grown, -r * 0.66, r * 0.66, h + 1.35 * grown, r * 0.66);
                k.pop();
            }
            if (u > 0.76f) for (int i = 0; i < 10; i++) { // what it was goes up in light
                double c = (u - 0.76) / 0.24, g = i * 0.63 * 2;
                k.cube(i % 3 == 0 ? HEART : i % 3 == 1 ? LEAF : WOOD, Math.cos(g) * (0.6 + 0.9 * c), 0.6 + i % 4 * 0.6 + 1.2 * c, Math.sin(g) * (0.6 + 0.9 * c), 0.2 * (1 - c));
            }
        });
    }

    /** Three pages go into the book, one after the other. */
    private static void pages(PoseStack ps, MultiBufferSource buffers, float u) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-14));
        ps.pushPose();
        ps.translate(0, -0.22, 0);
        var flips = new float[3];
        for (int i = 0; i < 3; i++) flips[i] = Mth.clamp((u - 0.24f - i / 3f) / 0.13f, 0, 1);
        book(ps, buffers, 0, 1, 0.4f + 0.3f * Math.max(0, sin(u * 3 - 0.05)), flips);
        ps.popPose();
        var all = new Page[]{Page.PLAIN, Page.SPROUT, Page.MOUNTAIN};
        for (int i = 0; i < 3; i++) {
            float c = (u - i / 3f + 1.0001f) % 1 * 3; // each has a third of the round
            if (c >= 1) continue;
            float in = ease((c - 0.45f) / 0.35f), come = ease(c / 0.3f), size = 0.52f * come * (1 - in * 0.85f);
            if (c > 0.8f) continue;
            ps.pushPose();
            ps.translate(0, Mth.lerp(in, 0.5f + 0.2f * (1 - come), -0.1f), 0.1 * (1 - in));
            ps.mulPose(Axis.YP.rotationDegrees(14 + 180 * (1 - come) + 40 * in));
            ps.scale(size, size, size);
            item(ps, buffers, new ItemStack(ModRegistry.PAGES.get(all[i]).get()));
            ps.popPose();
        }
        kit(ps, buffers, k -> motes(k.fine(160), u, 6, 0.32, -0.1, 0.7, 0.022));
        ps.popPose();
    }

    /** The stone at work: its rings, its heart, and a model of the work that gets done above it. */
    private static Shot monolith() {
        var state = ModRegistry.MONOLITH.get().defaultBlockState();
        var stone = new MonolithBlockEntity(MC.player.blockPosition(), state);
        stone.setLevel(MC.level);
        stone.working = stone.heart = true;
        stone.charge = 1;
        var drawer = MC.getBlockEntityRenderDispatcher().getRenderer(stone);
        return (ps, buffers, u, t) -> {
            ps.pushPose();
            ps.translate(0, -2.1, 0);
            for (int i = 0; i < 3; i++) {
                ps.pushPose();
                ps.translate(-0.5, i, -0.5);
                block(ps, buffers, state.setValue(MonolithBlock.PART, i));
                ps.popPose();
            }
            ps.pushPose();
            ps.translate(-0.5, 0, -0.5);
            drawer.render(stone, 1, ps, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            ps.popPose();
            ps.translate(0, 3.6, 0);
            ps.mulPose(Axis.YP.rotationDegrees(u * 360));
            kit(ps, buffers, k -> {
                k.scale(0.2).fine(4);
                float done = beat(u, 0.04f, 0, 0.72f, 1, 0.9f, 1, 1, 0) * 36;
                int i = 0;
                for (int y = 0; y < 3; y++) // a tower with steps, floor by floor
                    for (int x = -2 + y; x <= 2 - y; x++)
                        for (int z = -2 + y; z <= 2 - y; z++) {
                            float c = Mth.clamp(done - i++, 0, 1);
                            if (c > 0.02f) k.cube(y == 2 ? HEART : y == 1 ? TELURITE : (x + z) % 2 == 0 ? TELURITE : HEART, x, y, z, 0.5 * c);
                            else if (Math.abs(x) == 2 - y || Math.abs(z) == 2 - y) k.wire(IN, x, y, z, 0.4);
                        }
            });
            ps.popPose();
        };
    }

    /** Somebody who works with the book, seen by whoever is around. */
    private static Shot worker(Page p) {
        var mine = get(TOOLS, "MINE");
        return (ps, buffers, u, t) -> {
            hold(mine, p);
            boolean busy = u > 0.18f && u < 0.78f;
            set(mine, "busy", busy);
            set(mine, "pulled", busy ? (int) (16 * ease((u - 0.2f) / 0.4f)) : 0);
            call(mine, "frame", step, 60 * sin(u + 0.25), 0f);
            var who = MC.player;
            who.hurtTime = who.deathTime = 0; // the fall into the new world shows as red
            float body = 24 + 16 * sin(u);
            who.yBodyRot = who.yBodyRotO = body;
            who.yHeadRot = who.yHeadRotO = body - 10 + 6 * sin(u + 0.3);
            who.setYRot(who.yHeadRot);
            who.yRotO = who.yHeadRot;
            who.setXRot(8 + 5 * sin(u * 2));
            who.xRotO = who.getXRot();
            ps.pushPose();
            view(ps, 10, 0);
            ps.translate(0, -0.95, 0);
            var all = MC.getEntityRenderDispatcher();
            all.setRenderShadow(false);
            var halo = call(of("Kit$Shine"), "of", get(of("Light"), "SHEET")); // light in the air comes out as dirt where there is no air
            var nowhere = (com.mojang.blaze3d.vertex.VertexConsumer) get(of("Late"), "NOWHERE");
            all.render(who, 0, 0, 0, 0, 1, ps, type -> type == halo ? nowhere : buffers.getBuffer(type), LightTexture.FULL_BRIGHT);
            all.setRenderShadow(true);
            ps.popPose();
        };
    }

    static void run() {
        int small = 480;
        double round = 3.9;
        film("grimoire", 640, 4.8, 6, 1.15f, (ps, b, u, t) -> opens(ps, b, 0, u));
        film("apprentice", small, 4.8, 6, 1.15f, (ps, b, u, t) -> opens(ps, b, 3, u));
        film("tools", 900, 4.8, 6, 0.95f, (ps, b, u, t) -> orbit(ps, b, u));
        film("pages", small, 5.4, 6, 1.1f, (ps, b, u, t) -> pages(ps, b, u));
        film("teach", small, 4.2, 7, 1.15f, (ps, b, u, t) -> {
            ps.translate(0, -0.12, 0);
            ps.mulPose(Axis.XP.rotationDegrees(-24));
            ps.mulPose(Axis.YP.rotationDegrees(-16 + 12 * sin(u)));
            book(ps, b, 3, 1, 0.5f);
            call(of("Diorama"), "draw", ps, b, LightTexture.FULL_BRIGHT, Page.MOUNTAIN, START + (Math.floor(((double) get(CLOCK, "seconds") - START + 0.001) / 4.2)) * 4.2, 1f);
        });
        for (var p : Page.values()) {
            var id = p.name().toLowerCase(Locale.ROOT);
            film(id, small, round, 6, 1, tool(p));
            film("does-" + id, small, 4.2, 7, 2.5f, (ps, b, u, t) -> {
                ps.translate(0, -0.1, 0);
                view(ps, 34, -28);
                call(of("Diorama"), "draw", ps, b, LightTexture.FULL_BRIGHT, p, START + (Math.floor(((double) get(CLOCK, "seconds") - START + 0.001) / 4.2)) * 4.2, 1f);
            });
        }
        film("works", 640, 6.3, 7, 0.16f, (ps, b, u, t) -> {
            view(ps, 32, -32);
            works(ps, b, u);
        });
        film("drafts", small, 4.2, 7, 0.17f, (ps, b, u, t) -> {
            view(ps, 28, -30);
            drafts(ps, b, u);
        });
        film("undo", small, 4.2, 7, 0.21f, (ps, b, u, t) -> {
            ps.translate(0, -0.6, 0);
            view(ps, 30, -32);
            undo(ps, b, u);
        });
        film("help", small, 3.6, 6, 0.14f, (ps, b, u, t) -> {
            view(ps, 8, 32 * sin(u));
            help(ps, b, u);
        });
        film("languages", small, 4.8, 6, 0.125f, (ps, b, u, t) -> {
            view(ps, 14, 0);
            globe(ps, b, u);
        });
        film("farm", small, 4.8, 6, 0.62f, (ps, b, u, t) -> {
            ps.translate(0, -0.1, 0);
            view(ps, 26, -45);
            farm(ps, b, u);
        });
        film("shard", small, 3.6, 6, 1.1f, (ps, b, u, t) -> {
            ps.translate(0, 0.05 * sin(u * 2), 0);
            view(ps, 10, u * 360);
            item(ps, b, new ItemStack(ModRegistry.SHARD.get()));
            kit(ps, b, k -> motes(k.fine(160), u, 6, 0.55, -0.5, 0.6, 0.035));
        });
        film("hourglass", small, 3.6, 6, 1.1f, (ps, b, u, t) -> {
            ps.translate(0, 0.05 * sin(u * 2), 0);
            view(ps, 10, u * 360);
            item(ps, b, new ItemStack(ModRegistry.HOURGLASS.get()));
            kit(ps, b, k -> motes(k.fine(160), u, 6, 0.6, -0.5, 0.6, 0.035));
        });
        film("plume", small, 3.6, 6, 1.1f, (ps, b, u, t) -> { // it sways as a feather does, and turns once
            ps.translate(0, 0.06 * sin(u * 2), 0);
            view(ps, 10, u * 360);
            ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(14 * (float) sin(u * 2 + 0.2)));
            item(ps, b, new ItemStack(ModRegistry.PLUME.get()));
            kit(ps, b, k -> motes(k.fine(160), u, 6, 0.6, -0.5, 0.6, 0.035));
        });
        film("spyglass", small, 3.6, 6, 1.1f, (ps, b, u, t) -> {
            ps.translate(0, 0.05 * sin(u * 2), 0);
            view(ps, 10, u * 360);
            item(ps, b, new ItemStack(ModRegistry.SPYGLASS.get()));
            kit(ps, b, k -> motes(k.fine(160), u, 6, 0.6, -0.5, 0.6, 0.035));
        });
        film("matter", small, 4.2, 7, 0.4f, (ps, b, u, t) -> {
            view(ps, 24, -24);
            matter(ps, b, u);
        });
        film("strength", small, 4.2, 7, 0.4f, (ps, b, u, t) -> {
            view(ps, 20, -30 + u * 90);
            strength(ps, b, u);
        });
        film("owner", small, 4.2, 7, 0.4f, (ps, b, u, t) -> {
            view(ps, 24, -32);
            owner(ps, b, u);
        });
        film("again", small, 4.8, 6, 0.26f, (ps, b, u, t) -> {
            ps.translate(0, -0.9, 0);
            view(ps, 24, -45 + u * 90);
            again(ps, b, u);
        });
        film("monolith", 640, 6.3, 7, 0.33f, (ps, b, u, t) -> {
            ps.translate(0, -0.35, 0);
            view(ps, 20, -30);
            monolithShot(ps, b, u, t);
        });
        film("seen", 640, round, 6, 0.85f, worker(Page.WIND));
        game(() -> {
            call(get(TOOLS, "MINE"), "clear");
            set(CLOCK, "plan", new BlockMap());
        });
        check("something was filmed", filmed > 0, ONLY);
    }

    private static Shot stone;

    private static void monolithShot(PoseStack ps, MultiBufferSource.BufferSource buffers, float u, float t) {
        if (stone == null) stone = monolith();
        stone.draw(ps, buffers, u, t);
    }
}
