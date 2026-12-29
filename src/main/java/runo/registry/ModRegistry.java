package runo.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import runo.Runo;
import runo.block.MonolithBlock;
import runo.block.MonolithBlockEntity;
import runo.block.MonolithMenu;
import runo.block.NestBlock;
import runo.block.NestFeature;
import runo.block.TeluriteBudBlock;
import runo.book.BookItem;
import runo.book.BookMenu;
import runo.book.HourglassItem;
import runo.book.Page;
import runo.book.PlumeItem;
import runo.book.PrimerItem;
import runo.book.ShardItem;
import runo.book.SpyglassItem;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

public final class ModRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Runo.ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Runo.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Runo.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, Runo.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Runo.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, Runo.ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Runo.ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, Runo.ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Runo.ID);
    private static final DeferredRegister<com.mojang.serialization.Codec<? extends IGlobalLootModifier>> LOOT = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Runo.ID);

    // ---- blocks
    public static final RegistryObject<Block> TELURITE_BLOCK = block("telurite_block", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(1.5f, 3).sound(SoundType.AMETHYST).requiresCorrectToolForDrops().lightLevel(s -> 6)));
    public static final RegistryObject<Block> NEST = block("telurite_nest", () -> new NestBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(1.5f, 3).randomTicks().sound(SoundType.AMETHYST).requiresCorrectToolForDrops().lightLevel(s -> 3).pushReaction(PushReaction.NORMAL)));
    /** Small, medium, large, and the full cluster. */
    @SuppressWarnings("unchecked")
    public static final RegistryObject<Block>[] BUDS = new RegistryObject[]{
            bud("small_telurite_bud", 3, 4, 2, SoundType.SMALL_AMETHYST_BUD), bud("medium_telurite_bud", 4, 3, 4, SoundType.MEDIUM_AMETHYST_BUD),
            bud("large_telurite_bud", 5, 3, 6, SoundType.LARGE_AMETHYST_BUD), bud("telurite_cluster", 7, 3, 9, SoundType.AMETHYST_CLUSTER)};
    public static final RegistryObject<Block> MONOLITH = BLOCKS.register("monolith", () -> new MonolithBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(5, 1200).sound(SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> s.getValue(MonolithBlock.PART) == 2 ? 11 : 4)));
    public static final RegistryObject<BlockEntityType<MonolithBlockEntity>> MONOLITH_ENTITY = ENTITIES.register("monolith", () -> BlockEntityType.Builder.of(MonolithBlockEntity::new, MONOLITH.get()).build(null));

    // ---- items
    public static final RegistryObject<Item> SHARD = ITEMS.register("telurite_shard", () -> new ShardItem(new Item.Properties()));
    public static final RegistryObject<Item> PRIMER = ITEMS.register("apprentice_grimoire", () -> new PrimerItem(one()));
    public static final RegistryObject<Item> GRIMOIRE = ITEMS.register("grimoire", () -> new BookItem(0, one().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> GRIMOIRE_DIAMOND = ITEMS.register("grimoire_diamond", () -> new BookItem(1, one().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> GRIMOIRE_NETHERITE = ITEMS.register("grimoire_netherite", () -> new BookItem(2, one().rarity(Rarity.EPIC).fireResistant()));
    public static final Map<Page, RegistryObject<Item>> PAGES = new EnumMap<>(Page.class);
    public static final RegistryObject<Item> HOURGLASS = ITEMS.register("telurite_hourglass", () -> new HourglassItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> PLUME = ITEMS.register("telurite_plume", () -> new PlumeItem(one().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> SPYGLASS = ITEMS.register("telurite_spyglass", () -> new SpyglassItem(one().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> HEART, MONOLITH_ITEM;

    static {
        for (var p : Page.values()) PAGES.put(p, ITEMS.register(p.item, () -> new Page.PageItem(p, one())));
        HEART = ITEMS.register("heart_of_the_mountain", () -> new Item(one().rarity(Rarity.EPIC).fireResistant()));
        MONOLITH_ITEM = ITEMS.register("monolith", () -> new BlockItem(MONOLITH.get(), new Item.Properties().rarity(Rarity.RARE)));
    }

    // ---- the rest
    public static final RegistryObject<MenuType<BookMenu>> BOOK_MENU = MENUS.register("grimoire", () -> IForgeMenuType.create(BookMenu::new));
    public static final RegistryObject<MenuType<MonolithMenu>> MONOLITH_MENU = MENUS.register("monolith", () -> IForgeMenuType.create(MonolithMenu::new));
    public static final RegistryObject<SimpleParticleType> SPARK = PARTICLES.register("telurite_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> GLYPH = PARTICLES.register("glyph", () -> new SimpleParticleType(false));
    public static final RegistryObject<NestFeature> NEST_FEATURE = FEATURES.register("telurite_nest", NestFeature::new);
    public static final RegistryObject<RecipeSerializer<CoverRecipe>> COVER_RECIPE = RECIPES.register("cover", CoverRecipe.Serializer::new);

    public static final RegistryObject<SoundEvent> SOUND_OPEN = sound("grimoire.open"), SOUND_CLOSE = sound("grimoire.close"), SOUND_FLOAT = sound("grimoire.float"),
            SOUND_PAGE = sound("grimoire.page"), SOUND_AWAKEN = sound("grimoire.awaken"), SOUND_DRAW = sound("grimoire.draw"), SOUND_STAKE = sound("grimoire.stake"),
            SOUND_COPY = sound("grimoire.copy"), SOUND_LINK = sound("grimoire.link"), SOUND_CHARGE = sound("grimoire.charge"), SOUND_START = sound("work.start"),
            SOUND_FINISH = sound("work.finish"), SOUND_FAIL = sound("work.fail"), SOUND_CUT = sound("work.cut"), SOUND_LAND = sound("work.land"), SOUND_LIFT = sound("work.lift"),
            SOUND_LET_DOWN = sound("work.let_down"), SOUND_HUM = sound("monolith.hum"), SOUND_GEODE = sound("geode.hum"), SOUND_DEBT = sound("story.debt_settled");

    private ModRegistry() {}

    static {
        LOOT.register("shard", ShardModifier.CODEC);
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.literal("Runo")).icon(() -> new ItemStack(GRIMOIRE.get())).displayItems((params, out) -> ITEMS.getEntries().forEach(i -> {
            out.accept(i.get());
            if (i.get() instanceof BookItem) {
                var full = new ItemStack(i.get());
                BookItem.setEnergy(full, BookItem.capacity(full));
                out.accept(full);
            }
        })).build());
    }

    private static Item.Properties one() {
        return new Item.Properties().stacksTo(1);
    }

    private static RegistryObject<Block> block(String name, Supplier<Block> make) {
        var b = BLOCKS.register(name, make);
        ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties()));
        return b;
    }

    private static RegistryObject<Block> bud(String name, int height, int inset, int light, SoundType sound) {
        return block(name, () -> new TeluriteBudBlock(height, inset, BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).forceSolidOn().noOcclusion().randomTicks().sound(sound).strength(1.5f).lightLevel(s -> light).pushReaction(PushReaction.DESTROY)));
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Runo.id(name)));
    }

    public static void register(IEventBus bus) {
        for (var r : new DeferredRegister<?>[]{BLOCKS, ITEMS, ENTITIES, MENUS, SOUNDS, PARTICLES, RECIPES, FEATURES, TABS, LOOT}) r.register(bus);
    }
}
