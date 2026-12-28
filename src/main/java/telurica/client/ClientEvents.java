package telurica.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import telurica.Config;
import telurica.Telurica;
import telurica.book.BookItem;
import telurica.net.ToServer.Action;
import telurica.registry.ModRegistry;

/** Where the game calls the client side of the mod. */
public final class ClientEvents {
    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = Telurica.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                MenuScreens.register(ModRegistry.BOOK_MENU.get(), BookScreen::new);
                MenuScreens.register(ModRegistry.MONOLITH_MENU.get(), MonolithScreen::new);
                for (var i : ModRegistry.PAGES.values()) ItemProperties.register(i.get(), Telurica.id("light"), (s, level, entity, seed) -> s.hasTag() && s.getTag().contains(HandTool.LIGHT) ? 1 : 0);
            });
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (var k : Keys.ALL) e.register(k);
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(ModRegistry.MONOLITH_ENTITY.get(), c -> new MonolithRenderer());
        }

        @SubscribeEvent
        public static void models(ModelEvent.RegisterAdditional e) {
            for (var m : BookItemRenderer.FLAT) e.register(Telurica.id(m));
        }

        @SubscribeEvent
        public static void particles(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(ModRegistry.SPARK.get(), s -> Particles.of(s, true));
            e.registerSpriteSet(ModRegistry.GLYPH.get(), s -> Particles.of(s, false));
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "grimoire", (gui, g, partial, w, h) -> Hud.draw(g, partial, w, h));
        }
    }

    @Mod.EventBusSubscriber(modid = Telurica.ID, value = Dist.CLIENT)
    public static final class Game {
        private Game() {}

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void early(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.START && Minecraft.getInstance().level != null) Keys.early();
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            var mc = Minecraft.getInstance();
            if (mc.level == null || mc.isPaused() || e.phase == TickEvent.Phase.START) return;
            ClientBook.tick();
            Keys.tick();
            Gesture.tick();
            HandTool.tick();
            Floating.tick();
            Flight.tick();
            Lifted.tick();
            Scenes.tick();
        }

        @SubscribeEvent
        public static void level(RenderLevelStageEvent e) {
            var mc = Minecraft.getInstance();
            var stage = e.getStage();
            if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
                ClientBook.seconds = (ClientBook.ticks + mc.getFrameTime()) / 20.0;
                Light.look(e.getCamera());
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                var cam = e.getCamera().getPosition();
                var buffers = mc.renderBuffers().bufferSource();
                Floating.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Flight.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Lifted.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Scenes.drawSolid(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                buffers.endBatch();
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) WorldView.draw(e);
        }

        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            HandTool.render(e);
        }

        /** The page draws its own aim, farther than the hand reaches. */
        @SubscribeEvent
        public static void outline(net.minecraftforge.client.event.RenderHighlightEvent.Block e) {
            if (ClientBook.page() != null && !Minecraft.getInstance().gameMode.isDestroying()) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void overlay(RenderGuiOverlayEvent.Pre e) {
            if (Hud.instead() && (e.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id()) || e.getOverlay().id().equals(VanillaGuiOverlay.ITEM_NAME.id()))) e.setCanceled(true);
        }

        /** The open page takes the mouse buttons it uses and leaves the others alone. */
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void click(InputEvent.InteractionKeyMappingTriggered e) {
            var mc = Minecraft.getInstance();
            if (mc.player == null) return;
            if (e.isUseItem() ? Gesture.use() : e.isAttack() && Gesture.hit()) {
                e.setSwingHand(false);
                e.setCanceled(true);
                return;
            }
            // A blow in the air lets the book go.
            if (e.isAttack() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS && mc.player.getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof BookItem) ClientBook.act(Action.FLOAT);
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void scroll(InputEvent.MouseScrollingEvent e) {
            var mc = Minecraft.getInstance();
            if (mc.screen != null || mc.player == null || mc.player.isSpectator() || e.getScrollDelta() == 0) return;
            if (Gesture.scroll(e.getScrollDelta() > 0 ? 1 : -1, mc.player.isShiftKeyDown())) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void leave(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientBook.forgetAll();
            HandTool.clear();
        }

        @SubscribeEvent
        public static void sound(PlaySoundEvent e) {
            if (e.getSound() != null && e.getSound().getLocation().getNamespace().equals(Telurica.ID) && !Config.SOUNDS.get()) e.setSound(null);
        }
    }
}
