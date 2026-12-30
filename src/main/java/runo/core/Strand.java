package runo.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A line that was drawn, for as long as its points can still be taken and moved: until the drawing is handed over to be done.
 *
 * @param op    how it is drawn
 * @param flip  the mirror that was up then, whatever is up now
 * @param dress what its blocks became since, when others were asked for in their place
 * @param cells the places it changed in the drawing; {@code laid} what it put there and {@code had} what there was before, where there was anything
 * @param out   what it would have there, and was asked to be left out
 */
public record Strand(int id, Op op, @Nullable Flip flip, Dress dress, LongOpenHashSet cells, BlockMap laid, BlockMap had, Left out) {
    /** Lines of one drawing that can be moved. The oldest one stays as it is when there are more. */
    public static final int MOST = 16;

    /** What a stroke changes in a drawing: only what it would keep. A place that it gives back to the world is in {@code gone}, and what it gives is what was left out. */
    public interface Hand {
        Left draw(Op op, @Nullable Flip flip, Dress dress, BlockMap on, BlockMap set, LongOpenHashSet gone);
    }

    /** Draws it on a drawing, and keeps what there was. */
    public static Strand draw(int id, Op op, @Nullable Flip flip, Dress dress, BlockMap on, Hand hand) {
        var laid = new BlockMap();
        var had = new BlockMap();
        var cells = new LongOpenHashSet();
        var out = hand.draw(op, flip, dress, on, laid, cells);
        cells.addAll(laid.cells.keySet());
        out.of().values().forEach(m -> cells.addAll(m.cells.keySet())); // they are places of it all the same, whatever is done there later
        for (var it = cells.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            copy(on, had, k);
            copy(laid, on, k);
        }
        return new Strand(id, op, flip, dress, cells, laid, had, out);
    }

    /**
     * The same line after some blocks of the whole drawing became others: what it is made of, and what there would be without it.
     *
     * @param was the drawing before that, and {@code got} what changed in it
     */
    public Strand dressed(Map<Block, BlockState> with, boolean loose, BlockMap was, BlockMap got) {
        var one = Dress.NONE.then(with, loose);
        var now = dressed(one, laid, was, got);
        var under = dressed(one, had, was, got);
        return now == null && under == null ? this : new Strand(id, op, flip, now == null ? dress : dress.then(with, loose), cells, now == null ? laid : now, under == null ? had : under, out);
    }

    @Nullable
    private static BlockMap dressed(Dress one, BlockMap from, BlockMap was, BlockMap got) {
        var out = from.copy();
        boolean any = false;
        for (var e : from.cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            var s = e.getValue();
            var to = was.get(k) != s ? one.of(s, from.loose.contains(k)) : got.get(k); // where it is what is seen, it is what was made of that
            if (to == null || to == s) continue;
            out.put(k, to, false);
            any = true;
        }
        return any ? out : null;
    }

    private static void copy(BlockMap from, BlockMap to, long k) {
        var s = from.get(k);
        if (s == null) to.remove(k);
        else to.put(k, s, from.loose.contains(k));
    }

    /**
     * A drawing without one of its lines.
     *
     * @param rest    the other lines, those that came after it drawn again over what is there now
     * @param touched where something else was done to it afterwards, what that left; and {@code bare} where it was taken away
     */
    public record Taken(BlockMap map, List<Strand> rest, Strand line, BlockMap touched, LongOpenHashSet bare) {
        /** Puts it back in the drawing as it is now. What was done to it by other means stays where the line is the same. */
        public Strand lay(Op op, BlockMap on, Hand hand) {
            var s = draw(line.id, op, line.flip, line.dress, on, hand);
            for (var it = s.cells.iterator(); it.hasNext(); ) {
                long k = it.nextLong();
                if (!line.cells.contains(k) || s.laid.get(k) != line.laid.get(k)) continue;
                if (touched.get(k) != null) copy(touched, on, k);
                else if (bare.contains(k)) on.remove(k);
            }
            return s;
        }
    }

    @Nullable
    public static Taken take(BlockMap now, List<Strand> all, int id, Hand hand) {
        int at = 0;
        while (at < all.size() && all.get(at).id != id) at++;
        if (at == all.size()) return null;
        var line = all.get(at);
        var map = now.copy();
        // As it was when each of them had just been drawn, to know what else was done since.
        var was = new BlockMap();
        var cells = new LongOpenHashSet();
        for (var s : all.subList(at, all.size())) for (var it = s.cells.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            cells.add(k);
            copy(s.laid, was, k);
        }
        for (int i = all.size() - 1; i >= at; i--) for (var it = all.get(i).cells.iterator(); it.hasNext(); ) copy(all.get(i).had, map, it.nextLong());
        var rest = new ArrayList<>(all.subList(0, at));
        var after = new LongOpenHashSet();
        for (var s : all.subList(at + 1, all.size())) {
            var again = draw(s.id, s.op, s.flip, s.dress, map, hand);
            rest.add(again);
            after.addAll(again.cells);
        }
        var touched = new BlockMap();
        var bare = new LongOpenHashSet();
        for (var it = cells.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            if (now.get(k) == was.get(k)) continue;
            if (after.contains(k)) {
                if (map.get(k) == was.get(k)) copy(now, map, k);
            } else if (line.cells.contains(k)) {
                if (now.get(k) == null) bare.add(k);
                else copy(now, touched, k);
            }
        }
        return new Taken(map, List.copyOf(rest), line, touched, bare);
    }
}
