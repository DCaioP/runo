package runo.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import runo.book.BookStore;
import runo.book.Grimoire;
import runo.registry.ModRegistry;

/** Three blocks of carved stone that do what took ten Runo. */
public final class MonolithBlock extends Block implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final VoxelShape[] SHAPE = {
            Shapes.or(box(0, 0, 0, 16, 4, 16), box(3, 4, 3, 13, 16, 13)), box(3, 0, 3, 13, 16, 13),
            Shapes.or(box(3, 0, 3, 13, 8, 13), box(5, 8, 5, 11, 14, 11))};

    public MonolithBlock(Properties p) {
        super(p.pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(PART);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPE[s.getValue(PART)];
    }

    @Override
    @SuppressWarnings("deprecation")
    public RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        var p = c.getClickedPos();
        for (int i = 1; i < 3; i++) if (c.getLevel().isOutsideBuildHeight(p.above(i)) || !c.getLevel().getBlockState(p.above(i)).canBeReplaced(c)) return null;
        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, @Nullable LivingEntity who, ItemStack stack) {
        for (int i = 1; i < 3; i++) level.setBlock(pos.above(i), s.setValue(PART, i), 3);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState s, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        int part = s.getValue(PART);
        boolean broken = side == Direction.UP && part < 2 && !(other.is(this) && other.getValue(PART) == part + 1)
                || side == Direction.DOWN && part > 0 && !(other.is(this) && other.getValue(PART) == part - 1);
        return broken ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s;
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState s, Player p) {
        var base = pos.below(s.getValue(PART));
        // The base carries the drop; in creative nothing should fall.
        if (!level.isClientSide && s.getValue(PART) > 0 && level.getBlockState(base).is(this)) level.destroyBlock(base, !p.isCreative() && p.hasCorrectToolForDrops(s), p);
        super.playerWillDestroy(level, pos, s, p);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MonolithBlockEntity m) m.dropAll();
        super.onRemove(s, level, pos, next, moving);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer p) || !(level.getBlockEntity(pos.below(s.getValue(PART))) instanceof MonolithBlockEntity m)) return InteractionResult.PASS;
        // With the book open, touching it hands over the draft, or ties it when the Link is the page; otherwise its own screen opens.
        if (BookStore.of(p).open && Grimoire.tie(p, m)) return InteractionResult.CONSUME;
        if (BookStore.of(p).open && Grimoire.deliver(p, m)) return InteractionResult.CONSUME;
        NetworkHooks.openScreen(p, m, m.getBlockPos());
        return InteractionResult.CONSUME;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return s.getValue(PART) == 0 ? new MonolithBlockEntity(pos, s) : null;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        if (type != ModRegistry.MONOLITH_ENTITY.get() || level.isClientSide) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<MonolithBlockEntity>) (l, p, st, m) -> m.serverTick();
    }
}
