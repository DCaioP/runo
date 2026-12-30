package runo.core;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What was left out of a drawing because somebody asked for it: where it would have been, by the block that was asked to be left out. What only went because
 * it would have had nothing to stand on is there with it. None of these maps is ever changed: what is different is another one.
 */
public record Left(Map<Block, BlockMap> of) {
    public static final Left NONE = new Left(Map.of());

    /** One that can still be added to, for whoever makes it. */
    static final class Making {
        private final Map<Block, BlockMap> of = new LinkedHashMap<>();

        void put(Block with, long k, net.minecraft.world.level.block.state.BlockState s) {
            of.computeIfAbsent(with, b -> new BlockMap()).put(k, s, false);
        }

        void all(Left more) {
            more.of.forEach((b, m) -> of.computeIfAbsent(b, x -> new BlockMap()).cells.putAll(m.cells));
        }

        Left done() {
            of.values().removeIf(BlockMap::isEmpty);
            return of.isEmpty() ? NONE : new Left(Collections.unmodifiableMap(of));
        }
    }

    public boolean isEmpty() {
        return of.isEmpty();
    }

    /** Places. */
    public int size() {
        int n = 0;
        for (var m : of.values()) n += m.size();
        return n;
    }

    @Nullable
    public BlockMap get(Block b) {
        return of.get(b);
    }

    public boolean contains(long k) {
        for (var m : of.values()) if (m.cells.containsKey(k)) return true;
        return false;
    }

    /** Both, one over the other. */
    public Left and(Left more) {
        if (more.isEmpty()) return this;
        if (isEmpty()) return more;
        var m = new Making();
        m.all(this);
        m.all(more);
        return m.done();
    }

    public Left without(Block b) {
        if (!of.containsKey(b)) return this;
        var m = new LinkedHashMap<>(of);
        m.remove(b);
        return m.isEmpty() ? NONE : new Left(Collections.unmodifiableMap(m));
    }

    /** The same, but for those places. */
    public Left without(LongSet places) {
        if (places.isEmpty() || isEmpty()) return this;
        var m = new Making();
        of.forEach((b, map) -> map.cells.forEach((k, s) -> {
            if (!places.contains((long) k)) m.put(b, k, s);
        }));
        return m.done();
    }

    // ---- disk

    ListTag save() {
        var l = new ListTag();
        of.forEach((b, m) -> {
            var t = m.save();
            t.putString("of", String.valueOf(BuiltInRegistries.BLOCK.getKey(b)));
            l.add(t);
        });
        return l;
    }

    static Left load(HolderGetter<Block> blocks, ListTag l) {
        var m = new Making();
        for (Tag x : l) {
            var id = ResourceLocation.tryParse(((CompoundTag) x).getString("of"));
            var b = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
            if (b == Blocks.AIR) continue; // from a mod that is no longer there
            BlockMap.load(blocks, (CompoundTag) x).cells.forEach((k, s) -> m.put(b, k, s));
        }
        return m.done();
    }
}
