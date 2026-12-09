package fr.modpack.solarchimney;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = SolarChimney.ID)
public final class SolarChimneyGameTests {
    private static final BlockPos TURBINE = new BlockPos(5, 1, 5);
    private static final Map<BlockPos, EnergyStorage> RECEIVERS = new HashMap<>();
    private static BlockPos protectedBuild;

    private SolarChimneyGameTests() {}

    @SubscribeEvent
    static void registerTestReceiver(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, blockEntity, side) ->
            side == Direction.SOUTH ? RECEIVERS.get(pos) : null, Blocks.IRON_BLOCK);
    }

    @SubscribeEvent
    static void protectAssemblyCell(BlockEvent.EntityMultiPlaceEvent event) {
        if (protectedBuild != null && event.getReplacedBlockSnapshots().stream()
            .anyMatch(snapshot -> snapshot.getPos().equals(protectedBuild))) {
            event.setCanceled(true);
        }
    }

    @GameTest(template = "test_space", batch = "recipes")
    public static void shaftAndCasingHaveDistinctCraftingGrids(GameTestHelper test) {
        var level = test.getLevel();
        var copper = new ItemStack(Items.COPPER_INGOT);
        var iron = new ItemStack(Items.IRON_INGOT);
        var glass = new ItemStack(Items.GLASS_PANE);
        var shaft = CraftingInput.of(3, 3, List.of(copper, iron, copper, iron, glass, iron, copper, iron, copper));
        var casing = CraftingInput.of(3, 3, List.of(iron, copper, iron, copper, glass, copper, iron, copper, iron));
        var recipes = level.getRecipeManager();
        var shaftMatches = recipes.getRecipesFor(RecipeType.CRAFTING, shaft, level);
        var casingMatches = recipes.getRecipesFor(RecipeType.CRAFTING, casing, level);
        test.assertTrue(shaftMatches.size() == 1 && shaftMatches.getFirst().id().equals(SolarChimney.id("shaft")),
            "The original shaft grid must only craft a shaft: " + shaftMatches);
        test.assertTrue(casingMatches.size() == 1 && casingMatches.getFirst().id().equals(SolarChimney.id("concentrator_casing")),
            "The casing grid must only craft a casing: " + casingMatches);
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "starter_assembly", skyAccess = true)
    public static void starterAssemblyBuildsOnlyWhenMaterialsAndSpaceAreReady(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        var turbine = turbine(test);
        var hatchPosition = test.absolutePos(TURBINE.north());
        var hatchOutput = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, hatchPosition, Direction.NORTH);
        test.assertTrue(hatchOutput.getCapability() == null, "Before assembly the hatch position cannot supply energy");
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        try {
            var report = StarterAssembly.inspect(level, player, turbine);
            test.assertTrue(report.result() == StarterAssembly.Result.MISSING
                && report.missing().get(StarterAssembly.Part.CASING) == 15
                && report.missing().get(StarterAssembly.Part.MIRROR) == 4,
                "The empty inventory must show the exact missing starter pieces");
            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.MISSING,
                "An inventory shortage must prevent construction");

            inventory.setItem(0, new ItemStack(ModContent.RECEIVER.get()));
            inventory.setItem(1, new ItemStack(ModContent.CONCENTRATOR_CASING.get(), 15));
            inventory.setItem(2, new ItemStack(ModContent.SERVICE_HATCH.get()));
            inventory.setItem(3, new ItemStack(ModContent.HELIOSTAT.get(), 4));
            inventory.setItem(4, new ItemStack(ModContent.GANTRY.get(), 12));
            test.setBlock(TURBINE.offset(1, 0, 1), ModContent.CONCENTRATOR_CASING.get());
            test.setBlock(TURBINE.above(), Blocks.STONE);
            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.BLOCKED
                && inventory.getItem(1).getCount() == 15
                && level.getBlockState(test.absolutePos(TURBINE.north())).isAir(),
                "A blocked spot must preserve the world and inventory");
            test.setBlock(TURBINE.above(), Blocks.AIR);
            protectedBuild = test.absolutePos(TURBINE.north(4).above(3));
            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.PROTECTED
                && inventory.getItem(0).getCount() == 1 && inventory.getItem(3).getCount() == 4
                && level.getBlockState(test.absolutePos(TURBINE.above())).isAir()
                && level.getBlockState(test.absolutePos(TURBINE.north(4))).isAir(),
                "Canceling a placement event must roll back every starter piece and preserve the inventory");
            protectedBuild = null;

            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.COMPLETE,
                "A starter kit must assemble with all materials and space available");
            test.assertTrue(hatchOutput.getCapability() == turbine.getEnergyOutput(),
                "Automatic placement must invalidate the cached hatch capability");
            test.assertTrue(inventory.getItem(1).getCount() == 1 && inventory.getItem(0).isEmpty()
                && inventory.getItem(2).isEmpty() && inventory.getItem(3).isEmpty() && inventory.getItem(4).isEmpty(),
                "Assembly must consume only pieces that were missing");
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 224);
            test.assertTrue(turbine.getStatus().housingIntact(), "The assembled starter must form its 3 × 3 shell");
            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.COMPLETE
                && inventory.getItem(1).getCount() == 1, "Repeating assembly must not consume extra pieces");

            var hatch = level.getBlockState(hatchPosition);
            test.setBlock(TURBINE.north(), hatch.setValue(TurbineBlock.FACING, Direction.EAST));
            test.assertTrue(hatchOutput.getCapability() == null, "Rotating the hatch must disconnect the old side");
            test.setBlock(TURBINE.north(), hatch);
            test.assertTrue(hatchOutput.getCapability() == turbine.getEnergyOutput(),
                "Restoring the hatch orientation must reconnect the outside port");
            test.setBlock(TURBINE.north(), Blocks.AIR);
            test.assertTrue(hatchOutput.getCapability() == null, "Breaking the hatch must disconnect a cached cable");
            test.succeed();
        } finally {
            protectedBuild = null;
            inventory.clearContent();
        }
    }

    @GameTest(template = "test_space", batch = "menu", skyAccess = true)
    public static void menuRequiresTheOriginalTurbine(GameTestHelper test) {
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        var player = FakePlayerFactory.getMinecraft(test.getLevel());
        var oldPosition = player.position();
        player.setPos(Vec3.atCenterOf(test.absolutePos(TURBINE.south())));
        try {
            var menu = new TurbineMenu(1, player.getInventory(), turbine(test));
            test.assertTrue(menu.stillValid(player), "The menu should be valid next to the original turbine");
            test.setBlock(TURBINE, Blocks.AIR);
            test.setBlock(TURBINE, ModContent.TURBINE.get());
            test.assertTrue(!menu.stillValid(player), "A replacement turbine must close the original menu");
            test.succeed();
        } finally {
            player.setPos(oldPosition);
        }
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

    @GameTest(template = "test_space", batch = "cable_rotation", skyAccess = true)
    public static void facingChangesRefreshCachedCablePorts(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        var position = test.absolutePos(TURBINE);
        var north = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, position, Direction.NORTH);
        var east = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, position, Direction.EAST);
        var northHatch = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, position.north(), Direction.NORTH);
        var eastHatch = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, position.east(), Direction.EAST);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        test.setBlock(TURBINE.east(), ModContent.SERVICE_HATCH.get().defaultBlockState().setValue(TurbineBlock.FACING, Direction.EAST));
        test.assertTrue(north.getCapability() != null && northHatch.getCapability() != null
            && east.getCapability() == null && eastHatch.getCapability() == null,
            "Cables should detect the original facing on both ports");

        test.setBlock(TURBINE, level.getBlockState(position).setValue(TurbineBlock.FACING, Direction.EAST));
        test.assertTrue(north.getCapability() == null && northHatch.getCapability() == null
            && east.getCapability() != null && eastHatch.getCapability() != null,
            "Cable caches should follow the new facing immediately, before the next turbine tick");
        test.succeed();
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
        var player = FakePlayerFactory.getMinecraft(level);
        var menu = new TurbineMenu(1, player.getInventory(), turbine(test));
        test.assertTrue(menu.assemblyResult() == StarterAssembly.Result.COMPLETE
            && menu.reason() == SolarStructure.Reason.GENERATING && menu.collectors() == 24,
            "The original canopy should retain its production menu");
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

    @GameTest(template = "test_space", batch = "tiers", skyAccess = true)
    public static void orderedTiersAndDatapackExtension(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        var turbine = turbine(test);
        assertTier(test, 1, 0, 416);

        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T3.get());
        assertOutput(test, turbine, SolarStructure.Reason.TIER_OUT_OF_ORDER, 0);
        test.setBlock(TURBINE.above(1), ModContent.SHAFT_T2.get());
        assertTier(test, 3, 288, 704);
        test.setBlock(TURBINE.above(2), ModContent.SHAFT.get());
        assertTier(test, 2, 96, 512);

        test.setBlock(TURBINE.above(3), ModContent.SHAFT_T4.get());
        var missingTier = SolarStructure.scan(level, test.absolutePos(TURBINE), SolarConfig.settings());
        test.assertTrue(missingTier.problem() == SolarStructure.Reason.TIER_OUT_OF_ORDER,
            "A standard section cannot stand in for a missing tier");
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T3.get());
        assertTier(test, 4, 672, 1_088);

        test.setBlock(TURBINE.above(4), Blocks.PURPLE_STAINED_GLASS);
        assertTier(test, 5, 1_440, 1_888);
        test.setBlock(TURBINE.above(5), ModContent.SHAFT.get());
        assertTier(test, 5, 1_440, 1_920);

        test.runAfterDelay(SolarConfig.settings().rescanTicks() + 2, () -> {
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 1_920);
            test.assertTrue(turbine.getStatus().tier().color() == 0xD69EFF, "The datapack tier sets the live tier color");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "mirrors", skyAccess = true)
    public static void elevatedMirrorsAimAtReceiverAndLeaveAccess(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            var pos = TURBINE.above(MirrorField.ELEVATION).relative(side, 4);
            test.setBlock(pos, ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }
        var position = test.absolutePos(TURBINE);
        var settings = SolarConfig.settings();
        var field = SolarStructure.scan(level, position, settings);
        test.assertTrue(field.problem() == null && field.height() == 1 && field.collectors() == 4 && field.sunlitCollectors() == 4
            && field.mirrorField().rays().size() == 4 && SolarStructure.calculateOutput(field, settings, 100) == 224,
            "Four aimed mirrors should form a compact T1 plant: " + field);
        var player = FakePlayerFactory.getMinecraft(level);
        test.assertTrue(StarterAssembly.inspect(level, player, turbine(test)).result() == StarterAssembly.Result.COMPLETE,
            "The hand-built mirror field should show production without requiring a housing retrofit");

        var foot = position.east(4);
        var path = new AABB(foot.getX() + 0.15, foot.getY(), foot.getZ() + 0.1,
            foot.getX() + 0.85, foot.getY() + 2.4, foot.getZ() + 0.9);
        test.assertTrue(level.noCollision(path), "The elevated bay must have room for a player underneath");

        var eastMirror = TURBINE.above(MirrorField.ELEVATION).east(4);
        test.setBlock(eastMirror, ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, Direction.EAST));
        var misaligned = SolarStructure.scan(level, position, settings);
        test.assertTrue(misaligned.problem() == SolarStructure.Reason.MIRRORS_MISSING && misaligned.collectors() == 3,
            "A reversed mirror must not count");
        test.setBlock(eastMirror, ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, Direction.WEST));
        test.setBlock(TURBINE.offset(0, 4, -4), Blocks.STONE);
        test.setBlock(TURBINE.offset(0, 2, 1), Blocks.STONE);
        var shaded = SolarStructure.scan(level, position, settings);
        test.assertTrue(shaded.sunlitCollectors() == 2 && SolarStructure.calculateOutput(shaded, settings, 100) == 112,
            "Shade and a blocked reflection path must each disable one mirror: " + shaded);
        test.setBlock(TURBINE.offset(0, 4, -4), Blocks.AIR);
        test.setBlock(TURBINE.offset(0, 2, 1), Blocks.AIR);
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T2.get());
        var upgraded = SolarStructure.scan(level, position, settings);
        test.assertTrue(upgraded.height() == 2 && upgraded.tier().number() == 2
            && SolarStructure.calculateOutput(upgraded, settings, 100) == 352,
            "The T2 section goes immediately above the new receiver");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "concentrator", skyAccess = true)
    public static void concentratorFormsLayersAndUsesItsOutsideHatch(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            test.setBlock(TURBINE.above(MirrorField.ELEVATION).relative(side, 4),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }
        var position = test.absolutePos(TURBINE);
        var settings = SolarConfig.settings();
        var entity = turbine(test);
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        var hatchPosition = TURBINE.north();
        var hatch = ModContent.SERVICE_HATCH.get().defaultBlockState();
        test.setBlock(hatchPosition, hatch.setValue(TurbineBlock.FACING, Direction.SOUTH));
        var incomplete = SolarStructure.scan(level, position, settings);
        test.assertTrue(incomplete.problem() == SolarStructure.Reason.CASING_INCOMPLETE
            && incomplete.assembly().layers() == 0 && incomplete.assembly().missing() == 1,
            "The outward-facing hatch completes the T1 shell");
        test.setBlock(hatchPosition, hatch);

        var assembled = SolarStructure.scan(level, position, settings);
        test.assertTrue(assembled.problem() == null && assembled.assembly().layers() == 2
            && assembled.sunlitCollectors() == 4 && SolarStructure.calculateOutput(assembled, settings, 100) == 224,
            "The base and receiver must join into a working 3 × 3 shell");
        var outward = level.getCapability(Capabilities.EnergyStorage.BLOCK, position.north(), Direction.NORTH);
        test.assertTrue(outward != null && outward.extractEnergy(224, true) == 224
            && level.getCapability(Capabilities.EnergyStorage.BLOCK, position.north(), Direction.EAST) == null,
            "Power must be accessible on the outward face of the service hatch");
        test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, position.north(), Direction.NORTH) != null,
            "Fuel automation must be accessible on the service hatch");

        var sink = new EnergyStorage(20_000, 200, 0);
        var outside = position.north(2);
        RECEIVERS.put(outside, sink);
        try {
            test.setBlock(TURBINE.north(2), Blocks.IRON_BLOCK);
            TurbineEntity.serverTick(level, position, level.getBlockState(position), entity);
            test.assertTrue(sink.getEnergyStored() == 200 && entity.housingLayers() == 2,
                "The formed concentrator must push FE outside its ring and publish its appearance");
        } finally {
            RECEIVERS.remove(outside);
            test.setBlock(TURBINE.north(2), Blocks.AIR);
        }
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T2.get());
        var unfinishedExtension = SolarStructure.scan(level, position, settings);
        test.assertTrue(unfinishedExtension.problem() == SolarStructure.Reason.CASING_INCOMPLETE
            && unfinishedExtension.assembly().layers() == 2 && unfinishedExtension.assembly().missing() == 8,
            "An unfinished upper ring must not break the finished lower shell");
        placeCasingRing(test, 2);
        var extended = SolarStructure.scan(level, position, settings);
        test.assertTrue(extended.problem() == null && extended.assembly().layers() == 3 && extended.tier().number() == 2,
            "A complete upper ring must extend the visible multiblock and advance the tier");

        test.setBlock(TURBINE.offset(1, 0, 1), Blocks.AIR);
        test.runAfterDelay(settings.rescanTicks() + 2, () -> {
            assertOutput(test, entity, SolarStructure.Reason.CASING_INCOMPLETE, 0);
            test.assertTrue(entity.housingLayers() == 0 && outward.extractEnergy(1, false) == 0,
                "A missing foundation corner must invalidate the visual shell and output");
            test.succeed();
        });
    }

    private static void placeCasingRing(GameTestHelper test, int y) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    test.setBlock(TURBINE.offset(x, y, z), ModContent.CONCENTRATOR_CASING.get());
                }
            }
        }
    }

    @GameTest(template = "test_space", batch = "concentrator_switch", skyAccess = true)
    public static void concentratorMovesCachedOutputToOuterPort(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            test.setBlock(TURBINE.above(MirrorField.ELEVATION).relative(side, 4),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }
        var near = test.absolutePos(TURBINE.north());
        var far = test.absolutePos(TURBINE.north(2));
        var first = new EnergyStorage(20_000, 180, 0);
        var second = new EnergyStorage(20_000, 180, 0);
        RECEIVERS.put(near, first);
        RECEIVERS.put(far, second);
        test.setBlock(TURBINE.north(), Blocks.IRON_BLOCK);
        test.setBlock(TURBINE.north(2), Blocks.IRON_BLOCK);
        var position = test.absolutePos(TURBINE);
        TurbineEntity.serverTick(level, position, level.getBlockState(position), turbine(test));
        test.assertTrue(first.getEnergyStored() == 180 && second.getEnergyStored() == 0,
            "The compact device pushes to the adjacent receiver");
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        test.runAfterDelay(3, () -> {
            try {
                test.assertTrue(first.getEnergyStored() == 180 && second.getEnergyStored() >= 180,
                    "A formed device must switch to the outer receiver even if it matches the same block state");
                test.succeed();
            } finally {
                RECEIVERS.remove(near);
                RECEIVERS.remove(far);
            }
        });
    }

    @GameTest(template = "test_space", batch = "fuel_flow", timeoutTicks = 45, skyAccess = true)
    public static void backupFuelOnlyBurnsOnDelivery(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        var turbine = turbine(test);
        var position = test.absolutePos(TURBINE);
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, position, Direction.WEST);
        test.assertTrue(items != null, "Automated fueling capability was not found");
        test.assertTrue(!items.insertItem(0, new ItemStack(Items.STICK), false).isEmpty(), "An unrelated item entered the burner");
        test.assertTrue(items.insertItem(0, new ItemStack(ModContent.COAL_BRIQUETTE.get(), 2), false).isEmpty(),
            "The fuel slot must accept a stack of tagged briquettes");
        var energy = turbine.getEnergyOutput();

        assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 512);
        test.assertTrue(energy.extractEnergy(40, false) == 40 && items.getStackInSlot(0).getCount() == 2,
            "Solar production must take priority over fuel");
        level.setDayTime(18_000L);
        test.runAfterDelay(2, () -> {
            assertOutput(test, turbine, SolarStructure.Reason.FUEL_GENERATING, 180);
            test.assertTrue(energy.extractEnergy(180, true) == 180 && items.getStackInSlot(0).getCount() == 2
                && turbine.fuelProgress() == 0, "Simulation or a disconnected turbine consumed fuel");
            test.assertTrue(energy.extractEnergy(70, false) == 70 && energy.extractEnergy(180, false) == 110,
                "Parallel draws must share the same 180 FE budget");
            test.assertTrue(items.getStackInSlot(0).getCount() == 1 && turbine.fuelProgress() == 997,
                "Two deliveries within one tick must consume one item and one burn tick");

            var saved = new CompoundTag();
            turbine.saveAdditional(saved, level.registryAccess());
            var reloaded = new TurbineEntity(position, level.getBlockState(position));
            reloaded.loadAdditional(saved, level.registryAccess());
            test.assertTrue(reloaded.fuelSlot().getStackInSlot(0).getCount() == 1 && reloaded.fuelProgress() == 997
                && reloaded.fuelInfo().output() == 180, "Fuel and remaining heat must survive a save and reload");

            test.runAfterDelay(3, () -> {
                test.assertTrue(turbine.fuelProgress() == 997, "A burner without a receiver lost heat");
                var receiverPos = test.absolutePos(TURBINE.north());
                var receiver = new EnergyStorage(20_000, 180, 0);
                RECEIVERS.put(receiverPos, receiver);
                try {
                    test.setBlock(TURBINE.north(), Blocks.IRON_BLOCK);
                    TurbineEntity.serverTick(level, position, level.getBlockState(position), turbine);
                    test.assertTrue(receiver.getEnergyStored() == 180 && turbine.fuelProgress() == 995,
                        "A real receiver did not consume exactly one tick of saved heat");
                    test.setBlock(TURBINE.west(), Blocks.REDSTONE_BLOCK);
                    assertOutput(test, turbine, SolarStructure.Reason.REDSTONE_DISABLED, 0);
                    test.assertTrue(turbine.fuelProgress() == 995 && energy.extractEnergy(1, false) == 0,
                        "Redstone must stop fuel generation and preserve heat");
                } finally {
                    RECEIVERS.remove(receiverPos);
                    test.setBlock(TURBINE.north(), Blocks.AIR);
                }
                test.succeed();
            });
        });
    }

    @GameTest(template = "test_space", batch = "fuel_tiers", skyAccess = true)
    public static void datapackFuelRequiresItsTier(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        level.setDayTime(18_000L);
        build(test, 3, 1);
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T3.get());
        test.setBlock(TURBINE.above(3), ModContent.SHAFT_T4.get());
        var turbine = turbine(test);
        var fuel = turbine.fuelSlot();
        test.assertTrue(fuel.insertItem(0, new ItemStack(Items.BLAZE_ROD), false).isEmpty(),
            "The example datapack fuel did not load");
        assertOutput(test, turbine, SolarStructure.Reason.FUEL_TIER_TOO_LOW, 0);
        test.assertTrue(turbine.getEnergyOutput().extractEnergy(1, false) == 0 && !fuel.getStackInSlot(0).isEmpty(),
            "T4 must not burn custom T5 fuel");
        test.setBlock(TURBINE.above(4), Blocks.PURPLE_STAINED_GLASS);
        turbine.invalidateStructure();
        assertOutput(test, turbine, SolarStructure.Reason.FUEL_GENERATING, 1_000);
        test.assertTrue(turbine.getEnergyOutput().extractEnergy(1_000, false) == 1_000 && fuel.getStackInSlot(0).isEmpty(),
            "T5 must burn the example item at its configured rate");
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

    private static void assertTier(GameTestHelper test, int number, int bonus, int fe) {
        var level = test.getLevel();
        var turbine = test.absolutePos(TURBINE);
        var settings = SolarConfig.settings();
        var layout = SolarStructure.scan(level, turbine, settings);
        var current = SolarStructure.evaluate(level, turbine, layout, settings);
        test.assertTrue(current.reason() == SolarStructure.Reason.GENERATING && current.tier().number() == number
            && current.tier().bonus() == bonus && current.potentialFePerTick() == fe,
            "Expected T" + number + " with +" + bonus + " bonus and " + fe + " FE/t, got " + current);
    }
}
