package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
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
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

final class HeatRecoveryBlock extends BaseEntityBlock {
    static final TagKey<Item> MODULES = TagKey.create(Registries.ITEM, SolarChimney.id("heat_recovery_modules"));
    private static final MapCodec<HeatRecoveryBlock> CODEC = simpleCodec(HeatRecoveryBlock::new);

    HeatRecoveryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TurbineBlock.FACING, Direction.NORTH).setValue(TurbineBlock.ACTIVE, false));
    }

    @Override protected MapCodec<HeatRecoveryBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TurbineBlock.FACING, TurbineBlock.ACTIVE);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(TurbineBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(TurbineBlock.FACING, rotation.rotate(state.getValue(TurbineBlock.FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(TurbineBlock.FACING)));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HeatRecoveryEntity(pos, state); }

    @Override public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModContent.HEAT_ENTITY.get(), HeatRecoveryEntity::tick);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(TurbineBlock.ACTIVE) && random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + .35 + random.nextDouble() * .3,
                pos.getY() + 1.05, pos.getZ() + .35 + random.nextDouble() * .3, 0, .018, 0);
        }
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                         Player player, InteractionHand hand, BlockHitResult hit) {
        if (FluidUtil.getFluidHandler(stack).isPresent()
            && level.getBlockEntity(pos) instanceof HeatRecoveryEntity recovery) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (FluidUtil.interactWithFluidHandler(player, hand, recovery.coolant())) return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof HeatRecoveryEntity recovery)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new HeatRecoveryMenu(id, inventory, recovery),
                Component.translatable("block.solar_chimney.heat_recovery")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (level instanceof ServerLevel server && previous.is(this)
            && previous.getValue(TurbineBlock.FACING) != state.getValue(TurbineBlock.FACING)) server.invalidateCapabilities(pos);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel && !replacement.is(this) && level.getBlockEntity(pos) instanceof HeatRecoveryEntity recovery) {
            recovery.upgrades().drop(level, pos);
            var module = recovery.module().extractItem(0, 1, false);
            if (!module.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), module);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}
