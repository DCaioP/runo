package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Cost;
import runo.core.Plants;
import runo.core.Terrain;

/**
 * What the attack button is about to do, for the runes that pick blocks with it: where there is paint in reach it takes that back and never picks, and it is said before the button goes down. A button that does two
 * things, and tells them apart by one block more or less to the side, puts the stairs of a roof into the mix of whoever only wanted to clean the edge of it.
 */
final class Deed {
    enum Kind {
        NONE, RUB, NEAR, PICK, DROP, FORGET
    }

    /** Where it has just taken something back, for so many ticks and as far around, there is nothing to pick: that click was meant for the paint. */
    private static final int AFTER = 60;
    @Nullable private static BlockPos rubbed;
    private static long when;
    private static Kind kind = Kind.NONE;
    @Nullable private static BlockState what;

    private Deed() {}

    static void rubbed(BlockPos at) {
        rubbed = at.immutable();
        when = ClientBook.ticks;
    }

    /** Whether the button has just been used there on the paint. */
    static boolean spent(BlockPos at, int radius) {
        return rubbed != null && ClientBook.ticks - when < AFTER && rubbed.distSqr(at) <= (radius + 1.5) * (radius + 1.5);
    }

    /** The same, for a click: whoever goes on clicking there still means the paint. */
    static boolean again(BlockPos at, int radius) {
        if (!spent(at, radius)) return false;
        when = ClientBook.ticks;
        return true;
    }

    /** Whether what the button does is done with: whoever goes elsewhere or draws again has another thing in mind. */
    static void forget() {
        rubbed = null;
        kind = Kind.NONE;
    }

    /** Once a tick, for what is said beside the pointer. */
    static void tick(@Nullable Page p) {
        kind = Kind.NONE;
        what = null;
        if (p == null || p.op == null || !Gesture.mixes(p) || Gesture.busy() || Lines.strung(p) && Lines.lit != null || ClientBook.book == null) return; // a point that is lit is what the button is for
        if (Gesture.rubs(p)) {
            kind = Kind.RUB;
            return;
        }
        if (Minecraft.getInstance().player.isShiftKeyDown()) {
            if (!ClientBook.mix().isEmpty()) kind = Kind.FORGET;
            return;
        }
        var at = Gesture.picks(p);
        if (at == null || spent(at, Gesture.rubber(p))) return;
        if (Gesture.near(p)) {
            kind = Kind.NEAR;
            return;
        }
        what = picked(Gesture.seen(at), p);
        if (what != null) kind = ClientBook.mix().contains(what) ? Kind.DROP : Kind.PICK;
    }

    /** What would be in the mix after a click on that: the server says the same, or that it will not do. */
    @Nullable
    static BlockState picked(BlockState seen, Page p) {
        boolean plant = Plants.isPlant(seen) && p == Page.SEED;
        if (!plant && p == Page.SEED) return null;
        var s = plant ? Plants.young(seen) : Cost.plain(Terrain.clean(seen));
        return Cost.of(s).impossible() || Cost.of(s).free() || !plant && !Terrain.isGround(s) || s.hasBlockEntity() ? null : s;
    }

    static Kind kind() {
        return kind;
    }

    static int color() {
        return kind == Kind.RUB ? 0xFFA08A : kind == Kind.NEAR ? 0xB8AD94 : 0xE6D8B4;
    }

    @Nullable
    static Component says() {
        var hit = Words.named("hit");
        return switch (kind) {
            case NONE -> null;
            case RUB -> Component.translatable("runo.hud.click.rub", hit);
            case NEAR -> Component.translatable("runo.hud.click.near", hit);
            case FORGET -> Component.translatable("runo.hud.click.forget", Words.named("sneak").copy().append(" + ").append(hit));
            case PICK -> Component.translatable("runo.hud.click.pick", hit, what.getBlock().getName());
            case DROP -> Component.translatable("runo.hud.click.drop", hit, what.getBlock().getName());
        };
    }
}
