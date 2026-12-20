package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
        return scan(level, turbine, settings, SolarData.forResources(level.getServer().getResourceManager()).tiers(), null);
    }

    static Layout scan(ServerLevel level, BlockPos turbine, SolarConfig.Settings settings, ShaftTiers tiers,
                       @Nullable MirrorField.Sample previous) {
        if (!isLoaded(level, turbine, 0)) {
            return Layout.empty(Reason.CHUNKS_UNLOADED);
        }

        boolean usesMirrors = level.getBlockState(turbine.above()).is(MirrorField.RECEIVERS);
        int receiverHeight = usesMirrors ? 1 : 0;
        int height = receiverHeight;
        int upgrades = 0;
        int bonus = 0;
        int color = ShaftTiers.BASE_COLOR;
        boolean outOfOrder = false;
        BlockPos.MutableBlockPos outlet = turbine.mutable().move(0, 1 + receiverHeight, 0);
        while (height <= settings.maxHeight() && !level.isOutsideBuildHeight(outlet)) {
            var state = level.getBlockState(outlet);
            int section = height - receiverHeight;
            var stage = tiers.atSection(section);
            if (stage != null && upgrades == section && state.is(stage.blocks())) {
                upgrades++;
                bonus += stage.bonus();
                color = stage.color();
            } else if (tiers.isTierBlock(state)) {
                outOfOrder = true;
                break;
            } else if (!state.is(SHAFTS)) {
                break;
            }
            height++;
            outlet.move(0, 1, 0);
        }

        var turbineState = level.getBlockState(turbine);
        var output = turbineState.getOptionalValue(TurbineBlock.FACING).orElse(Direction.NORTH);
        var assembly = ConcentratorAssembly.scan(level, turbine, height, output);
        var field = usesMirrors ? MirrorField.scan(level, turbine, settings.maxRadius(), assembly.formed(), previous) : null;
        var canopy = usesMirrors || assembly.requested() ? Canopy.EMPTY : scanCanopy(level, turbine, settings.maxRadius());
        int radius = field != null ? field.reach() : canopy.radius();
        int collectors = field != null ? field.mirrors() : 4 * radius * (radius + 1);
        int sunlit = field != null ? field.lit() : canopy.sunlit();

        Reason problem = null;
        if (assembly.unloaded()) {
            problem = Reason.CHUNKS_UNLOADED;
        } else if (assembly.requested() && !usesMirrors) {
            problem = Reason.RECEIVER_REQUIRED;
        } else if (assembly.missing() > 0) {
            problem = Reason.CASING_INCOMPLETE;
        } else if (outOfOrder) {
            problem = Reason.TIER_OUT_OF_ORDER;
        } else if (!usesMirrors && height < settings.minHeight()) {
            problem = Reason.SHAFT_TOO_SHORT;
        } else if (height > settings.maxHeight()) {
            problem = Reason.SHAFT_TOO_TALL;
        } else if (level.isOutsideBuildHeight(outlet) || !level.getBlockState(outlet).isAir()
            || (level.dimensionType().hasSkyLight() && !isExposed(level, outlet.getX(), outlet.getY(), outlet.getZ()))) {
            problem = Reason.OUTLET_BLOCKED;
        } else if (field != null && collectors < 4 * settings.minRadius()) {
            problem = field.unloaded() ? Reason.CHUNKS_UNLOADED : Reason.MIRRORS_MISSING;
        } else if (!usesMirrors && radius < settings.minRadius()) {
            problem = canopy.unloaded() ? Reason.CHUNKS_UNLOADED : Reason.CANOPY_TOO_SMALL;
        }

        return new Layout(height, radius, collectors, sunlit, new Tier(upgrades + 1, bonus, color), field, assembly, problem);
    }

    private static Canopy scanCanopy(ServerLevel level, BlockPos turbine, int maxRadius) {
        int radius = 0;
        int sunlit = 0;
        int roofY = turbine.getY() + 1;
        for (int ring = 1; ring <= maxRadius; ring++) {
            if (!isLoaded(level, turbine, ring)) {
                return new Canopy(radius, sunlit, true);
            }
            int exposed = scanRing(level, turbine.getX(), roofY, turbine.getZ(), ring);
            if (exposed < 0) {
                break;
            }
            radius = ring;
            sunlit += exposed;
        }
        return new Canopy(radius, sunlit, false);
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

    static boolean isExposed(ServerLevel level, int x, int y, int z) {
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
        if (level.hasNeighborSignal(turbine) || layout.assembly().formed()
            && level.hasNeighborSignal(turbine.relative(level.getBlockState(turbine).getValue(TurbineBlock.FACING)))) {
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
            + (long) settings.shaftOutput() * layout.height() + layout.tier().bonus();
        return (int) Math.min(settings.maxOutput(layout.tier().number()), fullPower * layout.sunlitCollectors() * weatherPercent
            / ((long) layout.collectors() * 100));
    }

    enum Reason {
        SHAFT_TOO_SHORT, OUTLET_BLOCKED, CANOPY_TOO_SMALL, CHUNKS_UNLOADED, REDSTONE_DISABLED, NO_SUNLIGHT, GENERATING,
        SHAFT_TOO_TALL, OUTPUT_DISABLED, TIER_OUT_OF_ORDER, FUEL_GENERATING, FUEL_TIER_TOO_LOW, MIRRORS_MISSING,
        RECEIVER_REQUIRED, CASING_INCOMPLETE, FUEL_OUTPUT_FULL
    }

    private record Canopy(int radius, int sunlit, boolean unloaded) {
        private static final Canopy EMPTY = new Canopy(0, 0, false);
    }

    record Tier(int number, int bonus, int color) {}

    record Layout(int height, int radius, int collectors, int sunlitCollectors, Tier tier,
                  @Nullable MirrorField.Sample mirrorField, ConcentratorAssembly assembly, @Nullable Reason problem) {
        static Layout empty(Reason problem) {
            return new Layout(0, 0, 0, 0, new Tier(1, 0, ShaftTiers.BASE_COLOR), null, ConcentratorAssembly.NONE, problem);
        }

        Status status(Reason reason, int potentialFePerTick) {
            return new Status(reason, height, radius, collectors, sunlitCollectors, tier,
                mirrorField != null || assembly.requested(), assembly, potentialFePerTick, 0);
        }
    }

    record Status(Reason reason, int height, int radius, int collectors, int sunlitCollectors, Tier tier, boolean usesMirrors,
                  ConcentratorAssembly assembly, int potentialFePerTick, int deliveredFePerTick) {
        boolean housingIntact() {
            return assembly.formed() && assembly.layers() == height + 1 && assembly.missing() == 0;
        }

        Status withDelivered(int delivered) {
            return withRates(potentialFePerTick, delivered);
        }

        Status withRates(int potential, int delivered) {
            return potential == potentialFePerTick && delivered == deliveredFePerTick ? this
                : new Status(reason, height, radius, collectors, sunlitCollectors, tier, usesMirrors, assembly, potential, delivered);
        }
    }
}
