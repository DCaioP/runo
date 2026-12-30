package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

/**
 * What becomes of a drawing when one of its blocks is left out, or let in again. Where it was to be, the land stays as it is: nothing is cut there and
 * nothing is put. What stood on it, or hung from it, goes along.
 *
 * @param set   what changes in the drawing: what is there again, and what held on to its neighbour and has none now
 * @param gone  the places that are no longer in it
 * @param lines its lines whose points can still be moved, as they are then
 * @param left  what is left out of it then, but for what those lines keep
 * @param many  how many of the block that was asked for, as they are counted on the bill, and {@code along} of those that go or come with it
 * @param still those that cannot come back, for they would have nothing to stand on
 */
public record Leave(BlockMap set, LongOpenHashSet gone, List<Strand> lines, Left left, int many, int along, int still) {

    /**
     * @param firm places that are not touched: those of a building that is moved, which goes whole
     * @param land the world with that drawing in it
     */
    public static Leave out(Block of, BlockMap map, LongPredicate firm, List<Strand> lines, Left left, View land) {
        LongFunction<BlockState> seen = map::get;
        var gone = going(of, map, firm, land);
        var set = new BlockMap();
        Props.keepLeaves(seen, logs(gone, seen), k -> firm.test(k) || gone.contains(k), set);
        join(land, map, set, gone);

        var rest = new Left.Making();
        rest.all(left);
        var kept = new LongOpenHashSet(); // by the line that put it there
        var before = new LongOpenHashSet();
        var after = new ArrayList<Strand>();
        for (var s : lines) {
            var out = new Left.Making();
            out.all(s.out());
            var laid = s.laid().copy();
            var had = s.had().copy();
            for (var e : s.laid().cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                var v = e.getValue();
                boolean at = map.get(k) == v;
                if (is(of, s.laid(), k, v) || at && gone.contains(k)) {
                    out.put(of, k, v);
                    laid.remove(k);
                    if (at) kept.add(k);
                } else if (at && set.get(k) != null) laid.put(k, set.get(k), false);
            }
            for (var e : s.had().cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                if (is(of, s.had(), k, e.getValue())) {
                    had.remove(k);
                    if (!before.contains(k)) rest.put(of, k, e.getValue()); // under all of them, and out as well
                } else if (map.get(k) == e.getValue() && set.get(k) != null) had.put(k, set.get(k), false);
            }
            before.addAll(s.cells());
            after.add(new Strand(s.id(), s.op(), s.flip(), s.dress().without(of), s.cells(), laid, had, out.done()));
        }
        int many = 0, along = 0;
        for (long k : gone) {
            var v = map.get(k);
            if (v.is(of)) many += items(v);
            else along += items(v);
            if (!kept.contains(k)) rest.put(of, k, v);
        }
        return new Leave(set, gone, List.copyOf(after), rest.done(), many, along, 0);
    }

    /** Where that block is, and whatever would have nothing to hold it without it. */
    private static LongOpenHashSet going(Block of, BlockMap map, LongPredicate firm, View land) {
        var going = new Long2ObjectOpenHashMap<Block>();
        for (var e : map.cells.long2ObjectEntrySet()) if (is(of, map, e.getLongKey(), e.getValue()) && !firm.test(e.getLongKey())) going.put(e.getLongKey(), of);
        Props.fall(land, map::get, firm, going);
        return new LongOpenHashSet(going.keySet());
    }

    /** What would go along with it, and how many of each, the most common first: to be told before it is done. */
    public static Map<Block, Integer> along(Block of, BlockMap map, LongPredicate firm, View land) {
        var with = new BlockMap();
        for (long k : going(of, map, firm, land)) if (!map.get(k).is(of)) with.put(k, map.get(k), false);
        var n = new LinkedHashMap<Block, Integer>();
        count(with, null).entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).forEach(e -> n.put(e.getKey(), e.getValue()));
        return n;
    }

    /** The other way round. What was drawn over a place since then stays there. */
    public static Leave back(Block of, BlockMap map, LongPredicate firm, List<Strand> lines, Left left, View land) {
        var set = new BlockMap();
        var under = left.get(of);
        // Each of them goes under what was drawn later. Only where nothing was, it is seen again.
        if (under != null) under.cells.forEach((k, v) -> {
            if (next(lines, 0, k) < 0) show(set, map, firm, land, k, v);
        });
        for (int i = 0; i < lines.size(); i++) {
            var out = lines.get(i).out().get(of);
            int from = i + 1;
            if (out != null) out.cells.forEach((k, v) -> {
                if (next(lines, from, k) < 0) show(set, map, firm, land, k, v);
            });
        }
        var not = Props.loose(land, map::get, set);
        int still = 0, many = 0, along = 0;
        for (long k : not) {
            still += items(set.get(k));
            set.remove(k);
        }
        for (var v : set.cells.values()) if (v.is(of)) many += items(v);
        else along += items(v);
        join(land, map, set, new LongOpenHashSet());

        var rest = new Left.Making();
        rest.all(left.without(of));
        var laid = new ArrayList<BlockMap>();
        var had = new ArrayList<BlockMap>();
        for (var s : lines) {
            laid.add(as(s.laid(), map, set));
            had.add(as(s.had(), map, set));
        }
        if (under != null) under.cells.forEach((k, v) -> {
            int over = next(lines, 0, k);
            if (over >= 0) lay(had.get(over), k, v);
            else if (not.contains((long) k)) rest.put(v.getBlock(), k, v); // by its own name now: what it would stand on is out by itself
        });
        var after = new ArrayList<Strand>();
        for (int i = 0; i < lines.size(); i++) {
            var s = lines.get(i);
            var out = new Left.Making();
            out.all(s.out().without(of));
            int at = i;
            var mine = s.out().get(of);
            if (mine != null) mine.cells.forEach((k, v) -> {
                if (not.contains((long) k)) {
                    out.put(v.getBlock(), k, v);
                    return;
                }
                int over = next(lines, at + 1, k);
                laid.get(at).put(k, over < 0 && set.get(k) != null ? set.get(k) : v, false);
                if (over >= 0) lay(had.get(over), k, v);
            });
            after.add(new Strand(s.id(), s.op(), s.flip(), s.dress().back(of), s.cells(), laid.get(i), had.get(i), out.done()));
        }
        return new Leave(set, new LongOpenHashSet(), List.copyOf(after), rest.done(), many, along, still);
    }

    private static boolean is(Block of, BlockMap in, long k, BlockState s) {
        return s.is(of) && !in.loose.contains(k);
    }

    /** The first of the lines from there on that has that place, or -1. */
    private static int next(List<Strand> lines, int from, long k) {
        for (int i = from; i < lines.size(); i++) if (lines.get(i).cells().contains(k)) return i;
        return -1;
    }

    private static void show(BlockMap set, BlockMap map, LongPredicate firm, View land, long k, BlockState v) {
        var at = BlockPos.of(k);
        var real = land.real(at.getX(), at.getY(), at.getZ());
        if (map.get(k) == null && !firm.test(k) && real != v && !Terrain.isOwned(land.level, at, real)) set.put(k, v, false);
    }

    private static void lay(BlockMap in, long k, BlockState v) {
        if (in.get(k) == null) in.put(k, v, false);
    }

    /** What a line keeps, where what is seen of it became something else. */
    private static BlockMap as(BlockMap kept, BlockMap map, BlockMap set) {
        var out = kept.copy();
        for (var e : kept.cells.long2ObjectEntrySet()) if (map.get(e.getLongKey()) == e.getValue() && set.get(e.getLongKey()) != null) out.put(e.getLongKey(), set.get(e.getLongKey()), false);
        return out;
    }

    /** Fences and walls look again for what they can hold on to. */
    private static void join(View land, BlockMap map, BlockMap set, LongSet gone) {
        var got = set.copy();
        for (long k : gone) got.put(k, land.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false);
        Joints.again(land, map, got);
        for (var e : got.cells.long2ObjectEntrySet()) if (!gone.contains(e.getLongKey())) set.put(e.getLongKey(), e.getValue(), false); // a fence of the world itself is nobody's to turn
    }

    static LongOpenHashSet logs(LongSet of, LongFunction<BlockState> seen) {
        var logs = new LongOpenHashSet();
        for (long k : of) {
            var s = seen.apply(k);
            if (s != null && s.is(BlockTags.LOGS)) logs.add(k);
        }
        return logs;
    }

    /** As it is counted on the bill: a door is one, and a whole slab is two. */
    public static int items(BlockState s) {
        var price = Cost.of(s);
        return price.free() ? 0 : Math.max(1, price.item().getCount());
    }

    /** How many of each there are among those places; {@code over} is what was drawn there since, and those are not counted. */
    public static Map<Block, Integer> count(BlockMap of, @Nullable BlockMap over) {
        var n = new LinkedHashMap<Block, Integer>();
        for (var e : of.cells.long2ObjectEntrySet()) {
            int by = items(e.getValue());
            if (by > 0 && (over == null || over.get(e.getLongKey()) == null)) n.merge(e.getValue().getBlock(), by, Integer::sum);
        }
        return n;
    }
}
