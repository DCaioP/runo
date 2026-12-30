package runo.core;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * What the moss leaves alone. It is said when the button goes down, and holds for the whole stroke: what is under the brush later on has no say in it.
 *
 * @param where one of the four below
 * @param of    what the block is of that the stroke began on
 * @param pairs one block for another, when that is what is done
 * @param kin   which blocks are of one family, for whoever is about to draw: it is never sent
 */
public record Mask(int where, Soil.Of of, Pairs pairs, @Nullable Family kin) {
    /** What is of the same as where it began; what is walked on; what is too steep for that; or all there is. */
    public static final int AUTO = 0, GROUND = 1, CLIFF = 2, ALL = 3, WAYS = 4;
    /** Nothing is spared. */
    public static final Mask NONE = new Mask(ALL, Soil.Of.LAND, Pairs.NONE, null);

    public Mask {
        where = Mth.clamp(where, 0, WAYS - 1);
    }

    public Mask with(Pairs pairs, @Nullable Family kin) {
        return new Mask(where, of, pairs, kin);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(where);
        buf.writeEnum(of);
    }

    public static Mask read(FriendlyByteBuf buf) {
        return new Mask(buf.readByte(), buf.readEnum(Soil.Of.class), Pairs.NONE, null);
    }
}
