package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import runo.book.BookItem;
import runo.book.Page;
import runo.client.Motion.Act;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;

/**
 * People with a grimoire, seen from outside: oneself with the camera pulled back, and everybody else. The page they are on is a tool in their
 * main hand, the arm holds it the way it is used, and everything they do with it shows.
 */
public final class Seen {
    /** A little larger than in one's own eyes, to be told apart from afar. */
    private static final float SIZE = 0.055f;
    /** Somebody who is not doing anything. */
    private static final Tools REST = new Tools();
    private static HumanoidModel.ArmPose holding, aloft;
    /** Degrees the arm with the book is raised from hanging, while it is drawn. */
    static final float USUAL = 18;
    static float raised = USUAL;
    /** How far between two ticks the body being drawn is. In the world it is the moment of the picture; the figure of the inventory is posed by hand and drawn as it is, at 1. */
    private static float moment = 1;

    private Seen() {}

    /** Before the first person is drawn: the game counts the poses once. */
    static void prepare() {
        holding = HumanoidModel.ArmPose.create("RUNO_HOLDING", false, (model, who, side) -> {
            if (!(who instanceof Player p)) return;
            boolean right = side == HumanoidArm.RIGHT;
            var arm = right ? model.rightArm : model.leftArm;
            var a = arm(p, right, arm.xRot, arm.yRot, arm.zRot);
            if (a != null) arm.setRotation(a[0], a[1], a[2]);
        });
        aloft = HumanoidModel.ArmPose.create("RUNO_ALOFT", false, (model, who, side) -> {
            if (who instanceof Player p) Poise.limbs(model, p, side);
        });
    }

    // ---- who holds what

    @Nullable
    private static Tools of(@Nullable LivingEntity who) {
        if (who == null) return null;
        if (who == Minecraft.getInstance().player) return Tools.MINE;
        var o = Floating.HOLDERS.get(who.getId());
        return o == null ? null : o.tool;
    }

    /** Whether there is a tool in the main hand, in the place of whatever is really there. */
    static boolean holds(@Nullable LivingEntity who) {
        var t = of(who);
        return t != null && t.showing != null;
    }

    /** The real tool of the book that is in the main hand, in the place of whatever is there; or nothing. */
    static ItemStack wields(@Nullable LivingEntity who) {
        if (who == null) return ItemStack.EMPTY;
        if (who == Minecraft.getInstance().player) return Wielded.shown();
        var o = Floating.HOLDERS.get(who.getId());
        return o == null || !o.h.open() || o.h.wield() < 0 || o.h.wield() >= o.h.tools().size() ? ItemStack.EMPTY : o.h.tools().get(o.h.wield());
    }

    /** Whether the hand that is not the main one has an open book in it. */
    private static float reads(Player p) {
        if (!(p.getOffhandItem().getItem() instanceof BookItem)) return 0;
        var o = Floating.HOLDERS.get(p.getId());
        return o == null || o.h.floating() ? 0 : Motion.ease(Mth.lerp(Minecraft.getInstance().getFrameTime(), o.openBefore, o.open));
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        for (var o : Floating.HOLDERS.values()) {
            if (mc.player != null && o.h.entity() == mc.player.getId()) continue;
            boolean there = mc.level != null && mc.level.getEntity(o.h.entity()) instanceof Player p && p.isAlive();
            o.tool.tick(there && o.h.open() && !o.tool.mining && (o.h.floating() || o.h.inHand()) ? o.page : null);
        }
        tellMore();
    }

    static void frame(float partial) {
        var mc = Minecraft.getInstance();
        float dt = Motion.dt;
        if (dt <= 0 || mc.level == null) return;
        for (var o : Floating.HOLDERS.values()) {
            if (mc.player != null && o.h.entity() == mc.player.getId() || !(mc.level.getEntity(o.h.entity()) instanceof Player p)) continue;
            o.tool.palette = o.h.palette();
            o.tool.tied = o.h.tied();
            float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
            o.turning += (Mth.clamp(Mth.wrapDegrees(yaw - o.facing) / dt, -600, 600) - o.turning) * (1 - (float) Math.exp(-dt * 12));
            o.facing = yaw;
            o.tool.frame(dt, o.turning, (float) (p.getY() - p.yo) * 300);
        }
    }

    // ---- the news of what the hands do

    private static final ToServer.Doing NOTHING = new ToServer.Doing((byte) 0, true, false, false, false, false, (byte) 0, (byte) 0, (byte) 4);
    private static ToServer.Doing told = NOTHING;
    private static int wait;

    private static ToServer.Doing now(int act) {
        var t = Tools.MINE;
        var mc = Minecraft.getInstance();
        return new ToServer.Doing((byte) act, t.way > 0, Gesture.busy(), mc.gameMode != null && mc.gameMode.isDestroying(), Gesture.mirror, Gesture.turned(), (byte) Gesture.posture(), (byte) Mth.clamp(Gesture.pulled(), 0, 100), (byte) Gesture.steep());
    }

    private static boolean alone() {
        var mc = Minecraft.getInstance();
        return mc.getConnection() == null || mc.level == null || mc.level.players().size() < 2 || !ClientBook.open();
    }

    static void tell(Act a) {
        if (alone()) return;
        told = now(0);
        Net.toServer(now(a.ordinal() + 1));
    }

    /** What changes little by little goes a few times a second. */
    private static void tellMore() {
        if (wait > 0) wait--;
        if (alone() || wait > 0) return;
        var is = now(0);
        if (is.equals(told)) return;
        told = is;
        wait = 3;
        Net.toServer(is);
    }

    static void receive(ToClient.Doing d) {
        var o = Floating.HOLDERS.get(d.entity());
        if (o == null) return;
        var t = o.tool;
        var w = d.what();
        t.way = w.forth() ? 1 : -1;
        t.busy = w.busy();
        t.mining = w.mining();
        t.mirror = w.mirror();
        t.dry = w.dry();
        t.turn = w.turn();
        t.pulled = w.pulled();
        t.steep = w.steep();
        if (w.act() > 0 && w.act() <= Act.values().length) t.did(Act.values()[w.act() - 1]);
    }

    // ---- the arms

    static void pose(Player p, PlayerModel<?> model, float partial) {
        moment = partial;
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        if (p.isUsingItem()) return;
        if (holds(p)) {
            if (right) model.rightArmPose = holding;
            else model.leftArmPose = holding;
        } else if (!wields(p).isEmpty()) { // the game only knows what is really there
            if (right) model.rightArmPose = HumanoidModel.ArmPose.ITEM;
            else model.leftArmPose = HumanoidModel.ArmPose.ITEM;
        }
        if (reads(p) > 0) {
            if (right) model.leftArmPose = holding;
            else model.rightArmPose = holding;
        } else if (Plumes.holds(p)) {
            var free = right ? model.leftArmPose : model.rightArmPose;
            if (free != HumanoidModel.ArmPose.EMPTY && free != HumanoidModel.ArmPose.ITEM) return;
            if (right) model.leftArmPose = aloft;
            else model.rightArmPose = aloft;
        }
    }

    /** What the inventory shows is a figure, and stands. */
    static boolean figure(float partial) {
        return partial == 1 && Minecraft.getInstance().screen != null;
    }

    /**
     * How an arm is turned, in radians, when there is something of a grimoire in it: from what it would be otherwise, or null to leave it alone.
     * Public for the mods that move the body after the game does.
     */
    @Nullable
    public static float[] arm(Player p, boolean right, float x, float y, float z) {
        float partial = Minecraft.getInstance().getFrameTime(), side = right ? 1 : -1;
        float look = p.getViewXRot(moment), head = Mth.wrapDegrees(Mth.rotLerp(moment, p.yHeadRotO, p.yHeadRot) - Mth.rotLerp(moment, p.yBodyRotO, p.yBodyRot));
        if (right != (p.getMainArm() == HumanoidArm.RIGHT)) {
            float k = reads(p);
            if (k <= 0) return null;
            float sway = Mth.sin((float) (Light.time() % 1000) * 1.1f);
            return new float[]{Mth.lerp(k, x, rad(-52 + 2 * sway + look * 0.2f)), Mth.lerp(k, y, rad(head * 0.3f - side * 14)), Mth.lerp(k, z, rad(side * 2 * sway))};
        }
        var t = of(p);
        if (t == null || t.showing == null) return null;
        float k = t.whole(partial), hold = t.hold();
        float[] rest = REST.pose(t.showing);
        float dx = t.place[0].x - rest[0], dy = t.place[1].x - rest[1], dz = t.place[2].x - rest[2];
        // The arm points where the hand of the first person has gone, and somewhat to where they look.
        float up = Mth.clamp(60 + 190 * dy - 100 * dz - look * 0.55f, 5, 165), out = side * (dx * 170 - 9) + head * 0.45f;
        if (t.showing == Page.MOUNTAIN) { // the horn goes to the mouth
            up = Mth.lerp(hold, up, 88 - look);
            out = Mth.lerp(hold, out, head - side * 32);
        }
        return new float[]{Mth.lerp(k, x, rad(-up)), Mth.lerp(k, y, rad(out)), Mth.lerp(k, z, rad(side * (t.place[5].x - rest[5]) * 0.15f))};
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }

    // ---- the tool

    static void draw(PlayerModel<AbstractClientPlayer> model, PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, float partial) {
        var t = of(p);
        if (t == null || t.showing == null) return;
        var page = t.showing;
        float in = t.whole(partial);
        if (in < 0.02f) return;
        var side = p.getMainArm();
        boolean right = side == HumanoidArm.RIGHT;
        light = LightTexture.pack(Math.max(LightTexture.block(light), 6), LightTexture.sky(light));
        float glow = t.glow(), u = SIZE * (0.25f + 0.75f * in) * Math.min(1, in * 4);
        var body = new Matrix4f(ps.last().pose());
        ps.pushPose();
        model.translateToHand(side, ps);
        // From here on the thumb is up, the arm behind and the world in front.
        ps.mulPose(Axis.XP.rotationDegrees(-90));
        ps.mulPose(Axis.YP.rotationDegrees(180));
        var m = new Matrix4f(ps.last().pose()).translate((right ? 1 : -1) / 16f, 0, -0.55f);
        ps.popPose();
        // The wrist gives back most of what the arm hangs.
        m.rotateX((Mth.HALF_PI + (right ? model.rightArm : model.leftArm).xRot) * 0.8f);
        if (!right) m.scale(-1, 1, 1);
        var a = new float[6];
        for (int i = 3; i < 6; i++) a[i] = t.place[i].x;
        m.mul(Tools.at(a)).scale(u).rotateY((1 - in) * 5);
        Kit.draw(m, buffers, light, glow, k -> t.build(page, k));
        float large = body.getScale(new org.joml.Vector3f()).x;
        if (page == Page.PLUMB) {
            // The ground is where the feet are.
            var hung = body.setTranslation(t.head).rotateZ(Mth.PI).scale(u);
            Kit.draw(hung, buffers, light, glow, t::weight);
        }
        HandTool.lights(buffers, t, in, glow, large * SIZE / Tools.SIZE);
    }
}
