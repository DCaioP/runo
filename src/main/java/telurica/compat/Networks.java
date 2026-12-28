package telurica.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;
import telurica.compat.ae2.Ae2;
import telurica.core.Stock;

/** The far end of a Link: an Applied Energistics 2 network when that mod is there, or any chest. */
public final class Networks {
    private static final boolean AE2 = ModList.get().isLoaded("ae2");

    private Networks() {}

    public static boolean isAccessPoint(Level level, BlockPos pos) {
        return AE2 && Ae2.isAccessPoint(level, pos);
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
        if (AE2 && Ae2.isAccessPoint(level, link.pos())) return Ae2.stock(actor, from, where, link.pos(), level);
        var be = level.getBlockEntity(link.pos());
        return be == null ? null : be.getCapability(ForgeCapabilities.ITEM_HANDLER).<Stock>map(Stock.OfHandler::new).orElse(null);
    }

    public static long energy(ServerPlayer p, GlobalPos link) {
        return energy(p, p.blockPosition(), p.level(), link);
    }

    /** Forge Energy kept inside the network, which only exists with Applied Flux. */
    public static long energy(ServerPlayer actor, BlockPos from, Level where, GlobalPos link) {
        return AE2 && stock(actor, from, where, link) instanceof Ae2.NetworkStock n ? n.energy() : 0;
    }

    public static boolean drain(ServerPlayer p, GlobalPos link, int amount) {
        return drain(p, p.blockPosition(), p.level(), link, amount);
    }

    public static boolean drain(ServerPlayer actor, BlockPos from, Level where, GlobalPos link, int amount) {
        return AE2 && stock(actor, from, where, link) instanceof Ae2.NetworkStock n && n.drain(amount);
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
