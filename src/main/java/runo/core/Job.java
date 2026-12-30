package runo.core;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;
import runo.Config;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A draft being carried out, a few blocks per tick. Cuts go from the top down and fills from the bottom up,
 * side by side, so what is cut on one side is what lands on the other.
 */
public final class Job {
    /** Why a job stands still. */
    public enum Status { WORKING, NO_MATERIAL, NO_ENERGY, NO_ROOM, NO_TOOL, AWAY }

    /** Why a block was left as it was. */
    public enum Skip { OWNED, PROTECTED, NO_ITEM, NO_SUPPORT }

    /** Ticks a block spends in the air before it lands. */
    public static final int FLIGHT = 14;
    /** Ticks a building spends in the air while it moves, with nothing to hurry it. */
    public static final int LIFT = 70;
    /** Seconds in a tick, and the most of them that are kept from ticks in which there was no time for all. */
    private static final double TICK = 1 / 20.0, KEPT = 4 * TICK;

    private record Landing(long pos, BlockState state, ItemStack paid, int cost, int due) {}

    private record Held(long dst, long src, BlockState was, BlockState becomes) {}

    /** What one tick did, for the effects. */
    public static final class Tick {
        public final List<Long> cutAt = new ArrayList<>(), fillAt = new ArrayList<>();
        public final List<BlockState> cutState = new ArrayList<>(), fillState = new ArrayList<>();
        public final LongArrayList soon = new LongArrayList();
        public boolean lifted, landed;
    }

    public final UUID id;
    public final UUID owner;
    public final String ownerName;
    @Nullable public final BlockPos monolith;
    public final boolean undo;
    public final Draft todo;
    public final Journal journal;
    /** Grows when another one is joined to it. */
    public int total;
    /** How much had been left out of it when that was counted. */
    private int leftThen;
    private final Map<BlockState, Item> swaps;
    /** On the way back: where the land is given back for nothing, and gives nothing, for that is how it was changed. */
    private final Gratis lent;

    public Status status = Status.WORKING;
    public Item missing = Items.AIR;
    public int waited, cut, placed, moved, mountainPlaced;
    /** Blocks that left for another to come in their place. The bill counts them among the ones that go, and so does what is said at the end. */
    public int traded;
    /** How much water it took out. */
    public int drained;

    /** All that went away: what was broken, what another block took the place of, and water. */
    public int gone() {
        return cut + traded + drained;
    }

    /** Put aside for want of something: the ones after it go first, unless they were drawn over it. */
    public boolean aside;
    /** It would go on, but was drawn over one that cannot. */
    public boolean kept;
    /** What there was no room for, and where it stands still. */
    public ItemStack full = ItemStack.EMPTY;
    public long stuck;
    /** How many times in a row it took its turn and got nowhere, and how much was left the last time: each time it is looked at more seldom. */
    public int vain;
    private int restThen = -1;
    /** What is left to be paid, kept up to date as it goes. Counted again now and then, for the land changes too. */
    @Nullable public Bill bill;
    public long counted;
    public int took;
    /** What is on its way to its place: no longer to be done, and not there yet. */
    public final BlockMap flying = new BlockMap();
    /** Places that are settled, and those that were given another block, since the book was last told. */
    public final LongArrayList settled = new LongArrayList();
    public final BlockMap dressed = new BlockMap();
    /** Of the works before it, those it was drawn over, and those it was not. */
    private final Map<UUID, Boolean> over = new java.util.HashMap<>();
    public final Map<Skip, Integer> skipped = new EnumMap<>(Skip.class);

    private long[] cuts, fills;
    /** Places it leaves as they are, inside of what it raises: they stay in what is to be done, for whoever draws over it, and nobody goes there. */
    private int hollows;
    /** What is still to be put that nothing else can stand in for, by its line on the bill: what is buried must not use it up. */
    private final it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<Item> exact = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<>();
    private int cutAt, fillAt;
    private boolean secondPass;
    private final LongArrayList later = new LongArrayList();
    /** Places to be dried, from the top down, once everything that keeps the water out is there; and what is left to be cut after that, for it holds water back now. */
    private final LongArrayList dry = new LongArrayList(), dams = new LongArrayList();
    private boolean open;
    /** Places that were dried: water that was still moving comes back into them, so they are looked at until it is quiet, but not forever. */
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet dried = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    private int quiet, looks;
    /** Plants and torches of a place that is to be dried: they would be washed away at once, so they come last. */
    private final LongArrayList frail = new LongArrayList();
    private static final int QUIET_FOR = 16, MOST_LOOKS = 40;
    /** Where water is to come, and how many of those places were looked at: see {@link #remember}. */
    private final LongArrayList wet = new LongArrayList();
    private int seen;
    private final ArrayDeque<Landing> air = new ArrayDeque<>();
    private final List<Held> held = new ArrayList<>();
    private long moveBill = -1;
    private int liftedAt = -1, lift = LIFT;
    /** Seconds it has to work with. A cut takes as long as its tool does, and all the rest what the hourglasses say. What was begun is finished, and what it took too much is owed to the next tick. */
    private double time;
    /** How fast the last block that was broken came out, for the tool that took it. */
    private double bite = 1;
    private int clock;

    public Job(UUID owner, String ownerName, @Nullable BlockPos monolith, Draft todo, boolean undo, Map<BlockState, Item> swaps) {
        this(UUID.randomUUID(), owner, ownerName, monolith, todo, undo, swaps, Gratis.NONE, todo.map.built(), new Journal(todo.dim));
    }

    /** What takes back what that one tells of, or, with {@code undo} off, does it again after it was taken back. */
    public Job(UUID owner, String ownerName, Draft todo, boolean undo, Journal of) {
        this(UUID.randomUUID(), owner, ownerName, null, todo, undo, of.gave, undo ? of.free.back() : Gratis.NONE, todo.map.built(), new Journal(todo.dim));
    }

    /** The same work, which had stopped, going on with what was left of it: what it did before counts, and is taken back together with the rest. */
    public Job again(Draft rest) {
        var j = new Job(id, owner, ownerName, monolith, rest, undo, swaps, lent, total, journal);
        j.leftThen = leftThen;
        j.cut = cut;
        j.placed = placed;
        j.traded = traded;
        j.drained = drained;
        j.moved = moved;
        j.mountainPlaced = mountainPlaced;
        j.skipped.putAll(skipped);
        return j;
    }

    private Job(UUID id, UUID owner, String ownerName, @Nullable BlockPos monolith, Draft todo, boolean undo, Map<BlockState, Item> swaps, Gratis lent, int total, Journal journal) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.monolith = monolith;
        this.todo = todo;
        this.undo = undo;
        this.swaps = swaps;
        this.lent = lent;
        this.total = Math.max(1, total);
        this.journal = journal;
        leftThen = todo.left.size();
        order();
    }

    private void order() {
        var c = new LongArrayList();
        var f = new LongArrayList();
        for (var e : todo.map.cells.long2ObjectEntrySet()) {
            long p = e.getLongKey();
            if (todo.isPinned(p)) continue;
            if (e.getValue() == BlockMap.HOLLOW) {
                hollows++;
                continue;
            }
            (e.getValue() == BlockMap.DRY ? dry : e.getValue().isAir() ? c : f).add(p);
            if (e.getValue().getBlock() instanceof LiquidBlock) wet.add(p);
            if (!e.getValue().isAir() && !todo.map.loose.contains(p)) exact.addTo(Bill.line(e.getValue()), Cost.of(e.getValue()).item().getCount());
        }
        cuts = c.toLongArray();
        fills = f.toLongArray();
        it.unimi.dsi.fastutil.longs.LongArrays.quickSort(cuts, (a, b) -> {
            int y = Integer.compare(BlockPos.getY(b), BlockPos.getY(a));
            return y != 0 ? y : Long.compare(sweep(a), sweep(b));
        });
        it.unimi.dsi.fastutil.longs.LongArrays.quickSort(fills, (a, b) -> {
            int k = Integer.compare(turn(todo.map.get(a)), turn(todo.map.get(b)));
            if (k != 0) return k;
            int y = Integer.compare(BlockPos.getY(a), BlockPos.getY(b));
            return y != 0 ? y : Long.compare(sweep(a), sweep(b));
        });
        dry.sort((a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
        cutAt = fillAt = 0;
    }

    /** Diagonal order inside a layer: the work rolls over the land like a wave. */
    private static long sweep(long p) {
        return (long) (BlockPos.getX(p) + BlockPos.getZ(p)) * 100_000L + BlockPos.getX(p);
    }

    /** Solid blocks first, then what hangs on them, water at the end. */
    @SuppressWarnings("deprecation")
    private static int turn(BlockState s) {
        if (s.getBlock() instanceof LiquidBlock) return 2;
        if (s.hasProperty(BlockStateProperties.HANGING)) return 1; // a lantern is as solid as a wall, but falls when what is over it is changed
        return s.blocksMotion() && !(s.getBlock() instanceof DoorBlock) && !(s.getBlock() instanceof BedBlock) ? 0 : 1;
    }

    /** Whether this was drawn over what another one is still to do: then it has to come after it. */
    public boolean over(Job other) {
        if (todo.dim != other.todo.dim) return false;
        return over.computeIfAbsent(other.id, k -> other.todo.map.meets(todo.map) || !other.flying.isEmpty() && other.flying.meets(todo.map));
    }

    /** Whether it did anything yet. */
    public boolean begun() {
        return !journal.isEmpty() || !air.isEmpty() || !held.isEmpty();
    }

    /** Whether a building of it is up in the air: it cannot be left there. */
    public boolean lifted() {
        return !held.isEmpty();
    }

    /** What it will leave, from what is in its place first to what is on its way. */
    public List<BlockMap> leaves() {
        return flying.isEmpty() ? List.of(todo.map) : List.of(todo.map, flying);
    }

    /** How a work was before something in it was changed: what was asked for in those places, those where nothing was, and what was left out. */
    public record Was(BlockMap had, long[] none, Left left) {}

    /** Other blocks in some of the places that are still to be done; gives what was asked for there before. */
    public Was dress(BlockMap with) {
        return dress(with, new long[0], todo.left);
    }

    /**
     * The same, and some places where nothing is to be done any more, or is again.
     *
     * @param none those that are not to be done, and {@code left} what is left out from then on
     */
    public Was dress(BlockMap with, long[] none, Left left) {
        var had = new BlockMap();
        var added = new LongArrayList();
        for (var e : with.cells.long2ObjectEntrySet()) {
            long p = e.getLongKey();
            var was = todo.map.get(p);
            boolean any = todo.map.loose.contains(p), free = with.loose.contains(p);
            if (was == null && todo.left.contains(p)) added.add(p); // nobody has done it, for it was left out
            else if (was == null || was.isAir() || todo.isPinned(p)) continue; // it is there already
            else {
                had.put(p, was, any);
                if (!any) exact.addTo(Bill.line(was), -Cost.of(was).item().getCount());
                if (!free) exact.addTo(Bill.line(e.getValue()), Cost.of(e.getValue()).item().getCount());
            }
            todo.map.put(p, e.getValue(), free);
            dressed.put(p, e.getValue(), free);
            settled.rem(p);
        }
        var done = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        boolean fewer = false;
        for (long p : none) {
            var was = todo.map.get(p);
            if (was == null || todo.isPinned(p)) {
                done.add(p);
                continue;
            }
            had.put(p, was, todo.map.loose.contains(p));
            settle(p);
            dressed.remove(p);
            fewer = true;
        }
        var out = todo.left;
        todo.left = left.without(done);
        if (fewer || !added.isEmpty()) orderAgain();
        todo.version++;
        bill = null;
        return new Was(had, added.toLongArray(), out);
    }

    /** From the beginning, with what there is to do now. */
    private void orderAgain() {
        exact.clear();
        later.clear();
        dry.clear();
        dams.clear();
        frail.clear();
        secondPass = open = false;
        quiet = looks = hollows = 0;
        order();
    }

    /** What it was drawn over is to be looked at again: that one is no longer what it was. */
    public void lookUnder() {
        over.clear();
    }

    /** How much there is to do in it, with what is done and without what was left out since it began. */
    public int all() {
        return Math.max(1, total - todo.left.size() + leftThen);
    }

    /** That much more, drawn over it by another one that joined it. */
    public void join(Job other) {
        int had = todo.map.built(), out = todo.left.size();
        todo.lay(other.todo);
        total += todo.map.built() - had;
        leftThen += todo.left.size() - out;
    }

    /** The place is as it is going to be. */
    private void settle(long p) {
        todo.map.remove(p);
        settled.add(p);
    }

    public int remaining() {
        return todo.map.size() - hollows + air.size();
    }

    public boolean isDone() {
        return cutAt >= cuts.length && fillAt >= fills.length && later.isEmpty() && dry.isEmpty() && dams.isEmpty() && air.isEmpty() && held.isEmpty() && todo.moves.isEmpty() && frail.isEmpty() && (dried.isEmpty() || quiet >= QUIET_FOR);
    }

    /** The block it will work on next, to keep that place loaded. */
    @Nullable
    public BlockPos next() {
        if (cutAt < cuts.length) return BlockPos.of(cuts[cutAt]);
        if (!todo.moves.isEmpty()) return BlockPos.of(todo.moves.keySet().iterator().nextLong());
        if (fillAt < fills.length) return BlockPos.of(fills[fillAt]);
        return !dry.isEmpty() ? BlockPos.of(dry.getLong(0)) : !dams.isEmpty() ? BlockPos.of(dams.getLong(0)) : null;
    }

    /** The chunks of all that is left to do, in the order in which it comes to them. */
    public LongArrayList land() {
        var all = new LongLinkedOpenHashSet();
        for (int i = cutAt; i < cuts.length; i++) all.add(ChunkPos.asLong(BlockPos.getX(cuts[i]) >> 4, BlockPos.getZ(cuts[i]) >> 4));
        todo.moves.forEach((to, m) -> {
            all.add(ChunkPos.asLong(BlockPos.of(to)));
            all.add(ChunkPos.asLong(BlockPos.of(m.src())));
        });
        for (var h : held) {
            all.add(ChunkPos.asLong(BlockPos.of(h.dst)));
            all.add(ChunkPos.asLong(BlockPos.of(h.src)));
        }
        for (int i = fillAt; i < fills.length; i++) all.add(ChunkPos.asLong(BlockPos.getX(fills[i]) >> 4, BlockPos.getZ(fills[i]) >> 4));
        for (var e : todo.map.cells.long2ObjectEntrySet()) if (e.getValue() != BlockMap.HOLLOW) all.add(ChunkPos.asLong(BlockPos.getX(e.getLongKey()) >> 4, BlockPos.getZ(e.getLongKey()) >> 4)); // what has to be dried
        return new LongArrayList(all);
    }

    /** Where it asks for nothing: going back, wherever it was done that way; and otherwise everywhere, or nowhere. */
    public Gratis gratis(boolean free) {
        return undo ? lent : free ? Gratis.ALL : Gratis.NONE;
    }

    // ---- one tick

    public Tick tick(Worker w) {
        return tick(w, Long.MAX_VALUE);
    }

    /** Goes on until its pace says that it is enough for now, or until that time, by {@link System#nanoTime()}; one block it always does, however late it is. */
    public Tick tick(Worker w, long until) {
        var t = new Tick();
        clock++;
        land(w, false);
        if (status != Status.WORKING && ++waited % 10 != 0 && status != Status.AWAY) return t; // whether the land is there costs nothing to ask
        var before = status;
        status = Status.WORKING;
        if (!remember(w, until)) return t;
        time = Math.min(time + TICK, KEPT);
        boolean moving = !todo.moves.isEmpty() || !held.isEmpty();
        while (time > 0 && status == Status.WORKING) {
            boolean any = false;
            if (cutAt < cuts.length) {
                any = true;
                if (stepCut(w, t, cuts[cutAt])) cutAt++;
                else if (fillAt >= fills.length || moving) break;
            }
            var cutStatus = status;
            boolean put = false;
            if (!moving && fillAt < fills.length && time > 0) {
                any = true;
                status = Status.WORKING;
                long p = fills[fillAt];
                var want = todo.map.loose.contains(p) ? null : todo.map.get(p);
                if (put = stepFill(w, t, p)) fillAt++;
                else if (status == Status.NO_MATERIAL && (cutAt < cuts.length && cutStatus == Status.WORKING || swap(w, false))) status = Status.WORKING; // what is cut next may be what is missing
                else if (put = undo && status == Status.NO_MATERIAL && cutAt >= cuts.length && dams.isEmpty()) { // going back asks nobody for blocks: once nothing more is to come, what there is no block for is left out
                    drop(p, Skip.NO_ITEM);
                    fillAt++;
                    status = Status.WORKING;
                } else if (put = status == Status.NO_ROOM && swap(w, true)) status = Status.WORKING;
                if (want != null && todo.map.get(p) == null) exact.addTo(Bill.line(want), -Cost.of(want).item().getCount());
            }
            if (cutStatus != Status.WORKING && !(put && cutStatus == Status.NO_ROOM)) status = cutStatus; // what is put makes room for what is cut
            if (!any || System.nanoTime() >= until) break;
        }
        if (moving && cutAt >= cuts.length && status == Status.WORKING) stepMove(w, t);
        if (!moving && cutAt >= cuts.length && fillAt >= fills.length && !later.isEmpty() && air.isEmpty()) {
            if (secondPass) {
                for (long p : later) drop(p, Skip.NO_SUPPORT);
                later.clear();
            } else {
                fills = later.toLongArray();
                later.clear();
                fillAt = 0;
                secondPass = true;
            }
        }
        if (cutAt >= cuts.length && !dams.isEmpty() && status == Status.NO_MATERIAL) openDams(); // what holds the water may be what is missing
        else if (cutAt >= cuts.length && fillAt >= fills.length && later.isEmpty() && air.isEmpty()) {
            if (quiet == 0 && looks == 0 && !frail.isEmpty() && dried.isEmpty()) dry.sort((a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
            int done = 0;
            while (done < dry.size() && time > 0 && (done == 0 || System.nanoTime() < until) && stepDry(w, t, dry.getLong(done))) done++;
            dry.removeElements(0, done); // all at once: each one by itself would move a whole lake up one place
            if (dry.isEmpty() && !dams.isEmpty()) openDams();
            else if (dry.isEmpty() && !dried.isEmpty() && quiet < QUIET_FOR) {
                if (clock % 4 == 0) lookAgain(w);
            } else if (dry.isEmpty() && !frail.isEmpty()) {
                fills = frail.toLongArray();
                frail.clear();
                fillAt = 0;
            }
        }
        for (int i = cutAt; i < Math.min(cuts.length, cutAt + Math.min(SOON, (int) Math.ceil(w.tempo().cutting() / 3))); i++) t.soon.add(cuts[i]);
        if (status == Status.WORKING) waited = 0;
        else if (before == Status.WORKING) waited = 0;
        return t;
    }

    /**
     * What stood where water is to come, before any of it does: the first that is put runs into the places beside it before their turn, and what is found there by
     * then is not what was there. False while there is more to look at.
     */
    @SuppressWarnings("deprecation")
    private boolean remember(Worker w, long until) {
        for (int n = 0; seen < wet.size(); n++, seen++) {
            if (n > 1024 && n % 256 == 0 && System.nanoTime() >= until) return false;
            long p = wet.getLong(seen);
            var pos = BlockPos.of(p);
            if (journal.before.cells.containsKey(p) || !w.level().isLoaded(pos)) continue;
            var there = w.level().getBlockState(pos);
            if (Terrain.isOpen(there) || !there.blocksMotion()) journal.before.put(p, there, false); // a wall does not wash away
        }
        return true;
    }

    private void drop(long p, Skip why) {
        settle(p);
        skipped.merge(why, 1, Integer::sum);
    }

    private boolean stop(Status s) {
        status = s;
        return false;
    }

    private boolean pay(Worker w, int amount) {
        return undo || w.power().pay(amount);
    }

    private void openDams() {
        cuts = dams.toLongArray();
        dams.clear();
        cutAt = 0;
        open = true;
        status = Status.WORKING;
    }

    /** Whether there is water beside it, in a place that is about to be walled or dried. */
    private boolean isDam(Worker w, BlockPos pos) {
        for (var d : net.minecraft.core.Direction.values()) {
            var n = pos.relative(d);
            if (!w.level().isLoaded(n) || w.level().getFluidState(n).isEmpty()) continue;
            long k = n.asLong();
            var want = todo.map.get(k);
            if (want != null && want != BlockMap.AIR || flying.cells.containsKey(k)) return true;
        }
        return false;
    }

    private void lookAgain(Worker w) {
        for (long p : dried) {
            var pos = BlockPos.of(p);
            if (!w.level().isLoaded(pos) || w.level().getFluidState(pos).isEmpty()) continue;
            dry.add(p);
            todo.map.put(p, BlockMap.DRY, false);
        }
        dry.sort((a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
        quiet = dry.isEmpty() ? quiet + 4 : 0;
        if (++looks > MOST_LOOKS) quiet = QUIET_FOR; // a river runs into it, and will go on doing so
    }

    /** Whether water has to stay away from there: two springs side by side would make a third one between them. */
    public boolean keepsDry(BlockPos pos) {
        return dried.contains(pos.asLong()) || !dry.isEmpty() && todo.map.get(pos.asLong()) == BlockMap.DRY;
    }

    /** Takes the water out, and tells nobody beside it, so what is still to be taken does not run into the place. */
    private boolean stepDry(Worker w, Tick t, long p) {
        var pos = BlockPos.of(p);
        if (!w.level().isLoaded(pos)) return stop(Status.AWAY);
        var there = w.level().getBlockState(pos);
        int broken = cut;
        if (!there.getFluidState().isEmpty()) {
            int cost = dried.contains(p) ? 0 : Config.CUT.get();
            if (!undo && w.power().stored() < cost) return stop(Status.NO_ENERGY);
            if (there.getBlock() instanceof LiquidBlock) {
                if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(w.level(), pos, there, w.actor()))) {
                    drop(p, Skip.PROTECTED);
                    return true;
                }
                if (!pay(w, cost)) return stop(Status.NO_ENERGY);
            } else if (!breakBlock(w, t, pos, there, cost)) return status == Status.WORKING;
            if (!journal.before.cells.containsKey(p)) journal.before.put(p, there, false);
            w.level().setBlock(pos, BlockMap.AIR, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            journal.after.put(p, BlockMap.AIR, false);
            time -= 1 / w.tempo().placing();
        }
        boolean first = dried.add(p);
        if (todo.map.get(p) == BlockMap.DRY) {
            settle(p);
            if (first && cut == broken) drained++; // seagrass and the like were counted as they broke
            if (first && bill != null) bill.drained(Config.CUT.get());
        } else if (bill != null) bill.spent(Config.CUT.get());
        return true;
    }

    /** True when the position is settled, one way or another. */
    private boolean stepCut(Worker w, Tick t, long p) {
        var pos = BlockPos.of(p);
        if (!w.level().isLoaded(pos)) return stop(Status.AWAY);
        var there = w.level().getBlockState(pos);
        if (there.isAir() || there.getBlock() instanceof LiquidBlock) {
            settle(p);
            return true;
        }
        if (!open && isDam(w, pos)) {
            dams.add(p);
            return true;
        }
        if (!breakBlock(w, t, pos, there, Config.CUT.get())) return status == Status.WORKING;
        settle(p);
        journal.after.put(p, BlockMap.AIR, false);
        cut++;
        time -= 1 / (w.tempo().cutting() * (undo ? Math.max(1, bite) : bite)); // the land remembers as fast as it did, whatever the tools are
        return true;
    }

    /**
     * Where the other half of that stands, which is about to go with it: half a door or half a tall plant does not stand by itself. It is written down as it is
     * now, or only this half would be known when all of it is to come back.
     */
    @Nullable
    private BlockPos twin(Worker w, BlockPos pos, BlockState there) {
        var twin = Cost.twin(there, pos);
        if (twin == null || !w.level().isLoaded(twin)) return null;
        var other = w.level().getBlockState(twin);
        if (other.getBlock() != there.getBlock() || !pos.equals(Cost.twin(other, twin))) return null;
        if (!journal.before.cells.containsKey(twin.asLong())) journal.before.put(twin.asLong(), other, false);
        return twin;
    }

    /** Breaks a block as a player with the right tool would. False when it stayed; the status says if it is worth waiting. */
    private boolean breakBlock(Worker w, Tick t, BlockPos pos, BlockState there, int cost) {
        long p = pos.asLong();
        if (Terrain.isOwned(w.level(), pos, there)) {
            drop(p, Skip.OWNED);
            return false;
        }
        boolean gratis = gratis(w.free()).cuts(p);
        var tool = gratis ? ItemStack.EMPTY : w.rack().pick(there);
        if (tool == null && !w.free()) return stop(Status.NO_TOOL);
        if (tool == null) tool = ItemStack.EMPTY; // in creative the hand breaks anything
        if (!undo && w.power().stored() < cost) return stop(Status.NO_ENERGY);
        var drops = gratis ? List.<ItemStack>of() : Block.getDrops(there, w.level(), pos, null, w.actor(), tool);
        for (var d : drops) if (w.stock().give(d, true) > 0) {
            full = d.copyWithCount(1);
            return stop(Status.NO_ROOM);
        }
        var event = new BlockEvent.BreakEvent(w.level(), pos, there, w.actor());
        if (MinecraftForge.EVENT_BUS.post(event)) {
            drop(p, Skip.PROTECTED);
            return false;
        }
        if (!pay(w, cost)) return stop(Status.NO_ENERGY);
        for (var d : drops) {
            int left = w.stock().give(d, false);
            if (left > 0) Block.popResource(w.level(), w.home(), d.copyWithCount(left)); // two drops racing for the last slot
        }
        if (bill != null) bill.cut(drops, cost > 0, cost);
        if (drops.size() == 1 && drops.get(0).getCount() == 1 && drops.get(0).getItem() instanceof net.minecraft.world.item.BlockItem) journal.gave.putIfAbsent(there, drops.get(0).getItem());
        if (!(w.actor() instanceof FakePlayer) && !undo && !gratis) {
            int xp = there.getExpDrop(w.level(), w.level().random, pos, EnchantmentHelper.getTagEnchantmentLevel(Enchantments.BLOCK_FORTUNE, tool), EnchantmentHelper.getTagEnchantmentLevel(Enchantments.SILK_TOUCH, tool));
            if (xp > 0) w.actor().giveExperiencePoints(xp);
        }
        bite = gratis || there.getDestroySpeed(w.level(), pos) == 0 ? 1 : Rack.bite(tool, there); // what goes at a touch does not ask for a tool
        if (!tool.isEmpty() && Config.TOOL_WEAR.get() && !w.actor().getAbilities().instabuild) tool.mineBlock(w.level(), there, pos, w.actor());
        if (!journal.before.cells.containsKey(p)) journal.before.put(p, there, false);
        Gratis.mark(journal.free.took(), p, gratis);
        var twin = twin(w, pos, there);
        w.level().setBlock(pos, there.getFluidState().createLegacyBlock(), 3);
        if (twin != null) journal.after.put(twin.asLong(), w.level().getBlockState(twin), false);
        t.cutAt.add(p);
        t.cutState.add(there);
        return true;
    }

    private boolean stepFill(Worker w, Tick t, long p) {
        var pos = BlockPos.of(p);
        if (!w.level().isLoaded(pos)) return stop(Status.AWAY);
        var want = todo.map.get(p);
        if (want == null) return true;
        var there = w.level().getBlockState(pos);
        if (there == want) {
            var had = journal.before.get(p); // two springs side by side make a third one between them: it came with this work, and goes with it
            if (had != null && had != want) journal.after.put(p, want, false);
            settle(p);
            return true;
        }
        if (Cost.onlyDries(there, want)) { // it does not have to be broken for that
            if (!undo && w.power().stored() < Config.CUT.get()) return stop(Status.NO_ENERGY);
            if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(w.level(), pos, there, w.actor()))) {
                drop(p, Skip.PROTECTED);
                return true;
            }
            if (!pay(w, Config.CUT.get())) return stop(Status.NO_ENERGY);
            if (!journal.before.cells.containsKey(p)) journal.before.put(p, there, false);
            w.level().setBlock(pos, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            journal.after.put(p, want, false);
            settle(p);
            drained++;
            if (bill != null) bill.drained(Config.CUT.get());
            time -= 1 / w.tempo().placing();
            return true;
        }
        var price = Cost.of(want);
        if (price.free()) {
            // The other half brings it; if it did not, this half cannot stand alone.
            settle(p);
            if (bill != null) bill.spent(0);
            return true;
        }
        boolean gratis = gratis(w.free()).puts(p), gift = undo && gratis || undo && Cost.isBorrowed(price.item()) || undo && want.canBeReplaced() && price.item().isEmpty() || undo && Terrain.isGrowth(want) && want.canBeReplaced();
        if (price.impossible() && !gift) {
            drop(p, Skip.NO_ITEM);
            return true;
        }
        if (Terrain.isOwned(w.level(), pos, there)) {
            drop(p, Skip.OWNED);
            return true;
        }
        boolean open = Terrain.isOpen(there);
        if (open && (!want.canSurvive(w.level(), pos) || Props.falls(w.level(), pos, want) && !flying.cells.containsKey(pos.below().asLong()))) {
            later.add(p);
            return true;
        }
        if (!dry.isEmpty() && !there.getFluidState().isEmpty() && turn(want) == 1 && want.getFluidState().isEmpty()) {
            dry.add(p);
            frail.add(p);
            return true;
        }
        int cost = open ? Config.PLACE.get() : Config.PAINT.get();
        if (!undo && w.power().stored() < cost) return stop(Status.NO_ENERGY);
        var found = gift || gratis ? new Found(want, ItemStack.EMPTY) : find(w.stock(), want, price, todo.map.loose.contains(p));
        var itself = open ? ItemStack.EMPTY : Cost.substitute(want);
        if (found == null && !itself.isEmpty() && there.getBlock().asItem() == itself.getItem()) found = new Found(want, itself); // dirt that turns to grass pays with what it is
        if (found == null) {
            missing = Bill.payer(want, price);
            return stop(Status.NO_MATERIAL);
        }
        if (!clearOther(w, t, want, pos)) return status == Status.WORKING;
        boolean pays = !found.item.isEmpty() && !Cost.isBorrowed(found.item);
        // With a full bag, what goes out makes room for what is broken; unless that is what pays.
        boolean first = !open && pays && w.stock().count(found.item.getItem()) >= found.item.getCount() && takeAll(w, found.item);
        if (!open) {
            if (!breakBlock(w, t, pos, there, 0)) {
                if (first) w.stock().give(found.item, false);
                return status == Status.WORKING;
            }
            traded++;
        } else if (!journal.before.cells.containsKey(p)) journal.before.put(p, there, false);
        if (!pay(w, cost)) {
            if (first) w.stock().give(found.item, false);
            return stop(Status.NO_ENERGY);
        }
        if (pays && !first) {
            if (!takeAll(w, found.item)) {
                missing = found.item.getItem();
                return stop(Status.NO_MATERIAL);
            }
        }
        Gratis.mark(journal.free.put(), p, gratis);
        air.add(new Landing(p, found.state, Cost.isBorrowed(found.item) ? ItemStack.EMPTY : found.item, cost, clock + FLIGHT));
        if (bill != null) bill.put(Bill.line(want), Cost.isBorrowed(price.item()) || undo && gratis ? 0 : price.item().getCount(), todo.map.loose.contains(p), cost);
        todo.map.remove(p);
        flying.put(p, found.state, false);
        t.fillAt.add(p);
        t.fillState.add(found.state);
        time -= 1 / w.tempo().placing();
        return true;
    }

    /**
     * A door brings its upper half with it, and that would wipe out whatever stands there: so it is broken first, and what comes out of it is kept.
     * False when it stays, and then the door cannot be there either.
     */
    private boolean clearOther(Worker w, Tick t, BlockState want, BlockPos pos) {
        var at = Cost.otherHalf(want, pos);
        if (at == null) return true;
        if (!w.level().isLoaded(at)) return stop(Status.AWAY);
        var there = w.level().getBlockState(at);
        if (Terrain.isOpen(there) || Cost.paired(there)) return true;
        if (!breakBlock(w, t, at, there, Config.CUT.get())) {
            if (status == Status.WORKING) drop(pos.asLong(), Terrain.isOwned(w.level(), at, there) ? Skip.OWNED : Skip.PROTECTED);
            return false;
        }
        journal.after.put(at.asLong(), BlockMap.AIR, false);
        cut++;
        time -= 1 / (w.tempo().cutting() * (undo ? Math.max(1, bite) : bite));
        return true;
    }

    /** All of it or nothing: when the stock changed under our feet, the half that came goes back. */
    private static boolean takeAll(Worker w, ItemStack what) {
        int got = w.stock().take(what.getItem(), what.getCount());
        if (got >= what.getCount()) return true;
        if (got > 0) w.stock().give(what.copyWithCount(got), false);
        return false;
    }

    private static final int AHEAD = 4096;
    /** Most of the blocks to be cut next that whoever watches is told about, at each tick: a fast work would send a list of hundreds, again and again. */
    private static final int SOON = 120;

    /**
     * Something is missing: a block further on that takes the place of another, and can be paid for, goes first, for what comes out of there may be just that.
     * Or, {@code open}, there is no room for what comes out: one that goes into an empty place is first, and leaves some.
     */
    private boolean swap(Worker w, boolean open) {
        var front = todo.map.get(fills[fillAt]);
        for (int i = fillAt + 1; i < Math.min(fills.length, fillAt + AHEAD); i++) {
            long p = fills[i];
            var pos = BlockPos.of(p);
            var want = todo.map.get(p);
            if (want == null || !w.level().isLoaded(pos)) continue;
            var there = w.level().getBlockState(pos);
            if (Terrain.isOpen(there) != open || there == want || Terrain.isOwned(w.level(), pos, there)) continue;
            if (open && (front != null && turn(want) > turn(front) || want.getBlock() instanceof FallingBlock && FallingBlock.isFree(w.level().getBlockState(pos.below())) || !want.canSurvive(w.level(), pos))) continue;
            var price = Cost.of(want);
            if (price.free() || price.impossible() || find(w.stock(), want, price, todo.map.loose.contains(p)) == null) continue;
            fills[i] = fills[fillAt];
            fills[fillAt] = p;
            return true;
        }
        return false;
    }

    private record Found(BlockState state, ItemStack item) {}

    @Nullable
    private Found find(Stock stock, BlockState want, Cost.Price price, boolean loose) {
        boolean spare = !loose || spare(stock, want) > 0;
        if (spare && stock.count(price.item().getItem()) >= price.item().getCount()) return new Found(want, price.item());
        var swap = swaps.get(want);
        if (spare && swap != null && stock.count(swap) > 0) return new Found(want, new ItemStack(swap));
        var sub = Cost.substitute(want);
        if (spare && !sub.isEmpty() && stock.count(sub.getItem()) > 0) return new Found(want, sub);
        if (!loose) return null;
        Block best = null;
        long most = 0;
        boolean free = false;
        for (var b : Bill.fillers()) {
            long n = b.asItem() == Items.AIR ? 0 : stock.count(b.asItem());
            if (n == 0) continue;
            long left = Math.min(n, spare(stock, b.defaultBlockState()));
            if (free ? left > most : left > 0 || n > most) { // with nothing to spare, better to go on for as long as it lasts
                free |= left > 0;
                most = free ? left : n;
                best = b;
            }
        }
        return best == null ? null : new Found(best.defaultBlockState(), new ItemStack(best));
    }

    /** How much of what pays for a block would be left over after everything that has to be made of just that. */
    private long spare(Stock stock, BlockState of) {
        var line = Bill.line(of);
        var twin = Cost.alsoPays(line);
        return stock.count(line) + (twin == Items.AIR ? 0 : stock.count(twin)) - exact.getInt(line);
    }

    /** Puts down what is in the air; {@code now} forces it, when the job stops. */
    private void land(Worker w, boolean now) {
        while (!air.isEmpty() && (now || air.peek().due <= clock)) {
            var l = air.poll();
            var pos = BlockPos.of(l.pos);
            flying.remove(l.pos);
            settled.add(l.pos);
            if (!w.level().isLoaded(pos)) {
                refund(w, l);
                continue;
            }
            var there = w.level().getBlockState(pos);
            if (!Terrain.isOpen(there)) {
                refund(w, l);
                continue;
            }
            var twin = twin(w, pos, there);
            var snap = BlockSnapshot.create(w.level().dimension(), w.level(), pos);
            var state = Block.updateFromNeighbourShapes(l.state, w.level(), pos);
            if (state.isAir()) state = l.state;
            w.level().setBlock(pos, l.state.getBlock() instanceof LeavesBlock || l.state.getBlock() instanceof LiquidBlock ? l.state : state, 3);
            if (ForgeEventFactory.onBlockPlace(w.actor(), snap, Direction.UP)) {
                snap.restore(true, false);
                refund(w, l);
                skipped.merge(Skip.PROTECTED, 1, Integer::sum);
                continue;
            }
            if (l.state.getBlock() instanceof DoorBlock || l.state.getBlock() instanceof BedBlock || l.state.getBlock() instanceof DoublePlantBlock)
                l.state.getBlock().setPlacedBy(w.level(), pos, l.state, w.actor(), l.paid);
            if (twin != null) journal.after.put(twin.asLong(), w.level().getBlockState(twin), false);
            journal.after.put(l.pos, l.state, false);
            var along = Cost.otherHalf(l.state, pos); // it took the place of something, which has to come back there
            if (along != null && journal.after.cells.containsKey(along.asLong())) journal.after.put(along.asLong(), w.level().getBlockState(along), false);
            placed++;
            carryUp(w.level(), pos);
        }
    }

    /** Rising ground takes whoever stands there with it, instead of burying them. */
    private static void carryUp(ServerLevel level, BlockPos pos) {
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) return;
        for (var e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), x -> !x.isSpectator() && !x.noPhysics && !x.isPassenger())) {
            double top = pos.getY() + shape.max(Direction.Axis.Y);
            if (e.getY() >= top - 1e-4) continue;
            for (int up = 0; up < 24; up++) {
                double by = top + up - e.getY();
                if (!level.noCollision(e, e.getBoundingBox().move(0, by, 0))) continue;
                e.teleportTo(e.getX(), top + up, e.getZ());
                e.resetFallDistance();
                break;
            }
        }
    }

    private void refund(Worker w, Landing l) {
        if (!l.paid.isEmpty()) {
            int left = w.stock().give(l.paid, false);
            if (left > 0) Block.popResource(w.level(), w.home(), l.paid.copyWithCount(left));
        }
    }

    // ---- moving a building: pay, lift it whole, let it down

    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private void stepMove(Worker w, Tick t) {
        if (liftedAt >= 0) {
            if (clock - liftedAt >= lift) {
                letDown(w);
                t.landed = true;
            }
            return;
        }
        if (moveBill < 0) moveBill = undo ? 0 : (long) todo.moves.size() * Config.MOVE.get();
        int slice = (int) Math.min(moveBill, Math.max(1000, (long) (w.tempo().placing() * Config.MOVE.get())));
        if (slice > 0) {
            if (!w.power().pay(slice)) {
                stop(Status.NO_ENERGY);
                return;
            }
            moveBill -= slice;
            if (bill != null) bill.energy = Math.max(0, bill.energy - slice);
            if (moveBill > 0) return;
        }
        for (var e : todo.moves.long2ObjectEntrySet())
            if (!w.level().isLoaded(BlockPos.of(e.getLongKey())) || !w.level().isLoaded(BlockPos.of(e.getValue().src()))) {
                stop(Status.AWAY);
                return;
            }
        lift(w);
        liftedAt = clock;
        lift = w.tempo().lift(); // whoever watches is told now how long it will be up there
        t.lifted = true;
    }

    private void lift(Worker w) {
        for (var e : todo.moves.long2ObjectEntrySet()) {
            var m = e.getValue();
            var src = BlockPos.of(m.src());
            var dst = BlockPos.of(e.getLongKey());
            var was = w.level().getBlockState(src);
            if (was.isAir()) continue;
            if (Terrain.isOwned(w.level(), src, was)) {
                skipped.merge(Skip.OWNED, 1, Integer::sum);
                continue;
            }
            var there = w.level().getBlockState(dst);
            boolean free = Terrain.isOpen(there) || todo.sources.contains(dst.asLong());
            if (!free || MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(w.level(), src, was, w.actor()))) {
                skipped.merge(free ? Skip.PROTECTED : Skip.OWNED, 1, Integer::sum);
                continue;
            }
            held.add(new Held(dst.asLong(), src.asLong(), was, Plan.turn(was, m.rot(), m.mirror())));
        }
        for (var h : held) w.level().setBlock(BlockPos.of(h.src), BlockMap.AIR, QUIET);
        for (long p : todo.moves.keySet()) settle(p);
        for (long p : todo.sources) settle(p);
        for (var h : held) flying.put(h.dst, h.becomes, false);
        if (bill != null) bill.lifted();
        for (var h : held) {
            var m = todo.moves.get(h.dst);
            // Back again: the mirror undoes itself, and the turn goes the other way round.
            var back = m.mirror() == Mirror.NONE ? inverse(m.rot()) : m.rot();
            journal.movedBack.addMove(h.src, new Draft.Move(h.dst, back, m.mirror()));
            journal.movedBack.map.put(h.dst, BlockMap.AIR, false);
        }
        for (var h : held) journal.movedBack.map.put(h.src, h.was, false);
        todo.moves.clear();
        todo.sources.clear();
    }

    private static Rotation inverse(Rotation r) {
        return r == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : r == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : r;
    }

    private void letDown(Worker w) {
        for (var h : held) {
            var pos = BlockPos.of(h.dst);
            var there = w.level().getBlockState(pos);
            var snap = BlockSnapshot.create(w.level().dimension(), w.level(), pos);
            boolean ok = Terrain.isOpen(there) && w.level().setBlock(pos, h.becomes, QUIET);
            if (ok && ForgeEventFactory.onBlockPlace(w.actor(), snap, Direction.UP)) {
                snap.restore(true, false);
                ok = false;
            }
            if (!ok) { // someone took the place meanwhile: the block goes to the stock, never lost
                var back = Cost.of(h.was).item();
                if (!back.isEmpty() && w.stock().give(back, false) > 0) Block.popResource(w.level(), w.home(), back);
                skipped.merge(Skip.PROTECTED, 1, Integer::sum);
            } else moved++;
        }
        for (var h : held)
            for (long p : new long[]{h.dst, h.src}) {
                var pos = BlockPos.of(p);
                w.level().blockUpdated(pos, w.level().getBlockState(pos).getBlock());
            }
        for (var h : held) carryUp(w.level(), BlockPos.of(h.dst));
        for (var h : held) flying.remove(h.dst);
        held.clear();
        liftedAt = -1;
    }

    /** Blocks in the air right now, for the client's lifted building. */
    public BlockMap heldBlocks() {
        var m = new BlockMap();
        for (var h : held) m.put(h.src, h.was, false);
        return m;
    }

    /** Ticks it will be in the air. */
    public int lift() {
        return lift;
    }

    /** How the lifted building turns, read from the way back. */
    public Rotation liftTurn(Draft.Move back) {
        return back.mirror() == Mirror.NONE ? inverse(back.rot()) : back.rot();
    }

    public long anyHeldDestination() {
        return held.isEmpty() ? 0 : held.get(0).dst;
    }

    public long anyHeldSource() {
        return held.isEmpty() ? 0 : held.get(0).src;
    }

    /** Stops, for good or for a while: whatever is in the air lands, and what is left is only the drawing. */
    public Draft stopAndReturn(Worker w) {
        land(w, true);
        if (!held.isEmpty()) letDown(w);
        return todo;
    }

    /** Lets the others go first. What it stood still at is remembered, to be looked at again. */
    public void putAside(Worker w) {
        var why = status;
        var at = next();
        stuck = at == null ? 0 : at.asLong();
        stopAndReturn(w);
        status = why;
        aside = true;
        vain = restThen == remaining() ? vain + 1 : 0;
        restThen = remaining();
        waited = 0;
    }

    /** Tries again. */
    public void takeUp() {
        aside = false;
        status = Status.WORKING;
        waited = 0;
    }

    // ---- disk

    public CompoundTag save() {
        var t = new CompoundTag();
        t.putUUID("id", id);
        t.putUUID("owner", owner);
        t.putString("name", ownerName);
        if (monolith != null) t.putLong("monolith", monolith.asLong());
        t.putBoolean("undo", undo);
        t.putInt("total", total);
        t.putInt("leftThen", leftThen);
        t.put("todo", todo.save());
        t.putIntArray("count", new int[]{cut, placed, moved, mountainPlaced, traded, drained});
        var l = new ListTag();
        for (var a : air) {
            var c = new CompoundTag();
            c.putLong("p", a.pos);
            c.put("s", NbtUtils.writeBlockState(a.state));
            c.put("i", a.paid.save(new CompoundTag()));
            l.add(c);
        }
        t.put("air", l);
        var h = new ListTag();
        for (var a : held) {
            var c = new CompoundTag();
            c.putLong("d", a.dst);
            c.putLong("o", a.src);
            c.put("w", NbtUtils.writeBlockState(a.was));
            c.put("b", NbtUtils.writeBlockState(a.becomes));
            h.add(c);
        }
        t.put("held", h);
        var s = new ListTag();
        swaps.forEach((k, v) -> {
            var c = new CompoundTag();
            c.put("s", NbtUtils.writeBlockState(k));
            c.putString("i", String.valueOf(BuiltInRegistries.ITEM.getKey(v)));
            s.add(c);
        });
        t.put("swaps", s);
        if (!lent.took().isEmpty() || !lent.put().isEmpty()) t.put("lent", lent.save());
        if (aside) {
            t.putByte("aside", (byte) status.ordinal());
            t.putString("missing", String.valueOf(BuiltInRegistries.ITEM.getKey(missing)));
            t.putLong("stuck", stuck);
            if (!full.isEmpty()) t.put("full", full.save(new CompoundTag()));
        }
        return t;
    }

    @Nullable
    public static Job load(HolderGetter<Block> blocks, CompoundTag t) {
        var d = Draft.load(blocks, t.getCompound("todo"));
        if (d == null) return null;
        var swaps = new java.util.HashMap<BlockState, Item>();
        for (Tag x : t.getList("swaps", Tag.TAG_COMPOUND)) {
            var id = ResourceLocation.tryParse(((CompoundTag) x).getString("i"));
            if (id != null) swaps.put(NbtUtils.readBlockState(blocks, ((CompoundTag) x).getCompound("s")), BuiltInRegistries.ITEM.get(id));
        }
        var j = new Job(t.getUUID("id"), t.getUUID("owner"), t.getString("name"), t.contains("monolith") ? BlockPos.of(t.getLong("monolith")) : null, d, t.getBoolean("undo"), swaps, Gratis.load(t.getCompound("lent")), t.getInt("total"), new Journal(d.dim));
        j.leftThen = t.getInt("leftThen");
        int[] n = t.getIntArray("count");
        if (n.length >= 4) {
            j.cut = n[0];
            j.placed = n[1];
            j.moved = n[2];
            j.mountainPlaced = n[3];
            if (n.length > 4) j.traded = n[4];
            if (n.length > 5) j.drained = n[5];
        }
        for (Tag x : t.getList("air", Tag.TAG_COMPOUND)) {
            var c = (CompoundTag) x;
            j.air.add(new Landing(c.getLong("p"), NbtUtils.readBlockState(blocks, c.getCompound("s")), ItemStack.of(c.getCompound("i")), 0, 0));
        }
        for (Tag x : t.getList("held", Tag.TAG_COMPOUND)) {
            var c = (CompoundTag) x;
            j.held.add(new Held(c.getLong("d"), c.getLong("o"), NbtUtils.readBlockState(blocks, c.getCompound("w")), NbtUtils.readBlockState(blocks, c.getCompound("b"))));
        }
        for (var l : j.air) j.flying.put(l.pos, l.state, false);
        for (var h : j.held) j.flying.put(h.dst, h.becomes, false);
        if (t.contains("aside")) {
            j.aside = true;
            j.status = Status.values()[Math.min(t.getByte("aside"), Status.values().length - 1)];
            var id = ResourceLocation.tryParse(t.getString("missing"));
            if (id != null) j.missing = BuiltInRegistries.ITEM.get(id);
            j.stuck = t.getLong("stuck");
            j.full = ItemStack.of(t.getCompound("full"));
        }
        if (!j.held.isEmpty()) {
            j.liftedAt = 0;
            j.clock = LIFT;
        }
        return j;
    }
}
