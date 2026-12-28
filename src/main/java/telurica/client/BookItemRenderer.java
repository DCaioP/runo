package telurica.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.NotNull;
import telurica.Telurica;
import telurica.book.BookItem;

/** A flat picture in the menus, a real book in the hand, open when it is being read. */
public final class BookItemRenderer extends BlockEntityWithoutLevelRenderer {
    static final String[] FLAT = {"item/grimoire_flat", "item/grimoire_diamond_flat", "item/grimoire_netherite_flat"};

    public static final IClientItemExtensions EXTENSION = new IClientItemExtensions() {
        private BookItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new BookItemRenderer();
            return renderer;
        }
    };

    private BookItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(@NotNull ItemStack s, @NotNull ItemDisplayContext where, @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light, int overlay) {
        int cover = s.getItem() instanceof BookItem b ? b.cover : 0;
        var mc = Minecraft.getInstance();
        if (where == ItemDisplayContext.GUI) {
            var model = mc.getModelManager().getModel(Telurica.id(FLAT[cover]));
            var vc = buffers.getBuffer(net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderType(s, true));
            mc.getItemRenderer().renderModelLists(model, s, light, OverlayTexture.NO_OVERLAY, ps, vc);
            return;
        }
        boolean worn = where == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || where == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        var held = worn ? Floating.heldBy(s) : null;
        if (held != null && held.h.floating()) return; // it is in the air, not in the hand
        float open = 0;
        float[] flips = new float[5];
        if (held != null) {
            float partial = mc.getFrameTime();
            open = Mth.lerp(partial, held.openBefore, held.open);
            for (int i = 0; i < 5; i++) flips[i] = Mth.lerp(partial, held.flipBefore[i], held.flip[i]);
        }
        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        if (where == ItemDisplayContext.GROUND || where == ItemDisplayContext.FIXED) {
            ps.mulPose(Axis.XP.rotationDegrees(90));
            ps.mulPose(Axis.YP.rotationDegrees(-90));
            ps.mulPose(Axis.XP.rotationDegrees(90));
            ps.translate(0, -0.2, 0);
            ps.scale(1.6f, 1.6f, 1.6f);
        } else {
            // In a hand, up is where the thumb points: open, it lies back so that the pages face whoever reads.
            ps.mulPose(Axis.XP.rotationDegrees(open * 128));
            ps.translate(open * (where == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? 0.12 : -0.12), -0.2 + open * 0.42, open * -0.22);
            ps.scale(1.25f, 1.25f, 1.25f);
        }
        BookModel.draw(ps, buffers.getBuffer(BookModel.type(cover)), light, open, flips);
        ps.popPose();
    }

    /** In the other hand it is read: held low, leaning back towards the eyes, turning its own pages. */
    static void drawReading(PoseStack ps, MultiBufferSource buffers, int light, int cover, float equip, float swing) {
        var mine = Floating.HOLDERS.get(Minecraft.getInstance().player.getId());
        float partial = Minecraft.getInstance().getFrameTime(), open = mine == null ? 0 : Mth.lerp(partial, mine.openBefore, mine.open);
        ps.pushPose();
        ps.translate(Mth.lerp(open, -0.62, -0.58), Mth.lerp(open, -0.52, -0.4) - equip * 0.6 + Math.sin(Light.time() * 1.5) * 0.006, -0.95 - Mth.sin(swing * Mth.PI) * 0.15);
        ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(open, -58, 14)));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(open, 8, 50)));
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(open, 0, 5)));
        ps.scale(0.78f, 0.78f, 0.78f);
        float[] flips = new float[5];
        if (mine != null) for (int i = 0; i < 5; i++) flips[i] = Mth.lerp(partial, mine.flipBefore[i], mine.flip[i]);
        BookModel.draw(ps, buffers.getBuffer(BookModel.type(cover)), light, open, flips);
        if (mine != null && mine.page != null && open > 0.05f) {
            float rise = Mth.lerp(partial, mine.riseBefore, mine.rise);
            BookModel.rune(ps, buffers.getBuffer(RenderType.entityTranslucentEmissive(Light.SHEET)), Light.GLYPH + mine.page.ordinal(), Light.fade(Light.GOLD, open * rise), 0.12f, 0.03f + 0.09f * rise, 0);
        }
        ps.popPose();
    }
}
