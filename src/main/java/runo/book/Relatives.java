package runo.book;

import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.core.Family;

import java.util.concurrent.CompletableFuture;

/** The families of blocks on the server, where the moss asks for the stairs of what it paints with. Found out beside everything else, for with many mods it takes a moment. */
@Mod.EventBusSubscriber(modid = Runo.ID)
public final class Relatives {
    @Nullable private static volatile CompletableFuture<Family> all;

    private Relatives() {}

    private static CompletableFuture<Family> learn(MinecraftServer server) {
        var recipes = server.getRecipeManager();
        var access = server.registryAccess();
        return all = CompletableFuture.supplyAsync(() -> new Family(recipes, access), Util.backgroundExecutor()).exceptionally(e -> {
            Runo.LOG.warn("The families of blocks are not known", e);
            return new Family();
        });
    }

    static Family of(MinecraftServer server) {
        var f = all;
        return (f == null ? learn(server) : f).join();
    }

    @SubscribeEvent
    public static void onStart(ServerStartedEvent e) {
        learn(e.getServer());
    }

    /** The recipes or the tags are others now. */
    @SubscribeEvent
    public static void onReload(OnDatapackSyncEvent e) {
        if (e.getPlayer() == null) learn(e.getPlayerList().getServer());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent e) {
        all = null;
    }
}
