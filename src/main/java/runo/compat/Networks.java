package runo.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;
import runo.compat.ae2.Ae2;
import runo.core.Stock;

/** The far end of a Link: an Applied Energistics 2 network when that mod is there, or any chest. */
public final class Networks {
    private static final boolean AE2 = ModList.get().isLoaded("ae2");

    private Networks() {}

    /** How a link is doing, seen from where somebody is. */
    public enum Reach { NONE, CHEST, NETWORK, FAR }

    public static boolean isNetwork(Level level, BlockPos pos) {
        return AE2 && Ae2.isNetwork(level, pos);
    }

    public static Reach reach(ServerPlayer actor, BlockPos from, Level where, @Nullable GlobalPos link) {
        if (link == null) return Reach.NONE;
        var s = stock(actor, from, where, link);
        return s == null ? Reach.FAR : AE2 && s instanceof Ae2.NetworkStock ? Reach.NETWORK : Reach.CHEST;
    }

    /** The network a block belongs to, for a machine that touches it. */
    @Nullable
    public static Stock beside(ServerPlayer actor, Level level, BlockPos pos) {
        return AE2 && isNetwork(level, pos) ? Ae2.beside(actor, level, pos) : null;
    }

    /** Whether two stocks are the same network, reached in two ways. */
    public static boolean same(Stock a, Stock b) {
        return AE2 && a instanceof Ae2.NetworkStock x && b instanceof Ae2.NetworkStock y && x.grid() == y.grid();
    }

    /** What may be put in the slot of an access point, as a wireless terminal is. */
    public static void linkable(ItemLike... items) {
        if (AE2) for (var i : items) Ae2.linkable(i);
    }

    /** Null when the link is out of reach, unloaded or gone. */
    @Nullable
    public static Stock stock(ServerPlayer p, GlobalPos link) {
        return stock(p, p.blockPosition(), p.level(), link);
    }

    @Nullable
    public static Stock stock(ServerPlayer actor, BlockPos from, Level where, GlobalPos link) {
        var level = actor.server.getLevel(link.dimension());
        if (level == null || !level.isLoaded(link.pos())) return null;
        if (isNetwork(level, link.pos())) return Ae2.stock(actor, from, where, link.pos(), level);
        var be = level.getBlockEntity(link.pos());
        return be == null ? null : be.getCapability(ForgeCapabilities.ITEM_HANDLER).<Stock>map(Stock.OfHandler::new).orElse(null);
    }

    public static long energy(ServerPlayer p, GlobalPos link) {
        return energy(p, p.blockPosition(), p.level(), link);
    }

    /** Forge Energy kept inside the network, which only exists with Applied Flux. */
    public static long energy(ServerPlayer actor, BlockPos from, Level where, GlobalPos link) {
        return energy(stock(actor, from, where, link));
    }

    public static long energy(@Nullable Stock s) {
        return AE2 && s instanceof Ae2.NetworkStock n ? n.energy() : 0;
    }

    public static boolean drain(ServerPlayer p, GlobalPos link, int amount) {
        return drain(p, p.blockPosition(), p.level(), link, amount);
    }

    public static boolean drain(ServerPlayer actor, BlockPos from, Level where, GlobalPos link, int amount) {
        return drain(stock(actor, from, where, link), amount);
    }

    public static boolean drain(@Nullable Stock s, int amount) {
        return AE2 && s instanceof Ae2.NetworkStock n && n.drain(amount);
    }

    public static boolean canCraft(ServerPlayer p, GlobalPos link, Item item) {
        return AE2 && stock(p, link) instanceof Ae2.NetworkStock n && n.canCraft(item);
    }

    public static boolean craft(ServerPlayer p, GlobalPos link, Item item, long amount) {
        return AE2 && stock(p, link) instanceof Ae2.NetworkStock n && n.craft(p, item, amount);
    }

    public static void tick(MinecraftServer server) {
        if (AE2) Ae2.tick();
    }
}
