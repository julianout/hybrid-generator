package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

final class SalinityBlock extends BaseEntityBlock {
    static final TagKey<Item> SALTS = TagKey.create(Registries.ITEM, SolarChimney.id("brine_salts"));
    static final TagKey<Item> MEMBRANES = TagKey.create(Registries.ITEM, SolarChimney.id("brine_membranes"));
    private static final MapCodec<SalinityBlock> CODEC = simpleCodec(SalinityBlock::new);
    private static final VoxelShape CASING = Block.box(0, 0, 0, 16, 14.5, 16);

    SalinityBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TurbineBlock.FACING, Direction.NORTH).setValue(TurbineBlock.ACTIVE, false));
    }

    @Override protected MapCodec<SalinityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return CASING; }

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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SalinityEntity(pos, state); }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModContent.BRINE_ENTITY.get(),
            level.isClientSide ? SalinityEntity::clientTick : SalinityEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if ((stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET))
            && level.getBlockEntity(pos) instanceof SalinityEntity dynamo) {
            var tank = stack.is(Items.BUCKET) ? dynamo.brine() : dynamo.water();
            if (stack.is(Items.BUCKET) && dynamo.brineAmount() < 1000 && !level.isClientSide) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            return FluidUtil.interactWithFluidHandler(player, hand, tank)
                ? ItemInteractionResult.CONSUME : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SalinityEntity dynamo)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new SalinityMenu(id, inventory, dynamo),
                Component.translatable("menu.solar_chimney.brine_dynamo")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (level instanceof ServerLevel server && previous.is(this)
            && previous.getValue(TurbineBlock.FACING) != state.getValue(TurbineBlock.FACING)) server.invalidateCapabilities(pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel && !replacement.is(this) && level.getBlockEntity(pos) instanceof SalinityEntity dynamo) {
            var salts = dynamo.salting().extractItem(0, Integer.MAX_VALUE, false);
            if (!salts.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), salts);
            var membrane = dynamo.membrane().extractItem(0, Integer.MAX_VALUE, false);
            if (!membrane.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), membrane);
            dynamo.upgrades().drop(level, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}
