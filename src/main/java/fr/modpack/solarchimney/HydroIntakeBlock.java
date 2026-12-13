package fr.modpack.solarchimney;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

final class HydroIntakeBlock extends BaseEntityBlock {
    private static final MapCodec<HydroIntakeBlock> CODEC = simpleCodec(HydroIntakeBlock::new);

    HydroIntakeBlock(Properties properties) { super(properties); }

    @Override protected MapCodec<HydroIntakeBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HydroIntakeEntity(pos, state); }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        var drops = super.getDrops(state, context);
        if (!(context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof HydroIntakeEntity intake)
            || intake.amount() == 0) return drops;
        // Keep the loot table's tool/explosion rules. Even a modified table returning several
        // inlets gets just one filled item. Loot previews must never drain the live tank.
        for (int i = 0; i < drops.size(); i++) {
            var drop = drops.get(i);
            if (!drop.is(asItem())) continue;
            var result = new ArrayList<>(drops);
            var filled = drop.copyWithCount(1);
            intake.copyWaterTo(filled, context.getLevel().registryAccess());
            result.set(i, filled);
            if (drop.getCount() > 1) result.add(drop.copyWithCount(drop.getCount() - 1));
            return result;
        }
        return drops;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                         Player player, InteractionHand hand, BlockHitResult hit) {
        if (hit.getDirection() != Direction.DOWN && FluidUtil.getFluidHandler(stack).isPresent()
            && level.getBlockEntity(pos) instanceof HydroIntakeEntity intake) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (FluidUtil.interactWithFluidHandler(player, hand, intake.inlet())) return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        var turbine = HydroStructure.controllerFor(level, pos);
        return turbine == null ? InteractionResult.PASS : HydroTurbineBlock.open(level, pos, player, turbine);
    }
}
