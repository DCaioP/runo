package telurica.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageHelper;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import telurica.core.Stock;
import telurica.net.Net;
import telurica.net.ToClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

/** Applied Energistics 2. This class is only touched when the mod is installed. */
public final class Ae2 {
    private record Pending(ServerPlayer player, IGrid grid, IActionSource source, Item item, Future<ICraftingPlan> plan) {}

    private static final List<Pending> PENDING = new ArrayList<>();

    private Ae2() {}

    public static boolean isAccessPoint(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof IWirelessAccessPoint;
    }

    /** Same rule as a wireless terminal: some access point of the network has to reach that place. */
    @Nullable
    public static Stock stock(ServerPlayer actor, BlockPos from, Level where, BlockPos link, Level at) {
        if (!(at.getBlockEntity(link) instanceof IWirelessAccessPoint linked) || linked.getGrid() == null) return null;
        var grid = linked.getGrid();
        for (var p : grid.getMachines(WirelessAccessPointBlockEntity.class))
            if (p.isActive() && reaches(p, from, where)) return new NetworkStock(grid, IActionSource.ofPlayer(actor, p));
        return null;
    }

    private static boolean reaches(WirelessAccessPointBlockEntity p, BlockPos from, Level where) {
        // AE Infinity Booster only teaches its cards to AE2's own terminals, so they are read here too.
        var card = String.valueOf(BuiltInRegistries.ITEM.getKey(p.getInternalInventory().getStackInSlot(0).getItem()));
        if (card.equals("aeinfinitybooster:dimension_card")) return true;
        if (p.getLevel() != where) return false;
        return card.equals("aeinfinitybooster:infinity_card") || p.getBlockPos().distSqr(from) <= p.getRange() * p.getRange();
    }

    public record NetworkStock(IGrid grid, IActionSource source) implements Stock {
        @Override
        public long count(Item item) {
            return grid.getStorageService().getCachedInventory().get(AEItemKey.of(item));
        }

        @Override
        public int take(Item item, int n) {
            return (int) StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(), AEItemKey.of(item), n, source);
        }

        @Override
        public int give(ItemStack stack, boolean simulate) {
            var key = AEItemKey.of(stack);
            if (key == null) return stack.getCount();
            return stack.getCount() - (int) StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(), key, stack.getCount(), source,
                    simulate ? Actionable.SIMULATE : Actionable.MODULATE);
        }

        /** Applied Flux keeps Forge Energy as one more thing in the storage; found by name, so it is not a dependency. */
        @Nullable
        private AEKey flux() {
            for (var e : grid.getStorageService().getCachedInventory()) {
                var k = e.getKey();
                if (k.getType().getId().getNamespace().equals("appflux") && k.getId().getPath().equals("fe")) return k;
            }
            return null;
        }

        public long energy() {
            var k = flux();
            return k == null ? 0 : grid.getStorageService().getCachedInventory().get(k);
        }

        public boolean drain(int amount) {
            var k = flux();
            var inv = grid.getStorageService().getInventory();
            if (k == null || inv.extract(k, amount, Actionable.SIMULATE, source) < amount) return false;
            return inv.extract(k, amount, Actionable.MODULATE, source) >= amount;
        }

        public boolean canCraft(Item item) {
            return grid.getCraftingService().isCraftable(AEItemKey.of(item));
        }

        public boolean craft(ServerPlayer p, Item item, long amount) {
            if (!canCraft(item) || grid.getCraftingService().isRequesting(AEItemKey.of(item))) return false;
            PENDING.add(new Pending(p, grid, source, item, grid.getCraftingService().beginCraftingCalculation(p.level(), () -> source, AEItemKey.of(item), amount, CalculationStrategy.REPORT_MISSING_ITEMS)));
            return true;
        }
    }

    /** Crafting plans are worked out on another thread; once ready they are sent to the network from here. */
    public static void tick() {
        PENDING.removeIf(o -> {
            if (!o.plan.isDone()) return false;
            boolean ok = false;
            try {
                var plan = o.plan.get();
                ok = !plan.simulation() && o.grid.getCraftingService().submitJob(plan, null, null, false, o.source).successful();
            } catch (Exception e) {
                telurica.Telurica.LOG.warn("The network could not plan {}", o.item, e);
            }
            Net.to(o.player, new ToClient.Say(Component.translatable(ok ? "telurica.say.crafting" : "telurica.say.craft_failed", new ItemStack(o.item).getHoverName()), ok ? ToClient.Tone.GOOD : ToClient.Tone.BAD));
            return true;
        });
    }
}
