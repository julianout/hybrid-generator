package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

record ConcentratorAssembly(boolean requested, int layers, int missing, boolean unloaded) {
    static final TagKey<Block> CASINGS = TagKey.create(Registries.BLOCK, SolarChimney.id("concentrator_casings"));
    static final ConcentratorAssembly NONE = new ConcentratorAssembly(false, 0, 0, false);

    static ConcentratorAssembly scan(ServerLevel level, BlockPos turbine, int columnHeight, Direction output) {
        BlockPos port = turbine.relative(output);
        var cell = new BlockPos.MutableBlockPos();
        if (!hasFoundationPiece(level, turbine, cell)) {
            return NONE;
        }
        if (!SolarStructure.isLoaded(level, turbine, 1)) {
            return new ConcentratorAssembly(true, 0, 0, true);
        }

        int layers = 0;
        int missing = 0;
        for (int y = 0; y <= columnHeight; y++) {
            int gaps = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 || dx != 0 && dz != 0 && !SolarConfig.machines().corner(y)) {
                        continue;
                    }
                    var state = level.getBlockState(cell.set(turbine.getX() + dx, turbine.getY() + y, turbine.getZ() + dz));
                    boolean hatch = y == 0 && cell.equals(port);
                    boolean matches = hatch
                        ? state.is(ModContent.SERVICE_HATCH.get()) && state.getValue(TurbineBlock.FACING) == output
                        : state.is(CASINGS);
                    if (!matches) {
                        gaps++;
                    }
                }
            }
            if (gaps == 0 && missing == 0) {
                layers++;
            }
            missing += gaps;
        }
        // The turbine and receiver rings form together. Additional finished rings appear as the player builds upward.
        return new ConcentratorAssembly(true, layers >= 2 ? layers : 0, missing, false);
    }

    private static boolean hasFoundationPiece(ServerLevel level, BlockPos turbine, BlockPos.MutableBlockPos cell) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx == 0 && dz == 0) || dx != 0 && dz != 0 && !SolarConfig.machines().corner(0)
                    || !level.hasChunkAt(cell.set(turbine.getX() + dx, turbine.getY(), turbine.getZ() + dz))) {
                    continue;
                }
                var state = level.getBlockState(cell);
                if (state.is(CASINGS) || state.is(ModContent.SERVICE_HATCH.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    boolean formed() {
        return layers >= 2;
    }
}
