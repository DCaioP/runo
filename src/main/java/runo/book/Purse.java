package runo.book;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import runo.core.Bill;
import runo.core.Cost;
import runo.core.Stock;
import runo.net.ToClient.Line;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * What there is to pay with, as one work after the other will leave it: each takes what it needs, and what it cuts and does not use is there for the next.
 * Nothing is really taken or kept apart. It is only a forecast.
 */
final class Purse {
    private final Stock bag;
    @Nullable private final Stock base;
    private final Map<Item, Long> inBag = new HashMap<>(), inBase = new HashMap<>();

    Purse(Stock bag, @Nullable Stock base) {
        this.bag = bag;
        this.base = base;
    }

    private long bag(Item i) {
        return i == Items.AIR ? 0 : inBag.computeIfAbsent(i, bag::count);
    }

    private long base(Item i) {
        return i == Items.AIR || base == null ? 0 : inBase.computeIfAbsent(i, base::count);
    }

    /** All there is of it, wherever it is. */
    long of(Item i) {
        return bag(i) + base(i);
    }

    /** Everything there is, by now. */
    Map<Item, Long> all() {
        var have = new HashMap<Item, Long>();
        bag.tell((i, n) -> have.put(i, 0L));
        if (base != null) base.tell((i, n) -> have.put(i, 0L));
        inBag.keySet().forEach(i -> have.put(i, 0L));
        inBase.keySet().forEach(i -> have.put(i, 0L));
        have.replaceAll((i, n) -> of(i));
        return have;
    }

    /** Takes that much, or as much as there is; gives what is still wanting. */
    private long take(Item i, long n) {
        if (n <= 0 || i == Items.AIR) return n;
        long a = Math.min(n, bag(i));
        if (a > 0) inBag.put(i, bag(i) - a);
        long b = Math.min(n - a, base(i));
        if (b > 0) inBase.put(i, base(i) - b);
        return n - a - b;
    }

    /** What a work asks for against what there is by then, what is missing first; and then it is spent. */
    List<Line> pay(Bill b, Predicate<Item> craftable) {
        var lines = new ArrayList<Line>();
        var cut = new HashMap<Item, Integer>();
        b.yield.forEach(cut::put);
        for (var e : b.need.object2IntEntrySet()) {
            var item = e.getKey();
            var twin = Cost.alsoPays(item);
            int fromCut = Math.min(e.getIntValue(), cut.getOrDefault(item, 0));
            if (fromCut > 0) cut.merge(item, -fromCut, Integer::sum);
            long here = bag(item) + bag(twin), there = base(item) + base(twin);
            if (item == Items.BONE_MEAL) for (var g : b.grown.object2IntEntrySet()) { // the plants themselves are used first
                long own = Math.min(g.getIntValue(), bag(g.getKey()));
                here += own;
                there += Math.min(g.getIntValue() - own, base(g.getKey()));
            }
            lines.add(new Line(new ItemStack(item), e.getIntValue(), fromCut, here, there, craftable.test(item)));
            if (Cost.isBorrowed(new ItemStack(item))) continue;
            long left = e.getIntValue() - fromCut;
            if (item == Items.BONE_MEAL) for (var g : b.grown.object2IntEntrySet()) left -= Math.min(left, g.getIntValue()) - take(g.getKey(), Math.min(left, g.getIntValue()));
            take(twin, take(item, left));
        }
        if (b.loose > 0) {
            int fromCut = 0;
            for (var e : cut.entrySet()) if (e.getValue() > 0 && Bill.isFiller(e.getKey())) fromCut += e.getValue();
            long here = 0, there = 0;
            for (var f : Bill.fillers()) {
                here += bag(f.asItem());
                there += base(f.asItem());
            }
            lines.add(new Line(ItemStack.EMPTY, b.loose, Math.min(b.loose, fromCut), here, there, false));
            long left = b.loose;
            for (var e : cut.entrySet()) if (left > 0 && e.getValue() > 0 && Bill.isFiller(e.getKey())) {
                int n = (int) Math.min(left, e.getValue());
                e.setValue(e.getValue() - n);
                left -= n;
            }
            while (left > 0) { // of what there is most, as the work does it
                Item most = null;
                for (var f : Bill.fillers()) if (of(f.asItem()) > 0 && (most == null || of(f.asItem()) > of(most))) most = f.asItem();
                if (most == null) break;
                left = take(most, left);
            }
        }
        // What is cut goes to the base when there is one, and to the bag when there is not.
        for (var e : cut.entrySet()) if (e.getValue() > 0) {
            if (base != null) inBase.put(e.getKey(), base(e.getKey()) + e.getValue());
            else inBag.put(e.getKey(), bag(e.getKey()) + e.getValue());
        }
        lines.sort((x, y) -> x.missing() != y.missing() ? Long.compare(y.missing(), x.missing()) : Integer.compare(y.need(), x.need()));
        return lines;
    }
}
