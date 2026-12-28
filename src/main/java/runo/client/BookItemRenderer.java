package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.NotNull;
import runo.Runo;
import runo.book.BookItem;
import runo.book.PrimerItem;

/** A flat picture in the menus, a real book in the hand, open when it is being read. */
public final class BookItemRenderer extends BlockEntityWithoutLevelRenderer {
    static final String[] FLAT = {"item/grimoire_flat", "item/grimoire_diamond_flat", "item/grimoire_netherite_flat", "item/apprentice_grimoire_flat"};

    public static final IClientItemExtensions EXTENSION = new IClientItemExtensions() {
        private BookItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new BookItemRenderer();
            return renderer;
        }
    };

    /** Which of the books it is, or -1. */
    static int cover(ItemStack s) {
        return s.getItem() instanceof BookItem b ? b.cover : s.getItem() instanceof PrimerItem ? BookModel.PRIMER : -1;
    }

    private BookItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(@NotNull ItemStack s, @NotNull ItemDisplayContext where, @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light, int overlay) {
        int cover = Math.max(0, cover(s));
        var mc = Minecraft.getInstance();
        if (where == ItemDisplayContext.GUI) {
            var model = mc.getModelManager().getModel(Runo.id(FLAT[cover]));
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
            ps.mulPose(Axis.XP.rotationDegrees(open * (worn ? 146 - Seen.raised : 128)));
            ps.translate(open * (where == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? 0.12 : -0.12), -0.2 + open * 0.42, open * -0.22);
            ps.scale(1.25f, 1.25f, 1.25f);
        }
        float lies = BookModel.breathe(open, cover);
        flips = BookModel.pages(flips, open, cover);
        BookModel.draw(ps, buffers.getBuffer(BookModel.type(cover)), light, lies, flips);
        if (worn) {
            BookModel.shine(ps, buffers, cover, lies, flips, 0.3f + 0.12f * Light.pulse(2.2, 0));
            if (held != null && held.page != null) Diorama.draw(ps, buffers, light, held.page, held.shownAt, held.standing(mc.getFrameTime()));
        }
        ps.popPose();
    }
}
