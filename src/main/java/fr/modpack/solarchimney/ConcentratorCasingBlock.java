package fr.modpack.solarchimney;

import java.util.Locale;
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

    enum Part implements StringRepresentable {
        FRAME, BASE_CORNER, CORNER, FOOTING, GRILLE, APERTURE, COLUMN, ROTOR;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
