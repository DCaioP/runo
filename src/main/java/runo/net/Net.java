package runo.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import runo.Runo;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** One channel, two kinds of message. Packets are records that know how to write themselves. */
public final class Net {
    private static final String VERSION = "10";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Runo.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);
    private static int next;

    public interface Packet {
        void write(FriendlyByteBuf buf);
    }

    private Net() {}

    public static void register() {
        server(ToServer.Act.class, ToServer.Act::read, ToServer.Act::handle);
        server(ToServer.Stroke.class, ToServer.Stroke::read, ToServer.Stroke::handle);
        server(ToServer.Select.class, ToServer.Select::read, ToServer.Select::handle);
        server(ToServer.Point.class, ToServer.Point::read, ToServer.Point::handle);
        server(ToServer.Lay.class, ToServer.Lay::read, ToServer.Lay::handle);
        server(ToServer.Sow.class, ToServer.Sow::read, ToServer.Sow::handle);
        server(ToServer.Import.class, ToServer.Import::read, ToServer.Import::handle);
        server(ToServer.Doing.class, ToServer.Doing::read, ToServer.Doing::handle);
        server(ToServer.Task.class, ToServer.Task::read, ToServer.Task::handle);
        server(ToServer.Swap.class, ToServer.Swap::read, ToServer.Swap::handle);
        server(ToServer.Pick.class, ToServer.Pick::read, ToServer.Pick::handle);
        server(ToServer.Weigh.class, ToServer.Weigh::read, ToServer.Weigh::handle);
        server(ToServer.Keep.class, ToServer.Keep::read, ToServer.Keep::handle);
        server(ToServer.Far.class, ToServer.Far::read, ToServer.Far::handle);
        client(ToClient.Book.class, ToClient.Book::read);
        client(ToClient.DraftPart.class, ToClient.DraftPart::read);
        client(ToClient.Bills.class, ToClient.Bills::read);
        client(ToClient.PlanPart.class, ToClient.PlanPart::read);
        client(ToClient.Holder.class, ToClient.Holder::read);
        client(ToClient.Work.class, ToClient.Work::read);
        client(ToClient.Lift.class, ToClient.Lift::read);
        client(ToClient.Say.class, ToClient.Say::read);
        client(ToClient.Moment.class, ToClient.Moment::read);
        client(ToClient.Doing.class, ToClient.Doing::read);
        client(ToClient.Molds.class, ToClient.Molds::read);
        client(ToClient.Stores.class, ToClient.Stores::read);
        client(ToClient.Far.class, ToClient.Far::read);
        client(ToClient.Queue.class, ToClient.Queue::read);
        client(ToClient.Layer.class, ToClient.Layer::read);
        client(ToClient.Stone.class, ToClient.Stone::read);
        server(ToServer.Lift.class, ToServer.Lift::read, ToServer.Lift::handle);
        client(ToClient.Lines.class, ToClient.Lines::read);
        server(ToServer.Pair.class, ToServer.Pair::read, ToServer.Pair::handle);
        client(ToClient.Paired.class, ToClient.Paired::read);
        server(ToServer.Leave.class, ToServer.Leave::read, ToServer.Leave::handle);
    }

    private static <T extends Packet> void server(Class<T> type, Function<FriendlyByteBuf, T> read, BiConsumer<T, ServerPlayer> handle) {
        CHANNEL.registerMessage(next++, type, Packet::write, read, (m, ctx) -> {
            var from = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (from != null) handle.accept(m, from);
            });
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static <T extends Packet> void client(Class<T> type, Function<FriendlyByteBuf, T> read) {
        CHANNEL.registerMessage(next++, type, Packet::write, read, (m, ctx) -> {
            ctx.get().enqueueWork(() -> runo.client.ClientBook.receive(m));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void toServer(Packet p) {
        CHANNEL.sendToServer(p);
    }

    public static void to(ServerPlayer player, Packet p) {
        if (player.connection != null && CHANNEL.isRemotePresent(player.connection.connection)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), p);
    }

    public static void near(ServerLevel level, BlockPos at, double range, Packet p) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.getX(), at.getY(), at.getZ(), range, level.dimension())), p);
    }

    /** Everybody who sees somebody, but not that somebody. */
    public static void others(ServerPlayer player, Packet p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player), p);
    }

    public static void watching(Entity e, Packet p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), p);
    }
}
