package runo.playtest;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.registry.ModRegistry;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** What JEI has to say about the mod. It is asked directly, because where a slot is on the screen is up to every modpack. */
final class JeiScene {
    private JeiScene() {}

    static void run() {
        fresh();
        for (var item : List.of(ModRegistry.PRIMER.get(), ModRegistry.SHARD.get(), ModRegistry.GRIMOIRE.get(), ModRegistry.PAGES.get(Page.MOUNTAIN).get(), ModRegistry.HOURGLASS.get(), ModRegistry.PLUME.get(), ModRegistry.SPYGLASS.get())) for (boolean uses : new boolean[]{false, true}) {
            var s = new ItemStack(item);
            game(() -> {
                var jei = (IJeiRuntime) Class.forName("mezz.jei.common.Internal").getMethod("getJeiRuntime").invoke(null);
                jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, s));
                return null;
            });
            rest(10);
            check((uses ? "uses" : "recipes") + " of " + item, MC.screen != null, "no screen");
            shot("jei-" + item + (uses ? "-uses" : "-recipes"));
            if (MC.screen != null) tap(GLFW.GLFW_KEY_ESCAPE);
            rest(3);
        }
    }
}
