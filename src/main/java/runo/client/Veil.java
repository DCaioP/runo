package runo.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.material.FogType;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * Where drawings are put together before they are laid over the world: a picture of their own, with the depth of the solid world in it, taken before the
 * water was drawn. So the sea does not hide what is at its bottom, and a hole can be opened in the ground that is still there (see {@link #dig}) and be
 * looked into. Shader packs do not see any of it but the finished picture.
 */
final class Veil {
    /** Copies the depth of one picture to another, whatever kind each of them has. */
    @Nullable static ShaderInstance copy;
    /** Shader packs squeeze the hands into the first part of the depth; nothing of the world is ever so near. */
    private static final double HAND = 0.5626;

    /** A shader pack lights the picture as if a torch stood before it: so much of its colour is handed over that it comes out as it was meant. */
    private static final float[] TONE = {0.55f, 0.65f, 0.74f}, PLAIN = {1, 1, 1};
    /** And whoever dives sees it through the water of the pack, which swallows the red first. */
    private static final float[] DIVED = {1, 0.8f, 0.72f};

    @Nullable private static TextureTarget sheet;
    /** The world of this frame is in it; and something is being drawn on it. */
    private static boolean taken, open;

    private Veil() {}

    /** Once all that is solid was drawn, and nothing of the water yet. */
    static void take() {
        taken = false;
        if (copy == null) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (sheet == null) {
            sheet = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            sheet.enableStencil();
        } else if (sheet.width != main.width || sheet.height != main.height) sheet.resize(main.width, main.height, Minecraft.ON_OSX);
        sheet.bindWrite(false);
        // Red that nobody sees yet: what is laid over nothing takes a part of its colour from what was there.
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.clearColor(1, 0.42f, 0.34f, 0);
        RenderSystem.stencilMask(0xFF);
        RenderSystem.clearStencil(0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.setShaderTexture(0, main.getDepthTextureId());
        depth(0);
        after();
        main.bindWrite(false);
        taken = true;
    }

    /** The depth of the whole picture: of the one that is bound as a texture, or, from 1, the farthest. */
    private static void depth(float far) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.setShader(() -> copy);
        float[] v = {-1, -1, 0, 0, 0, far, 0, 0, 1, 1, -1, 0, 1, 0, far, 0, 0, 1, 1, 1, 0, 1, 1, far, 0, 0, 1, -1, 1, 0, 0, 1, far, 0, 0, 1};
        Late.upload(v, v.length, 1);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    /** From here on what is drawn goes to this picture. False when there is none. */
    static boolean begin() {
        if (!taken) take(); // the first frame of a drawing: the water is over it, and in the next one no more
        if (!taken) return false;
        sheet.bindWrite(false);
        return open = true;
    }

    static boolean on() {
        return open;
    }

    /** Whatever is drawn in there, where it is the nearest thing to be seen, stops being there: behind it is nothing, until something is drawn. */
    static void dig(Runnable what) {
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        RenderSystem.stencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
        RenderSystem.stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(false);
        what.run();
        RenderSystem.stencilFunc(GL11.GL_EQUAL, 1, 0xFF);
        RenderSystem.stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_ZERO);
        depth(1);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
    }

    /** Over what is there, on a picture that has to keep how much of it can be seen through. */
    static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** The picture is laid over the world, but not over the hands. */
    static void end(Matrix4f view, Matrix4f projection) {
        if (!open) return;
        open = taken = false;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        if (Minecraft.useShaderTransparency() && Minecraft.getInstance().levelRenderer.getParticlesTarget() != null) Minecraft.getInstance().levelRenderer.getParticlesTarget().bindWrite(false);
        // A leaf across all that is seen, as far as the shadows of a shader pack do not reach: it takes light from where it is.
        var out = new Matrix4f(projection).mul(view).invert();
        float[] v = new float[36];
        float[] tone = !Late.shaders() ? PLAIN : Minecraft.getInstance().gameRenderer.getMainCamera().getFluidInCamera() == FogType.WATER ? DIVED : TONE;
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? 1.01f : -1.01f, y = i > 1 ? 1.01f : -1.01f;
            var at = out.transformProject(new Vector3f(x, y, 0.9998f));
            float[] c = {at.x, at.y, at.z, x / 2 + 0.5f, y / 2 + 0.5f, tone[0], tone[1], tone[2], 1};
            System.arraycopy(c, 0, v, i * 9, 9);
        }
        var stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        stack.mulPoseMatrix(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, sheet.getColorTextureId());
        GL11.glDepthRange(HAND, HAND);
        Late.upload(v, v.length, 1);
        GL11.glDepthRange(0, 1);
        after();
        stack.popPose();
        RenderSystem.applyModelViewMatrix();
    }

    private static void after() {
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
