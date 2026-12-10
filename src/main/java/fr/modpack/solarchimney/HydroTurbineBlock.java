package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

final class HydroTurbineBlock extends BaseEntityBlock {
    private static final MapCodec<HydroTurbineBlock> CODEC = simpleCodec(HydroTurbineBlock::new);

    HydroTurbineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TurbineBlock.FACING, Direction.NORTH).setValue(TurbineBlock.ACTIVE, false));
    }

    @Override protected MapCodec<HydroTurbineBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TurbineBlock.FACING, TurbineBlock.ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(TurbineBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(TurbineBlock.FACING, rotation.rotate(state.getValue(TurbineBlock.FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(TurbineBlock.FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HydroTurbineEntity(pos, state); }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModContent.HYDRO_ENTITY.get(),
            level.isClientSide ? HydroTurbineEntity::clientTick : HydroTurbineEntity::serverTick);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos source, boolean moved) {
        if (level.getBlockEntity(pos) instanceof HydroTurbineEntity turbine) turbine.invalidateStructure();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (level instanceof ServerLevel server && previous.is(this)
            && previous.getValue(TurbineBlock.FACING) != state.getValue(TurbineBlock.FACING)) server.invalidateCapabilities(pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel && !replacement.is(this) && level.getBlockEntity(pos) instanceof HydroTurbineEntity turbine) {
            turbine.upgrades().drop(level, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return level.getBlockEntity(pos) instanceof HydroTurbineEntity turbine ? open(level, pos, player, turbine) : InteractionResult.PASS;
    }

    static InteractionResult open(Level level, BlockPos accessed, Player player, HydroTurbineEntity turbine) {
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new HydroMenu(id, inventory, turbine, accessed),
                Component.translatable("menu.solar_chimney.hydro_turbine")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
