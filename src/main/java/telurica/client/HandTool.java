package telurica.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderHandEvent;
import org.jetbrains.annotations.Nullable;
import telurica.book.BookItem;
import telurica.book.Page;
import telurica.registry.ModRegistry;

/** The tool of light a rune puts in the hand. It is drawn with the game's own arm, so other hand animations still work. */
final class HandTool {
    /** Marks the stack that is drawn as a tool of light instead of a page. Never leaves this class. */
    static final String LIGHT = "TeluricaLight";
    @Nullable private static Page showing;
    private static ItemStack stack = ItemStack.EMPTY;
    private static float form, formBefore;
    private static boolean drawing;

    private HandTool() {}

    /** Mining still belongs to the real tool, so it comes back while a block is being broken. */
    @Nullable
    private static Page wanted() {
        var mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.gameMode.isDestroying()) return null;
        return ClientBook.page();
    }

    static void tick() {
        formBefore = form;
        var want = wanted();
        if (want == showing) form = Math.min(1, form + 0.16f);
        else {
            form = Math.max(0, form - 0.34f);
            if (form > 0) return;
            showing = want;
            stack = want == null ? ItemStack.EMPTY : new ItemStack(ModRegistry.PAGES.get(want).get());
            if (want != null) stack.getOrCreateTag().putBoolean(LIGHT, true);
        }
    }

    static void render(RenderHandEvent e) {
        var mc = Minecraft.getInstance();
        if (drawing || mc.player == null || mc.player.isScoping()) return;
        if (e.getHand() == InteractionHand.OFF_HAND && e.getItemStack().getItem() instanceof BookItem b && ClientBook.book != null && ClientBook.book.inHand()) {
            e.setCanceled(true);
            BookItemRenderer.drawReading(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), b.cover, e.getEquipProgress(), e.getSwingProgress());
            return;
        }
        if (showing == null || e.getHand() != InteractionHand.MAIN_HAND) {
            // The book left the hand to float; it is not in two places.
            if (e.getItemStack().getItem() instanceof BookItem && ClientBook.book != null && ClientBook.book.floating()) e.setCanceled(true);
            return;
        }
        e.setCanceled(true);
        float k = Mth.lerp(e.getPartialTick(), formBefore, form), in = 1 - (1 - k) * (1 - k) * (1 - k);
        if (in <= 0.01f) return;
        var ps = e.getPoseStack();
        ps.pushPose();
        // It gathers out of the air, turning, instead of being raised from below.
        ps.translate(0.56 * (1 - in), -0.5 * (1 - in), -0.72 * (1 - in));
        ps.scale(in, in, in);
        ps.mulPose(Axis.ZP.rotationDegrees((1 - in) * 70));
        ps.translate(0, Math.sin(Light.time() * 2.1) * 0.008, 0);
        drawing = true;
        try {
            // Once for its body, thin as glass, and once more for its glow.
            var arm = mc.getEntityRenderDispatcher().getItemInHandRenderer();
            arm.renderArmWithItem(mc.player, e.getPartialTick(), e.getInterpolatedPitch(), e.getHand(), e.getSwingProgress(), stack, 0, ps, e.getMultiBufferSource(), LightTexture.FULL_BRIGHT);
            var glow = new Glow(e.getMultiBufferSource().getBuffer(Shine.TYPE), (0.42f + 0.14f * Light.pulse(2.6, 0)) * in);
            arm.renderArmWithItem(mc.player, e.getPartialTick(), e.getInterpolatedPitch(), e.getHand(), e.getSwingProgress(), stack, 0, ps, type -> glow, LightTexture.FULL_BRIGHT);
        } finally {
            drawing = false;
        }
        ps.popPose();
    }

    /**
     * The game's own "eyes" light, except that it minds the alpha: Sodium and Embeddium give a colour to the invisible pixels of every
     * texture, and plain addition would light the whole square around the tool.
     */
    private static final class Shine extends RenderType {
        static final RenderType TYPE = create("telurica_shine", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                .setShaderState(RENDERTYPE_EYES_SHADER).setTextureState(new TextureStateShard(InventoryMenu.BLOCK_ATLAS, false, false))
                .setTransparencyState(LIGHTNING_TRANSPARENCY).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Shine(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbles, boolean sorts, Runnable on, Runnable off) {
            super(name, format, mode, size, crumbles, sorts, on, off);
        }
    }

    /** Dims what goes through it, for light that is added to what is behind. */
    private record Glow(VertexConsumer to, float k) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            to.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            to.color((int) (r * k), (int) (g * k), (int) (b * k), a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            to.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            to.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            to.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            to.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            to.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            to.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            to.unsetDefaultColor();
        }
    }

    static void clear() {
        showing = null;
        stack = ItemStack.EMPTY;
        form = formBefore = 0;
    }
}
