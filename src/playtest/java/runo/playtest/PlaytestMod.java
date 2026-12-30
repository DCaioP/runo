package runo.playtest;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import runo.core.Gift;

@Mod("runo_playtest")
public final class PlaytestMod {
    /** Gifts that give nothing, to see what the book does with one: some that stack, and one that wears out, as a tool would. */
    private static final class Trinket extends Item implements Gift {
        Trinket(Properties p) {
            super(p);
        }
    }

    /** One tool for stone, earth and wood, as many mods have and the game has not. */
    private static final class Paxel extends DiggerItem {
        Paxel(Properties p) {
            super(5, -3, Tiers.NETHERITE, BlockTags.MINEABLE_WITH_PICKAXE, p);
        }

        private static boolean cuts(BlockState s) {
            return s.is(BlockTags.MINEABLE_WITH_PICKAXE) || s.is(BlockTags.MINEABLE_WITH_SHOVEL) || s.is(BlockTags.MINEABLE_WITH_AXE);
        }

        @Override
        public float getDestroySpeed(ItemStack stack, BlockState s) {
            return cuts(s) ? speed : 1;
        }

        @Override
        public boolean isCorrectToolForDrops(ItemStack stack, BlockState s) {
            return cuts(s);
        }
    }

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "runo_playtest");
    static final RegistryObject<Item> FEATHER = ITEMS.register("feather", () -> new Trinket(new Item.Properties())), LENS = ITEMS.register("lens", () -> new Trinket(new Item.Properties().durability(20))),
            PAXEL = ITEMS.register("paxel", () -> new Paxel(new Item.Properties()));

    public PlaytestMod() {
        if (!System.getProperty("runo.playtest.join", "").isEmpty()) return; // a server that somebody joins does not know them
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
        Oddities.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
