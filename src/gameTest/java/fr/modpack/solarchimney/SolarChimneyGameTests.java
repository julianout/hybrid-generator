package fr.modpack.solarchimney;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = SolarChimney.ID)
public final class SolarChimneyGameTests {
    private static final BlockPos TURBINE = new BlockPos(5, 1, 5);
    private static final Map<BlockPos, EnergyStorage> RECEIVERS = new HashMap<>();

    private SolarChimneyGameTests() {}

    @SubscribeEvent
    static void registerTestReceiver(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, blockEntity, side) ->
            side == Direction.SOUTH ? RECEIVERS.get(pos) : null, Blocks.IRON_BLOCK);
    }

    @GameTest(template = "test_space", batch = "direct_energy", skyAccess = true)
    public static void pushAndPullShareOneBudget(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        var turbine = turbine(test);
        BlockPos absolute = test.absolutePos(TURBINE);
        var output = level.getCapability(Capabilities.EnergyStorage.BLOCK, absolute, Direction.NORTH);
        test.assertTrue(output != null && output.canExtract() && !output.canReceive(), "Front must expose output-only FE");
        test.assertTrue(output.receiveEnergy(100, false) == 0, "External FE must not charge the turbine");
        test.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK, absolute, Direction.SOUTH) == null,
            "The back must not expose FE");

        var status = turbine.getStatus();
        int potential = status.potentialFePerTick();
        test.assertTrue(potential == 416, "Expected 416 FE/t with eight collectors and three shaft sections, got " + status);
        test.assertTrue(output.extractEnergy(Integer.MAX_VALUE, true) == potential
            && output.extractEnergy(Integer.MAX_VALUE, true) == potential, "Simulation must not spend any FE");
        test.assertTrue(output.extractEnergy(80, false) == 80, "Cable pull before producer tick failed");

        BlockPos receive = TURBINE.north();
        BlockPos absoluteReceiver = test.absolutePos(receive);
        var receiver = new EnergyStorage(20_000, 123, 0);
        RECEIVERS.put(absoluteReceiver, receiver);
        try {
            test.setBlock(receive, Blocks.IRON_BLOCK);
            TurbineEntity.serverTick(level, absolute, level.getBlockState(absolute), turbine);
            test.assertTrue(receiver.getEnergyStored() == 123, "Sided producer push failed");
            test.assertTrue(output.extractEnergy(Integer.MAX_VALUE, false) == potential - 80 - 123,
                "Push and pull must share the same FE budget");
            TurbineEntity.serverTick(level, absolute, level.getBlockState(absolute), turbine);
            test.assertTrue(receiver.getEnergyStored() == 123 && output.extractEnergy(1, false) == 0,
                "No FE from a second push or pull in the same tick after the budget is spent");
        } finally {
            RECEIVERS.remove(absoluteReceiver);
            test.setBlock(receive, Blocks.AIR);
        }
        long startTick = level.getGameTime();
        test.runAfterDelay(3, () -> {
            int extracted = output.extractEnergy(Integer.MAX_VALUE, false);
            test.assertTrue(extracted == potential, "Idle generation must not stockpile FE between ticks. Expected "
                + potential + ", got " + extracted + " after " + (level.getGameTime() - startTick) + " ticks. Status: "
                + turbine.getStatus() + ", removed: " + turbine.isRemoved() + ", receiver: " + receiver.getEnergyStored());
            test.setBlock(TURBINE, Blocks.AIR);
            test.assertTrue(output.extractEnergy(1, false) == 0, "A removed turbine must not supply FE through a cached handle");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "structure", timeoutTicks = 35, skyAccess = true)
    public static void geometryAndOutputSettings(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        clearNoon(level);
        build(test, 4, 2);
        BlockPos absolute = test.absolutePos(TURBINE);
        var defaults = SolarConfig.settings();
        var layout = SolarStructure.scan(level, absolute, defaults);
        test.assertTrue(layout.height() == 4 && layout.radius() == 2 && layout.collectors() == 24
            && layout.sunlitCollectors() == 24 && layout.problem() == null, "Unexpected roof and shaft geometry: " + layout);
        test.assertTrue(SolarStructure.calculateOutput(layout, defaults, 100) == 960, "Building larger must raise FE/t");
        var configured = new SolarConfig.Settings(3, 4, 1, 2, 10, 112, 80, 48, 1_500, 60, 30);
        test.assertTrue(SolarStructure.calculateOutput(layout, configured, 100) == 1_500, "Configured cap must apply");
        test.assertTrue(SolarStructure.calculateOutput(layout, configured, 60) == 1_334, "Configured FE and weather must apply");

        test.setBlock(TURBINE.offset(2, 1, 0), Blocks.AIR);
        var gap = SolarStructure.scan(level, absolute, defaults);
        test.assertTrue(gap.radius() == 1 && gap.collectors() == 8, "An incomplete ring must not count");
        test.setBlock(TURBINE.offset(1, 1, 0), Blocks.AIR);
        test.assertTrue(SolarStructure.scan(level, absolute, defaults).problem() == SolarStructure.Reason.CANOPY_TOO_SMALL,
            "Missing minimum canopy");

        test.setBlock(TURBINE.above(5), Blocks.STONE);
        test.assertTrue(SolarStructure.scan(level, absolute, defaults).problem() == SolarStructure.Reason.OUTLET_BLOCKED,
            "Outlet physically obstructed");
        test.setBlock(TURBINE.above(5), Blocks.AIR);
        var shortLimit = new SolarConfig.Settings(3, 3, 1, 2, 10, 112, 80, 48, 1_500, 60, 30);
        test.assertTrue(SolarStructure.scan(level, absolute, shortLimit).problem() == SolarStructure.Reason.SHAFT_TOO_TALL,
            "Configured maximum height enforced");

        var far = new BlockPos(23_000_000, 100, -23_000_000);
        var chunks = level.getChunkSource();
        test.assertTrue(chunks.getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "Test chunk is already loaded");
        test.assertTrue(SolarStructure.scan(level, far, defaults).problem() == SolarStructure.Reason.CHUNKS_UNLOADED
            && chunks.getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "Scan must not force-load chunks");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "environment", timeoutTicks = 250, skyAccess = true)
    public static void shadeWeatherNightAndRedstone(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        var turbine = turbine(test);
        assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 416);
        test.setBlock(TURBINE.offset(1, 2, 0), Blocks.STONE);

        test.runAfterDelay(SolarConfig.settings().rescanTicks() + 2, () -> {
            var partial = turbine.getStatus();
            test.assertTrue(partial.sunlitCollectors() == 7 && partial.potentialFePerTick() == 364,
                "One shaded panel must lower production on a periodic rescan");
            level.setDayTime(18_000L);
            test.runAfterDelay(2, () -> {
                assertOutput(test, turbine, SolarStructure.Reason.NO_SUNLIGHT, 0);
                level.setDayTime(6_000L);
                level.setWeatherParameters(0, 6_000, true, false);
                level.setRainLevel(1.0F);
                level.setThunderLevel(0.0F);
                test.runAfterDelay(2, () -> {
                    assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 182);
                    level.setWeatherParameters(0, 6_000, true, true);
                    level.setRainLevel(1.0F);
                    level.setThunderLevel(1.0F);
                    test.runAfterDelay(2, () -> {
                        assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 91);
                        clearNoon(level);
                        test.setBlock(TURBINE.west(), Blocks.REDSTONE_BLOCK);
                        assertOutput(test, turbine, SolarStructure.Reason.REDSTONE_DISABLED, 0);
                        test.setBlock(TURBINE.west(), Blocks.AIR);
                        assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 364);
                        test.succeed();
                    });
                });
            });
        });
    }

    private static void build(GameTestHelper test, int height, int radius) {
        test.setBlock(TURBINE, ModContent.TURBINE.get().defaultBlockState().setValue(TurbineBlock.FACING, Direction.NORTH));
        for (int section = 1; section <= height; section++) {
            test.setBlock(TURBINE.above(section), ModContent.SHAFT.get());
        }
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x != 0 || z != 0) {
                    test.setBlock(TURBINE.offset(x, 1, z), ModContent.COLLECTOR.get());
                }
            }
        }
    }

    private static TurbineEntity turbine(GameTestHelper test) {
        return (TurbineEntity) test.getLevel().getBlockEntity(test.absolutePos(TURBINE));
    }

    private static void clearNoon(ServerLevel level) {
        level.setDayTime(6_000L);
        level.setWeatherParameters(6_000, 0, false, false);
        level.setRainLevel(0.0F);
        level.setThunderLevel(0.0F);
    }

    private static void assertOutput(GameTestHelper test, TurbineEntity turbine, SolarStructure.Reason reason, int fe) {
        var current = turbine.getStatus();
        test.assertTrue(current.reason() == reason && current.potentialFePerTick() == fe,
            "Expected " + reason + " / " + fe + " FE/t, got " + current.reason() + " / " + current.potentialFePerTick());
    }
}
