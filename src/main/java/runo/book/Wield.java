package runo.book;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.core.Rack;
import runo.net.ToClient;

import java.util.function.Supplier;

/**
 * Breaking by hand with a tool that is in the book. It stays in its place there: the game finds it in the hand only while it reckons with it or breaks with it, inside of one call, and before
 * anybody else looks what was in the hand is back. Everything else is the game's own, as with any tool: how fast it goes, what drops, how it wears, whose land it is, and the tools of other mods
 * that take more than one block. It asks for no energy.
 */
@Mod.EventBusSubscriber(modid = Runo.ID)
public final class Wield {
    /** A tool that is out of its place, and what it took the place of in the hand. Of the server, and never for longer than one call. */
    private static final class Loan {
        final ServerPlayer p;
        final BookData d;
        final int slot, hand;
        final ItemStack mine, was;
        /** Whether the block may be broken was asked, or it was refused before that. */
        boolean asked;

        Loan(ServerPlayer p, BookData d, int slot) {
            this.p = p;
            this.d = d;
            this.slot = slot;
            hand = p.getInventory().selected;
            mine = p.getInventory().items.get(hand);
            var tool = d.tools.getStackInSlot(slot);
            was = tool.copy();
            d.tools.swap(slot, ItemStack.EMPTY); // it is in one place at a time
            p.getInventory().items.set(hand, tool);
        }
    }

    @Nullable private static Loan loan;
    /** The game is being asked again, with the tool in the hand: what it asks us meanwhile is its own business. The client and the server of one game each have theirs. */
    private static final ThreadLocal<Boolean> ASKING = ThreadLocal.withInitial(() -> false);

    private Wield() {}

    // ---- how fast it goes, and whether anything drops

    /** Whether somebody else has to answer, for the tool is already in the hand. */
    public static boolean asking() {
        return ASKING.get();
    }

    private static <T> T ask(Player p, ItemStack tool, Supplier<T> what) {
        var hands = p.getInventory();
        int hand = hands.selected;
        var mine = hands.items.get(hand);
        ASKING.set(true);
        hands.items.set(hand, tool);
        try {
            return what.get();
        } finally {
            hands.items.set(hand, mine);
            ASKING.set(false);
        }
    }

    /** Not reckoned here but asked of the game, with all that enchantments, potions, water and other mods make of it: it has to be the same as with the tool in the hand. */
    public static void speed(PlayerEvent.BreakSpeed e, ItemStack tool) {
        float v = ask(e.getEntity(), tool, () -> e.getEntity().getDigSpeed(e.getState(), e.getPosition().orElse(null)));
        e.setCanceled(v < 0);
        e.setNewSpeed(Math.max(0, v));
    }

    public static void harvest(PlayerEvent.HarvestCheck e, ItemStack tool) {
        e.setCanHarvest(ask(e.getEntity(), tool, () -> e.getEntity().hasCorrectToolForDrops(e.getTargetBlock())));
    }

    /** Last of all, and even over a refusal: what the others said was about something else in the hand, and they were asked again. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onSpeed(PlayerEvent.BreakSpeed e) {
        var tool = tool(e.getEntity(), e.getState());
        if (tool != null) speed(e, tool);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHarvest(PlayerEvent.HarvestCheck e) {
        var tool = tool(e.getEntity(), e.getTargetBlock());
        if (tool != null) harvest(e, tool);
    }

    /** What that player breaks it with, when it is not what is in the hand. */
    @Nullable
    private static ItemStack tool(Player who, BlockState s) {
        if (asking() || lent(who)) return null;
        var d = wielding(who);
        int i = d == null ? Rack.HAND : rack(d).wielded(d.wield, s);
        return i < 0 ? null : d.tools.getStackInSlot(i);
    }

    /** The client of the same game asks too, from its own thread. */
    private static boolean lent(Entity who) {
        var l = loan;
        return l != null && l.p == who;
    }

    /** The book of somebody who has one of its tools in the hand, or null. */
    @Nullable
    private static BookData wielding(Player who) {
        if (!(who instanceof ServerPlayer p) || p instanceof FakePlayer) return null;
        var d = BookStore.of(p);
        return d.open && d.wield != Rack.HAND && !p.isSpectator() ? d : null;
    }

    /** The one that is locked is for the works: here each has been chosen by hand. */
    private static Rack rack(BookData d) {
        return new Rack(d.tools, Rack.HAND);
    }

    // ---- breaking

    /** First of all, so that everybody else is only asked once, and with the tool in the hand. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHit(PlayerInteractEvent.LeftClickBlock e) {
        var act = e.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START ? ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                : e.getAction() == PlayerInteractEvent.LeftClickBlock.Action.STOP ? ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK : null;
        if (act == null || !(e.getEntity() instanceof ServerPlayer p) || p instanceof FakePlayer || loan != null) return;
        boolean stop = act == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK;
        var level = p.serverLevel();
        var at = e.getPos();
        var there = level.getBlockState(at);
        var d = wielding(p);
        if (stop) late(d == null ? BookStore.of(p) : d, level, at); // what it takes in the end is whatever is in the hand then
        if (d == null) return;
        if (refuses(p, d, there)) {
            e.setCanceled(true);
            p.connection.send(new ClientboundBlockUpdatePacket(level, at));
            return;
        }
        int slot = rack(d).wielded(d.wield, there);
        if (slot != d.wielded && slot >= 0) { // the others see it too
            d.wielded = slot;
            d.stamp++;
        }
        if (slot < 0 || p.getInventory().selected >= p.getInventory().items.size()) return;
        e.setCanceled(true);
        boolean asked = with(p, d, slot, () -> p.gameMode.handleBlockBreakAction(at, act, e.getFace(), level.getMaxBuildHeight(), 0));
        if (asked) d.late.remove(at); // broken or refused: if neither, it was too soon for the server, which goes on by itself and breaks it when it is time
    }

    private static void late(BookData d, ServerLevel level, BlockPos at) {
        if (d.late.size() >= 16) d.late.clear();
        d.late.removeIf(b -> level.isEmptyBlock(b));
        d.late.add(at.immutable());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRefused(PlayerInteractEvent.LeftClickBlock e) {
        if (lent(e.getEntity()) && e.isCanceled()) loan.asked = true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (loan != null) {
            if (lent(e.getPlayer())) loan.asked = true;
            return;
        }
        if (e.isCanceled() || !(e.getPlayer() instanceof ServerPlayer p) || p instanceof FakePlayer || !BookStore.of(p).late.remove(e.getPos())) return;
        var d = wielding(p);
        if (d == null) return;
        int slot = rack(d).wielded(d.wield, e.getState());
        if (refuses(p, d, e.getState())) e.setCanceled(true);
        else if (slot >= 0) {
            e.setCanceled(true);
            with(p, d, slot, () -> p.gameMode.destroyBlock(e.getPos()));
        }
    }

    /** The book never breaks a tool, not even by hand. */
    private static boolean refuses(ServerPlayer p, BookData d, BlockState there) {
        int worn = p.isCreative() || there.isAir() ? Rack.HAND : rack(d).spent(d.wield, there);
        if (worn >= 0) worn(p, d.tools.getStackInSlot(worn));
        return worn >= 0;
    }

    private static void worn(ServerPlayer p, ItemStack tool) {
        Grimoire.say(p, ToClient.Tone.BAD, "worn", tool.getHoverName());
    }

    /** Does that with the tool of the place in the hand. Whether there was an answer about the block, one or the other. */
    private static boolean with(ServerPlayer p, BookData d, int slot, Runnable what) {
        var l = loan = new Loan(p, d, slot);
        try {
            what.run();
        } finally {
            if (loan == l) back(l);
            else d.changed(); // somebody could not wait, and it may have worn since
        }
        return l.asked;
    }

    /** All in its place again. What became of the tool goes there too, whatever it is now: broken, charged, or another one that a mod put in the hand after it. */
    private static void back(Loan l) {
        loan = null;
        var hands = l.p.getInventory();
        var now = hands.items.get(l.hand);
        hands.items.set(l.hand, l.mine);
        boolean fits = now.isEmpty() || Rack.isTool(now);
        l.d.tools.swap(l.slot, fits ? now : ItemStack.EMPTY);
        if (!fits && !hands.add(now)) l.p.drop(now, false);
        if (ItemStack.matches(now, l.was)) return;
        l.d.changed();
        if (Rack.isWorn(now) && !Rack.isWorn(l.was) && !l.p.isCreative()) worn(l.p, now);
    }

    /** What is lost by dying, or left behind, is what was really in the hands. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent e) {
        if (loan != null && loan.p == e.getEntity()) back(loan);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTravel(EntityTravelToDimensionEvent e) {
        if (loan != null && loan.p == e.getEntity()) back(loan);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (loan != null && loan.p == e.getEntity()) back(loan);
    }

    // ---- the other button

    /** With a tool in the hand nobody sees what is under it: a door still opens, and the block of the bar stays where it is. The other hand does what it always did. */
    public static void use(PlayerInteractEvent e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        if (e instanceof PlayerInteractEvent.RightClickBlock b) b.setUseItem(Event.Result.DENY);
        else if (e instanceof PlayerInteractEvent.RightClickItem i) i.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (wielding(e.getEntity()) != null) use(e);
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem e) {
        if (wielding(e.getEntity()) != null) use(e);
    }
}
