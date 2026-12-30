package runo.book;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.core.Cost;
import runo.core.Rack;
import runo.core.Stock;
import runo.core.Terrain;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The hand that goes as far as the eye, while the Telurite Spyglass is in the open book and the rune was put aside for a block. It puts blocks down, takes
 * back the ones it put, and there is nothing else it can do: what is asked is not a longer arm, which would open chests and empty buckets as well, but
 * one block in one place. Within the reach of the player nothing here has a say.
 */
@Mod.EventBusSubscriber(modid = Runo.ID)
public final class FarHand {
    /** How far from where the server believes the eyes to be they may be: whoever flies is always a little ahead of what was told. */
    private static final double LAG = 6;
    /** How many of the last blocks can be taken back. */
    private static final int KEPT = 64;
    /** Ticks between one block and the next, and how many of them may come together after a hitch. The game asks every four. */
    private static final int PACE = 3, BURST = 4 * PACE;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** One place, as it was found and as it was left. */
    private record Cell(BlockPos pos, BlockState before, BlockState after) {
        /** The block that was put there and only that: what grew, or was added to by somebody, is no longer it. */
        boolean stands(BlockState now) {
            return now.getBlock() == after.getBlock() && Cost.of(now).item().getCount() == Cost.of(after).item().getCount();
        }

        /** What stays when it goes: the half it was put over, the water it was put in, or nothing. */
        BlockState without(BlockState now) {
            if (before.getBlock() == after.getBlock()) return before;
            var fluid = (now.hasProperty(BlockStateProperties.WATERLOGGED) ? now : before).getFluidState();
            return fluid.isSource() ? fluid.createLegacyBlock() : Blocks.AIR.defaultBlockState();
        }
    }

    /** What one click did. {@code paid} is what it cost, and is all that ever comes back. */
    private record Put(UUID owner, ServerLevel level, List<Cell> cells, ItemStack paid, @Nullable Put under) {
        boolean stands() {
            return cells.stream().allMatch(c -> level.isLoaded(c.pos) && c.stands(level.getBlockState(c.pos)));
        }

        GlobalPos key(Cell c) {
            return GlobalPos.of(level.dimension(), c.pos);
        }
    }

    private static final class Mine {
        final ArrayDeque<Put> put = new ArrayDeque<>();
        int next, told;
    }

    private static final Map<UUID, Mine> MINE = new HashMap<>();
    /** The last click in each place, whoever did it. */
    private static final Map<GlobalPos, Put> AT = new HashMap<>();
    /** Every place changed by the click that is being done, as they were; null while there is none. */
    @Nullable private static List<BlockSnapshot> seen;
    private static boolean refused, taking;

    private FarHand() {}

    // ---- when it is there

    /** What can be put from afar: blocks, and nothing that pours, floats or has to be written on. */
    public static boolean puts(ItemStack s) {
        var i = s.getItem();
        return i instanceof BlockItem && !(i instanceof SolidBucketItem) && !(i instanceof PlaceOnWaterBlockItem) && !(i instanceof SignItem);
    }

    /** Whether what is in the main hand leaves it free to take something back. */
    public static boolean takes(Player p) {
        return p.getMainHandItem().isEmpty() || puts(p.getMainHandItem());
    }

    private static boolean ready(ServerPlayer p, BookData d) {
        return d.open && d.bare && d.wield == Rack.HAND && d.holds(ModRegistry.SPYGLASS.get()) && p.isAlive() && !p.isSpectator();
    }

    /** What is seen from there, past the reach of the player. The client asks the same, and has to have found the same. */
    @Nullable
    public static BlockHitResult sight(Player p, Vec3 eye, float yaw, float pitch) {
        double far = Config.HAND_REACH.get();
        var dir = Vec3.directionFromRotation(pitch, yaw);
        double to = 0; // only over land that is there: to look must not bring any more of it
        while (to < far && p.level().getChunkSource().hasChunk(Mth.floor(eye.x + dir.x * (to + 2)) >> 4, Mth.floor(eye.z + dir.z * (to + 2)) >> 4)) to += 2;
        var hit = p.level().clip(new ClipContext(eye, eye.add(dir.scale(Math.min(to, far))), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        return hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(eye) <= p.getBlockReach() ? null : hit;
    }

    @Nullable
    private static BlockHitResult sight(ServerPlayer p, ToServer.Far m) {
        if (!(m.eye().distanceTo(p.getEyePosition()) <= LAG) || !Float.isFinite(m.yaw()) || !Float.isFinite(m.pitch())) return null;
        var hit = sight(p, m.eye(), m.yaw(), m.pitch());
        return hit == null || !hit.getBlockPos().equals(m.at()) || hit.getDirection() != m.face() ? null : hit;
    }

    private static Mine mine(ServerPlayer p) {
        return MINE.computeIfAbsent(p.getUUID(), k -> new Mine());
    }

    private static boolean paced(ServerPlayer p) {
        var m = mine(p);
        int now = p.server.getTickCount();
        if (m.next - now > BURST) return false;
        m.next = Math.max(m.next, now) + PACE;
        return true;
    }

    /** Why it did not happen, once a second: the button may be held down. */
    private static void refuse(ServerPlayer p, String why) {
        var m = mine(p);
        int now = p.server.getTickCount();
        if (m.told != 0 && now - m.told < 20) return;
        m.told = now;
        Grimoire.say(p, ToClient.Tone.BAD, why);
    }

    // ---- to put

    public static void put(ServerPlayer p, ToServer.Far m) {
        var d = BookStore.of(p);
        var hand = m.off() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var s = p.getItemInHand(hand);
        var level = p.serverLevel();
        if (!ready(p, d) || !puts(s) || !s.isItemEnabled(level.enabledFeatures()) || p.getCooldowns().isOnCooldown(s.getItem())) return;
        var hit = sight(p, m);
        if (hit == null || !paced(p)) return;
        float yaw = p.getYRot(), pitch = p.getXRot(), head = p.getYHeadRot();
        look(p, m.yaw(), m.pitch(), m.yaw()); // stairs and logs turn with whoever puts them, and that is how the one who asked saw it
        try {
            put(p, d, level, hand, s, hit);
        } finally {
            look(p, yaw, pitch, head);
        }
    }

    private static void look(ServerPlayer p, float yaw, float pitch, float head) {
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.setYHeadRot(head);
    }

    private static void put(ServerPlayer p, BookData d, ServerLevel level, InteractionHand hand, ItemStack s, BlockHitResult hit) {
        var where = ((BlockItem) s.getItem()).updatePlacementContext(new BlockPlaceContext(p, hand, s, hit));
        if (where == null) return;
        var to = where.getClickedPos().immutable();
        if (!level.isLoaded(to) || level.isOutsideBuildHeight(to)) return;
        var power = Grimoire.power(p, d);
        int price = Config.PLACE.get();
        if (power == null) return;
        if (power.stored() < price) {
            refuse(p, "no_energy");
            return;
        }
        // Asked of the place it goes to, and not of what is behind it: nobody touches that door, but the land around it may still have an owner.
        var asked = level.mayInteract(p, hit.getBlockPos()) && level.mayInteract(p, to) ? ForgeHooks.onRightClickBlock(p, hand, to, hit.withPosition(to)) : null;
        if (asked == null || asked.isCanceled() || asked.getUseItem() == Event.Result.DENY) {
            refuse(p, "guarded");
            return;
        }
        var held = s.copy();
        boolean eating = p.isUsingItem(), done;
        List<BlockSnapshot> places;
        seen = new ArrayList<>();
        refused = false;
        try {
            done = s.useOn(new UseOnContext(p, hand, hit)).consumesAction();
        } finally {
            places = seen;
            seen = null;
        }
        if (p.getAbilities().instabuild) s.setCount(held.getCount());
        if (!eating && p.isUsingItem()) { // what did not fit was food
            p.stopUsingItem();
            return;
        }
        if (!done || places.isEmpty()) {
            if (refused) refuse(p, "guarded");
            return;
        }
        power.pay(price);
        CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(p, hit.getBlockPos(), held);
        remember(p, level, places, held.copyWithCount(Math.max(0, held.getCount() - s.getCount())));
        Net.watching(p, new ToClient.Far(p.getId(), false, to, level.getBlockState(to)));
    }

    private static void remember(ServerPlayer p, ServerLevel level, List<BlockSnapshot> places, ItemStack paid) {
        var cells = new ArrayList<Cell>();
        for (var b : places) {
            var now = level.getBlockState(b.getPos());
            if (now != b.getReplacedBlock() && cells.stream().noneMatch(c -> c.pos.equals(b.getPos()))) cells.add(new Cell(b.getPos().immutable(), b.getReplacedBlock(), now));
        }
        if (cells.isEmpty()) return;
        Put under = null;
        for (var c : cells) {
            var old = AT.get(GlobalPos.of(level.dimension(), c.pos));
            if (old == null) continue;
            if (cells.size() == 1 && old.owner.equals(p.getUUID()) && c.before.getBlock() == c.after.getBlock()) under = old;
            else drop(old);
        }
        var put = new Put(p.getUUID(), level, List.copyOf(cells), paid, under);
        for (var c : cells) AT.put(put.key(c), put);
        var all = mine(p).put;
        all.add(put);
        if (all.size() > KEPT) forget(all.poll());
    }

    // ---- to take back

    /** Only what this hand put, only while it is what it was, and only what it cost. */
    public static void back(ServerPlayer p, ToServer.Far m) {
        var d = BookStore.of(p);
        if (!ready(p, d) || !takes(p)) return;
        var hit = sight(p, m);
        var level = p.serverLevel();
        var put = hit == null ? null : AT.get(GlobalPos.of(level.dimension(), hit.getBlockPos()));
        if (put == null || !put.owner.equals(p.getUUID()) || !paced(p)) return;
        if (!put.stands()) {
            drop(put);
            return;
        }
        for (var c : put.cells) if (Terrain.isOwned(level, c.pos, level.getBlockState(c.pos))) {
            refuse(p, "owned");
            return;
        }
        boolean pays = !put.paid.isEmpty() && !p.getAbilities().instabuild, hand = p.getMainHandItem().isEmpty();
        Stock bag = new Stock.OfPlayer(p), to = bag.give(put.paid, true) == 0 ? bag : Grimoire.stock(p, d);
        if (pays && !hand && to.give(put.paid, true) > 0) {
            refuse(p, "no_room");
            return;
        }
        for (var c : put.cells)
            if (!level.mayInteract(p, c.pos) || p.blockActionRestricted(level, c.pos, p.gameMode.getGameModeForPlayer()) || MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, c.pos, level.getBlockState(c.pos), p))) {
                refuse(p, "guarded");
                return;
            }
        if (!put.stands()) return; // whoever was asked may have done something to it
        var was = level.getBlockState(hit.getBlockPos());
        drop(put);
        take(level, put.cells);
        if (put.under != null && mine(p).put.contains(put.under)) for (var c : put.under.cells) AT.put(put.under.key(c), put.under);
        if (pays && hand) p.getInventory().setItem(p.getInventory().selected, put.paid.copy());
        else if (pays) {
            int left = to.give(put.paid, false);
            if (left > 0) p.drop(put.paid.copyWithCount(left), false);
        }
        level.levelEvent(p, LevelEvent.PARTICLES_DESTROY_BLOCK, hit.getBlockPos(), Block.getId(was));
        Net.watching(p, new ToClient.Far(p.getId(), true, hit.getBlockPos(), was));
    }

    /** All its parts go at once: the half of a door that is left alone would drop as an item. */
    private static void take(ServerLevel level, List<Cell> cells) {
        taking = true;
        try {
            var was = cells.stream().map(c -> level.getBlockState(c.pos)).toList();
            for (int i = 0; i < cells.size(); i++) level.setBlock(cells.get(i).pos, cells.get(i).without(was.get(i)), QUIET);
            for (int i = 0; i < cells.size(); i++) {
                var pos = cells.get(i).pos;
                var now = level.getBlockState(pos);
                was.get(i).updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
                now.updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
                now.updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
                level.updateNeighborsAt(pos, was.get(i).getBlock());
                level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(was.get(i)));
            }
        } finally {
            taking = false;
        }
    }

    // ---- what is remembered

    /** It is no longer to be taken back. */
    private static void forget(Put put) {
        for (var c : put.cells) AT.remove(put.key(c), put);
    }

    /** Nor what it was put over. */
    private static void drop(Put put) {
        forget(put);
        var mine = MINE.get(put.owner);
        if (mine != null) mine.put.remove(put);
    }

    /** Opened or closed, the book has nothing to take back. */
    public static void forget(UUID player) {
        var mine = MINE.remove(player);
        if (mine != null) mine.put.forEach(FarHand::forget);
    }

    /** Before anything is decided about them: a click that is refused afterwards leaves none of these behind. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onPut(BlockEvent.EntityPlaceEvent e) {
        if (seen == null) return;
        refused |= e.isCanceled();
        if (e instanceof BlockEvent.EntityMultiPlaceEvent all) seen.addAll(all.getReplacedBlockSnapshots());
        else seen.add(e.getBlockSnapshot());
    }

    /** Once something else happened to a block it belongs to the world, even if one just like it comes to the same place. */
    @SubscribeEvent
    public static void onChange(BlockEvent.NeighborNotifyEvent e) {
        if (AT.isEmpty() || seen != null || taking || !(e.getLevel() instanceof Level l)) return;
        var put = AT.get(GlobalPos.of(l.dimension(), e.getPos()));
        if (put != null && !put.stands()) for (var x = put; x != null; x = x.under) drop(x);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        forget(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent e) {
        MINE.clear();
        AT.clear();
    }
}
