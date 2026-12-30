package runo.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import runo.book.FarHand;
import runo.core.BlockMap;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** What the Telurite Spyglass shows: the block that would be put far away, how far that is, and the thread of light that takes it there or brings it back. */
final class Spyglass {
    /** What is looked at past the reach of the hand. {@code state} is what would be put, or null when it would not fit; {@code hand} is null when there is nothing to put. */
    record Aim(@Nullable InteractionHand hand, Vec3 eye, float yaw, float pitch, BlockHitResult hit, BlockPos to, @Nullable BlockState state, boolean mine) {
        int far() {
            return (int) Math.round(hit.getLocation().distanceTo(eye));
        }
    }

    private record Going(ToClient.Far m, long since) {}

    static final ItemStack ITEM = new ItemStack(ModRegistry.SPYGLASS.get());
    private static final int TIME = 11;
    /** The game keeps to itself which way a block would face. */
    private static final Method STATE = ObfuscationReflectionHelper.findMethod(BlockItem.class, "m_5965_", BlockPlaceContext.class);

    @Nullable static Aim aim;
    /** What was put from here since the book was opened, and how many times in the same place, as slabs are. The server has the last word on it. */
    private static final Long2ObjectOpenHashMap<Block> OWN = new Long2ObjectOpenHashMap<>();
    private static final Long2IntOpenHashMap TIMES = new Long2IntOpenHashMap();
    @Nullable private static ClientLevel where;
    private static final List<Going> GOING = new ArrayList<>();
    private static final BlockMap ghost = new BlockMap();
    private static final Mesh mesh = new Mesh(false);
    @Nullable private static ToServer.Far asked;
    private static long askedAt;
    /** Where the frame is on its way to where it should be, and since when it goes there. */
    @Nullable private static AABB frame;
    private static double framedAt, changedAt;

    private Spyglass() {}

    static boolean in(@Nullable List<ItemStack> tools) {
        return tools != null && tools.stream().anyMatch(s -> s.is(ITEM.getItem()));
    }

    /** Whether the hand goes far now: the book open, with this in it, and the rune put aside. */
    static boolean ready() {
        return ClientBook.open() && ClientBook.book.bare() && !ClientBook.wields() && in(ClientBook.book.tools());
    }

    static void tick() {
        GOING.removeIf(g -> ClientBook.ticks - g.since > TIME);
        var level = Minecraft.getInstance().level;
        if (!ClientBook.open() || level != where) OWN.clear();
        where = level;
    }

    static void clear() {
        aim = null;
        asked = null;
        frame = null;
        where = null;
        OWN.clear();
        GOING.clear();
        ghost.clear();
        mesh.clear();
    }

    // ---- to look

    /** At each frame, with the same eyes that the server will be told of. */
    static void look(float partial) {
        var was = aim;
        aim = null;
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p != null && mc.level != null && ready() && !p.isSpectator() && past(mc)) {
            var hand = FarHand.puts(p.getMainHandItem()) ? InteractionHand.MAIN_HAND : FarHand.puts(p.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
            var eye = p.getEyePosition(partial);
            float yaw = p.getViewYRot(partial), pitch = p.getViewXRot(partial);
            var hit = hand == null && !FarHand.takes(p) ? null : FarHand.sight(p, eye, yaw, pitch);
            if (hit != null) {
                var at = hit.getBlockPos();
                boolean mine = FarHand.takes(p) && OWN.get(at.asLong()) == mc.level.getBlockState(at).getBlock();
                var to = at.relative(hit.getDirection());
                BlockState state = null;
                if (hand != null) {
                    var s = p.getItemInHand(hand);
                    var where = ((BlockItem) s.getItem()).updatePlacementContext(new BlockPlaceContext(p, hand, s, hit));
                    if (where != null) {
                        to = where.getClickedPos().immutable();
                        if (where.canPlace() && !mc.level.isOutsideBuildHeight(to)) state = state((BlockItem) s.getItem(), where);
                    }
                }
                if (hand != null || mine) aim = new Aim(hand, eye, yaw, pitch, hit, to, state, mine);
            }
        }
        if (was == null || aim == null || was.state != aim.state || !was.to.equals(aim.to)) show();
    }

    /** Nothing in reach: then the game would do nothing with the button either. */
    private static boolean past(Minecraft mc) {
        return mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS;
    }

    @Nullable
    private static BlockState state(BlockItem i, BlockPlaceContext c) {
        try {
            return (BlockState) STATE.invoke(i, c);
        } catch (ReflectiveOperationException x) {
            return null;
        }
    }

    private static void show() {
        mesh.touchAll(ghost);
        ghost.clear();
        changedAt = Light.time();
        if (aim == null || aim.state == null) return;
        ghost.put(aim.to.asLong(), aim.state, false);
        var o = other(aim.to, aim.state);
        if (o != null) ghost.put(o.asLong(), half(aim.state), false);
        mesh.touchAll(ghost);
    }

    /** Where the rest of it goes, when it is a door, a tall flower or a bed. */
    @Nullable
    private static BlockPos other(BlockPos at, BlockState s) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? at.above() : at.below();
        if (s.hasProperty(BlockStateProperties.BED_PART) && s.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT) return at.relative(s.getValue(BlockStateProperties.HORIZONTAL_FACING));
        return null;
    }

    private static BlockState half(BlockState s) {
        return s.hasProperty(BlockStateProperties.BED_PART) ? s.setValue(BlockStateProperties.BED_PART, BedPart.HEAD) : s.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
    }

    // ---- to do

    /** The game asks for one hand and then the other, and goes on asking while the button is down. */
    static boolean use(InteractionHand hand) {
        var a = aim;
        if (a == null || a.hand != hand || a.state == null || !past(Minecraft.getInstance())) return false;
        ask(new ToServer.Far(false, hand == InteractionHand.OFF_HAND, a.eye, a.yaw, a.pitch, a.hit.getBlockPos(), a.hit.getDirection()), hand);
        return true;
    }

    /** Only what was put from here. On anything else it is a blow in the air, as always. */
    static boolean hit() {
        var a = aim;
        if (a == null || !a.mine || !past(Minecraft.getInstance())) return false;
        ask(new ToServer.Far(true, false, a.eye, a.yaw, a.pitch, a.hit.getBlockPos(), a.hit.getDirection()), InteractionHand.MAIN_HAND);
        return true;
    }

    /** Not twice for the same place, while the answer is on its way. */
    private static void ask(ToServer.Far m, InteractionHand hand) {
        if (asked != null && ClientBook.ticks - askedAt < 9 && asked.back() == m.back() && asked.at().equals(m.at()) && asked.face() == m.face()) return;
        asked = m;
        askedAt = ClientBook.ticks;
        Net.toServer(m);
        var mc = Minecraft.getInstance();
        mc.player.swing(hand);
        if (!m.back()) mc.gameRenderer.itemInHandRenderer.itemUsed(hand);
    }

    static void receive(ToClient.Far m) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean own = m.entity() == mc.player.getId();
        var home = home(m.entity(), 1);
        if (own) {
            var o = other(m.at(), m.state());
            if (m.back()) {
                if (TIMES.addTo(m.at().asLong(), -1) <= 1) OWN.remove(m.at().asLong());
                if (o != null) OWN.remove(o.asLong());
                mc.level.addDestroyBlockEffect(m.at(), m.state());
            } else if (!m.state().hasBlockEntity()) { // what keeps things inside has an owner, even here
                if (OWN.put(m.at().asLong(), m.state().getBlock()) == m.state().getBlock()) TIMES.addTo(m.at().asLong(), 1);
                else TIMES.put(m.at().asLong(), 1);
                if (o != null) OWN.put(o.asLong(), m.state().getBlock());
            }
            asked = null;
            // It settles too far away to be heard, and a hand that hears nothing is not sure of what it did.
            var type = m.state().getSoundType(mc.level, m.at(), mc.player);
            if (runo.Config.SOUNDS.get()) mc.getSoundManager().play(SimpleSoundInstance.forUI(m.back() ? type.getBreakSound() : type.getPlaceSound(), type.getPitch() * (0.72f + mc.level.random.nextFloat() * 0.12f), 0.28f * type.getVolume()));
        }
        if (home == null) return;
        Chime.far(m.back(), own ? null : home);
        GOING.add(new Going(m, ClientBook.ticks));
        if (GOING.size() > 40) GOING.remove(0);
    }

    /** Where the thread begins: the book in the air, or the one in the other hand. */
    @Nullable
    private static Vec3 home(int entity, float partial) {
        if (!(Minecraft.getInstance().level.getEntity(entity) instanceof LivingEntity e)) return null;
        var side = Vec3.directionFromRotation(0, e.getViewYRot(partial) - 90);
        return Floating.homeOf(entity, e.getEyePosition(partial).add(e.getViewVector(partial).scale(0.7)).add(side.scale(0.42)).add(0, -0.3, 0));
    }

    // ---- to be seen

    static boolean shows() {
        return aim != null && aim.state != null;
    }

    static void draw(RenderLevelStageEvent e, float shown) {
        var mc = Minecraft.getInstance();
        var cam = e.getCamera().getPosition();
        mesh.build(mc.level, ghost, 2_000_000);
        for (var g : GOING) thread(g, e.getPartialTick(), cam);
        double now = Light.time(), dt = Math.max(0, now - framedAt);
        framedAt = now;
        if (aim == null) {
            frame = null;
            return;
        }
        if (aim.state != null) mesh.draw(e.getPoseStack().last().pose(), e.getProjectionMatrix(), cam, e.getFrustum(), null, 1, 1, 1, (0.72f + 0.2f * Light.pulse(2.6, 0)) * shown);
        AABB want;
        int rgb;
        if (aim.hand == null) {
            want = new AABB(aim.hit.getBlockPos());
            rgb = Light.PALE;
        } else {
            want = new AABB(aim.to);
            for (long g : ghost.cells.keySet()) want = want.minmax(new AABB(BlockPos.of(g)));
            rgb = aim.state == null ? Light.RED : Light.GOLD;
        }
        // It glides from one place to the next, and closes in on it.
        frame = frame == null || frame.getCenter().distanceTo(want.getCenter()) > 24 ? want : between(frame, want, 1 - Math.exp(-dt * 26));
        // From far away it stands off from the block, or the crosshair would cover the two of them.
        double far = Light.far(want.getCenter()), open = Math.max(0.04 + far * 0.003, far * 0.027 - 0.5) + far * 0.008 * Math.exp((changedAt - now) * 9);
        corners(cam, frame.inflate(open), rgb, shown);
        if (aim.mine && aim.hand != null) corners(cam, new AABB(aim.hit.getBlockPos()).inflate(0.03 + far * 0.002), Light.PALE, 0.55f * shown);
    }

    private static AABB between(AABB a, AABB b, double k) {
        return new AABB(Mth.lerp(k, a.minX, b.minX), Mth.lerp(k, a.minY, b.minY), Mth.lerp(k, a.minZ, b.minZ), Mth.lerp(k, a.maxX, b.maxX), Mth.lerp(k, a.maxY, b.maxY), Mth.lerp(k, a.maxZ, b.maxZ));
    }

    /** Its eight corners, and not the whole box: from so far away twelve lines would hide what is in them. */
    private static void corners(Vec3 cam, AABB b, int rgb, float alpha) {
        double x = b.getXsize() * 0.27, y = b.getYsize() * 0.27, z = b.getZsize() * 0.27;
        for (int i = 0; i < 8; i++) {
            int sx = i & 1, sy = i >> 1 & 1, sz = i >> 2;
            var c = new Vec3(sx == 0 ? b.minX : b.maxX, sy == 0 ? b.minY : b.maxY, sz == 0 ? b.minZ : b.maxZ);
            int full = Light.fade(rgb, alpha), end = Light.fade(rgb, 0.25f * alpha);
            line(cam, c, c.add(sx == 0 ? x : -x, 0, 0), 0.0024, full, end);
            line(cam, c, c.add(0, sy == 0 ? y : -y, 0), 0.0024, full, end);
            line(cam, c, c.add(0, 0, sz == 0 ? z : -z), 0.0024, full, end);
        }
    }

    /** As thin from near as from far, so many parts of how far it is: {@link Light#line} is for what is as large as the land. */
    private static void line(Vec3 cam, Vec3 a, Vec3 b, double thin, int atA, int atB) {
        var side = b.subtract(a).cross(a.add(b).scale(0.5).subtract(cam));
        double l = side.length();
        if (l < 1e-7) return;
        var sa = side.scale(Math.max(0.0015, a.distanceTo(cam) * thin) / l);
        var sb = side.scale(Math.max(0.0015, b.distanceTo(cam) * thin) / l);
        Light.quad(Light.BEAM, a.add(sa), b.add(sb), b.subtract(sb), a.subtract(sa), atA, atB, atB, atA);
    }

    /** A thread from the book to the block, along which a light goes and leaves it, or comes back with it. */
    private static void thread(Going g, float partial, Vec3 cam) {
        float t = Mth.clamp((ClientBook.ticks - g.since + partial) / TIME, 0, 1);
        var home = home(g.m.entity(), partial);
        if (home == null) return;
        var there = Vec3.atCenterOf(g.m.at());
        double length = home.distanceTo(there), rise = Math.min(1.6, length * 0.03);
        float head = Motion.ease(Math.min(1, t * 2)), rest = 1 - Motion.ease((t - 0.35f) / 0.65f);
        if (g.m.back()) head = 1 - head;
        int parts = 18, rgb = g.m.back() ? Light.PALE : Light.GOLD;
        Vec3 from = null;
        int before = 0;
        for (int i = 0; i <= parts; i++) {
            double k = (double) i / parts;
            var at = home.lerp(there, k).add(0, Math.sin(k * Math.PI) * rise, 0);
            float gone = g.m.back() ? (float) k - head : head - (float) k; // how long ago the light went by
            float a = gone < 0 ? Math.max(0, 1 + gone * 9) : Math.max(0.16f, 1 - gone * 1.5f);
            int c = Light.fade(Light.mix(rgb, Light.PALE, a), a * 0.85f * rest * (float) Math.min(1, k * 6 + 0.15));
            if (from != null) line(cam, from, at, 0.0021, before, c);
            from = at;
            before = c;
        }
        var light = home.lerp(there, head).add(0, Math.sin(head * Math.PI) * rise, 0);
        float near = (float) light.distanceTo(cam);
        if (t < 0.55f) {
            Light.billboard(light, 0.008f + near * 0.007f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f));
            Light.billboard(light, 0.02f + near * 0.016f, 0, Light.DOT, Light.fade(Light.GOLD, 0.45f));
        }
        float o = Mth.clamp((t - (g.m.back() ? 0 : 0.42f)) / 0.5f, 0, 1);
        if (o > 0 && o < 1) { // where it settles, or was
            float size = 0.55f + (float) there.distanceTo(cam) * 0.012f;
            Light.billboard(there, size * (0.6f + 1.1f * o), 0, Light.RING, Light.fade(rgb, 0.8f * (1 - o)));
            Light.billboard(there, size * 1.3f, 0, Light.DOT, Light.fade(rgb, 0.5f * (1 - o)));
        }
    }

    /** Under the crosshair: how far it is, and beside it the block itself, turned as it would be, for from there it is only a few points on the screen. */
    static void pointer(GuiGraphics g, Minecraft mc, int w, int h) {
        var a = aim;
        if (a == null) return;
        var c = Component.translatable("runo.hud.far", a.far());
        if (a.hand != null && a.state == null) c.append("  ").append(Component.translatable("runo.hud.no_fit").withStyle(ChatFormatting.RED));
        Hud.center(g, mc.font, c, w / 2, h / 2 + 12, 0xFFF0C0, 0.95f);
        if (a.mine) Hud.center(g, mc.font, Component.translatable("runo.hud.take_back", Words.key(mc.options.keyAttack)), w / 2, h / 2 + 24, 0xB8AC90, 0.8f);
        if (a.state == null || a.far() < 14) return;
        int x = w / 2 - mc.font.width(c) / 2 - 20, y = h / 2 + 8;
        g.fill(x - 14, y - 14, x + 14, y + 14, 0x70140C0A);
        g.fill(x - 14, y + 13, x + 14, y + 14, 0xA0FFC94A);
        var ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 120);
        ps.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1));
        float size = ghost.cells.size() > 1 ? 9 : 13;
        ps.scale(size, size, size);
        // From a little higher, to see its top as well, and a little from the side: stairs seen from the front are a block like any other.
        var turn = Axis.XP.rotationDegrees(Mth.clamp(a.pitch, -60, 60) * 0.6f + 14).mul(Axis.YP.rotationDegrees(a.yaw + 180 + 26));
        ps.mulPose(turn);
        Lighting.setupLevel(new Matrix4f().rotation(turn)); // the light of the world, and not the one of the menus
        for (var part : ghost.cells.long2ObjectEntrySet()) {
            var at = BlockPos.of(part.getLongKey()).subtract(a.to);
            ps.pushPose();
            ps.translate(at.getX() - 0.5, at.getY() - 0.5 * ghost.cells.size(), at.getZ() - 0.5);
            mc.getBlockRenderer().renderSingleBlock(part.getValue(), ps, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, net.minecraftforge.client.model.data.ModelData.EMPTY, null);
            ps.popPose();
        }
        g.flush();
        Lighting.setupFor3DItems();
        ps.popPose();
    }

    // ---- beside the book

    /** It looks about: turns, stops, looks up. When a block goes, it is there that it looks. */
    static void peer(PoseStack ps, int entity, double t) {
        float c = (float) (t * 0.13 % 1);
        float turn = Motion.beat(c, 0.05f, 0, 0.17f, 62, 0.34f, 62, 0.45f, -28, 0.62f, -28, 0.74f, -75, 0.9f, -75, 1, 0), up = Motion.beat(c, 0.2f, 0, 0.28f, 16, 0.4f, -6, 0.66f, 12, 0.95f, 0);
        float kick = 0;
        for (var g : GOING) if (g.m.entity() == entity) kick = Math.max(kick, 1 - Mth.clamp((ClientBook.ticks - g.since + Minecraft.getInstance().getFrameTime()) / 7, 0, 1));
        ps.mulPose(Axis.YP.rotationDegrees(turn));
        ps.mulPose(Axis.ZP.rotationDegrees(up + 14 * kick));
        float k = 1 + 0.18f * kick;
        ps.scale(k, k, k);
    }
}
