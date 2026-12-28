package telurica.registry;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;
import telurica.book.BookItem;

/** A better cover on the same book: the energy and the owner come along. */
public final class CoverRecipe extends ShapedRecipe {
    private final ItemStack out;

    private CoverRecipe(ShapedRecipe r) {
        super(r.getId(), r.getGroup(), CraftingBookCategory.EQUIPMENT, r.getWidth(), r.getHeight(), r.getIngredients(), r.getResultItem(RegistryAccess.EMPTY));
        out = r.getResultItem(RegistryAccess.EMPTY);
    }

    @Override
    public ItemStack assemble(CraftingContainer grid, RegistryAccess access) {
        var s = out.copy();
        for (int i = 0; i < grid.getContainerSize(); i++) {
            var in = grid.getItem(i);
            if (in.getItem() instanceof BookItem && in.hasTag()) s.setTag(in.getTag().copy());
        }
        return s;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRegistry.COVER_RECIPE.get();
    }

    public static final class Serializer implements RecipeSerializer<CoverRecipe> {
        @Override
        public CoverRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new CoverRecipe(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
        }

        @Nullable
        @Override
        public CoverRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            var r = RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buf);
            return r == null ? null : new CoverRecipe(r);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, CoverRecipe r) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, r);
        }
    }
}
