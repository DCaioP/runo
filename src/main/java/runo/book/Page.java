package runo.book;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import runo.core.Op;

import java.util.List;
import java.util.Locale;

/** What can be written in the grimoire. Each page is an item until it is put in the book. */
public enum Page {
    PLUMB("plumb", null, 0, 0, 0),
    STAKE("stake", null, 0, 0, 0),
    PLAIN("rune_plain", Op.Type.PLAIN, 4, 0, 24),
    WIND("rune_wind", Op.Type.WIND, 5, 1, 24),
    SLOPE("rune_slope", Op.Type.SLOPE, 2, 0, 16),
    SPROUT("rune_sprout", Op.Type.SPROUT, 2, 0, 16),
    WELL("rune_well", Op.Type.WELL, 2, 0, 16),
    MOSS("rune_moss", Op.Type.MOSS, 3, 0, 16),
    PLATE("memory_plate", null, 12, 2, 24),
    LINK("link", null, 0, 0, 0),
    RIVER("rune_river", Op.Type.RIVER, 3, 1, 10),
    MOUNTAIN("rune_mountain", Op.Type.MOUNTAIN, 12, 4, 40),
    PEBBLE("rune_pebble", Op.Type.PEBBLE, 3, 0, 12),
    COMPASS("rune_compass", Op.Type.COMPASS, 1, 0, 5),
    TRAIL("rune_trail", Op.Type.TRAIL, 1, 0, 4),
    SEED("rune_seed", Op.Type.SEED, 4, 0, 16),
    RAIN("rune_rain", Op.Type.RAIN, 7, 2, 20),
    TIDE("rune_tide", Op.Type.TIDE, 8, 2, 32);

    public final String item;
    @Nullable public final Op.Type op;
    /** Brush size: the starting value and its limits. For the plate, when it sows; for the compass, how thick its walls are, 0 for a full shape. */
    public final int size, min, max;

    Page(String item, @Nullable Op.Type op, int size, int min, int max) {
        this.item = item;
        this.op = op;
        this.size = size;
        this.min = min;
        this.max = max;
    }

    public static final class PageItem extends Item {
        public final Page page;

        public PageItem(Page page, Properties p) {
            super(p);
            this.page = page;
        }

        /** What it does, and that it belongs in the book: out of it, a page looks like any other thing. */
        @Override
        public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
            tip.add(Component.translatable("runo.page." + page.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.GRAY));
            tip.add(Component.translatable("runo.tip.page").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Nullable
    public static Page of(ItemStack s) {
        return s.getItem() instanceof PageItem i ? i.page : null;
    }

    /** Drawn by pressing in one place and letting go in another. */
    public boolean dragsAlong() {
        return this == STAKE || this == SLOPE || this == RIVER || this == COMPASS;
    }

    /** Goes on for as long as the button is held, even in the same place: each time it does a little more. */
    public boolean wears() {
        return this == WIND || this == PEBBLE || this == RAIN;
    }

    /** Works with blocks that are picked with the other button. */
    public boolean mixes() {
        return this == MOSS || this == COMPASS || this == TRAIL || this == SEED;
    }

    /** Has a way at least that works with them. */
    public boolean picks() {
        return mixes() || this == SLOPE;
    }

    /** Drawn by grabbing a face and pulling it. */
    public boolean pulls() {
        return this == SPROUT || this == WELL || this == MOUNTAIN || this == TIDE;
    }
}
