package runo.registry;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import runo.Runo;
import runo.book.Page;
import runo.book.BookStore;
import runo.book.Grimoire;
import runo.book.Works;
import runo.compat.Carried;
import runo.compat.Networks;
import runo.net.Net;

@Mod.EventBusSubscriber(modid = Runo.ID)
public final class ModEvents {
    private ModEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Grimoire.tick(p);
        if (p.tickCount % 10 == 0 && !BookStore.of(p).awakened && Carried.all(p).stream().anyMatch(s -> s.is(ModRegistry.SHARD.get()))) Grimoire.awaken(p);
    }

    // First and last of all: in between, whoever else lets a player fly has had the time to say so.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerTickBegins(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.START && e.player instanceof ServerPlayer p) BookStore.of(p).wings.before(p);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTickEnds(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        var d = BookStore.of(p);
        d.wings.after(p, d);
    }

    @SubscribeEvent
    public static void onFall(net.minecraftforge.event.entity.living.LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && BookStore.of(p).wings.safe()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Works.of(e.getServer()).tick(e.getServer());
        Networks.tick(e.getServer());
    }

    @SubscribeEvent
    public static void onSpring(net.minecraftforge.event.level.BlockEvent.CreateFluidSourceEvent e) {
        if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel l && Works.of(l.getServer()).keepsDry(l, e.getPos())) e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /** A fresh connection knows nothing: everything is sent again. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var d = BookStore.of(p);
        d.open = d.floating = d.inHand = false;
        d.sent = d.stamp - 1;
        d.wings.begin(p);
        d.queue = null;
        d.layers.clear();
        d.billNow = true;
        Grimoire.sendAll(p, d);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var d = BookStore.of(p);
        Grimoire.putBack(p, d);
        d.open = d.floating = d.inHand = false;
        d.undo.clear();
    }

    /** Understanding something writes a new chapter. */
    @SubscribeEvent
    public static void onAdvancement(net.minecraftforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent e) {
        var id = e.getAdvancement().getId();
        if (!id.getNamespace().equals(Runo.ID) || !(e.getEntity() instanceof ServerPlayer p) || p.connection == null) return;
        BookStore.of(p).stamp++;
        if (Grimoire.CHAPTERS.contains(id.getPath())) Grimoire.say(p, runo.net.ToClient.Tone.GOOD, "new_chapter", net.minecraft.network.chat.Component.translatable("advancement.runo." + id.getPath()));
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BookStore.of(p).wings.tellAgain();
        BookStore.of(p).stamp++;
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BookStore.of(p).wings.begin(p);
        BookStore.of(p).stamp++;
    }

    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer watcher && e.getTarget() instanceof ServerPlayer seen) {
            var d = BookStore.of(seen);
            if (d.floating || d.inHand) Net.to(watcher, Grimoire.holder(seen, d, Grimoire.find(seen)));
        }
    }

    @Mod.EventBusSubscriber(modid = Runo.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent e) {
            // Jobs ask again for the chunks they need, so nothing stays loaded by accident after a restart.
            e.enqueueWork(() -> ForgeChunkManager.setForcedChunkLoadingCallback(Runo.ID, (level, tickets) -> {
                tickets.getBlockTickets().keySet().forEach(tickets::removeAllTickets);
                tickets.getEntityTickets().keySet().forEach(tickets::removeAllTickets);
            }));
            e.enqueueWork(() -> Networks.linkable(ModRegistry.GRIMOIRE.get(), ModRegistry.GRIMOIRE_DIAMOND.get(), ModRegistry.GRIMOIRE_NETHERITE.get(), ModRegistry.PAGES.get(Page.LINK).get()));
        }
    }
}
