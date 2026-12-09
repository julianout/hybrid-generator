package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

final class SolarStructure {
    static final TagKey<Block> SHAFTS = tag("shafts");
    static final TagKey<Block> COLLECTORS = tag("collectors");
    private static final long DAY_LENGTH = 24_000L;

    private SolarStructure() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("solar_chimney", name));
    }

    static Layout scan(ServerLevel level, BlockPos turbine, SolarConfig.Settings settings) {
        if (!isLoaded(level, turbine, 0)) {
            return new Layout(0, 0, 0, 0, Reason.CHUNKS_UNLOADED);
        }

        int height = 0;
        BlockPos.MutableBlockPos outlet = turbine.mutable().move(0, 1, 0);
        while (height <= settings.maxHeight() && !level.isOutsideBuildHeight(outlet)
            && level.getBlockState(outlet).is(SHAFTS)) {
            height++;
            outlet.move(0, 1, 0);
        }

        int radius = 0;
        int sunlit = 0;
        int roofY = turbine.getY() + 1;
        boolean unloadedRoof = false;
        for (int ring = 1; ring <= settings.maxRadius(); ring++) {
            if (!isLoaded(level, turbine, ring)) {
                unloadedRoof = true;
                break;
            }
            int exposed = scanRing(level, turbine.getX(), roofY, turbine.getZ(), ring);
            if (exposed < 0) {
                break;
            }
            radius = ring;
            sunlit += exposed;
        }

        Reason problem = null;
        if (height < settings.minHeight()) {
            problem = Reason.SHAFT_TOO_SHORT;
        } else if (height > settings.maxHeight()) {
            problem = Reason.SHAFT_TOO_TALL;
        } else if (level.isOutsideBuildHeight(outlet) || !level.getBlockState(outlet).isAir()
            || (level.dimensionType().hasSkyLight() && !isExposed(level, outlet.getX(), outlet.getY(), outlet.getZ()))) {
            problem = Reason.OUTLET_BLOCKED;
        } else if (radius < settings.minRadius()) {
            problem = unloadedRoof ? Reason.CHUNKS_UNLOADED : Reason.CANOPY_TOO_SMALL;
        }

        return new Layout(height, radius, 4 * radius * (radius + 1), sunlit, problem);
    }

    private static int scanRing(ServerLevel level, int centerX, int y, int centerZ, int ring) {
        var position = new BlockPos.MutableBlockPos();
        int exposed = 0;
        // Walk each side clockwise. The end of one side is the first position of the next side.
        for (int offset = -ring; offset < ring; offset++) {
            int north = scanCollector(level, position.set(centerX + offset, y, centerZ - ring));
            int east = scanCollector(level, position.set(centerX + ring, y, centerZ + offset));
            int south = scanCollector(level, position.set(centerX - offset, y, centerZ + ring));
            int west = scanCollector(level, position.set(centerX - ring, y, centerZ - offset));
            if (north < 0 || east < 0 || south < 0 || west < 0) {
                return -1;
            }
            exposed += north + east + south + west;
        }
        return exposed;
    }

    private static int scanCollector(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).is(COLLECTORS)) {
            return -1;
        }
        return level.dimensionType().hasSkyLight() && isExposed(level, pos.getX(), pos.getY() + 1, pos.getZ()) ? 1 : 0;
    }

    private static boolean isExposed(ServerLevel level, int x, int y, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) <= y;
    }

    static boolean isLoaded(ServerLevel level, BlockPos turbine, int radius) {
        int minX = (turbine.getX() - radius) >> 4;
        int maxX = (turbine.getX() + radius) >> 4;
        int minZ = (turbine.getZ() - radius) >> 4;
        int maxZ = (turbine.getZ() + radius) >> 4;
        for (int chunkZ = minZ; chunkZ <= maxZ; chunkZ++) {
            for (int chunkX = minX; chunkX <= maxX; chunkX++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    static Status evaluate(ServerLevel level, BlockPos turbine, Layout layout, SolarConfig.Settings settings) {
        if (layout.problem() != null) {
            return layout.status(layout.problem(), 0);
        }
        if (level.hasNeighborSignal(turbine)) {
            return layout.status(Reason.REDSTONE_DISABLED, 0);
        }
        long worldTime = level.dimensionType().fixedTime().orElse(level.getDayTime());
        if (!level.dimensionType().hasSkyLight() || Math.floorMod(worldTime, DAY_LENGTH) >= DAY_LENGTH / 2
            || layout.sunlitCollectors() == 0) {
            return layout.status(Reason.NO_SUNLIGHT, 0);
        }
        int weather = level.isThundering() ? settings.thunderPercent() : level.isRaining() ? settings.rainPercent() : 100;
        int production = calculateOutput(layout, settings, weather);
        return layout.status(production > 0 ? Reason.GENERATING : Reason.OUTPUT_DISABLED, production);
    }

    static int calculateOutput(Layout layout, SolarConfig.Settings settings, int weatherPercent) {
        if (layout.collectors() == 0) {
            return 0;
        }
        long fullPower = settings.baseOutput() + (long) settings.collectorOutput() * layout.collectors()
            + (long) settings.shaftOutput() * layout.height();
        return (int) Math.min(settings.maxOutput(), fullPower * layout.sunlitCollectors() * weatherPercent
            / ((long) layout.collectors() * 100));
    }

    enum Reason {
        SHAFT_TOO_SHORT, OUTLET_BLOCKED, CANOPY_TOO_SMALL, CHUNKS_UNLOADED, REDSTONE_DISABLED, NO_SUNLIGHT, GENERATING,
        SHAFT_TOO_TALL, OUTPUT_DISABLED
    }

    record Layout(int height, int radius, int collectors, int sunlitCollectors, @Nullable Reason problem) {
        Status status(Reason reason, int potentialFePerTick) {
            return new Status(reason, height, radius, collectors, sunlitCollectors, potentialFePerTick, 0);
        }
    }

    record Status(Reason reason, int height, int radius, int collectors, int sunlitCollectors,
                  int potentialFePerTick, int deliveredFePerTick) {
        Status withDelivered(int delivered) {
            return new Status(reason, height, radius, collectors, sunlitCollectors, potentialFePerTick, delivered);
        }
    }
}
