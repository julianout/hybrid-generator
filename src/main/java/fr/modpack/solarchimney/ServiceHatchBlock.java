package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

final class ServiceHatchBlock extends Block {
    ServiceHatchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TurbineBlock.FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TurbineBlock.FACING);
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
        return rotate(state, mirror.getRotation(state.getValue(TurbineBlock.FACING)));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (level instanceof ServerLevel serverLevel && state != previous) {
            serverLevel.invalidateCapabilities(pos);
            serverLevel.invalidateCapabilities(pos.above());
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (level instanceof ServerLevel serverLevel && !replacement.is(this)) {
            serverLevel.invalidateCapabilities(pos);
            serverLevel.invalidateCapabilities(pos.above());
        }
        super.onRemove(state, level, pos, replacement, moved);
    }

    @Nullable
    static TurbineEntity turbineAt(Level level, BlockPos pos, BlockState state, @Nullable Direction side) {
        Direction front = state.getValue(TurbineBlock.FACING);
        if (side != null && side != front) {
            return null;
        }
        var turbinePosition = pos.relative(front.getOpposite());
        if (level.hasChunkAt(turbinePosition) && level.getBlockEntity(turbinePosition) instanceof TurbineEntity turbine
            && turbine.getBlockState().getValue(TurbineBlock.FACING) == front) {
            return turbine;
        }
        return null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return TurbineBlock.openMenu(level, player, turbineAt(level, pos, state, null), pos);
    }
}
