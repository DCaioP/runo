package runo.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import runo.Config;
import runo.Runo;
import runo.client.BookScreen;
import runo.client.Words;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.Locale;

/** What each thing does, for whoever looks it up in JEI. Only loaded when JEI is there. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return Runo.id("pages");
    }

    @Override
    public void registerRecipes(@NotNull IRecipeRegistration r) {
        ModRegistry.PAGES.forEach((p, i) -> {
            var key = p.name().toLowerCase(Locale.ROOT);
            info(r, i.get(), Component.translatable("runo.page." + key), Component.literal(String.join("\n", Words.hints("runo.hint." + key))));
        });
        info(r, ModRegistry.PRIMER.get(), Component.translatable("runo.tip.apprentice"), Component.translatable("runo.tip.apprentice.next"));
        info(r, ModRegistry.SHARD.get(), Component.translatable("runo.diary.hum.how.0"), Component.translatable("runo.diary.talk.how.3"));
        for (var b : List.of(ModRegistry.GRIMOIRE, ModRegistry.GRIMOIRE_DIAMOND, ModRegistry.GRIMOIRE_NETHERITE)) info(r, b.get(), Component.translatable("runo.diary.hum.how.1"), Component.translatable("runo.diary.hum.how.2"), Component.translatable("runo.diary.hum.how.3"));
        info(r, ModRegistry.NEST.get().asItem(), Component.translatable("runo.diary.talk.how.3"));
        info(r, ModRegistry.MONOLITH_ITEM.get(), Component.translatable("runo.diary.great.how.0"), Component.translatable("runo.diary.great.how.1"));
        info(r, ModRegistry.HOURGLASS.get(), Component.translatable("runo.tip.hourglass", Config.GLASS_HASTE.get()), Component.translatable("runo.tip.hourglass.not"), Component.translatable("runo.tip.hourglass.most", runo.core.Rack.GLASSES));
        info(r, ModRegistry.PLUME.get(), Component.translatable("runo.tip.plume"), Component.translatable("runo.tip.plume.where", Words.number(Config.FLIGHT.get())), Component.translatable("runo.diary.mountain.how.2"));
        info(r, ModRegistry.SPYGLASS.get(), Component.translatable("runo.tip.spyglass", Config.HAND_REACH.get()), Component.translatable("runo.tip.spyglass.where", Config.PLACE.get()), Component.literal(String.join("\n", Words.hints("runo.hint.far"))));
        info(r, ModRegistry.HEART.get(), Component.translatable("runo.diary.mountain.how.0", Words.number(Config.DEBT.get())), Component.translatable("runo.diary.mountain.how.1"));
    }

    private static void info(IRecipeRegistration r, Item item, Component... text) {
        r.addIngredientInfo(new ItemStack(item), VanillaTypes.ITEM_STACK, text);
    }

    @Override
    public void registerGuiHandlers(@NotNull IGuiHandlerRegistration r) {
        r.addGuiContainerHandler(BookScreen.class, new IGuiContainerHandler<>() {
            @Override
            public @NotNull List<Rect2i> getGuiExtraAreas(@NotNull BookScreen s) {
                return s.outside();
            }
        });
        r.addGuiContainerHandler(runo.client.MonolithScreen.class, new IGuiContainerHandler<>() {
            @Override
            public @NotNull List<Rect2i> getGuiExtraAreas(@NotNull runo.client.MonolithScreen s) {
                return s.outside();
            }
        });
    }
}
