package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

final class TurbineBlock extends BaseEntityBlock {
    private static final MapCodec<TurbineBlock> CODEC = simpleCodec(TurbineBlock::new);
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    TurbineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<TurbineBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurbineEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof TurbineEntity turbine) {
            turbine.setOwner(player.getUUID());
        }
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModContent.TURBINE_ENTITY.get(),
            level.isClientSide ? TurbineEntity::clientTick : TurbineEntity::serverTick);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos source, boolean moved) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TurbineEntity turbine) {
            turbine.invalidateStructure();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!state.is(replacement.getBlock()) && level instanceof ServerLevel serverLevel
            && level.getBlockEntity(pos) instanceof TurbineEntity turbine) {
            invalidateCoolingInlets(serverLevel, pos);
            dropSlotContents(level, pos, turbine.fuelSlot());
            dropSlotContents(level, pos, turbine.fuelReturns());
            turbine.upgradeSlot().drop(level, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    private static void dropSlotContents(Level level, BlockPos pos, ItemStackHandler slot) {
        for (int index = 0; index < slot.getSlots(); index++) {
            ItemStack contents = slot.getStackInSlot(index);
            if (!contents.isEmpty()) {
                slot.setStackInSlot(index, ItemStack.EMPTY);
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), contents);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return openMenu(level, player, level.getBlockEntity(pos) instanceof TurbineEntity turbine ? turbine : null, pos);
    }

    static InteractionResult openMenu(Level level, Player player, @Nullable TurbineEntity turbine, BlockPos accessedPos) {
        if (turbine == null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
            if (!TurbineAccess.canOperate(turbine, player)) {
                TurbineAccess.showAccessDenied(player);
                return InteractionResult.CONSUME;
            }
            serverPlayer.openMenu(new SimpleMenuProvider(
                (id, inventory, viewer) -> new TurbineMenu(id, inventory, turbine, accessedPos),
                Component.translatable("menu.solar_chimney.turbine")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        Direction face = state.getValue(FACING);
        if (!previous.is(this)) {
            invalidateCoolingInlets(serverLevel, pos);
        } else {
            Direction oldFace = previous.getValue(FACING);
            if (oldFace != face) {
                serverLevel.invalidateCapabilities(pos);
                serverLevel.invalidateCapabilities(pos.relative(oldFace));
                serverLevel.invalidateCapabilities(pos.relative(face));
                serverLevel.invalidateCapabilities(pos.relative(oldFace).above());
                serverLevel.invalidateCapabilities(pos.relative(face).above());
            }
        }
    }

    private static void invalidateCoolingInlets(ServerLevel level, BlockPos pos) {
        for (var side : Direction.Plane.HORIZONTAL) {
            level.invalidateCapabilities(pos.relative(side));
            level.invalidateCapabilities(pos.relative(side).above());
        }
    }
}
