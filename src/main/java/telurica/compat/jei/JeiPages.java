package telurica.compat.jei;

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
import telurica.Config;
import telurica.Telurica;
import telurica.client.BookScreen;
import telurica.registry.ModRegistry;

import java.util.List;
import java.util.Locale;

/** What each thing does, for whoever looks it up in JEI. Only loaded when JEI is there. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return Telurica.id("pages");
    }

    @Override
    public void registerRecipes(@NotNull IRecipeRegistration r) {
        ModRegistry.PAGES.forEach((p, i) -> {
            var key = p.name().toLowerCase(Locale.ROOT);
            info(r, i.get(), Component.translatable("telurica.page." + key), Component.translatable("telurica.hint." + key));
        });
        info(r, ModRegistry.SHARD.get(), Component.translatable("telurica.diary.hum.how.0"), Component.translatable("telurica.diary.talk.how.3"));
        for (var b : List.of(ModRegistry.GRIMOIRE, ModRegistry.GRIMOIRE_DIAMOND, ModRegistry.GRIMOIRE_NETHERITE)) info(r, b.get(), Component.translatable("telurica.diary.hum.how.1"), Component.translatable("telurica.diary.hum.how.2"), Component.translatable("telurica.diary.hum.how.3"));
        info(r, ModRegistry.NEST.get().asItem(), Component.translatable("telurica.diary.talk.how.3"));
        info(r, ModRegistry.MONOLITH_ITEM.get(), Component.translatable("telurica.diary.great.how.0"), Component.translatable("telurica.diary.great.how.1"));
        info(r, ModRegistry.HEART.get(), Component.translatable("telurica.diary.mountain.how.0", String.format("%,d", Config.DEBT.get())), Component.translatable("telurica.diary.mountain.how.1"));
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
    }
}
