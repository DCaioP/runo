package runo.core;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import runo.Config;

import java.util.HashMap;

/** What a draft asks for: blocks by item, loose filler, energy, and what the cutting itself will bring back. */
public final class Bill {
    public final Object2IntMap<Item> need = new Object2IntOpenHashMap<>();
    public final Object2IntMap<Item> yield = new Object2IntOpenHashMap<>();
    /** Buried cells that take any filler block. */
    public int loose;
    /** The plants that bone meal could stand in for: how many of each. */
    public final Object2IntOpenHashMap<Item> grown = new Object2IntOpenHashMap<>();
    /** Things that cannot be made: no item, an owner, or no tool for them. */
    public int blocked;
    public int cuts, fills, moves;
    /** Water that is taken out: no tool is needed for it, but it goes away like the rest. */
    public int drains;
    public long energy;
    /** Places where something has to be done: what the time it takes goes by. */
    public int steps;
    /** Of those, where something is only cut, which goes by the tools; and how many blocks' worth of time they save there, or lose, when they are worse than iron. */
    private int bare;
    private double saved;

    public static Bill of(ServerLevel level, Draft draft, Rack rack, Player actor) {
        return of(level, draft, rack, actor, Layers.NONE, Gratis.NONE);
    }

    /**
     * @param before what will have been done by then: the bill is of what is left to do on that land, and what they cut is no longer there to be cut
     * @param free   where it asks for nothing. When that is everywhere the blocks are told all the same, for whoever wants to see them or to choose others
     */
    public static Bill of(ServerLevel level, Draft draft, Rack rack, Player actor, Layers before, Gratis free) {
        var b = new Bill();
        var view = new View(level, null, before);
        var drops = new HashMap<BlockState, Object2IntMap<Item>>();
        var tools = new HashMap<BlockState, java.util.Optional<ItemStack>>();
        var bites = new HashMap<BlockState, Double>();
        var at = new BlockPos.MutableBlockPos();
        for (var e : draft.map.cells.long2ObjectEntrySet()) {
            long p = e.getLongKey();
            var want = e.getValue();
            if (draft.moves.containsKey(p)) {
                b.moves++;
                b.energy += Config.MOVE.get();
                continue;
            }
            if (want == BlockMap.HOLLOW || draft.sources.contains(p)) continue;
            at.set(p);
            var there = view.real(at.getX(), at.getY(), at.getZ());
            if (there == want) continue;
            b.steps++;
            if (want == BlockMap.DRY) {
                b.drains++;
                b.energy += Config.CUT.get();
                continue;
            }
            if (Cost.onlyDries(there, want)) {
                b.drains++;
                b.energy += Config.CUT.get();
                continue;
            }
            boolean along = Cost.comesAlong(want); // the other half brings it, and only what stands there is work
            if (along && Cost.paired(there)) continue;
            boolean cut = !Terrain.isOpen(there) || want.isAir() && !there.isAir() && there.getFluidState().isEmpty();
            if (cut) {
                boolean gives = !free.cuts(p);
                var tool = tools.computeIfAbsent(there, s -> java.util.Optional.ofNullable(rack.pick(s))).orElse(gives ? null : ItemStack.EMPTY);
                if (Terrain.isOwned(level, at, there) || tool == null) {
                    b.blocked++;
                    continue;
                }
                if (gives) for (var x : drops.computeIfAbsent(there, s -> guess(level, at.immutable(), s, actor, tool)).object2IntEntrySet()) b.yield.mergeInt(x.getKey(), x.getIntValue(), Integer::sum);
                b.cuts++;
            }
            if (want.isAir() || along) {
                if (!cut) continue;
                b.energy += Config.CUT.get();
                b.bare++;
                if (!free.cuts(p)) b.saved += 1 - 1 / bites.computeIfAbsent(there, s -> s.getDestroySpeed(level, at) == 0 ? 1 : Rack.bite(tools.get(s).orElse(ItemStack.EMPTY), s));
                continue;
            }
            var price = Cost.of(want);
            if (price.impossible()) {
                b.blocked++;
                continue;
            }
            b.energy += cut ? Config.PAINT.get() : Config.PLACE.get();
            b.fills++;
            if (price.free() || !free.all() && free.puts(p)) continue;
            if (draft.map.loose.contains(p)) b.loose++;
            else if (Cost.isBorrowed(price.item())) b.need.put(price.item().getItem(), 1);
            else {
                var payer = payer(want, price);
                b.need.mergeInt(payer, price.item().getCount(), Integer::sum);
                if (payer == net.minecraft.world.item.Items.BONE_MEAL && payer != price.item().getItem()) b.grown.addTo(price.item().getItem(), 1);
            }
        }
        if (free.all()) b.energy = 0;
        return b;
    }

    // ---- while the work goes on: the bill is of what is left

    /** A block was put, and paid for. */
    void put(Item line, int n, boolean any, int cost) {
        if (any) loose = Math.max(0, loose - 1);
        else less(need, line, n);
        fills = Math.max(0, fills - 1);
        spent(cost);
    }

    /** A block was broken, and this came out of it. */
    void cut(java.util.List<ItemStack> drops, boolean only, int cost) {
        for (var d : drops) less(yield, d.getItem(), d.getCount());
        cuts = Math.max(0, cuts - 1);
        if (!only) return;
        saved -= bare == 0 ? saved : saved / bare;
        bare = Math.max(0, bare - 1);
        spent(cost);
    }

    /** All that goes away. */
    public int gone() {
        return cuts + drains;
    }

    void drained(int cost) {
        drains = Math.max(0, drains - 1);
        spent(cost);
    }

    /** The building is up: that much was paid for it. */
    void lifted() {
        moves = 0;
    }

    void spent(int cost) {
        energy = Math.max(0, energy - cost);
        steps = Math.max(0, steps - 1);
    }

    private static void less(Object2IntMap<Item> of, Item item, int n) {
        int left = of.getInt(item) - n;
        if (left > 0) of.put(item, left);
        else of.removeInt(item);
    }

    /** How long it takes, in seconds. The land remembers as fast as it did, whatever the tools are, so {@code undo} never loses for them. */
    public int seconds(Tempo t, boolean undo) {
        return (int) Math.ceil(Math.max(0, bare - (undo ? Math.max(0, saved) : saved)) / t.cutting() + Math.max(0, steps - bare) / t.placing() + (moves == 0 ? 0 : moves / t.placing() / 20 + t.lift() / 20.0));
    }

    /** On which line of the bill a block is. */
    public static Item line(BlockState want) {
        var price = Cost.of(want);
        return price.free() || price.impossible() ? Items.AIR : payer(want, price);
    }

    /** Grass is billed as dirt: that is what a survival stock holds, and grass grows back. */
    static Item payer(BlockState want, Cost.Price price) {
        var sub = Cost.substitute(want);
        return sub.isEmpty() ? price.item().getItem() : sub.getItem();
    }

    /** Average drop of a block, rounded, so a random table does not make the bill jump around. */
    private static Object2IntMap<Item> guess(ServerLevel level, BlockPos pos, BlockState s, Player actor, ItemStack tool) {
        var m = new Object2IntOpenHashMap<Item>();
        int tries = s.is(Terrain.NATURAL) ? 1 : 4;
        for (int i = 0; i < tries; i++) for (var d : Block.getDrops(s, level, pos, null, actor, tool)) m.mergeInt(d.getItem(), d.getCount(), Integer::sum);
        if (tries > 1) for (var e : m.object2IntEntrySet()) e.setValue(Math.round(e.getIntValue() / (float) tries));
        return m;
    }

    public static boolean isFiller(Item item) {
        return item != Items.AIR && Block.byItem(item).defaultBlockState().is(Terrain.FILLER);
    }

    /** Every filler block the game knows, in registry order. */
    public static Iterable<Block> fillers() {
        var tag = BuiltInRegistries.BLOCK.getTag(Terrain.FILLER);
        return tag.<Iterable<Block>>map(t -> t.stream().map(net.minecraft.core.Holder::value).toList()).orElse(java.util.List.of());
    }
}
