package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Rack;
import runo.net.ToClient;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/** Grimoires in the air beside whoever they belong to, for everybody to see. */
final class Floating {
    static final class Held {
        ToClient.Holder h;
        /** In the air at all, and how far open. */
        float out, outBefore, open, openBefore;
        final float[] flip = new float[5], flipBefore = new float[5];
        /** Since the page turned: the rune climbs out of the paper. */
        float rise = 1, riseBefore = 1;
        @Nullable Page page;
        int age, nextFlip = 90;
        /** When what the page does was last shown from the start, and how far the pages have closed over it because there is work to do. */
        double shownAt;
        float folded, foldedBefore;
        /** Offset from the eyes, following a little late. */
        @Nullable Vec3 off;
        float yaw, tilt;
        /** Where the book was drawn last: blocks fly to and from here. */
        Vec3 at = Vec3.ZERO;
        double drawnAt;
        /** The tool the page turned into, in the other hand. This player's own is {@link Tools#MINE}. */
        final Tools tool = new Tools();
        float turning, facing;

        Held(ToClient.Holder h) {
            this.h = h;
        }

        /** How far the land on its pages stands up. */
        float standing(float partial) {
            float up = Mth.clamp(Mth.lerp(partial, riseBefore, rise) * 1.5f - 0.5f, 0, 1);
            return Motion.ease(Mth.lerp(partial, openBefore, open) * 1.6f - 0.6f) * ease(up) * (1 - Motion.ease(Mth.lerp(partial, foldedBefore, folded)));
        }

        void turn(int pages) {
            for (int i = 0; i < flip.length && pages > 0; i++)
                if (flip[i] <= 0 || flip[i] >= 1) {
                    flip[i] = flipBefore[i] = 0.001f + 0.0001f * pages;
                    flip[i] -= pages * 0.12f - 0.12f; // one after the other
                    pages--;
                }
        }
    }

    static final Map<Integer, Held> HOLDERS = new HashMap<>();

    private Floating() {}

    /** Whose hand this very stack is in, among those using a grimoire. */
    @Nullable
    static Held heldBy(ItemStack s) {
        var level = Minecraft.getInstance().level;
        if (level != null) for (var o : HOLDERS.values()) if (level.getEntity(o.h.entity()) instanceof LivingEntity e && (e.getMainHandItem() == s || e.getOffhandItem() == s)) return o;
        return null;
    }

    static void receive(ToClient.Holder h) {
        if (!h.working()) Finale.forget(h.entity());
        var o = HOLDERS.get(h.entity());
        if (o == null) {
            if (!h.floating() && !h.inHand()) return;
            HOLDERS.put(h.entity(), o = new Held(h));
        }
        var p = Page.of(h.page());
        if (p != o.page || h.open() && !o.h.open()) {
            o.turn(h.open() && !o.h.open() ? 4 : 2);
            o.rise = o.riseBefore = 0;
            o.page = p;
            o.shownAt = Light.time() + 0.6;
        }
        o.h = h;
    }

    static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Iterator<Held> it = HOLDERS.values().iterator(); it.hasNext(); ) {
            var o = it.next();
            var e = level.getEntity(o.h.entity());
            o.age++;
            o.outBefore = o.out;
            o.openBefore = o.open;
            o.riseBefore = o.rise;
            boolean out = o.h.floating() && e != null && e.isAlive();
            o.out = Mth.clamp(o.out + (out ? 0.07f : -0.09f), 0, 1);
            o.open += ((o.h.open() ? 1 : 0) - o.open) * 0.2f;
            o.rise = Math.min(1, o.rise + 0.05f);
            for (int i = 0; i < o.flip.length; i++) {
                o.flipBefore[i] = o.flip[i];
                if (o.flip[i] != 0 && o.flip[i] < 1) o.flip[i] = Math.min(1, o.flip[i] + 0.1f);
            }
            // While it works, the book reads itself.
            o.foldedBefore = o.folded;
            o.folded = Mth.clamp(o.folded + (o.h.working() ? 0.09f : -0.06f), 0, 1);
            if (o.h.working()) o.nextFlip = Math.min(o.nextFlip, 5);
            if (o.h.open() && --o.nextFlip <= 0) { // and now and then on its own
                o.turn(1);
                o.nextFlip = o.h.working() ? 5 : 130 + level.random.nextInt(120);
            }
            boolean near = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            if (!near && o.out > 0.4f && o.h.open() && e != null && o.age % 14 == 0 && !Plumes.fast(e) && Flight.wanted(1)) level.addParticle(runo.registry.ModRegistry.SPARK.get(), o.at.x + (level.random.nextFloat() - 0.5) * 0.5, o.at.y, o.at.z + (level.random.nextFloat() - 0.5) * 0.5, 0, 0.012, 0);
            if (!o.h.floating() && !o.h.inHand() && o.out <= 0 && o.tool.form <= 0) it.remove();
        }
    }

    private static float ease(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** Moves the book towards its place and gives the matrix it is drawn with, or null when it is not to be seen. */
    @Nullable
    private static PoseStack place(Held o, float partial, Vec3 cam, PoseStack base) {
        var mc = Minecraft.getInstance();
        float out = Mth.lerp(partial, o.outBefore, o.out);
        if (out <= 0 || !(mc.level.getEntity(o.h.entity()) instanceof Player p) || p.isInvisible() && p != mc.player) return null;
        boolean mine = p == mc.player && mc.options.getCameraType().isFirstPerson();
        float yaw = mine ? p.getViewYRot(partial) : Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), pitch = mine ? p.getViewXRot(partial) : 0;
        float open = Mth.lerp(partial, o.openBefore, o.open);
        double t = Light.time(), bob = Math.sin(t * 1.7) * 0.035;
        Vec3 want;
        float tilt;
        if (mine) {
            // On the left, where a book is held, low enough to leave the view free. Closed, it drifts farther out.
            var f = Vec3.directionFromRotation(Mth.clamp(pitch * 0.85f, -70, 70), yaw);
            var r = Vec3.directionFromRotation(0, yaw + 90);
            var up = r.cross(f);
            want = f.scale(1.15).add(r.scale(Mth.lerp(open, -1.02, -0.86))).add(up.scale(Mth.lerp(open, -0.5, -0.36) + bob * 0.6));
            tilt = 52 - pitch * 0.85f;
        } else {
            // On the side of the hand that has no tool in it.
            int free = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? -1 : 1;
            double g = Math.toRadians(yaw + 90 + free * (38 + Math.sin(t * 0.5) * 16)), away = 1.2;
            want = new Vec3(Math.cos(g) * away, -0.3 + bob, Math.sin(g) * away);
            tilt = 40;
        }
        double dt = o.drawnAt == 0 ? 1 : Math.max(0, t - o.drawnAt);
        o.drawnAt = t;
        float k = (float) (1 - Math.exp(-dt * (mine ? 16 : 7)));
        if (o.off == null) {
            o.off = want;
            o.yaw = yaw;
            o.tilt = tilt;
        }
        o.off = o.off.lerp(want, k);
        o.yaw += Mth.wrapDegrees(yaw - o.yaw) * k;
        o.tilt += (tilt - o.tilt) * k;
        float e = ease(out);
        // It comes out of the hand in a turn, and goes back the same way.
        var hand = Vec3.directionFromRotation(20, yaw + 25).scale(0.55).add(0, -0.45, 0);
        o.at = p.getEyePosition(partial).add(hand.lerp(o.off, e));
        var ps = new PoseStack();
        ps.last().pose().set(base.last().pose());
        ps.last().normal().set(base.last().normal());
        ps.translate(o.at.x - cam.x, o.at.y - cam.y, o.at.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180 - o.yaw + (1 - e) * 360 + (mine ? -16 : 0)));
        ps.mulPose(Axis.XP.rotationDegrees(o.tilt));
        ps.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(t * 1.1) * 2.5f + (mine ? 6 : 0)));
        float s = (0.25f + 0.75f * e) * (mine ? 0.72f : 1.15f);
        ps.scale(s, s, s);
        return ps;
    }

    static void draw(float partial, Vec3 cam, PoseStack base, MultiBufferSource buffers) {
        var mc = Minecraft.getInstance();
        for (var o : HOLDERS.values()) {
            var ps = place(o, partial, cam, base);
            if (ps == null) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(o.at));
            light = LightTexture.pack(Math.max(LightTexture.block(light), 9), LightTexture.sky(light));
            float open = Mth.lerp(partial, o.openBefore, o.open);
            float[] flips = new float[o.flip.length];
            for (int i = 0; i < flips.length; i++) flips[i] = Mth.lerp(partial, o.flipBefore[i], o.flip[i]);
            float lies = BookModel.breathe(open, o.h.entity());
            flips = BookModel.pages(flips, open, o.h.entity());
            BookModel.draw(ps, buffers.getBuffer(BookModel.type(o.h.cover())), light, lies, flips);
            BookModel.shine(ps, buffers, o.h.cover(), lies, flips, 0.3f + 0.12f * Light.pulse(2.2, o.h.entity()));
            if (o.page != null) Diorama.draw(ps, buffers, light, o.page, o.shownAt, o.standing(partial));
            tools(o, partial, cam, base, buffers, light);
        }
    }

    /** The places that have something like that in them, in order. */
    static int[] places(List<ItemStack> all, Predicate<ItemStack> what) {
        return IntStream.range(0, all.size()).filter(i -> what.test(all.get(i))).toArray();
    }

    /** Each tool plays at its own work while it waits: the pickaxe chops, the shovel digs, the axe goes round. */
    static void dance(PoseStack ps, ItemStack s, int place, double t) {
        float c = (float) ((t * 0.42 + place * 0.37) % 1), face = (float) Math.sin(t * 0.8 + place) * 25;
        switch (s.canPerformAction(ToolActions.PICKAXE_DIG) ? 0 : s.canPerformAction(ToolActions.SHOVEL_DIG) ? 1 : 2) {
            case 0 -> {
                ps.mulPose(Axis.YP.rotationDegrees(face));
                ps.mulPose(Axis.ZP.rotationDegrees(Motion.beat(c, 0, 0, 0.5f, 0, 0.62f, 42, 0.7f, -48, 0.76f, -40, 0.95f, 0)));
            }
            case 1 -> {
                float dig = Motion.beat(c, 0.4f, 0, 0.55f, 1, 0.68f, 1, 0.9f, 0);
                ps.translate(0, -0.05 * dig, 0);
                ps.mulPose(Axis.YP.rotationDegrees(face));
                ps.mulPose(Axis.ZP.rotationDegrees(-135 * Motion.beat(c, 0.3f, 0, 0.45f, 1, 0.75f, 1, 0.95f, 0)));
                ps.mulPose(Axis.XP.rotationDegrees(Motion.beat(c, 0.55f, 0, 0.68f, 38, 0.85f, 0)));
            }
            default -> ps.mulPose(Axis.YP.rotationDegrees(face + Motion.beat(c, 0.35f, 0, 0.45f, -40, 0.72f, 360, 1, 360)));
        }
    }

    /** The tools circle the book, and go down to the work when there is any. Each gift has a way of its own. */
    private static void tools(Held o, float partial, Vec3 cam, PoseStack base, MultiBufferSource buffers, int light) {
        var mc = Minecraft.getInstance();
        float open = Mth.lerp(partial, o.openBefore, o.open), out = Mth.lerp(partial, o.outBefore, o.out);
        if (open < 0.05f || out < 0.3f) return;
        double t = Light.time();
        boolean mine = mc.player != null && o.h.entity() == mc.player.getId() && mc.options.getCameraType().isFirstPerson();
        int[] all = places(o.h.tools(), Rack::isTool);
        for (int k = 0; k < all.length; k++) {
            int i = all[k];
            ItemStack s = o.h.tools().get(i);
            double g = t * 0.9 + k * Math.PI * 2 / all.length;
            var home = o.at.add(Math.cos(g) * 0.42 * open, 0.12 + Math.sin(t * 1.9 + i * 2) * 0.05, Math.sin(g) * 0.42 * open);
            var work = o.h.working() ? Flight.toolAt(o.h.entity(), i) : null;
            float down = Flight.reach(o.h.entity(), i, work != null, partial);
            var at = work == null || down <= 0 ? home : home.lerp(work, down);
            float size = Mth.lerp(down, (mine ? 0.2f : 0.32f) * (1 - Wielded.gone(o.h, i, partial)), 0.95f);
            if (size < 0.01f) continue;
            var ps = new PoseStack();
            ps.last().pose().set(base.last().pose());
            ps.last().normal().set(base.last().normal());
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(Axis.YP.rotation((float) -g + (float) (down * t * 9)));
            if (down < 0.05f) dance(ps, s, i, t);
            ps.mulPose(Axis.ZP.rotationDegrees(down * (float) (Math.sin(t * 16 + i) * 50) + 10));
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, down > 0.5f ? LightTexture.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, i);
        }
        if (Plumes.in(o.h)) plume(o, open, cam, base, buffers, mine);
        if (Spyglass.in(o.h.tools())) spyglass(o, open, cam, base, buffers, light, mine);
        int[] glasses = places(o.h.tools(), Rack::isGlass);
        for (int i = 0; i < glasses.length; i++) {
            var at = glassAt(o, i, glasses.length, open, t);
            var ps = new PoseStack();
            ps.last().pose().set(base.last().pose());
            ps.last().normal().set(base.last().normal());
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            pour(ps, i, t, o.h.working());
            float size = (mine ? 0.13f : 0.2f) * open * full(o.h.tools().get(glasses[i]));
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(GLASS, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, i);
        }
    }

    private static Vec3 plumeAt(Held o, float open, boolean mine) {
        double g = Light.time() * 0.35;
        return o.at.add(Math.cos(g) * 0.4 * open, mine ? 0.27 : 0.42, Math.sin(g) * 0.4 * open);
    }

    /** Over all the rest, on its own, with a light of its own. */
    private static void plume(Held o, float open, Vec3 cam, PoseStack base, MultiBufferSource buffers, boolean mine) {
        boolean aloft = (o.h.wings() & runo.book.Wings.ALOFT) != 0;
        var at = plumeAt(o, open, mine);
        var ps = new PoseStack();
        ps.last().pose().set(base.last().pose());
        ps.last().normal().set(base.last().normal());
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        Plumes.waft(ps, Light.time(), aloft);
        float size = (mine ? 0.145f : 0.3f) * open;
        ps.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(Plumes.ITEM, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, Minecraft.getInstance().level, 0);
    }

    /** Outside all the rest, looking about. Whoever has the book before them has it behind the book: from so near it would hide the page. */
    private static void spyglass(Held o, float open, Vec3 cam, PoseStack base, MultiBufferSource buffers, int light, boolean mine) {
        double t = Light.time(), g = mine ? Math.atan2(o.at.z - cam.z, o.at.x - cam.x) + Math.sin(t * 0.31) * 1.2 : -t * 0.28;
        var ps = new PoseStack();
        ps.last().pose().set(base.last().pose());
        ps.last().normal().set(base.last().normal());
        ps.translate(o.at.x + Math.cos(g) * 0.46 * open - cam.x, o.at.y + (mine ? 0.2 : 0.3) + Math.sin(t * 1.3) * 0.03 - cam.y, o.at.z + Math.sin(g) * 0.46 * open - cam.z);
        Spyglass.peer(ps, o.h.entity(), t);
        float size = (mine ? 0.18f : 0.3f) * open;
        ps.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(Spyglass.ITEM, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, Minecraft.getInstance().level, 0);
    }

    static final ItemStack GLASS = new ItemStack(runo.registry.ModRegistry.HOURGLASS.get());

    /** One for each place that has some, over the tools and the other way round. */
    private static Vec3 glassAt(Held o, int i, int of, float open, double t) {
        double g = -t * 0.55 + i * Math.PI * 2 / of;
        return o.at.add(Math.cos(g) * 0.27 * open, 0.3 + Math.sin(t * 1.5 + i) * 0.03, Math.sin(g) * 0.27 * open);
    }

    /** The more there are in a place, the larger the one that stands for them. */
    static float full(ItemStack glasses) {
        return 0.8f + 0.08f * Math.min(Rack.GLASSES, glasses.getCount());
    }

    /** An hourglass runs out and is turned over, more often while there is work. */
    static void pour(PoseStack ps, int i, double t, boolean working) {
        ps.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t * 0.7 + i) * 30));
        ps.mulPose(Axis.ZP.rotationDegrees(180 * turned(i, t, working)));
    }

    /** How many times it was turned over: 0 or 1, and on the way to the next. */
    static float turned(int i, double t, boolean working) {
        double c = t * (working ? 0.9 : 0.3) + i * 0.29;
        float k = Mth.clamp((float) (c - Math.floor(c)) * (working ? 3 : 7), 0, 1);
        return (float) (Math.floor(c) % 2 + k * k * (3 - 2 * k));
    }

    /** The light around the book: the rune over the page, an aura, a beam to the work. */
    static void shine(float partial, Vec3 cam) {
        var mc = Minecraft.getInstance();
        for (var o : HOLDERS.values()) {
            float out = Mth.lerp(partial, o.outBefore, o.out), open = Mth.lerp(partial, o.openBefore, o.open);
            if (out <= 0.05f || o.off == null) continue;
            boolean mine = mc.player != null && o.h.entity() == mc.player.getId() && mc.options.getCameraType().isFirstPerson();
            float k = open * out, rise = ease(Mth.lerp(partial, o.riseBefore, o.rise));
            int rgb = o.h.settled() ? 0xFFE9A0 : Light.GOLD;
            float size = mine ? 0.5f : 0.75f;
            if (Light.soft()) Light.billboard(o.at, size * (0.9f + 0.1f * Light.pulse(2, 0)), 0, Light.DOT, Light.fade(rgb, 0.28f * k));
            if (o.page != null) {
                var up = o.at.add(0, 0.12 + 0.24 * rise + 0.015 * Math.sin(Light.time() * 2), 0);
                float flash = (1 - rise) * 0.8f;
                Light.billboard(up, (mine ? 0.085f : 0.15f) * (0.4f + 0.6f * rise), 0, Light.GLYPH + o.page.ordinal(), Light.fade(Light.PALE, k * Math.min(1, rise * 2)));
                if (Light.soft()) Light.billboard(up, (mine ? 0.2f + flash * 0.12f : 0.34f + flash * 0.3f), 0, Light.DOT, Light.fade(rgb, k * (0.35f + flash)));
                if (flash > 0) Light.billboard(o.at, mine ? 0.1f + 0.2f * rise : 0.25f + 0.6f * rise, 0, Light.RING, Light.fade(rgb, k * flash));
            }
            // A grain of light goes round each hourglass for every one of them that is in that place.
            int[] glasses = places(o.h.tools(), Rack::isGlass);
            for (int i = 0; i < glasses.length && k > 0.05f; i++) {
                var at = glassAt(o, i, glasses.length, open, Light.time());
                int n = Math.min(Rack.GLASSES, o.h.tools().get(glasses[i]).getCount());
                for (int j = 0; j < n; j++) {
                    double g = Light.time() * (o.h.working() ? 3.4 : 1.3) + j * Math.PI * 2 / n + i;
                    float r = mine ? 0.075f : 0.115f;
                    Light.billboard(at.add(Math.cos(g) * r, Math.sin(g * 2 + i) * r * 0.3, Math.sin(g) * r), mine ? 0.011f : 0.018f, 0, Light.DOT, Light.fade(Light.PALE, 0.85f * k));
                }
            }
            if (Light.soft() && Plumes.in(o.h)) Light.billboard(plumeAt(o, open, mine), (mine ? 0.17f : 0.3f) * (1 + 0.1f * Light.pulse(1.7, 0)), 0, Light.DOT, Light.fade(Light.GOLD, k * ((o.h.wings() & runo.book.Wings.ALOFT) != 0 ? 0.55f : 0.3f)));
            // The paid debt leaves a crown of light.
            if (o.h.settled()) for (int i = 0; i < 6; i++) {
                double g = Light.time() * 0.8 + i * Math.PI / 3;
                Light.billboard(o.at.add(Math.cos(g) * 0.36, 0.05 + Math.sin(g * 2) * 0.05, Math.sin(g) * 0.36), 0.05f, 0, Light.GEM, Light.fade(Light.PALE, k * 0.9f));
            }
        }
    }

    /** Where the blocks of a player's work come from and go to. */
    static Vec3 homeOf(int entity, Vec3 otherwise) {
        var o = HOLDERS.get(entity);
        return o != null && o.off != null && Light.time() - o.drawnAt < 1 ? o.at : otherwise;
    }
}
