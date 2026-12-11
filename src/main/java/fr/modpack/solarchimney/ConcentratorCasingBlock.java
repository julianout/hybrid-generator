package fr.modpack.solarchimney;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

final class ConcentratorCasingBlock extends Block {
    // The placed casing is always FRAME. The renderer uses the other baked models for the assembled shell.
    static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    ConcentratorCasingBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.FRAME));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    // This block has no block entity to invalidate cached fuel and coolant connections for us.
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
        super.onPlace(state, level, pos, previous, moved);
        if (!previous.is(this) && level instanceof ServerLevel server) server.invalidateCapabilities(pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!replacement.is(this) && level instanceof ServerLevel server) server.invalidateCapabilities(pos);
        super.onRemove(state, level, pos, replacement, moved);
    }

    enum Part implements StringRepresentable {
        FRAME, BASE_CORNER, CORNER, FOOTING, GRILLE, APERTURE, COLUMN, ROTOR;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
