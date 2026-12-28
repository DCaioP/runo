package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** What people have in their hands, where the tool of a grimoire takes the place of the item it is drawn over. */
final class SeenLayer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Whether the items are drawn here too, or only the tool, because another mod has a layer of its own for them. */
    private final boolean items;

    private SeenLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> on, ItemInHandRenderer hands, boolean items) {
        super(on, hands);
        this.items = items;
    }

    static void on(PlayerRenderer r, ItemInHandRenderer hands) {
        for (int i = 0; i < r.layers.size(); i++)
            if (r.layers.get(i).getClass() == PlayerItemInHandLayer.class) {
                r.layers.set(i, new SeenLayer(r, hands, true));
                return;
            }
        r.addLayer(new SeenLayer(r, hands, false));
    }

    @Override
    public void render(@NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light, @NotNull AbstractClientPlayer p, float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (items) super.render(ps, buffers, light, p, swing, amount, partial, age, yaw, pitch);
        Seen.draw(getParentModel(), ps, buffers, light, p, partial);
    }

    @Override
    protected void renderArmWithItem(@NotNull LivingEntity who, @NotNull ItemStack s, @NotNull ItemDisplayContext where, @NotNull HumanoidArm side, @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int light) {
        if (side == who.getMainArm() && Seen.holds(who)) return;
        var model = getParentModel();
        Seen.raised = Mth.clamp((side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm).xRot * -Mth.RAD_TO_DEG, 0, 120);
        super.renderArmWithItem(who, s, where, side, ps, buffers, light);
        Seen.raised = Seen.USUAL;
    }
}
