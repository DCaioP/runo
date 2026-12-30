package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.book.Works;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Job;
import runo.core.Rack;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The clock on real works: some three thousand blocks cut, placed, painted and both at once, with a netherite book and ten hourglasses. What the screen promises is one thing, and how many come out is another. */
final class HasteScene {
    private HasteScene() {}

    /** How much of the work was done at the end of each tick. */
    @Mod.EventBusSubscriber(modid = "runo_playtest", value = Dist.CLIENT)
    static final class Clock {
        @Nullable private static volatile Job of;
        private static final List<int[]> DONE = new ArrayList<>();
        private static long began, last;

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void tick(TickEvent.ServerTickEvent e) {
            var j = of;
            if (e.phase != TickEvent.Phase.END || j == null) return;
            DONE.add(new int[]{j.cut, j.placed});
            last = System.nanoTime();
        }
    }

    private static ItemStack good(Item i) {
        var s = new ItemStack(i);
        s.enchant(Enchantments.BLOCK_EFFICIENCY, 5);
        s.getOrCreateTag().putBoolean("Unbreakable", true); // three thousand blocks are more than one lasts
        return s;
    }

    /** Two chests in one, with that in it, and the book tied to them. */
    private static void store(Item what, int n) {
        var c = new BlockPos(-14, Land.height(-14, -24) + 1, -24); // beside the widest of the works, not on it
        server(() -> {
            for (int i = 0; i < 2; i++) {
                level().setBlock(c.east(i), Blocks.AIR.defaultBlockState(), 2);
                level().setBlock(c.east(i), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, i == 0 ? ChestType.LEFT : ChestType.RIGHT), 2);
                if (level().getBlockEntity(c.east(i)) instanceof ChestBlockEntity b) for (int k = 0; k < 27; k++) if ((i * 27 + k) * 64 < n) b.setItem(k, new ItemStack(what, 64));
            }
            data().link = GlobalPos.of(level().dimension(), c);
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, ItemStack.EMPTY);
            data().changed();
        });
    }

    private interface Drawing {
        @Nullable
        BlockState at(int x, int up, int z);
    }

    /** Draws it over the land there, {@code up} counted from its surface, gives the order with the key, and times all of it. */
    static double time(String name, int wide, int from, int to, Drawing what) {
        double rate = once(name, wide, from, to, what, false);
        once(name, wide, from, to, what, true);
        return rate;
    }

    /** To be measured, or to be seen: a picture stops the game for longer than any of this. */
    private static double once(String name, int wide, int from, int to, Drawing what, boolean seen) {
        var draft = new Draft(level().dimension());
        server(() -> {
            for (int x = -wide / 2; x < wide / 2; x++) for (int z = -wide / 2; z < wide / 2; z++) {
                level().setBlock(new BlockPos(x, Land.height(x, z) + 1, z), Blocks.AIR.defaultBlockState(), 2); // a flower would be one more to break
                for (int up = from; up <= to; up++) {
                    var s = what.at(x, up, z);
                    if (s != null) draft.map.put(BlockPos.asLong(x, Land.height(x, z) + up, z), s, false);
                }
            }
            runo.book.BookItem.setEnergy(me().getInventory().getItem(0), Integer.MAX_VALUE); // some thirty thousand blocks are more than one battery
            data().drafts[0] = draft;
            draft.version++;
            data().fresh();
        });
        int all = draft.map.size();
        var said = server(() -> runo.book.Grimoire.worker(me(), false).tempo());
        rest(30);
        Clock.DONE.clear();
        FinaleScene.Frames.start();
        long pressed = level().getGameTime(), at = System.nanoTime();
        tap(code("key.runo.execute"));
        until(40, () -> server(() -> {
            if (Clock.of == null) Clock.of = Works.of(level().getServer()).byBook(me().getUUID());
            return Clock.of != null;
        }));
        long began = level().getGameTime();
        check(name + ": it begins", Clock.of != null, "no work");
        if (seen) film("haste-" + name, 4, 4);
        check(name + ": it ends", finish(2400), "still working");
        Clock.of = null;
        var frames = FinaleScene.Frames.stop();
        check(name + ": all of it is done", drawn() == 0, drawn() + " left");
        var done = List.copyOf(Clock.DONE);
        int end = 0, most = 0;
        for (int i = 0; i < done.size(); i++) if (done.get(i)[0] + done.get(i)[1] > (end == 0 ? 0 : done.get(end - 1)[0] + done.get(end - 1)[1])) end = i + 1;
        for (int i = 20; i < done.size(); i++) most = Math.max(most, done.get(i)[0] + done.get(i)[1] - done.get(i - 20)[0] - done.get(i - 20)[1]);
        double rate = all * 20.0 / Math.max(1, end), real = (Clock.last - at) / 1e9;
        if (!seen) System.out.println(String.format(Locale.ROOT, "[haste] %s: %d blocks, the book says %s; %d ticks from the first to the last, %.0f a second, at best %d in one; %d ticks from the key to the first; %.2f s of real time, %.1f ticks in each; a frame takes %.1f ms, one in twenty over %.1f, the slowest %.1f",
                name, all, said, end, rate, most, began - pressed, real, done.size() / real, frames[0], frames[1], frames[2]));
        var line = new StringBuilder();
        for (int i = 0; i < end + 4 && i < done.size(); i += Math.max(1, end / 30)) line.append(done.get(i)[0]).append('+').append(done.get(i)[1]).append(' ');
        if (!seen) System.out.println("[haste] " + name + ": " + line);
        rest(30);
        tap(code("key.runo.undo"));
        rest(4);
        long t = level().getGameTime();
        check(name + ": it is taken back", finish(2400), "still working");
        if (!seen) System.out.println("[haste] " + name + ": taken back in " + (level().getGameTime() - t) + " ticks");
        rest(20);
        return rate;
    }

    /** A small house from one place to another: it goes as it always did, in less time. */
    private static void move(boolean seen) {
        int y = Land.height(4, -4) + 1;
        server(() -> {
            var draft = new Draft(level().dimension());
            for (int x = 0; x < 7; x++) for (int up = 0; up < 5; up++) for (int z = 0; z < 7; z++) {
                boolean wall = x == 0 || x == 6 || z == 0 || z == 6, roof = up == 4;
                if (!wall && !roof) continue;
                var s = (roof ? Blocks.BRICKS : (x == 3 || z == 3) && up == 2 ? Blocks.GLASS : Blocks.OAK_PLANKS).defaultBlockState();
                var from = new BlockPos(-8 + x, y + up, 2 + z);
                var to = from.offset(12, 0, -8);
                level().setBlock(from, s, 2);
                draft.addMove(to.asLong(), new Draft.Move(from.asLong(), net.minecraft.world.level.block.Rotation.NONE, net.minecraft.world.level.block.Mirror.NONE));
                draft.map.put(from.asLong(), BlockMap.AIR, false);
                draft.map.put(to.asLong(), s, false);
            }
            data().drafts[0] = draft;
            draft.version++;
            data().fresh();
        });
        rest(20);
        int lift = server(() -> runo.book.Grimoire.worker(me(), false).tempo().lift());
        long t = level().getGameTime();
        tap(code("key.runo.execute"));
        check("move: it begins", until(40, () -> server(() -> Works.of(level().getServer()).byBook(me().getUUID()) != null)), "no work");
        if (seen) film("haste-move", 8, 4);
        check("move: it ends", finish(400), "still working");
        long took = level().getGameTime() - t;
        if (!seen) check("move: it takes little more than its time in the air", took < lift + 20, took + " ticks, " + lift + " of them in the air");
        if (!seen) System.out.println("[haste] move: " + took + " ticks, " + lift + " of them in the air");
        check("move: it is there", drawn() == 0 && server(() -> level().getBlockState(new BlockPos(4, y + 4, -6)).is(Blocks.BRICKS)), "no");
        rest(20);
        tap(code("key.runo.undo"));
        rest(4);
        check("move: it goes back", finish(400), "still working");
        server(() -> {
            for (int x = 0; x < 7; x++) for (int up = 0; up < 5; up++) for (int z = 0; z < 7; z++) level().setBlock(new BlockPos(-8 + x, y + up, 2 + z), Blocks.AIR.defaultBlockState(), 2);
        });
    }

    private static void equip() {
        server(() -> {
            var t = data().tools;
            t.setStackInSlot(0, good(Items.NETHERITE_PICKAXE));
            t.setStackInSlot(1, good(Items.NETHERITE_SHOVEL));
            t.setStackInSlot(2, good(Items.NETHERITE_AXE));
            for (int i = 3; i < Rack.SLOTS; i++) t.setStackInSlot(i, new ItemStack(ModRegistry.HOURGLASS.get(), 5));
            data().changed();
        });
    }

    /** The same with the book as it is tied: all of it comes from there and goes there. Only on the side of the land where x is not below zero. */
    static void linked(String name) {
        var before = server(() -> me().getInventory().getItem(0).copy());
        server(() -> me().getInventory().setItem(0, book(2)));
        rest(10);
        if (!data().open) tap(code("key.runo.book"));
        check(name + ": the book is open", until(40, () -> data().open && runo.client.ClientBook.open()), "closed");
        equip();
        double cut = time(name + "-hole", 28, -7, 0, (x, up, z) -> x < 0 ? null : BlockMap.AIR), placed = time(name + "-fill", 28, 1, 8, (x, up, z) -> x < 0 ? null : Blocks.DIRT.defaultBlockState());
        check(name + ": neither is held back by what it is tied to", cut > 2000 && placed > 700, cut + " and " + placed);
        server(() -> me().getInventory().setItem(0, before));
        rest(10);
    }

    static void run() {
        fresh(Page.PLUMB, Page.LINK, Page.PLAIN);
        give(book(2));
        equip();
        var h = Land.height(0, 0);
        hover(-16, h + 16, -16, 0.5, h + 1, 0.5);
        var dirt = Blocks.DIRT.defaultBlockState();
        var cobble = Blocks.COBBLESTONE.defaultBlockState();
        store(Items.DIRT, 0);
        time("hole", 20, -7, 0, (x, up, z) -> BlockMap.AIR);
        store(Items.DIRT, 54 * 64);
        time("fill", 20, 1, 8, (x, up, z) -> dirt);
        store(Items.DIRT, 0);
        time("both", 28, -3, 4, (x, up, z) -> x < 0 ? up <= 0 ? BlockMap.AIR : null : up > 0 ? dirt : null);
        store(Items.COBBLESTONE, 50 * 64);
        time("paint", 40, -1, 0, (x, up, z) -> cobble);
        move(false);
        move(true);
    }
}
