package runo.core;

import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Works that are still to be done, one over the other, the last one on top. With the world under them, this is the land as it will be once all of them are
 * over: what is drawn next is drawn on that, and not on what is about to go.
 */
public final class Layers {
    public static final Layers NONE = new Layers(List.of());
    private final List<BlockMap> maps;

    public Layers(List<BlockMap> maps) {
        this.maps = maps;
    }

    public boolean isEmpty() {
        return maps.isEmpty();
    }

    /** What will be there, or null where none of them has anything to do. */
    @Nullable
    public BlockState get(long pos) {
        for (int i = maps.size() - 1; i >= 0; i--) {
            var s = maps.get(i).get(pos);
            if (s != null && s != BlockMap.HOLLOW) return s == BlockMap.DRY ? BlockMap.AIR : s;
        }
        return null;
    }

    public boolean isHollowed() {
        for (var m : maps) if (m.isHollowed()) return true;
        return false;
    }

    /** Whether that place is inside of what one of them raises with nothing in it. */
    public boolean isHollow(long pos) {
        for (int i = maps.size() - 1; i >= 0; i--) {
            var s = maps.get(i).get(pos);
            if (s != null) return s == BlockMap.HOLLOW;
        }
        return false;
    }
}
