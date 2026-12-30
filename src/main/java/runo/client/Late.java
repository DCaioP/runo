package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Light under shaders. Iris and Oculus draw hands and entities into a picture that knows no transparency, where a glow comes out as a solid
 * disc. So with a shader pack in use every glow is kept, and drawn once the solid world is finished, where the hand still was.
 */
final class Late {
    /** Everything of one kind, with the view it was made for. */
    private static final class Pile {
        final Map<ResourceLocation, Kept> kept = new LinkedHashMap<>();
        final Matrix4f projection = new Matrix4f(), view = new Matrix4f();
        boolean any;

        Kept of(ResourceLocation texture) {
            projection.set(RenderSystem.getProjectionMatrix());
            view.set(RenderSystem.getModelViewMatrix());
            any = true;
            return kept.computeIfAbsent(texture, t -> new Kept());
        }

        void draw() {
            if (!any) return;
            any = false;
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            var stack = RenderSystem.getModelViewStack();
            stack.pushPose();
            stack.setIdentity();
            stack.mulPoseMatrix(view);
            RenderSystem.applyModelViewMatrix();
            kept.forEach((texture, k) -> k.draw(texture));
            stack.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static final int PER = 9;

    /** Remembers position, texture and colour, and forgets the rest. */
    private static class Kept implements VertexConsumer {
        private float[] v = new float[PER * 256];
        private int n;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            if (n + PER > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            v[n] = (float) x;
            v[n + 1] = (float) y;
            v[n + 2] = (float) z;
            return this;
        }

        /** Light that is added has its strength in its colour; laid over, it has it in the alpha. */
        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            float most = Math.max(1, Math.max(r, Math.max(g, b)));
            v[n + 5] = r / most;
            v[n + 6] = g / most;
            v[n + 7] = b / most;
            v[n + 8] = most / 255 * a / 255;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float w) {
            v[n + 3] = u;
            v[n + 4] = w;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
            n += PER;
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}

        void draw(ResourceLocation texture) {
            if (n == 0) return;
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);
            upload(v, n, 1);
            n = 0;
        }
    }

    /** One for everybody: a builder never gives its memory back, so a new one for each picture would eat the computer's. */
    private static final BufferBuilder BUILDER = new BufferBuilder(16 * 1024);
    private static final Pile WORLD = new Pile(), HAND = new Pile();
    /** The world is being drawn, and what is kept now will be shown at the end of it. */
    private static boolean open;

    private Late() {}

    /** Draws quads of {@code x y z u v r g b a} with whatever shader and texture are set. */
    static void upload(float[] v, int n, float alpha) {
        upload(v, n, alpha, 0);
    }

    /** @param least nothing is made fainter than this: shader packs throw away what is under a tenth, and a pale colour would vanish at once */
    static void upload(float[] v, int n, float alpha, float least) {
        begin(BUILDER);
        for (int i = 0; i < n; i += PER) BUILDER.vertex(v[i], v[i + 1], v[i + 2]).uv(v[i + 3], v[i + 4]).color(v[i + 5], v[i + 6], v[i + 7], Math.max(v[i + 8] * alpha, Math.min(v[i + 8], least))).endVertex();
        BufferUploader.drawWithShader(BUILDER.end());
    }

    /** Also when something went wrong half way through the last time. */
    static void begin(BufferBuilder b) {
        begin(b, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static void begin(BufferBuilder b, VertexFormat.Mode mode, VertexFormat format) {
        if (b.building()) {
            var left = b.endOrDiscardIfEmpty();
            if (left != null) left.release();
        }
        b.begin(mode, format);
    }

    /** Where light with this texture goes. */
    static VertexConsumer light(MultiBufferSource buffers, ResourceLocation texture) {
        if (!shaders()) return buffers.getBuffer(Kit.Shine.of(texture));
        if (Shaders.shadow()) return NOWHERE;
        return (Shaders.hand() ? HAND : WORLD).of(texture);
    }

    /** A shader pack is drawing the world right now. */
    static boolean shaders() {
        return open && Shaders.on();
    }

    static void open() {
        open = true;
    }

    static void close() {
        open = false;
        if (!WORLD.any && !HAND.any) return;
        RenderSystem.backupProjectionMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        WORLD.draw();
        HAND.draw();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Light casts no shadow. */
    private static final VertexConsumer NOWHERE = new Kept() {
        @Override
        public void endVertex() {}
    };

    /** The hands are gone over twice, for the solid and for the see-through things. Once is enough. */
    static boolean solid() {
        return !Shaders.hand() || Shaders.ask(Shaders.SOLID, Shaders.HANDS, true);
    }

    /** What Iris or Oculus is doing, if one of them is here at all. */
    private static final class Shaders {
        @Nullable private static Object HANDS, API;
        @Nullable private static MethodHandle ACTIVE, SOLID, IN_USE, SHADOW;

        static {
            var look = MethodHandles.publicLookup();
            var yes = MethodType.methodType(boolean.class);
            for (var name : new String[]{"net.irisshaders.iris.pathways.HandRenderer", "net.coderbot.iris.pipeline.HandRenderer"})
                try {
                    var c = Class.forName(name);
                    ACTIVE = look.findVirtual(c, "isActive", yes);
                    SOLID = look.findVirtual(c, "isRenderingSolid", yes);
                    HANDS = c.getField("INSTANCE").get(null);
                    break;
                } catch (ReflectiveOperationException | LinkageError x) {
                    HANDS = null; // not that one
                }
            try {
                var c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                IN_USE = look.findVirtual(c, "isShaderPackInUse", yes);
                SHADOW = look.findVirtual(c, "isRenderingShadowPass", yes);
                API = c.getMethod("getInstance").invoke(null);
            } catch (ReflectiveOperationException | LinkageError x) {
                API = null;
            }
        }

        static boolean on() {
            return ask(IN_USE, API, false);
        }

        static boolean shadow() {
            return ask(SHADOW, API, false);
        }

        static boolean hand() {
            return ask(ACTIVE, HANDS, false);
        }

        static boolean ask(@Nullable MethodHandle what, @Nullable Object whom, boolean otherwise) {
            if (whom == null || what == null) return otherwise;
            try {
                return (boolean) what.invoke(whom);
            } catch (Throwable x) {
                return otherwise;
            }
        }
    }
}
