package runo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import runo.Config;
import runo.Runo;
import runo.book.BookItem;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

/** Where the game calls the client side of the mod. */
public final class ClientEvents {
    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = Runo.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                Seen.prepare();
                MenuScreens.register(ModRegistry.BOOK_MENU.get(), BookScreen::new);
                MenuScreens.register(ModRegistry.MONOLITH_MENU.get(), MonolithScreen::new);
            });
        }

        /** After the game has read its own words. */
        @SubscribeEvent
        public static void words(RegisterClientReloadListenersEvent e) {
            e.registerReloadListener((ResourceManagerReloadListener) m -> Words.lay());
        }

        @SubscribeEvent
        public static void settings(ModConfigEvent e) {
            if (e.getConfig().getSpec() == Config.CLIENT_SPEC && !(e instanceof ModConfigEvent.Unloading)) Minecraft.getInstance().execute(Words::lay);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (var k : Keys.ALL) e.register(k);
        }

        @SubscribeEvent
        public static void shaders(RegisterShadersEvent e) {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), Runo.id("veil"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> Veil.copy = s);
            } catch (java.io.IOException x) {
                throw new java.io.UncheckedIOException(x);
            }
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(ModRegistry.MONOLITH_ENTITY.get(), c -> new MonolithRenderer());
        }

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (var skin : e.getSkins()) if (e.getSkin(skin) instanceof PlayerRenderer r) SeenLayer.on(r, e.getContext().getItemInHandRenderer());
        }

        @SubscribeEvent
        public static void models(ModelEvent.RegisterAdditional e) {
            for (var m : BookItemRenderer.FLAT) e.register(Runo.id(m));
        }

        @SubscribeEvent
        public static void particles(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(ModRegistry.SPARK.get(), s -> Particles.of(s, true));
            e.registerSpriteSet(ModRegistry.GLYPH.get(), s -> Particles.of(s, false));
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "grimoire", (gui, g, partial, w, h) -> {
                Hud.draw(g, partial, w, h);
                gui.leftHeight += Hud.lift(partial); // hearts, armour, food, air, and whatever other mods pile over them
                gui.rightHeight += Hud.lift(partial);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = Runo.ID, value = Dist.CLIENT)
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
            if (ClientBook.book != null) Kin.learn();
            Keys.tick();
            Gesture.tick();
            Hints.tick();
            HandTool.tick();
            Wielded.tick();
            if (!mc.options.keyAttack.isDown()) Game.refused = false;
            Seen.tick();
            Floating.tick();
            Flight.tick();
            Plumes.tick();
            Lifted.tick();
            Scenes.tick();
            Spyglass.tick();
            Chime.tick();
        }

        @SubscribeEvent
        public static void frame(TickEvent.RenderTickEvent e) {
            if (e.phase == TickEvent.Phase.START && Minecraft.getInstance().level != null) Chime.frame();
        }

        @SubscribeEvent
        public static void level(RenderLevelStageEvent e) {
            var mc = Minecraft.getInstance();
            var stage = e.getStage();
            if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
                ClientBook.seconds = (ClientBook.ticks + mc.getFrameTime()) / 20.0;
                Light.look(e.getCamera());
                HandTool.frame();
                Seen.frame(mc.getFrameTime());
                Late.open();
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                var cam = e.getCamera().getPosition();
                var buffers = mc.renderBuffers().bufferSource();
                Floating.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Flight.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Lifted.draw(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                Scenes.drawSolid(e.getPartialTick(), cam, e.getPoseStack(), buffers);
                buffers.endBatch();
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                WorldView.before();
            } else if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                WorldView.draw(e);
                Late.close();
            }
        }

        /** Early, so that whoever animates the hands of the game does not move what is not there. */
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void hand(RenderHandEvent e) {
            HandTool.render(e);
        }

        @SubscribeEvent
        public static void body(RenderPlayerEvent.Pre e) {
            Seen.pose(e.getEntity(), e.getRenderer().getModel(), e.getPartialTick());
        }

        private static boolean bent;
        /** How things stood before, for the name over the head: it does not lean with the body. */
        private static final org.joml.Matrix4f UPRIGHT = new org.joml.Matrix4f();

        /** Last of all: whoever keeps a player from being drawn has said so by now, and what is begun here is ended below. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bend(RenderPlayerEvent.Pre e) {
            var f = Plumes.of(e.getEntity());
            bent = f != null && !Seen.figure(e.getPartialTick());
            if (!bent) return;
            e.getPoseStack().pushPose();
            UPRIGHT.set(e.getPoseStack().last().pose());
            Poise.bend(f, e.getEntity().getId(), e.getPoseStack(), e.getPartialTick());
        }

        @SubscribeEvent
        public static void name(net.minecraftforge.client.event.RenderNameTagEvent e) {
            if (bent && e.getEntity() instanceof net.minecraft.world.entity.player.Player) e.getPoseStack().last().pose().set(UPRIGHT);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void unbend(RenderPlayerEvent.Post e) {
            if (bent) e.getPoseStack().popPose();
            bent = false;
        }

        @SubscribeEvent
        public static void eyes(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles e) {
            var mc = Minecraft.getInstance();
            var f = mc.player == null || !Updraft.own(mc.player) ? null : Plumes.of(mc.player);
            if (f != null) e.setPitch(e.getPitch() + Poise.nod(f));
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

        /** The two that the game writes at a height of their own. */
        private static final java.util.Set<net.minecraft.resources.ResourceLocation> FIXED = java.util.Set.of(VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.JUMP_BAR.id());
        private static int lifted;

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void lift(RenderGuiOverlayEvent.Pre e) {
            if (!FIXED.contains(e.getOverlay().id())) return;
            lifted = Hud.lift(e.getPartialTick());
            e.getGuiGraphics().pose().translate(0, -lifted, 0);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void letDown(RenderGuiOverlayEvent.Post e) {
            if (!FIXED.contains(e.getOverlay().id())) return;
            e.getGuiGraphics().pose().translate(0, lifted, 0);
            lifted = 0;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void key(InputEvent.Key e) {
            if (e.getAction() != org.lwjgl.glfw.GLFW.GLFW_REPEAT) Hints.struck(com.mojang.blaze3d.platform.InputConstants.getKey(e.getKey(), e.getScanCode()), e.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS);
            Keys.alone();
            switch (e.getAction()) {
                case org.lwjgl.glfw.GLFW.GLFW_PRESS -> Keys.pressed(e.getKey(), e.getScanCode(), e.getModifiers());
                case org.lwjgl.glfw.GLFW.GLFW_RELEASE -> Keys.released(e.getKey(), e.getScanCode());
                default -> Keys.repeated(e.getKey(), e.getScanCode(), e.getModifiers());
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void button(InputEvent.MouseButton.Pre e) {
            Hints.struck(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(e.getButton()), e.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS);
        }

        /** The server reckons the same for itself: see {@link runo.book.Wings}. */
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void aloft(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed e) {
            if (e.getEntity() == Minecraft.getInstance().player && Plumes.ready()) runo.book.Wings.steady(e);
        }

        /** The server reckons the same for itself: see {@link runo.book.Wield}. */
        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public static void speed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed e) {
            var tool = e.getEntity() == Minecraft.getInstance().player ? ClientBook.breaks(e.getState()) : null;
            if (tool != null) runo.book.Wield.speed(e, tool);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void harvest(net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck e) {
            var tool = e.getEntity() == Minecraft.getInstance().player ? ClientBook.breaks(e.getTargetBlock()) : null;
            if (tool != null) runo.book.Wield.harvest(e, tool);
        }

        @SubscribeEvent
        public static void use(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
            if (e.getEntity() == Minecraft.getInstance().player && ClientBook.wields()) runo.book.Wield.use(e);
        }

        @SubscribeEvent
        public static void use(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem e) {
            if (e.getEntity() == Minecraft.getInstance().player && ClientBook.wields()) runo.book.Wield.use(e);
        }

        /** The button is still down from a blow that was refused. */
        private static boolean refused;

        private static boolean refuses(Minecraft mc) {
            if (mc.level == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer() || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h) || h.getType() != HitResult.Type.BLOCK
                    || !ClientBook.refuses(mc.level.getBlockState(h.getBlockPos()), !refused)) return false;
            refused = true;
            return true;
        }

        /** The open page takes the mouse buttons it uses and leaves the others alone. */
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void click(InputEvent.InteractionKeyMappingTriggered e) {
            var mc = Minecraft.getInstance();
            if (mc.player == null) return;
            if (e.isUseItem() ? Gesture.use() || Spyglass.use(e.getHand()) : e.isAttack() && (Gesture.hit() || Spyglass.hit() || refuses(mc))) {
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
            Hints.turned(e.getScrollDelta() > 0 ? 1 : -1);
            if (Gesture.scroll(e.getScrollDelta() > 0 ? 1 : -1, mc.player.isShiftKeyDown(), Keys.sprint())) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void recipes(net.minecraftforge.client.event.RecipesUpdatedEvent e) {
            Kin.forget();
        }

        @SubscribeEvent
        public static void tags(net.minecraftforge.event.TagsUpdatedEvent e) {
            Kin.forget();
        }

        @SubscribeEvent
        public static void leave(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientBook.forgetAll();
            Kin.forget();
            HandTool.clear();
            Chime.clear();
        }

        @SubscribeEvent
        public static void sound(PlaySoundEvent e) {
            if (e.getSound() != null && e.getSound().getLocation().getNamespace().equals(Runo.ID)) e.setSound(Config.SOUNDS.get() ? Chime.soft(Chime.heard(e.getSound())) : null);
        }
    }
}
