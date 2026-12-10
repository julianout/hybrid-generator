package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

final class EvaporationBasinBlock extends BaseEntityBlock {
    static final BooleanProperty WET = BooleanProperty.create("wet");
    static final BooleanProperty HAS_CRYSTALS = BooleanProperty.create("has_crystals");
    private static final VoxelShape OUTLINE = Block.box(0, 0, 0, 16, 5, 16);
    private static final MapCodec<EvaporationBasinBlock> CODEC = simpleCodec(EvaporationBasinBlock::new);

    EvaporationBasinBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WET, false).setValue(HAS_CRYSTALS, false)
            .setValue(TurbineBlock.ACTIVE, false));
    }

    @Override protected MapCodec<EvaporationBasinBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return OUTLINE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new EvaporationBasinEntity(pos, state); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WET, HAS_CRYSTALS, TurbineBlock.ACTIVE);
    }

    @Override public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModContent.EVAPORATION_ENTITY.get(), EvaporationBasinEntity::tick);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(TurbineBlock.ACTIVE) && random.nextInt(7) == 0) {
            level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + .2 + random.nextDouble() * .6,
                pos.getY() + .28, pos.getZ() + .2 + random.nextDouble() * .6, 0, .025, 0);
        }
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                         Player player, InteractionHand hand, BlockHitResult hit) {
        if (FluidUtil.getFluidHandler(stack).isPresent() && level.getBlockEntity(pos) instanceof EvaporationBasinEntity basin) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (FluidUtil.interactWithFluidHandler(player, hand, basin.tank())) return ItemInteractionResult.CONSUME;
            player.displayClientMessage(Component.translatable("message.solar_chimney.basin.salty_only"), true);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof EvaporationBasinEntity basin)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new EvaporationBasinMenu(id, inventory, basin),
                ModContent.EVAPORATION_BASIN.get().getName()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel && !replacement.is(this) && level.getBlockEntity(pos) instanceof EvaporationBasinEntity basin) {
            var crystals = basin.output().extractItem(0, 64, false);
            if (!crystals.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), crystals);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}
