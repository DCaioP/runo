package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/** Blocks as other mods have them: a wood whose shapes go by names of their own, and a shape that the game has not. */
final class Oddities {
    /** Half a block that leans to a side, which it calls by the usual name, but any of the six. */
    static final class Roof extends Block {
        static final DirectionProperty FACING = DirectionProperty.create("facing", Direction.values());

        Roof() {
            super(BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS));
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING);
        }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
            return Block.box(0, 0, 0, 16, 9, 16);
        }
    }

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "runo_playtest");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "runo_playtest");
    private static final BlockBehaviour.Properties WOOD = BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS);
    static final RegistryObject<Block> BOARDS = add("driftwood_boards", () -> new Block(WOOD)), STEPS = add("driftwood_steps", () -> new StairBlock(() -> Blocks.STONE.defaultBlockState(), WOOD)),
            HALF = add("driftwood_half", () -> new SlabBlock(WOOD)), RAIL = add("driftwood_rail", () -> new FenceBlock(WOOD)), OAK_ROOF = add("oak_roof", Roof::new), SPRUCE_ROOF = add("spruce_roof", Roof::new),
            TRUNK = add("driftwood_trunk", () -> new RotatedPillarBlock(WOOD));

    private Oddities() {}

    private static RegistryObject<Block> add(String name, Supplier<Block> block) {
        var b = BLOCKS.register(name, block);
        ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties()));
        return b;
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}
