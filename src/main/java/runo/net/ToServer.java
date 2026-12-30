package runo.net;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.book.FarHand;
import runo.book.Grimoire;
import runo.core.BlockMap;
import runo.core.Grove;
import runo.core.Mold;
import runo.core.Op;
import runo.core.Row;

import java.util.UUID;

/** What the player asks. The server checks everything again. */
public final class ToServer {
    private ToServer() {}

    public enum Action {
        /** Let the book out of the hand, to float around. */
        FLOAT,
        /** Open or close the page bar. */
        TOGGLE,
        /** Back to the inventory. */
        RECALL,
        /** Open the screen with everything in it. */
        SCREEN,
        /** Turn to a page of the bar. */
        PAGE,
        EXECUTE, UNDO, CLEAR, STOP,
        /** Ask the network to craft what is missing. */
        ORDER,
        /** Always use the tool of this slot, or let the book choose. */
        LOCK,
        /** Give up one of the two drafts. */
        FORGET,
        /** Forget the blocks of the moss palette. */
        PALETTE_CLEAR,
        UNLINK,
        /** Do again what was undone. */
        REDO,
        /** The mold the trail is made by, or -1. */
        MOLD,
        /** Paint only what has a pair, or again whatever there is; with -1, forget them all. */
        PAIRS,
        /** Give up the work that is going on: what is left of it is a drawing again. */
        CANCEL,
        /** The same of everything there is to be done. */
        CANCEL_ALL,
        /** Break blocks with the tool in that place, with the best of them, or with none: back to the rune. */
        WIELD
    }

    public record Act(Action action, int arg) implements Net.Packet {
        public Act(Action action) {
            this(action, 0);
        }

        @Override
        public void write(FriendlyByteBuf b) {
            b.writeEnum(action).writeVarInt(arg);
        }

        static Act read(FriendlyByteBuf b) {
            return new Act(b.readEnum(Action.class), b.readVarInt());
        }

        void handle(ServerPlayer p) {
            Grimoire.act(p, action, arg);
        }
    }

    /** A stroke of the current rune. Strokes of one gesture, made without letting go, are undone together. */
    public record Stroke(Op op, int gesture) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            op.write(b);
            b.writeVarInt(gesture);
        }

        static Stroke read(FriendlyByteBuf b) {
            return new Stroke(Op.read(b), b.readVarInt());
        }

        void handle(ServerPlayer p) {
            Grimoire.stroke(p, op, gesture);
        }
    }

    /** Takes a line that is drawn into the hand, to move its points: the stroke of the same gesture puts it back. With 0, it goes back as it was. */
    public record Lift(int line, int gesture) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(line).writeVarInt(gesture);
        }

        static Lift read(FriendlyByteBuf b) {
            return new Lift(b.readVarInt(), b.readVarInt());
        }

        void handle(ServerPlayer p) {
            Grimoire.lift(p, line, gesture);
        }
    }

    public record Select(@Nullable BoundingBox box) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            Op.writeBox(b, box);
        }

        static Select read(FriendlyByteBuf b) {
            return new Select(Op.readBox(b));
        }

        void handle(ServerPlayer p) {
            Grimoire.select(p, box);
        }
    }

    public enum Use {
        /** Remember the selected building. */
        COPY,
        /** The same, to take it somewhere else. */
        TAKE,
        /** A block like that one for the hand, to be put by hand. */
        GRAB,
        /** Draw the remembered building here; the argument is turns plus 4 when mirrored. */
        PASTE,
        /** Add this block to the moss palette. */
        PICK,
        LINK,
        /** Stand the mirror there; the argument is {@link runo.core.Flip#bits}, or 0 to take it away. */
        MIRROR
    }

    public record Point(Use use, BlockPos pos, Direction face, int arg) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeEnum(use).writeBlockPos(pos).writeEnum(face).writeVarInt(arg);
        }

        static Point read(FriendlyByteBuf b) {
            return new Point(b.readEnum(Use.class), b.readBlockPos(), b.readEnum(Direction.class), b.readVarInt());
        }

        void handle(ServerPlayer p) {
            Grimoire.point(p, use, pos, face, arg);
        }
    }

    /** Copies of the remembered building, from one place to another. */
    public record Lay(Row row) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBlockPos(row.from()).writeBlockPos(row.to()).writeEnum(row.face()).writeByte(row.turn() & 3 | (row.mirror() ? 4 : 0) | (row.level() ? 8 : 0)).writeByte(row.gap());
        }

        static Lay read(FriendlyByteBuf b) {
            var from = b.readBlockPos();
            var to = b.readBlockPos();
            var face = b.readEnum(Direction.class);
            int bits = b.readByte();
            return new Lay(new Row(from, to, face, bits & 3, (bits & 4) != 0, b.readByte(), (bits & 8) != 0));
        }

        void handle(ServerPlayer p) {
            Grimoire.lay(p, row);
        }
    }

    /** The remembered building sown over the land. */
    public record Sow(Grove grove, int gesture) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBlockPos(grove.at()).writeVarInt(gesture).writeByte(grove.radius()).writeByte(grove.thin());
        }

        static Sow read(FriendlyByteBuf b) {
            var at = b.readBlockPos();
            int gesture = b.readVarInt();
            return new Sow(new Grove(at, b.readByte(), b.readByte()), gesture);
        }

        void handle(ServerPlayer p) {
            Grimoire.sow(p, grove, gesture);
        }
    }

    public enum With { UP, DOWN, OUT, /** The list is open at it: what there is to build with is told for that one. */ LOOK }

    /** Something about one of the works that are to be done. None is the drawing at hand. */
    public record Task(With what, @Nullable UUID work) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeEnum(what);
            b.writeNullable(work, FriendlyByteBuf::writeUUID);
        }

        static Task read(FriendlyByteBuf b) {
            return new Task(b.readEnum(With.class), b.readNullable(FriendlyByteBuf::readUUID));
        }

        void handle(ServerPlayer p) {
            Grimoire.task(p, what, work);
        }
    }

    /**
     * In the drawing around the player, or in a work that is still to be done, some blocks for others: everywhere there is one of the first, or wherever just anything would do.
     * The first of them is the one that was chosen, and the others go along with it, just as they were shown.
     */
    public record Swap(@Nullable UUID work, boolean loose, java.util.Map<Block, BlockState> with) implements Net.Packet {
        /** More shapes than any material has. */
        public static final int MOST = 64;

        @Override
        public void write(FriendlyByteBuf b) {
            b.writeNullable(work, FriendlyByteBuf::writeUUID);
            b.writeBoolean(loose).writeByte(with.size());
            with.forEach((from, to) -> b.writeVarInt(Block.getId(from.defaultBlockState())).writeVarInt(Block.getId(to)));
        }

        static Swap read(FriendlyByteBuf b) {
            var work = b.readNullable(FriendlyByteBuf::readUUID);
            boolean loose = b.readBoolean();
            var with = new java.util.LinkedHashMap<Block, BlockState>();
            for (int n = Math.min(b.readUnsignedByte(), MOST); n > 0; n--) {
                var from = Block.stateById(b.readVarInt()).getBlock();
                with.put(from, Block.stateById(b.readVarInt()));
            }
            return new Swap(work, loose, with);
        }

        void handle(ServerPlayer p) {
            Grimoire.swap(p, work, loose, with);
        }
    }

    /** Leaves a block out of the drawing, or of a work that is still to be done: the land stays there as it is. Or, {@code back}, lets it in again. */
    public record Leave(@Nullable UUID work, Block of, boolean back) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeNullable(work, FriendlyByteBuf::writeUUID);
            b.writeVarInt(Block.getId(of.defaultBlockState())).writeBoolean(back);
        }

        static Leave read(FriendlyByteBuf b) {
            return new Leave(b.readNullable(FriendlyByteBuf::readUUID), Block.stateById(b.readVarInt()).getBlock(), b.readBoolean());
        }

        void handle(ServerPlayer p) {
            Grimoire.leave(p, work, of, back);
        }
    }

    /** Puts a block in the moss palette, or takes it out, without having one to touch. */
    public record Pick(BlockState block) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(Block.getId(block));
        }

        static Pick read(FriendlyByteBuf b) {
            return new Pick(Block.stateById(b.readVarInt()));
        }

        void handle(ServerPlayer p) {
            Grimoire.pick(p, block);
        }
    }

    /** So many parts more of a block of the mix, or fewer. */
    public record Weigh(BlockState block, int by) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(Block.getId(block));
            b.writeByte(by);
        }

        static Weigh read(FriendlyByteBuf b) {
            return new Weigh(Block.stateById(b.readVarInt()), b.readByte());
        }

        void handle(ServerPlayer p) {
            Grimoire.weigh(p, block, by);
        }
    }

    /** What becomes of a block where the moss goes over it: another one, some of the mix for air, or nothing at all. */
    public record Pair(Block from, @Nullable Block to) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(BuiltInRegistries.BLOCK.getId(from)).writeVarInt(to == null ? -1 : BuiltInRegistries.BLOCK.getId(to));
        }

        static Pair read(FriendlyByteBuf b) {
            var from = BuiltInRegistries.BLOCK.byId(b.readVarInt());
            int to = b.readVarInt();
            return new Pair(from, to < 0 ? null : BuiltInRegistries.BLOCK.byId(to));
        }

        void handle(ServerPlayer p) {
            Grimoire.pair(p, from, to);
        }
    }

    /** How a mold is now; none when it is thrown away. */
    public record Keep(int at, @Nullable Mold mold) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(at).writeNullable(mold, (f, m) -> m.write(f));
        }

        static Keep read(FriendlyByteBuf b) {
            return new Keep(b.readVarInt(), b.readNullable(Mold::read));
        }

        void handle(ServerPlayer p) {
            Grimoire.keep(p, at, mold);
        }
    }

    /** A building read from a file of the player's own computer, in parts. */
    public record Import(boolean first, boolean last, BlockPos size, BlockMap part) implements Net.Packet {
        /** Client packets are limited to 32 KiB. */
        public static final int PART = 2_000;

        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(first).writeBoolean(last);
            b.writeBlockPos(size);
            part.write(b);
        }

        static Import read(FriendlyByteBuf b) {
            boolean first = b.readBoolean(), last = b.readBoolean();
            return new Import(first, last, b.readBlockPos(), BlockMap.read(b));
        }

        void handle(ServerPlayer p) {
            Grimoire.importPlan(p, this);
        }
    }

    /** A block for that side of that one, too far for the hand, as it was seen from there; or that one back, if it was put the same way. */
    public record Far(boolean back, boolean off, Vec3 eye, float yaw, float pitch, BlockPos at, Direction face) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(back).writeBoolean(off);
            b.writeDouble(eye.x).writeDouble(eye.y).writeDouble(eye.z);
            b.writeFloat(yaw).writeFloat(pitch);
            b.writeBlockPos(at).writeEnum(face);
        }

        static Far read(FriendlyByteBuf b) {
            return new Far(b.readBoolean(), b.readBoolean(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readFloat(), b.readBlockPos(), b.readEnum(Direction.class));
        }

        void handle(ServerPlayer p) {
            if (back) FarHand.back(p, this);
            else FarHand.put(p, this);
        }
    }

    /** What the hands are doing, for whoever sees them: nothing is decided by it. {@code act} is one more than the act, or 0 for none. */
    public record Doing(byte act, boolean forth, boolean busy, boolean mining, boolean mirror, boolean dry, byte turn, byte pulled, byte steep) implements Net.Packet {
        @Override
        public void write(FriendlyByteBuf b) {
            b.writeByte(act).writeByte((forth ? 1 : 0) | (busy ? 2 : 0) | (mining ? 4 : 0) | (mirror ? 8 : 0) | (dry ? 16 : 0) | (turn & 3) << 5).writeByte(pulled).writeByte(steep);
        }

        static Doing read(FriendlyByteBuf b) {
            byte act = b.readByte(), f = b.readByte();
            return new Doing(act, (f & 1) != 0, (f & 2) != 0, (f & 4) != 0, (f & 8) != 0, (f & 16) != 0, (byte) (f >> 5 & 3), b.readByte(), b.readByte());
        }

        void handle(ServerPlayer p) {
            Grimoire.doing(p, this);
        }
    }
}
