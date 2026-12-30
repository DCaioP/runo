package runo.core;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Which block the moss puts in the place of which: this one becomes that one, or some of the mix. While it is in use whatever is not in it is not painted, and it is kept when it is not.
 *
 * @param to by the block that is there; {@link #MIX} for whatever is in the mix
 */
public record Pairs(boolean on, Map<Block, Block> to) {
    public static final int MOST = 32;
    /** In the place of a block, all of the mix. */
    public static final Block MIX = Blocks.AIR;
    public static final Pairs NONE = new Pairs(false, Map.of());

    public Pairs {
        to = Collections.unmodifiableMap(new LinkedHashMap<>(to));
        on &= !to.isEmpty();
    }

    /** Whether such a block can be changed for another: ground of any shape, and logs, which are never painted without being asked for. What comes in two halves cannot, for the brush could take one of them alone. */
    public static boolean can(BlockState s) {
        return (Terrain.isGround(s) || s.is(BlockTags.LOGS)) && !s.hasBlockEntity() && !Cost.paired(s) && !s.is(Terrain.IMMOVABLE);
    }

    /** Whether that one can come in its place: it is paid like any other, and it is no less of a block than what was there. */
    public static boolean can(BlockState s, BlockState into) {
        return can(s) && can(into) && Choice.can(into) && whole(s) == whole(into);
    }

    /** Whether it is a block all through, or next to it: a path is a little lower than the grass beside it, and still the ground. */
    public static boolean whole(BlockState s) {
        return Coat.whole(s) || s.is(Terrain.TOPSOIL);
    }

    /** With one more pair, or another one in the place of the one it had; {@code null} takes it out. Whoever adds one means it to be used. */
    public Pairs with(Block from, @Nullable Block into) {
        var m = new LinkedHashMap<>(to);
        if (into == null) m.remove(from);
        else if (m.containsKey(from) || m.size() < MOST) m.put(from, into);
        return new Pairs(on || into != null && !m.isEmpty(), m);
    }

    public Pairs turned(boolean on) {
        return new Pairs(on, to);
    }

    /** What becomes of it: {@link #MIX}, or null when it stays. */
    @Nullable
    public Block of(BlockState s) {
        return to.get(s.getBlock());
    }

    /** Whether there is something to paint with even when the mix is empty. */
    public boolean alone() {
        return on && to.values().stream().anyMatch(b -> b != MIX);
    }

    // ---- kept and told

    public CompoundTag save() {
        var t = new CompoundTag();
        var all = new ListTag();
        to.forEach((a, b) -> {
            var x = new CompoundTag();
            x.putString("from", BuiltInRegistries.BLOCK.getKey(a).toString());
            if (b != MIX) x.putString("to", BuiltInRegistries.BLOCK.getKey(b).toString());
            all.add(x);
        });
        t.put("all", all);
        t.putBoolean("on", on);
        return t;
    }

    /** One whose mod is gone is left out. */
    public static Pairs load(HolderGetter<Block> blocks, CompoundTag t) {
        var m = new LinkedHashMap<Block, Block>();
        for (Tag x : t.getList("all", Tag.TAG_COMPOUND)) {
            var c = (CompoundTag) x;
            var from = find(blocks, c.getString("from"));
            var to = c.contains("to") ? find(blocks, c.getString("to")) : MIX;
            if (from != null && to != null && m.size() < MOST) m.put(from, to);
        }
        return new Pairs(t.getBoolean("on"), m);
    }

    @Nullable
    private static Block find(HolderGetter<Block> blocks, String id) {
        var r = ResourceLocation.tryParse(id);
        return r == null ? null : blocks.get(ResourceKey.create(Registries.BLOCK, r)).map(h -> h.value()).filter(b -> b != Blocks.AIR).orElse(null);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(on);
        buf.writeVarInt(to.size());
        to.forEach((a, b) -> buf.writeVarInt(BuiltInRegistries.BLOCK.getId(a)).writeVarInt(BuiltInRegistries.BLOCK.getId(b)));
    }

    public static Pairs read(FriendlyByteBuf buf) {
        boolean on = buf.readBoolean();
        var m = new LinkedHashMap<Block, Block>();
        for (int n = Math.min(buf.readVarInt(), MOST); n > 0; n--) m.put(BuiltInRegistries.BLOCK.byId(buf.readVarInt()), BuiltInRegistries.BLOCK.byId(buf.readVarInt()));
        return new Pairs(on, m);
    }
}
