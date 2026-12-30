package runo.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import runo.compat.Networks;
import runo.core.BlockMap;
import runo.core.Mold;
import runo.core.Op;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What the client is told. Only pictures and numbers: every decision was already made. */
public final class ToClient {
    private ToClient() {}

    /**
     * Everything of the player's own grimoire except the drafts. {@code wings}, here and below, is what {@link runo.book.Wings} has to say; {@code free} is creative:
     * the pages are lent, and nothing is asked for.
     */
    public record Book(boolean present, boolean open, boolean floating, boolean inHand, boolean bare, int wield, int page, List<ItemStack> pages, List<ItemStack> tools, int wings, int lock,
                       @Nullable BlockPos link, String linkDim, @Nullable BoundingBox selection, @Nullable runo.core.Flip flip, List<BlockState> palette, List<BlockState> plants, int cover, int side, int chapters, boolean settled, boolean free) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(present).writeBoolean(open).writeBoolean(floating).writeBoolean(inHand).writeBoolean(bare);
            b.writeVarInt(wield + 1).writeVarInt(page);
            b.writeCollection(pages, FriendlyByteBuf::writeItem);
            b.writeCollection(tools, FriendlyByteBuf::writeItem);
            b.writeVarInt(wings).writeVarInt(lock + 1);
            b.writeNullable(link, FriendlyByteBuf::writeBlockPos);
            b.writeUtf(linkDim);
            Op.writeBox(b, selection);
            b.writeNullable(flip, (f, m) -> m.write(f));
            b.writeCollection(palette, (f, s) -> f.writeVarInt(Block.getId(s)));
            b.writeCollection(plants, (f, s) -> f.writeVarInt(Block.getId(s)));
            b.writeVarInt(cover).writeVarInt(side).writeVarInt(chapters);
            b.writeBoolean(settled).writeBoolean(free);
        }

        static Book read(FriendlyByteBuf b) {
            return new Book(b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readVarInt() - 1, b.readVarInt(), b.readList(FriendlyByteBuf::readItem), b.readList(FriendlyByteBuf::readItem),
                    b.readVarInt(), b.readVarInt() - 1, b.readNullable(FriendlyByteBuf::readBlockPos), b.readUtf(), Op.readBox(b), b.readNullable(runo.core.Flip::read), b.readList(f -> Block.stateById(f.readVarInt())), b.readList(f -> Block.stateById(f.readVarInt())), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean());
        }
    }

    /** Part of a draft: cells to set, cells to forget. {@code reset} starts it from nothing. */
    public record DraftPart(int slot, ResourceLocation dim, boolean reset, BlockMap set, long[] gone, long[] sources) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(slot).writeResourceLocation(dim).writeBoolean(reset);
            set.write(b);
            b.writeLongArray(gone);
            b.writeLongArray(sources);
        }

        static DraftPart read(FriendlyByteBuf b) {
            return new DraftPart(b.readVarInt(), b.readResourceLocation(), b.readBoolean(), BlockMap.read(b), b.readLongArray(), b.readLongArray());
        }
    }

    /** A line of a drawing whose points can still be moved. */
    public record Strung(int id, Op op, @Nullable runo.core.Flip flip, runo.core.Dress dress) {}

    /** All those of one draft, in the order in which they were drawn. */
    public record Lines(int slot, List<Strung> all) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(slot);
            b.writeCollection(all, (f, s) -> {
                f.writeVarInt(s.id);
                s.op.write(f);
                f.writeNullable(s.flip, (g, m) -> m.write(g));
                s.dress.write(f);
            });
        }

        static Lines read(FriendlyByteBuf b) {
            return new Lines(b.readVarInt(), b.readList(f -> new Strung(f.readVarInt(), Op.read(f), f.readNullable(runo.core.Flip::read), runo.core.Dress.read(f))));
        }
    }

    /** One line of the bill. {@code item} is empty for loose filler. */
    public record Line(ItemStack item, int need, int fromCut, long inBag, long inNetwork, boolean craftable) {
        public long missing() {
            return Math.max(0, need - fromCut - inBag - inNetwork);
        }

        void write(FriendlyByteBuf b) {
            b.writeItem(item).writeVarInt(need).writeVarInt(fromCut).writeVarLong(inBag).writeVarLong(inNetwork).writeBoolean(craftable);
        }

        static Line read(FriendlyByteBuf b) {
            return new Line(b.readItem(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readBoolean());
        }
    }

    /** Something that was left out: how many of it, as they are counted on the bill, and how many others went with it for want of anything to stand on. */
    public record Out(net.minecraft.world.level.block.Block of, int many, int along) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(net.minecraft.world.level.block.Block.getId(of.defaultBlockState())).writeVarInt(many).writeVarInt(along);
        }

        static Out read(FriendlyByteBuf b) {
            return new Out(net.minecraft.world.level.block.Block.stateById(b.readVarInt()).getBlock(), b.readVarInt(), b.readVarInt());
        }
    }

    /** The bill of one draft, once all that is to be done before it is paid, and how the running job is doing when there is one. {@code halted} is how much was done of a work that was cancelled there, or -1; {@code out} what was left out of the draft, only while the list is open. */
    public record Bills(int slot, int cuts, int fills, int moves, int blocked, long energy, long power, Networks.Reach link, List<Line> lines,
                        int jobDone, int jobTotal, int jobStatus, int halted, List<Out> out) implements Net.Packet {
        /** Whether what is tied to the book counts here. */
        public boolean network() {
            return link == Networks.Reach.NETWORK || link == Networks.Reach.CHEST;
        }

        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(slot + 1).writeVarInt(cuts).writeVarInt(fills).writeVarInt(moves).writeVarInt(blocked).writeVarLong(energy).writeVarLong(power).writeEnum(link);
            b.writeCollection(lines, (f, l) -> l.write(f));
            b.writeVarInt(jobDone).writeVarInt(jobTotal).writeVarInt(jobStatus).writeVarInt(halted + 1);
            b.writeCollection(out, (f, o) -> o.write(f));
        }

        static Bills read(FriendlyByteBuf b) {
            return new Bills(b.readVarInt() - 1, b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readEnum(Networks.Reach.class),
                    b.readList(Line::read), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt() - 1, b.readList(Out::read));
        }

        public boolean payable() {
            return energy <= power && lines.stream().allMatch(l -> l.missing() == 0);
        }
    }

    /**
     * One of the works that are to be done: how it stands and what it will ask for, once those before it have had their share.
     *
     * @param aside  it stands still for want of something, and the others go first; {@code status} says of what
     * @param kept   it was drawn over one that stands still, and waits for it
     * @param tired  there will be no energy left for all of it
     * @param up     whether it may go before the one over it in the list, and {@code down} after the one below
     * @param lack   what there will not be enough of, how much, and of how many kinds; empty for loose filler
     * @param lines  only while the list is open, and so is what was left {@code out} of it
     */
    public record Task(UUID id, int rune, boolean undo, boolean aside, boolean kept, int status, int done, int total, int cuts, int fills, int moves, long energy, int seconds, boolean tired,
                       boolean up, boolean down, Item lack, long lacks, int kinds, List<Line> lines, List<Out> out) {
        void write(FriendlyByteBuf b) {
            b.writeUUID(id).writeVarInt(rune + 1).writeByte((undo ? 1 : 0) | (aside ? 2 : 0) | (kept ? 4 : 0) | (tired ? 8 : 0) | (up ? 16 : 0) | (down ? 32 : 0));
            b.writeByte(status);
            b.writeVarInt(done).writeVarInt(total).writeVarInt(cuts).writeVarInt(fills).writeVarInt(moves).writeVarLong(energy).writeVarInt(seconds);
            b.writeVarInt(Item.getId(lack)).writeVarLong(lacks).writeVarInt(kinds);
            b.writeCollection(lines, (f, l) -> l.write(f));
            b.writeCollection(out, (f, o) -> o.write(f));
        }

        static Task read(FriendlyByteBuf b) {
            var id = b.readUUID();
            int rune = b.readVarInt() - 1, is = b.readByte();
            return new Task(id, rune, (is & 1) != 0, (is & 2) != 0, (is & 4) != 0, b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt(),
                    (is & 8) != 0, (is & 16) != 0, (is & 32) != 0, Item.byId(b.readVarInt()), b.readVarLong(), b.readVarInt(), b.readList(Line::read), b.readList(Out::read));
        }
    }

    /** All that the book has to do, in the order in which it will, and how many it holds. */
    public record Queue(List<Task> tasks, int most) implements Net.Packet {
        public static final Queue EMPTY = new Queue(List.of(), 1);

        @Override
        public void write(FriendlyByteBuf b) {
            b.writeCollection(tasks, (f, t) -> t.write(f));
            b.writeVarInt(most);
        }

        static Queue read(FriendlyByteBuf b) {
            return new Queue(b.readList(Task::read), b.readVarInt());
        }
    }

    /** The same of a Monolith, for whoever has its screen open. */
    public record Stone(List<Task> tasks) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeCollection(tasks, (f, t) -> t.write(f));
        }

        static Stone read(FriendlyByteBuf b) {
            return new Stone(b.readList(Task::read));
        }
    }

    /** What one of them will leave: the land as it is going to be is what the next drawing begins from. {@code gone} are the places where it already is so. */
    public record Layer(UUID work, ResourceLocation dim, boolean reset, BlockMap set, long[] gone) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeUUID(work).writeResourceLocation(dim).writeBoolean(reset);
            set.write(b);
            b.writeLongArray(gone);
        }

        static Layer read(FriendlyByteBuf b) {
            return new Layer(b.readUUID(), b.readResourceLocation(), b.readBoolean(), BlockMap.read(b), b.readLongArray());
        }
    }

    /** Something to build with: how much of it there is, and how much the drawing leaves over, below zero when it is not even enough for that. {@code item} is a line of the bill. */
    public record Some(Item item, long all, long spare) {}

    /** All there is to build with, for the open book; and how much earth and rock is left over once what is buried has what it needs. */
    public record Stores(long slack, List<Some> all) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarLong(slack);
            b.writeCollection(all, (f, s) -> f.writeVarInt(Item.getId(s.item)).writeVarLong(s.all).writeVarLong(s.spare));
        }

        static Stores read(FriendlyByteBuf b) {
            return new Stores(b.readVarLong(), b.readList(f -> new Some(Item.byId(f.readVarInt()), f.readVarLong(), f.readVarLong())));
        }

        @Nullable
        public Some of(Item line) {
            for (var s : all) if (s.item == line) return s;
            return null;
        }
    }

    public record PlanPart(boolean first, boolean present, BlockPos size, BlockPos from, boolean move, int skipped, BlockMap part) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(first).writeBoolean(present);
            b.writeBlockPos(size).writeBlockPos(from).writeBoolean(move).writeInt(skipped);
            part.write(b);
        }

        static PlanPart read(FriendlyByteBuf b) {
            return new PlanPart(b.readBoolean(), b.readBoolean(), b.readBlockPos(), b.readBlockPos(), b.readBoolean(), b.readInt(), BlockMap.read(b));
        }
    }

    /** The molds of the trail, and which is in use. Afterwards whoever changes them says so, and is not told. */
    public record Molds(List<Mold> all, int used) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeCollection(all, (f, m) -> m.write(f));
            b.writeVarInt(used);
        }

        static Molds read(FriendlyByteBuf b) {
            return new Molds(b.readCollection(ArrayList::new, Mold::read), b.readVarInt());
        }
    }

    /** Which block the moss puts in the place of which. */
    public record Paired(runo.core.Pairs pairs) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            pairs.write(b);
        }

        static Paired read(FriendlyByteBuf b) {
            return new Paired(runo.core.Pairs.read(b));
        }
    }

    /** How somebody's grimoire looks from outside. {@code wield} is the place of the tool that is in the hand instead of a rune, or -1. */
    public record Holder(int entity, boolean floating, boolean open, boolean inHand, int cover, ItemStack page, int wield, List<ItemStack> tools, int wings, List<BlockState> palette, boolean tied, boolean working, boolean settled) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(entity).writeBoolean(floating).writeBoolean(open).writeBoolean(inHand);
            b.writeByte(cover);
            b.writeItem(page);
            b.writeVarInt(wield + 1);
            b.writeCollection(tools, FriendlyByteBuf::writeItem);
            b.writeVarInt(wings);
            b.writeCollection(palette, (f, s) -> f.writeVarInt(Block.getId(s)));
            b.writeBoolean(tied).writeBoolean(working).writeBoolean(settled);
        }

        static Holder read(FriendlyByteBuf b) {
            return new Holder(b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readByte(), b.readItem(), b.readVarInt() - 1, b.readList(FriendlyByteBuf::readItem), b.readVarInt(),
                    b.readList(f -> Block.stateById(f.readVarInt())), b.readBoolean(), b.readBoolean(), b.readBoolean());
        }
    }

    /** What a job did in one tick. {@code entity} is whose book the blocks fly to, or -1 when it is a monolith. */
    public record Work(int entity, BlockPos home, List<BlockState> cutState, long[] cutAt, List<BlockState> fillState, long[] fillAt, long[] soon) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeInt(entity).writeLong(home.asLong());
            states(b, cutState);
            b.writeLongArray(cutAt);
            states(b, fillState);
            b.writeLongArray(fillAt);
            b.writeLongArray(soon);
        }

        private static void states(FriendlyByteBuf b, List<BlockState> l) {
            b.writeCollection(l, (f, s) -> f.writeVarInt(Block.getId(s)));
        }

        static Work read(FriendlyByteBuf b) {
            int e = b.readInt();
            var home = BlockPos.of(b.readLong());
            List<BlockState> c = b.readCollection(ArrayList::new, f -> Block.stateById(f.readVarInt()));
            long[] ca = b.readLongArray();
            List<BlockState> fs = b.readCollection(ArrayList::new, f -> Block.stateById(f.readVarInt()));
            return new Work(e, home, c, ca, fs, b.readLongArray(), b.readLongArray());
        }
    }

    /** A whole building in the air. One source and its destination say where everything goes. */
    public record Lift(boolean first, boolean last, BlockMap part, BlockPos src, BlockPos dst, Rotation rot, Mirror mirror, int ticks) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(first).writeBoolean(last);
            part.write(b);
            b.writeBlockPos(src).writeBlockPos(dst).writeEnum(rot).writeEnum(mirror).writeVarInt(ticks);
        }

        static Lift read(FriendlyByteBuf b) {
            return new Lift(b.readBoolean(), b.readBoolean(), BlockMap.read(b), b.readBlockPos(), b.readBlockPos(), b.readEnum(Rotation.class), b.readEnum(Mirror.class), b.readVarInt());
        }
    }

    public enum Tone { PLAIN, GOOD, BAD }

    /** A short line over the page bar. */
    public record Say(Component text, Tone tone) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeComponent(text).writeEnum(tone);
        }

        static Say read(FriendlyByteBuf b) {
            return new Say(b.readComponent(), b.readEnum(Tone.class));
        }
    }

    public enum Scene { AWAKEN, COPY, FINISH, DEBT_SETTLED, NO_RESOURCE, CLEARED, /** A work is over, and the next one begins. */ NEXT }

    /** A one-off effect. */
    public record Moment(Scene scene, int entity, BlockPos from, BlockPos to) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeEnum(scene).writeInt(entity);
            b.writeLong(from.asLong()).writeLong(to.asLong());
        }

        static Moment read(FriendlyByteBuf b) {
            return new Moment(b.readEnum(Scene.class), b.readInt(), BlockPos.of(b.readLong()), BlockPos.of(b.readLong()));
        }
    }

    /** Somebody put a block from afar, or took it back. */
    public record Far(int entity, boolean back, BlockPos at, BlockState state) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(entity).writeBoolean(back);
            b.writeBlockPos(at).writeVarInt(Block.getId(state));
        }

        static Far read(FriendlyByteBuf b) {
            return new Far(b.readVarInt(), b.readBoolean(), b.readBlockPos(), Block.stateById(b.readVarInt()));
        }
    }

    /** What somebody's hands are doing, passed on as it came. */
    public record Doing(int entity, ToServer.Doing what) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(entity);
            what.write(b);
        }

        static Doing read(FriendlyByteBuf b) {
            return new Doing(b.readVarInt(), ToServer.Doing.read(b));
        }
    }
}
