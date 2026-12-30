package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * How the body of somebody behaves whom a plume holds up. They gather themselves on a step of light and spring from it, lean to where they fly, hang in
 * the air as in water, and give at the knees when they are back. All of it goes over the whole body, from outside, so that it holds with whatever else
 * moves the arms and the legs.
 */
final class Poise {
    /** The middle of the body, which it turns about. */
    private static final double WAIST = 0.9;
    private static final float LEAN = 15;

    private Poise() {}

    /** What is done to the body, from its feet. The wings are on its back and go through the same. */
    static void bend(Plumes.Flyer f, int id, PoseStack ps, float partial) {
        float leap = f.leap(), land = f.land(), out = f.open(partial);
        float tall = Motion.beat(leap, 0, 1, 0.09f, 0.78f, 0.25f, 1.17f, 0.44f, 0.95f, 0.64f, 1) * Motion.beat(land, 0, 1, 0.08f, 0.84f, 0.24f, 1.05f, 0.4f, 1);
        float wide = 1 / Mth.sqrt(tall), twist = Motion.beat(leap, 0, 0, 0.09f, -18, 0.32f, 22, 0.56f, -6, 0.78f, 0);
        var go = f.drift(partial);
        double fast = Math.sqrt(go.x * go.x + go.z * go.z);
        float lean = LEAN * (float) (1 - Math.exp(-fast * 2.4)) * out;
        ps.translate(0, Math.sin(Light.time() * 1.9 + id) * 0.05 * out * f.still(partial), 0);
        ps.translate(0, WAIST, 0);
        if (lean > 0.05f) ps.mulPose(new Quaternionf().rotateAxis(lean * Mth.DEG_TO_RAD, (float) (go.z / fast), 0, (float) (-go.x / fast)));
        ps.mulPose(Axis.YP.rotationDegrees(twist));
        ps.translate(0, -WAIST, 0);
        ps.scale(wide, tall, wide);
    }

    /** The free arm and the legs, for whoever has nothing else that moves them in the air: knees up in the leap, then loose, one behind the other. */
    static void limbs(HumanoidModel<?> model, Player p, HumanoidArm side) {
        var f = Plumes.of(p);
        boolean right = side == HumanoidArm.RIGHT;
        var arm = right ? model.rightArm : model.leftArm;
        if (!p.getItemInHand(side == p.getMainArm() ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND).isEmpty()) arm.xRot = arm.xRot * 0.5f - Mth.PI / 10;
        if (f == null) return;
        float partial = net.minecraft.client.Minecraft.getInstance().getFrameTime(), out = f.open(partial);
        if (out <= 0) return;
        double t = Light.time() + p.getId();
        float fast = 1 - f.still(partial), tuck = Motion.beat(f.leap(), 0, 0, 0.09f, 1, 0.3f, -0.35f, 0.6f, 0), spread = Motion.beat(f.leap(), 0, 0, 0.1f, 0.2f, 0.3f, 1, 0.8f, 0);
        arm.xRot = Mth.lerp(out, arm.xRot, 0.1f + 0.45f * fast);
        arm.zRot = Mth.lerp(out, arm.zRot, (right ? 1 : -1) * (0.3f + 0.07f * (float) Math.sin(t * 1.9) + 0.9f * spread));
        model.rightLeg.xRot = Mth.lerp(out, model.rightLeg.xRot, 0.08f + 0.07f * (float) Math.sin(t * 1.5) + 0.3f * fast - 0.7f * tuck);
        model.leftLeg.xRot = Mth.lerp(out, model.leftLeg.xRot, 0.36f + 0.07f * (float) Math.sin(t * 1.5 + 1.4) + 0.2f * fast - 1.1f * tuck);
    }

    /** What the eyes feel of the leap, in degrees: down with the knees, and up. */
    static float nod(Plumes.Flyer f) {
        return Motion.beat(f.leap(), 0, 0, 0.09f, 1.8f, 0.27f, -2.3f, 0.62f, 0) * Math.min(1.5f, Motion.much());
    }

    /** A place on the body, from its feet, after all that. */
    static Vec3 at(org.joml.Matrix4f bent, Vec3 feet, Vec3 on) {
        var v = bent.transformPosition(new org.joml.Vector3f((float) on.x, (float) on.y, (float) on.z));
        return feet.add(v.x, v.y, v.z);
    }
}
