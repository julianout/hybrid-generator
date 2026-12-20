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
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.material.Fluids;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = SolarChimney.ID)
public final class SolarChimneyGameTests {
    private static final BlockPos TURBINE = new BlockPos(5, 1, 5);
    private static final Map<BlockPos, EnergyStorage> RECEIVERS = new HashMap<>();
    private static final Map<BlockPos, FluidTank> FLUID_RECEIVERS = new HashMap<>();
    private static BlockPos protectedBuild;

    private SolarChimneyGameTests() {}

    @SubscribeEvent
    static void registerTestReceiver(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, blockEntity, side) ->
            side == Direction.SOUTH ? RECEIVERS.get(pos) : null, Blocks.IRON_BLOCK);
        event.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, blockEntity, side) ->
            side == Direction.EAST ? FLUID_RECEIVERS.get(pos) : null, Blocks.IRON_BLOCK);
    }

    @SubscribeEvent
    static void protectAssemblyCell(BlockEvent.EntityMultiPlaceEvent event) {
        if (protectedBuild != null && event.getReplacedBlockSnapshots().stream()
            .anyMatch(snapshot -> snapshot.getPos().equals(protectedBuild))) {
            event.setCanceled(true);
        }
    }

    @GameTest(template = "test_space", batch = "brine_dynamo")
    public static void brineDynamoConsumesOnlyWhenEnergyIsTaken(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.BRINE_DYNAMO.get());
        var dynamo = (SalinityEntity) level.getBlockEntity(pos);
        var water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
        var brine = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.WEST);
        var inlet = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var output = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
        test.assertTrue(water != null && brine != null && inlet != null && output != null,
            "The dynamo must expose water, brine, salt and rear FE ports");
        test.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.NORTH) == null,
            "The front is not an FE port");
        test.assertTrue(output.extractEnergy(48, true) == 0 && water.fill(new FluidStack(Fluids.LAVA, 1000),
            IFluidHandler.FluidAction.EXECUTE) == 0, "Dry dynamo produces no FE and rejects lava");
        test.assertTrue(water.fill(new FluidStack(Fluids.WATER, 8), IFluidHandler.FluidAction.EXECUTE) == 8,
            "Water inlet must fill");
        test.assertTrue(water.drain(8, IFluidHandler.FluidAction.EXECUTE).isEmpty()
            && brine.fill(new FluidStack(ModContent.BRINE.get(), 8), IFluidHandler.FluidAction.EXECUTE) == 0,
            "Water is insert-only and brine is drain-only");
        test.assertTrue(inlet.insertItem(0, new ItemStack(Items.STICK), false).is(Items.STICK), "The salt inlet rejects other items");
        test.assertTrue(inlet.insertItem(0, new ItemStack(ModContent.BRINE_SALT.get()), false).isEmpty(), "Salt item is accepted");
        test.runAfterDelay(3, () -> {
            test.assertTrue(dynamo.status() == SalinityEntity.Status.DISCONNECTED && dynamo.water().getFluidAmount() == 8
                && dynamo.salting().getStackInSlot(0).getCount() == 1, "A disconnected dynamo must keep its ingredients");
            test.assertTrue(output.extractEnergy(100, true) == 48 && dynamo.charge() == 0, "Simulation must preserve the batch");
            test.assertTrue(output.extractEnergy(12, false) == 12 && output.extractEnergy(48, false) == 36
                && output.extractEnergy(1, false) == 0, "FE transfers share a single tick budget");
            test.assertTrue(dynamo.water().getFluidAmount() == 4 && dynamo.charge() == 996 && dynamo.brineAmount() == 4
                && dynamo.salting().getStackInSlot(0).isEmpty(), "A productive tick converts precisely four mB of water into brine");
        });
        test.runAfterDelay(5, () -> {
            test.assertTrue(output.extractEnergy(48, false) == 48 && dynamo.water().getFluidAmount() == 0
                && dynamo.charge() == 992 && dynamo.brineAmount() == 8, "The next tick reuses the loaded salt batch");
        });
        test.runAfterDelay(7, () -> {
            test.assertTrue(output.extractEnergy(48, false) == 0 && dynamo.status() == SalinityEntity.Status.NO_WATER
                && dynamo.charge() == 992, "A dry dynamo keeps its remaining salt and stops supplying FE");
            var drained = brine.drain(8, IFluidHandler.FluidAction.EXECUTE);
            test.assertTrue(drained.is(ModContent.BRINE.get()) && drained.getAmount() == 8 && dynamo.brineAmount() == 0,
                "The output port drains real brine");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "evaporation_basin", timeoutTicks = 270, skyAccess = true)
    public static void evaporationConsumesBrineInSunlightAndOutputsSaltBelow(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.EVAPORATION_BASIN.get());
        var basin = (EvaporationBasinEntity) level.getBlockEntity(pos);
        var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        var sideOutput = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.EAST);
        test.assertTrue(fluid != null && output != null && sideOutput != null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.DOWN) == null
            && level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP) == null,
            "The basin exposes side fluid input and both side and bottom crystal outputs");
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var menu = new EvaporationBasinMenu(1, player.getInventory(), basin);
        test.assertTrue(level.getRecipeManager().byKey(SolarChimney.id("brine_salt")).isEmpty(),
            "The original quartz recipe must be absent");
        for (String id : List.of("brine_dynamo", "brine_membrane_t2", "brine_membrane_t3", "evaporation_basin")) {
            test.assertTrue(level.getRecipeManager().byKey(SolarChimney.id(id)).isEmpty(),
                "Paused salinity recipes must not load: " + id);
        }
        test.assertTrue(new ItemStack(ModContent.BRINE_DYNAMO.get()).is(net.neoforged.neoforge.common.Tags.Items.HIDDEN_FROM_RECIPE_VIEWERS)
            && new ItemStack(ModContent.EVAPORATION_BASIN.get()).is(net.neoforged.neoforge.common.Tags.Items.HIDDEN_FROM_RECIPE_VIEWERS)
            && level.getRecipeManager().byKey(SolarChimney.id("brine_bucket_from_kelp")).isPresent(),
            "The retired machines are hidden while the heat reclaimer coolant remains craftable");
        test.assertTrue(fluid.fill(new FluidStack(Fluids.WATER, 2000), IFluidHandler.FluidAction.EXECUTE) == 0
            && fluid.fill(new FluidStack(ModContent.BRINE.get(), 2000), IFluidHandler.FluidAction.EXECUTE) == 2000
            && fluid.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "The inlet accepts brine only and prevents draining");
        test.setBlock(TURBINE.above(), Blocks.STONE);
        test.runAfterDelay(12, () -> {
            test.assertTrue(basin.progress() == 0 && basin.tank().getFluidAmount() == 2000
                && basin.state() == EvaporationBasinEntity.State.COVERED, "The covered basin must hold its input");
            test.assertTrue(menu.amount() == 2000 && menu.fluid() == ModContent.BRINE.get()
                && menu.state() == EvaporationBasinEntity.State.COVERED, "The menu reports the real tank and obstruction");
            test.setBlock(TURBINE.above(), Blocks.AIR);
        });
        test.runAfterDelay(112, () -> {
            var saved = basin.saveWithoutMetadata(level.registryAccess());
            var restored = new EvaporationBasinEntity(pos, basin.getBlockState());
            restored.loadAdditional(saved, level.registryAccess());
            test.assertTrue(restored.progress() > 0 && restored.progress() == basin.progress()
                && restored.tank().getFluidAmount() == basin.tank().getFluidAmount(), "Partial evaporation must survive a save");
        });
        test.runAfterDelay(222, () -> {
            var sample = sideOutput.extractItem(0, 64, true);
            test.assertTrue(sample.is(ModContent.BRINE_SALT.get()) && sample.getCount() == 1
                && ItemStack.matches(sample, menu.getSlot(0).getItem()), "The menu and both ports share the crystal inventory");
            var crystal = output.extractItem(0, 64, false);
            test.assertTrue(crystal.is(ModContent.BRINE_SALT.get()) && crystal.getCount() == 1
                && basin.tank().getFluidAmount() == 0 && basin.progress() == 0,
                "Two buckets of brine must yield exactly one crystal");
            test.assertTrue(!output.insertItem(0, crystal, false).isEmpty(), "The outlet refuses inserted items");
            test.assertTrue(!menu.getSlot(0).mayPlace(crystal), "The menu outlet refuses inserted items");
            basin.output().setStackInSlot(0, crystal.copy());
            test.assertTrue(ItemStack.matches(crystal, menu.quickMoveStack(player, 0)) && sideOutput.getStackInSlot(0).isEmpty()
                && player.getInventory().contains(crystal), "Shift-click moves the crystal exactly once");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "solar_menu_ports")
    public static void solarManualSlotsAndCachedPorts(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        var menu = new TurbineMenu(1, FakePlayerFactory.getMinecraft(level).getInventory(), turbine(test));
        test.assertTrue(!menu.getSlot(TurbineMenu.FUEL_RETURN_SLOT).mayPlace(new ItemStack(Items.STONE)),
            "Return slot must reject manual insertions");
        var card = new ItemStack(ModContent.UPGRADE_CARD.get());
        if (menu.activeUpgradeSlots() > 1 && menu.getSlot(TurbineMenu.UPGRADE_SLOT).mayPlace(card)) {
            test.assertTrue(menu.getSlot(TurbineMenu.UPGRADE_SLOT + 1).mayPlace(card), "Second enabled slot accepts manual cards");
        }
        var fuel = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, level, pos.north().above(), Direction.NORTH);
        var fluid = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, pos.east(), Direction.EAST);
        for (int i = 0; i < 2; i++) {
            test.assertTrue(fuel.getCapability() == null && fluid.getCapability() == null, "Removed casings must disconnect");
            test.setBlock(TURBINE.north().above(), ModContent.CONCENTRATOR_CASING.get());
            test.setBlock(TURBINE.east(), ModContent.CONCENTRATOR_CASING.get());
            test.assertTrue(fuel.getCapability() != null && fluid.getCapability() != null, "New casings must connect");
            test.setBlock(TURBINE.north().above(), Blocks.AIR);
            test.setBlock(TURBINE.east(), Blocks.AIR);
        }
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "solar_creative", skyAccess = true)
    public static void creativeCanopyPreservesUpgradesAndInventory(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        var player = FakePlayerFactory.getMinecraft(level);
        var inv = player.getInventory();
        boolean wasCreative = player.getAbilities().instabuild;
        try {
            inv.clearContent();
            inv.setItem(0, new ItemStack(ModContent.SHAFT.get(), 1));
            player.getAbilities().instabuild = true;
            var solar = turbine(test);
            var result = StarterAssembly.assemble(level, player, solar, StarterAssembly.Design.CANOPY);
            test.assertTrue(result == StarterAssembly.Result.COMPLETE && solar.getStatus().tier().number() == 2
                && solar.getStatus().collectors() == 8, "An upgraded starter must keep its T2 shaft");
            test.assertTrue(inv.getItem(0).getCount() == 1, "Creative assembly must not consume materials");
        } finally {
            player.getAbilities().instabuild = wasCreative;
            inv.clearContent();
        }
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_menu_materials")
    public static void hydroMenuClearsUnusedRequirements(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        var player = FakePlayerFactory.getMinecraft(level);
        player.getInventory().clearContent();
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        var menu = new HydroMenu(1, player.getInventory(), turbine, pos);
        test.assertTrue(menu.missing(2) > 0, "A new turbine requires three materials");
        for (var cell : HydroStructure.parts(pos, turbine.facing(), HydroStructure.tiers(level).get(1))) {
            if (cell.block() != ModContent.HYDRO_CASING.get()) level.setBlockAndUpdate(cell.pos(), cell.block().defaultBlockState());
        }
        test.runAfterDelay(6, () -> {
            menu.broadcastChanges();
            test.assertTrue(menu.missing(0) > 0 && menu.missing(1) == 0 && menu.missing(2) == 0,
                "Manually placed materials must no longer disable assembly");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "fuel_return_ports", skyAccess = true)
    public static void solarFuelEntersAboveTheHatchAndReturnsContainersBelow(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        level.setDayTime(18_000L);
        test.setBlock(TURBINE, ModContent.TURBINE.get().defaultBlockState().setValue(TurbineBlock.FACING, Direction.NORTH));
        var solar = turbine(test);
        var pos = test.absolutePos(TURBINE);
        for (var piece : StarterAssembly.plan(pos, Direction.NORTH, 2, 4, 6)) {
            level.setBlockAndUpdate(piece.pos(), piece.state());
        }
        var left = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.west(), Direction.WEST);
        var right = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.east(), Direction.EAST);
        test.assertTrue(left != null && right != null && left.insertItem(0, new ItemStack(Items.CHARCOAL), true).isEmpty(),
            "Both lateral fuel inputs must be available on the T1 base");
        var tooHot = new ItemStack(Items.LAVA_BUCKET);
        test.assertTrue(!left.isItemValid(0, tooHot) && left.insertItem(0, tooHot, true).is(Items.LAVA_BUCKET)
            && right.insertItem(0, tooHot, false).is(Items.LAVA_BUCKET) && right.getStackInSlot(0).isEmpty(),
            "Both simulation and execution must reject T2 fuel before the shaft upgrade");
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T2.get());
        test.assertTrue(right.insertItem(0, tooHot, true).isEmpty(), "The same pipe must accept lava after the upgrade");
        var inlet = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.north().above(), Direction.NORTH);
        var outlet = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.north(), Direction.DOWN);
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.north(), Direction.NORTH);
        test.assertTrue(inlet != null && outlet != null && energy != null, "The assembled hatch has separate FE and fuel connections");
        var fuel = new ItemStack(Items.LAVA_BUCKET);
        test.assertTrue(outlet.insertItem(0, fuel, false).is(Items.LAVA_BUCKET)
            && inlet.insertItem(0, fuel, false).isEmpty() && inlet.extractItem(0, 1, false).isEmpty(), "Fuel goes in and stays in the inlet");
        solar.fuelReturns().setStackInSlot(0, new ItemStack(Items.BUCKET, Items.BUCKET.getDefaultMaxStackSize()));
        test.assertTrue(energy.extractEnergy(100, false) == 0 && solar.getStatus().reason() == SolarStructure.Reason.FUEL_OUTPUT_FULL
            && inlet.getStackInSlot(0).is(Items.LAVA_BUCKET), "A full return buffer must keep the next bucket unburned");
        test.assertTrue(outlet.extractItem(0, 64, false).is(Items.BUCKET), "The bottom port extracts empty buckets");
        test.assertTrue(energy.extractEnergy(160, true) == 160 && outlet.getStackInSlot(0).isEmpty(),
            "Simulation does not burn fuel or create a return container");
        test.assertTrue(energy.extractEnergy(160, false) == 160 && inlet.getStackInSlot(0).isEmpty()
            && outlet.getStackInSlot(0).is(Items.BUCKET) && outlet.getStackInSlot(0).getCount() == 1,
            "A bucket returns once when the turbine starts to burn it");
        var tag = solar.saveWithoutMetadata(level.registryAccess());
        var restored = new TurbineEntity(pos, solar.getBlockState());
        restored.loadAdditional(tag, level.registryAccess());
        test.assertTrue(restored.fuelReturns().getStackInSlot(0).is(Items.BUCKET),
            "The bucket output survives a save and reload");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "brine_dynamo")
    public static void brineMembranesAndWasteBackpressure(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.BRINE_DYNAMO.get());
        var dynamo = (SalinityEntity) level.getBlockEntity(pos);
        var output = dynamo.output();
        test.assertTrue(dynamo.membrane().insertItem(0, new ItemStack(Items.STICK), false).is(Items.STICK),
            "The membrane slot rejects unrelated items");
        dynamo.water().fill(new FluidStack(Fluids.WATER, SalinityEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        dynamo.salting().setStackInSlot(0, new ItemStack(ModContent.BRINE_SALT.get(), 4));
        var remainder = dynamo.membrane().insertItem(0, new ItemStack(ModContent.BRINE_MEMBRANE_T2.get(), 2), false);
        test.assertTrue(remainder.getCount() == 1 && dynamo.tier() == 2,
            "One T2 membrane must fit in the slot (remainder " + remainder.getCount() + ", tier " + dynamo.tier() + ")");
        test.assertTrue(output.extractEnergy(1_000, false) == 160 && dynamo.brineAmount() == 12,
            "T2 runs at 160 FE/t and 12 mB/t");
        test.runAfterDelay(3, () -> {
            dynamo.membrane().setStackInSlot(0, new ItemStack(ModContent.BRINE_MEMBRANE_T3.get()));
            test.assertTrue(dynamo.tier() == 3 && output.extractEnergy(1_000, false) == 480
                && dynamo.brineAmount() == 44, "T3 draws 32 mB/t for 480 FE/t");
        });
        test.runAfterDelay(5, () -> {
            dynamo.membrane().setStackInSlot(0, new ItemStack(Items.ECHO_SHARD));
            test.assertTrue(dynamo.tier() == 4 && output.extractEnergy(100_000, false) == 90_000
                && dynamo.brineAmount() == 84, "The datapack membrane selects its custom T4");
            var player = FakePlayerFactory.getMinecraft(level);
            var menu = new SalinityMenu(1, player.getInventory(), dynamo);
            test.assertTrue(menu.production() == 90_000, "The menu carries production above the 16-bit packet limit");
            var full = new FluidTank(SalinityEntity.CAPACITY);
            full.fill(new FluidStack(ModContent.BRINE.get(), SalinityEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
            var state = dynamo.saveWithoutMetadata(level.registryAccess());
            state.put("Brine", full.writeToNBT(level.registryAccess(), new CompoundTag()));
            dynamo.loadAdditional(state, level.registryAccess());
        });
        test.runAfterDelay(7, () -> {
            test.assertTrue(dynamo.tier() == 4 && dynamo.water().getFluidAmount() == 3_916 && dynamo.charge() == 916,
                "Saving and loading preserves the membrane and both inputs");
            test.assertTrue(dynamo.status() == SalinityEntity.Status.BRINE_FULL && output.extractEnergy(100_000, false) == 0
                && dynamo.water().getFluidAmount() == 3_916 && dynamo.charge() == 916, "A full waste tank blocks FE without using supplies");
            var receiver = new FluidTank(SalinityEntity.CAPACITY);
            var drain = pos.relative(dynamo.brineFace());
            FLUID_RECEIVERS.put(drain, receiver);
            try {
                level.setBlockAndUpdate(drain, Blocks.IRON_BLOCK.defaultBlockState());
                level.invalidateCapabilities(drain);
                test.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, drain, Direction.EAST) == receiver,
                    "The adjacent tank exposes its fluid capability");
                SalinityEntity.serverTick(level, pos, level.getBlockState(pos), dynamo);
                test.assertTrue(receiver.getFluidAmount() == SalinityEntity.CAPACITY && receiver.getFluid().is(ModContent.BRINE.get()),
                    "Brine is pushed into the adjacent tank (received " + receiver.getFluidAmount() + ")");
                test.assertTrue(output.extractEnergy(100_000, false) == 90_000 && dynamo.brineAmount() == 40,
                    "Energy resumes after clearing the waste tank");
                test.setBlock(TURBINE.above(), Blocks.REDSTONE_BLOCK);
            } finally {
                FLUID_RECEIVERS.remove(drain);
                level.setBlockAndUpdate(drain, Blocks.AIR.defaultBlockState());
            }
        });
        test.runAfterDelay(12, () -> {
            test.assertTrue(dynamo.status() == SalinityEntity.Status.REDSTONE && output.extractEnergy(100_000, false) == 0,
                "A powered redstone input pauses production");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "heat_recovery")
    public static void heatRecoveryUsesFurnaceCardsCoolantAndDatapackTier(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HEAT_RECOVERY.get());
        var recovery = (HeatRecoveryEntity) level.getBlockEntity(pos);
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.NORTH);
        test.assertTrue(energy != null && level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH) == null
            && recovery.tier() == 1 && energy.extractEnergy(100, false) == 0
            && recovery.status() == HeatRecoveryEntity.State.NO_SOURCE, "The front FE port needs a source behind the block");
        test.setBlock(TURBINE.south(), Blocks.FURNACE.defaultBlockState());
        test.assertTrue(recovery.status() == HeatRecoveryEntity.State.SOURCE_IDLE, "A cold furnace must stay idle");
        test.setBlock(TURBINE.south(), Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true));
        test.assertTrue(energy.extractEnergy(100, true) == 16 && recovery.production() == 0, "A lit furnace enables 16 FE/t without simulation transfer");
        var coolant = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
        test.assertTrue(coolant != null && coolant.fill(new FluidStack(ModContent.BRINE.get(), 2), IFluidHandler.FluidAction.EXECUTE) == 2,
            "The side port accepts brine");
        test.assertTrue(energy.extractEnergy(16, false) == 16 && recovery.coolant().getFluidAmount() == 2,
            "Non-cooled FE are free of coolant cost");
        test.assertTrue(coolant.drain(2, IFluidHandler.FluidAction.EXECUTE).getAmount() == 2 && energy.extractEnergy(100, false) == 0,
            "Draining the tank between pulls in the same tick removes the bonus immediately");
        coolant.fill(new FluidStack(ModContent.BRINE.get(), 2), IFluidHandler.FluidAction.EXECUTE);
        test.setBlock(TURBINE.above(), Blocks.STONE);
        test.assertTrue(energy.extractEnergy(100, false) == 0, "A vent closed between pulls must block the surplus");
        test.setBlock(TURBINE.above(), Blocks.AIR);
        test.assertTrue(energy.extractEnergy(100, false) == 8 && recovery.coolant().getFluidAmount() == 1,
            "The available bonus consumes brine when the vent is cleared");
        test.runAfterDelay(3, () -> {
            test.setBlock(TURBINE.above(), Blocks.STONE);
            test.assertTrue(energy.extractEnergy(100, false) == 0 && recovery.status() == HeatRecoveryEntity.State.VENT_BLOCKED,
                "The top vent must be open");
            test.setBlock(TURBINE.above(), Blocks.AIR);
            test.assertTrue(recovery.module().insertItem(0, new ItemStack(Items.AMETHYST_SHARD), false).isEmpty()
                && recovery.tier() == 2 && energy.extractEnergy(100, true) == 44,
                "A datapack can define a new module and tier with its own rate");
            test.assertTrue(recovery.getUpdateTag(level.registryAccess()).getInt("Tint") == 0xC586E7,
                "The example tier must send its actual color to the client");
            var card = new ItemStack(ModContent.UPGRADE_CARD.get(), 10);
            recovery.upgrades().insertItem(0, card, false);
            test.assertTrue(energy.extractEnergy(100, false) == 88, "The standard production card doubles the custom tier");
            var tag = recovery.saveWithoutMetadata(level.registryAccess());
            var restored = new HeatRecoveryEntity(pos, recovery.getBlockState());
            restored.loadAdditional(tag, level.registryAccess());
            test.assertTrue(restored.module().getStackInSlot(0).is(Items.AMETHYST_SHARD)
                && restored.upgrades().total() == 10 && restored.coolant().getFluidAmount() == 1, "The module, cards and leftover fluid survive saving");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "compact_menu_replacement")
    public static void replacedCompactMachinesInvalidateTheirOpenMenus(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HEAT_RECOVERY.get());
        test.setBlock(TURBINE.east(), ModContent.BRINE_DYNAMO.get());
        var player = FakePlayerFactory.getMinecraft(level);
        var oldPosition = player.position();
        player.setPos(Vec3.atCenterOf(pos.north()));
        try {
            var heat = new HeatRecoveryMenu(1, player.getInventory(), (HeatRecoveryEntity) level.getBlockEntity(pos));
            var brine = new SalinityMenu(2, player.getInventory(), (SalinityEntity) level.getBlockEntity(pos.east()));
            test.assertTrue(heat.stillValid(player) && brine.stillValid(player), "Both menus are valid while their own machine is present");
            test.setBlock(TURBINE, Blocks.AIR);
            test.setBlock(TURBINE, ModContent.HEAT_RECOVERY.get());
            test.setBlock(TURBINE.east(), Blocks.AIR);
            test.setBlock(TURBINE.east(), ModContent.BRINE_DYNAMO.get());
            test.assertTrue(!heat.stillValid(player) && !brine.stillValid(player), "Same-block replacements must invalidate the old menus immediately");
            test.succeed();
        } finally {
            player.setPos(oldPosition);
        }
    }

    @GameTest(template = "test_space", batch = "brine_proportional")
    public static void brineDrawsOnlySuppliesForAcceptedEnergy(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.BRINE_DYNAMO.get());
        var dynamo = (SalinityEntity) level.getBlockEntity(pos);
        dynamo.water().fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        dynamo.salting().setStackInSlot(0, new ItemStack(ModContent.BRINE_SALT.get()));
        for (int tick = 1; tick <= 12; tick++) {
            test.runAfterDelay(tick, () -> {
                test.assertTrue(dynamo.output().extractEnergy(1, true) == 1 && dynamo.output().extractEnergy(1, false) == 1,
                    "A partial pull must get its single FE");
            });
        }
        test.runAfterDelay(13, () -> {
            test.assertTrue(dynamo.brineAmount() == 1 && dynamo.water().getFluidAmount() == 999 && dynamo.charge() == 999,
                "Twelve FE at T1 should consume one mB, even across twelve ticks");
            dynamo.brine().drain(1, IFluidHandler.FluidAction.EXECUTE);
            dynamo.membrane().setStackInSlot(0, new ItemStack(ModContent.BRINE_MEMBRANE_T3.get()));
            var full = new FluidTank(SalinityEntity.CAPACITY);
            full.fill(new FluidStack(Fluids.WATER, 8), IFluidHandler.FluidAction.EXECUTE);
            var tag = dynamo.saveWithoutMetadata(level.registryAccess());
            tag.put("Water", full.writeToNBT(level.registryAccess(), new CompoundTag()));
            dynamo.loadAdditional(tag, level.registryAccess());
            test.assertTrue(dynamo.output().extractEnergy(1_000, false) == 120 && dynamo.brineAmount() == 8,
                "The last 8 mB of a T3 batch can go into the bucket instead of being stranded");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "hydro_old_source", timeoutTicks = 130)
    public static void oldWaterSourceCannotPowerAnUpgradedDam(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        buildDam(test, pos, 1);
        test.setBlock(TURBINE.above(HydroTiers.head(1)), Blocks.WATER);
        test.runAfterDelay(38, () -> {
            test.assertTrue(turbine.tier() == 1 && turbine.flow() == HydroStructure.Flow.NO_SOURCE && turbine.power() == 0,
                "A vanilla water source at the top must no longer produce free FE");
            test.setBlock(TURBINE.above(HydroTiers.head(1)), Blocks.AIR);
        });
        test.runAfterDelay(90, () -> {
            buildDam(test, pos, 2);
            fillHydroIntake(level, pos, 2, HydroIntakeEntity.CAPACITY);
        });
        test.runAfterDelay(113, () -> {
            assertHydro(test, turbine, 2, 320);
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "hydroelectric", timeoutTicks = 420)
    public static void damConsumesPipedWaterForEachTier(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        var tiers = HydroStructure.tiers(level);
        test.assertTrue(tiers.get(3).runner() == ModContent.HYDRO_RUNNER_T3.get(), "The built-in T3 runner must be loaded");
        var exit = TURBINE.above().north(HydroStructure.OUTLET_LENGTH);
        buildDam(test, pos, 1);
        test.assertTrue(turbine.power() == 0, "Dry assembly must produce no FE");
        var first = fillHydroIntake(level, pos, 1, HydroIntakeEntity.CAPACITY);
        var inletPos = pos.above(HydroTiers.head(1));
        var inlet = level.getCapability(Capabilities.FluidHandler.BLOCK, inletPos, Direction.UP);
        test.assertTrue(inlet != null && inlet.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty()
            && inlet.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE) == 0
            && level.getCapability(Capabilities.FluidHandler.BLOCK, inletPos, Direction.DOWN) == null,
            "The top inlet accepts only water and offers no external fluid extraction");
        int[] sample = new int[1];
        test.runAfterDelay(35, () -> sample[0] = first.amount());
        test.runAfterDelay(36, () -> {
            test.assertTrue(first.amount() == sample[0] - 10, "An active T1 must debit exactly 10 mB each tick");
            var restored = new HydroIntakeEntity(inletPos, first.getBlockState());
            restored.loadAdditional(first.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
            test.assertTrue(restored.amount() == first.amount(), "Water survives reload");
        });
        test.runAfterDelay(38, () -> {
            assertHydro(test, turbine, 1, 96);
            test.assertTrue(level.getFluidState(test.absolutePos(exit)).isEmpty(),
                "Animated discharge must not create free collectible water");
            var output = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
            test.assertTrue(output != null && output.extractEnergy(1_000, true) == 96
                && output.extractEnergy(40, false) == 40 && output.extractEnergy(1000, false) == 56
                && output.extractEnergy(1, false) == 0, "The rear output must reserve only 96 FE per tick");
            test.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.NORTH) == null,
                "The water outlet must not expose an energy port");
            test.setBlock(TURBINE.above(HydroTiers.head(1)), Blocks.AIR);
            buildDam(test, pos, 2);
            fillHydroIntake(level, pos, 2, HydroIntakeEntity.CAPACITY);
        });
        test.runAfterDelay(90, () -> {
            assertHydro(test, turbine, 2, 320);
            test.setBlock(TURBINE.above(HydroTiers.head(2)), Blocks.AIR);
            buildDam(test, pos, 3);
            fillHydroIntake(level, pos, 3, HydroIntakeEntity.CAPACITY);
        });
        test.runAfterDelay(150, () -> {
            assertHydro(test, turbine, 3, 864);
            for (var side : Direction.Plane.HORIZONTAL) {
                test.assertTrue(level.getFluidState(pos.above(3).relative(side, 2)).isEmpty(),
                    "The water must stay inside the upper shaft");
            }
            test.setBlock(exit, Blocks.STONE);
        });
        test.runAfterDelay(169, () -> {
            test.assertTrue(turbine.flow() == HydroStructure.Flow.BLOCKED && turbine.power() == 0,
                "An obstructed outlet must stop a live turbine");
            test.setBlock(exit, Blocks.AIR);
        });
        test.runAfterDelay(194, () -> {
            assertHydro(test, turbine, 3, 864);
            test.setBlock(TURBINE.above(HydroTiers.head(3)), Blocks.AIR);
        });
        test.runAfterDelay(210, () -> test.assertTrue(turbine.flow() == HydroStructure.Flow.NO_SOURCE && turbine.power() == 0,
            "Removing the inlet must stop output"));
        test.runAfterDelay(220, () -> fillHydroIntake(level, pos, 3, 50));
        test.runAfterDelay(255, () -> {
            test.assertTrue(turbine.flow() == HydroStructure.Flow.NO_WATER && turbine.power() == 0,
                "The turbine must stop as soon as the inlet runs out of water");
            var landing = TURBINE.north(HydroStructure.OUTLET_LENGTH + 1);
            test.setBlock(landing, Blocks.AIR);
            test.setBlock(landing.above(), Blocks.AIR);
            test.assertTrue(HydroStructure.discharge(level, pos, Direction.NORTH) == HydroStructure.Discharge.DROP,
                "The outlet can drop into an open landing");
            test.setBlock(landing, Blocks.STONE);
            test.assertTrue(HydroStructure.discharge(level, pos, Direction.NORTH) == HydroStructure.Discharge.SHALLOW,
                "A floor limits the drop to its surface");
            test.setBlock(landing.above(), Blocks.STONE);
            test.assertTrue(HydroStructure.discharge(level, pos, Direction.NORTH) == HydroStructure.Discharge.CONFINED,
                "A wall confines the outlet to the channel");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "hydro_datapack", timeoutTicks = 130)
    public static void customDamTierUsesItsOwnRunnerAndOutput(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        var tiers = HydroStructure.tiers(level);
        test.assertTrue(tiers.stages().size() == 4 && tiers.get(4).runner() == Blocks.OXIDIZED_COPPER,
            "The test datapack must define a fourth tier with its own runner");
        for (int tier = 1; tier <= 4; tier++) buildDam(test, pos, tier);
        fillHydroIntake(level, pos, 4, HydroIntakeEntity.CAPACITY);
        test.runAfterDelay(85, () -> {
            assertHydro(test, turbine, 4, 1536);
            test.assertTrue(turbine.color() == 0x85E8BB, "The T4 tint must come from the datapack");
            test.succeed();
        });
    }

    @GameTest(template = "test_space", batch = "hydro_assembly")
    public static void damAssemblyHonorsProtectionAndMaterials(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        var tiers = HydroStructure.tiers(level);
        var report = HydroStructure.assembly(level, pos, Direction.NORTH, tiers, 1);
        test.assertTrue(report.state() == HydroStructure.Assembly.READY && !report.missing().isEmpty(), "Expected a T1 plan");
        test.assertTrue(!HydroStructure.assemble(level, player, report), "Assembly must require materials");
        int slot = 0;
        for (var entry : report.needed().entrySet()) inventory.setItem(slot++, new ItemStack(entry.getKey(), entry.getValue()));
        protectedBuild = report.missing().getFirst().pos();
        try {
            test.assertTrue(!HydroStructure.assemble(level, player, report)
                && report.missing().stream().allMatch(cell -> level.getBlockState(cell.pos()).isAir()),
                "An area protection must roll back every block");
            test.assertTrue(report.needed().entrySet().stream()
                .allMatch(entry -> HydroStructure.count(player, entry.getKey()) == entry.getValue()),
                "Canceled assembly must keep all materials");
        } finally {
            protectedBuild = null;
        }
        test.assertTrue(HydroStructure.assemble(level, player, report), "Assembly should succeed after clearing protection");
        test.assertTrue(report.needed().keySet().stream().allMatch(item -> HydroStructure.count(player, item) == 0),
            "Successful assembly should use exactly the requested materials");
        inventory.clearContent();
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_upgrade")
    public static void upgradeMovesIntakeAndRollsBackWater(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(TURBINE);
        test.setBlock(TURBINE, ModContent.HYDRO_TURBINE.get());
        buildDam(test, pos, 1);
        fillHydroIntake(level, pos, 1, 7341);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        var tiers = HydroStructure.tiers(level);
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        var previousPosition = player.position();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        try {
            for (int tier = 2; tier <= 3; tier++) {
                var old = pos.above(HydroTiers.head(tier - 1));
                var next = pos.above(HydroTiers.head(tier));
                level.setBlockAndUpdate(next, Blocks.STONE.defaultBlockState());
                test.assertTrue(HydroStructure.assembly(level, pos, Direction.NORTH, tiers, tier).state()
                    == HydroStructure.Assembly.BLOCKED, "Cannot overwrite a blocked roof");
                level.removeBlock(next, false);
                var report = HydroStructure.assembly(level, pos, Direction.NORTH, tiers, tier);
                var oldPipe = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, old, Direction.UP);
                var newPipe = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, next, Direction.UP);
                test.assertTrue(oldPipe.getCapability().getFluidInTank(0).getAmount() == 7341 && newPipe.getCapability() == null,
                    "Before upgrading, the old pipe must see the tank and the future pipe must see none");
                turbine.energy().extractEnergy(1, true);
                var menu = new HydroMenu(0, inventory, turbine, pos);
                int slot = 0;
                for (var entry : report.needed().entrySet()) inventory.setItem(slot++, new ItemStack(entry.getKey(), entry.getValue()));
                protectedBuild = next;
                test.assertTrue(!HydroStructure.assemble(level, player, report) && level.isEmptyBlock(next)
                    && level.getBlockEntity(old) instanceof HydroIntakeEntity original && original.amount() == 7341
                    && report.missing().stream().allMatch(cell -> level.isEmptyBlock(cell.pos()))
                    && report.needed().entrySet().stream().allMatch(e -> HydroStructure.count(player, e.getKey()) == e.getValue()),
                    "Protection must restore the tank and all building materials");
                protectedBuild = null;
                test.assertTrue(oldPipe.getCapability() != null && newPipe.getCapability() == null,
                    "A canceled upgrade must restore the old capability and leave the future port empty");
                test.assertTrue(menu.clickMenuButton(player, HydroMenu.ASSEMBLE) && level.isEmptyBlock(old)
                    && level.getBlockEntity(next) instanceof HydroIntakeEntity moved && moved.amount() == 7341
                    && inventory.isEmpty(), "The real menu action must move one inlet and all fluid to T" + tier);
                var contents = newPipe.getCapability().getFluidInTank(0);
                test.assertTrue(oldPipe.getCapability() == null && contents.getFluid() == Fluids.WATER
                    && contents.getAmount() == 7341, "Cached pipe capabilities must follow the moved intake");
            }
        } finally {
            protectedBuild = null;
            player.setPos(previousPosition.x, previousPosition.y, previousPosition.z);
            inventory.clearContent();
        }
        test.succeed();
    }

    private static void buildDam(GameTestHelper test, BlockPos pos, int tier) {
        var level = test.getLevel();
        var stage = HydroStructure.tiers(level).get(tier);
        for (var cell : HydroStructure.parts(pos, Direction.NORTH, stage)) level.setBlockAndUpdate(cell.pos(), cell.block().defaultBlockState());
    }

    private static HydroIntakeEntity fillHydroIntake(ServerLevel level, BlockPos pos, int tier, int amount) {
        var inletPos = pos.above(HydroTiers.head(tier));
        level.setBlockAndUpdate(inletPos, ModContent.HYDRO_INTAKE.get().defaultBlockState());
        var inlet = (HydroIntakeEntity) level.getBlockEntity(inletPos);
        inlet.inlet().fill(new FluidStack(Fluids.WATER, amount), IFluidHandler.FluidAction.EXECUTE);
        return inlet;
    }

    private static void assertHydro(GameTestHelper test, HydroTurbineEntity turbine, int tier, int power) {
        test.assertTrue(turbine.tier() == tier && turbine.flow() == HydroStructure.Flow.RUNNING && turbine.power() == power,
            "Expected running T" + tier + " at " + power + " FE/t. Actual T" + turbine.tier() + " " + turbine.flow());
    }

    @GameTest(template = "test_space", batch = "solar_canopy_starter", skyAccess = true)
    public static void solarCanopyPlanCompletesAPartialChimney(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.SHAFT.get());
        var producer = turbine(test);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        try {
            var report = StarterAssembly.inspect(level, player, producer, StarterAssembly.Design.CANOPY);
            test.assertTrue(report.result() == StarterAssembly.Result.MISSING && report.required().get(StarterAssembly.Part.SHAFT) == 2
                && report.required().get(StarterAssembly.Part.COLLECTOR) == 8,
                "The partial canopy must keep its plan and count the existing shaft");
            test.setBlock(TURBINE.above(2), ModContent.SHAFT.get());
            test.setBlock(TURBINE.above(3), ModContent.SHAFT.get());
            test.setBlock(TURBINE.above(4), ModContent.SHAFT.get());
            producer.invalidateStructure();
            var menu = new TurbineMenu(1, inventory, producer);
            var settings = SolarConfig.settings();
            test.assertTrue(menu.assemblyPower() == settings.baseOutput() + 8 * settings.collectorOutput() + 4 * settings.shaftOutput(),
                "The canopy preview includes a shaft that already exceeds the minimum height");
            inventory.add(new ItemStack(ModContent.SHAFT.get(), 2));
            inventory.add(new ItemStack(ModContent.COLLECTOR.get(), 8));
            test.assertTrue(StarterAssembly.assemble(level, player, producer, StarterAssembly.Design.CANOPY) == StarterAssembly.Result.COMPLETE,
                "The selected canopy plan must place the remaining pieces");
            test.assertTrue(producer.getStatus().reason() == SolarStructure.Reason.GENERATING && producer.getStatus().potentialFePerTick() > 0,
                "The assembled canopy delivers a functional starter");
            test.succeed();
        } finally {
            inventory.clearContent();
        }
    }

    @GameTest(template = "test_space", batch = "solar_floor_menu", skyAccess = true)
    public static void menuBuildsCompleteSolarFloorsInSurvival(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        var producer = turbine(test);
        var origin = producer.getBlockPos();
        var player = FakePlayerFactory.getMinecraft(level);
        var old = player.position();
        var inv = player.getInventory();
        inv.clearContent();
        try {
            player.setPos(Vec3.atCenterOf(origin.north(2)));
            var menu = new TurbineMenu(1, inv, producer);
            test.assertTrue(menu.clickMenuButton(player, TurbineMenu.SWITCH_DESIGN_BUTTON)
                && menu.design() == StarterAssembly.Design.MIRRORS, "Select the mirror design before assembly");
            var report = StarterAssembly.inspect(level, player, producer, StarterAssembly.Design.MIRRORS);
            report.required().forEach((part, count) -> inv.add(new ItemStack(part.item(), count)));
            test.assertTrue(menu.clickMenuButton(player, TurbineMenu.ASSEMBLE_BUTTON)
                && producer.getStatus().housingIntact() && inv.isEmpty(), "Starter via the actual menu");
            var shafts = List.of(ModContent.SHAFT_T2.get(), ModContent.SHAFT_T3.get(), ModContent.SHAFT_T4.get());
            for (int i = 0; i < shafts.size(); i++) {
                int tier = i + 2;
                var floor = origin.above(tier);
                inv.add(new ItemStack(shafts.get(i)));
                inv.add(new ItemStack(ModContent.CONCENTRATOR_CASING.get(), 7));
                menu.clickMenuButton(player, TurbineMenu.PREPARE_EXTENSION_BUTTON);
                test.assertTrue(level.isEmptyBlock(floor) && level.isEmptyBlock(floor.west())
                    && inv.countItem(ModContent.CONCENTRATOR_CASING.get().asItem()) == 7
                    && inv.countItem(shafts.get(i).asItem()) == 1, "Missing casing must leave everything intact");
                inv.add(new ItemStack(ModContent.CONCENTRATOR_CASING.get()));
                test.assertTrue(menu.clickMenuButton(player, TurbineMenu.PREPARE_EXTENSION_BUTTON), "Click accepted");
                var status = producer.getStatus();
                test.assertTrue(status.tier().number() == tier && status.assembly().layers() == tier + 1
                    && status.housingIntact() && status.potentialFePerTick() > 0 && inv.isEmpty()
                    && level.getBlockState(floor).is(shafts.get(i)), "Complete floor and exact cost T" + tier);
            }
            test.succeed();
        } finally {
            inv.clearContent();
            player.setPos(old);
        }
    }

    @GameTest(template = "test_space", batch = "solar_extension", skyAccess = true)
    public static void concentratorCanPrepareTheNextFloorWhileRunning(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        var producer = turbine(test);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        try {
            var report = StarterAssembly.inspect(level, player, producer, StarterAssembly.Design.MIRRORS);
            report.required().forEach((part, count) -> inventory.add(new ItemStack(part.item(), count)));
            test.assertTrue(StarterAssembly.assemble(level, player, producer, StarterAssembly.Design.MIRRORS) == StarterAssembly.Result.COMPLETE,
                "The mirror concentrator must be assembled first");
            int before = producer.getStatus().potentialFePerTick();
            inventory.add(new ItemStack(ModContent.CONCENTRATOR_CASING.get(), 8));
            test.assertTrue(StarterAssembly.assembleExtension(level, player, producer) == StarterAssembly.Result.MISSING
                && level.isEmptyBlock(producer.getBlockPos().above(2).east()) && before > 0,
                "Never place an empty ring when the shaft is missing");
            inventory.add(new ItemStack(ModContent.SHAFT_T2.get()));
            test.assertTrue(StarterAssembly.assembleExtension(level, player, producer) == StarterAssembly.Result.COMPLETE
                && producer.getStatus().tier().number() == 2 && producer.getStatus().potentialFePerTick() > before
                && producer.getStatus().housingIntact() && inventory.isEmpty(), "T2 must consume eight casings and its shaft");
            var floor = producer.getBlockPos().above(3);
            for (var pos : BlockPos.betweenClosed(floor.offset(-1, 0, -1), floor.offset(1, 0, 1))) {
                if (!pos.equals(floor)) level.setBlockAndUpdate(pos, ModContent.CONCENTRATOR_CASING.get().defaultBlockState());
            }
            inventory.add(new ItemStack(ModContent.SHAFT_T3.get()));
            test.assertTrue(StarterAssembly.assembleExtension(level, player, producer) == StarterAssembly.Result.COMPLETE
                && producer.getStatus().tier().number() == 3 && inventory.isEmpty(), "Reuse legacy empty rings");
            inventory.add(new ItemStack(ModContent.SHAFT_T4.get()));
            inventory.add(new ItemStack(ModContent.CONCENTRATOR_CASING.get(), 8));
            level.setBlockAndUpdate(floor.above(), Blocks.STONE.defaultBlockState());
            test.assertTrue(StarterAssembly.assembleExtension(level, player, producer) == StarterAssembly.Result.BLOCKED
                && level.isEmptyBlock(floor.above().east()) && level.getBlockState(floor.above()).is(Blocks.STONE),
                "A blocked centre must prevent the whole extension");
            test.succeed();
        } finally {
            inventory.clearContent();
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

    @GameTest(template = "test_space", batch = "starter_repair", skyAccess = true)
    public static void assemblyRepairsUpperRingWithoutRebuildingMirrors(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T2.get());
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            test.setBlock(TURBINE.relative(side, 3).above(MirrorField.ELEVATION),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }

        var turbine = turbine(test);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        try {
            var report = StarterAssembly.inspect(level, player, turbine);
            test.assertTrue(report.result() == StarterAssembly.Result.MISSING
                && report.missing().equals(Map.of(StarterAssembly.Part.CASING, 8)),
                "Only the eight missing casing blocks should be requested: " + report);
            var position = turbine.getBlockPos();
            var state = turbine.getBlockState();
            var clientCopy = new TurbineEntity(position, state);
            TurbineEntity.serverTick(level, position, state, turbine);
            clientCopy.handleUpdateTag(turbine.getUpdateTag(level.registryAccess()), level.registryAccess());
            test.assertTrue(!clientCopy.assemblyComplete(), "An incomplete assembly must keep the outlines available");

            inventory.setItem(0, new ItemStack(ModContent.CONCENTRATOR_CASING.get(), 8));
            test.assertTrue(StarterAssembly.assemble(level, player, turbine) == StarterAssembly.Result.COMPLETE
                && inventory.getItem(0).isEmpty()
                && level.getBlockState(test.absolutePos(TURBINE.north(4).above(MirrorField.ELEVATION))).isAir(),
                "Eight casing blocks should finish the ring and preserve the existing mirror field");
            test.assertTrue(turbine.getStatus().housingIntact(), "The repaired shell must include the upper ring");
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, 352);

            level.setDayTime(18_000L);
            turbine.invalidateStructure();
            TurbineEntity.serverTick(level, position, state, turbine);
            assertOutput(test, turbine, SolarStructure.Reason.NO_SUNLIGHT, 0);
            clientCopy.handleUpdateTag(turbine.getUpdateTag(level.registryAccess()), level.registryAccess());
            test.assertTrue(clientCopy.assemblyComplete(), "The repaired structure must dismiss its outlines even at night");
            test.succeed();
        } finally {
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

    @GameTest(template = "test_space", batch = "upgrade_cards", skyAccess = true)
    public static void upgradeCardsScaleOutputAndStayInTheirSlot(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        var turbine = turbine(test);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        inventory.clearContent();
        try {
            var empty = ItemStack.EMPTY;
            var quartz = new ItemStack(Items.QUARTZ);
            var copper = new ItemStack(Items.COPPER_INGOT);
            var redstone = new ItemStack(Items.REDSTONE);
            var gold = new ItemStack(Items.GOLD_INGOT);
            var grid = CraftingInput.of(3, 3, List.of(empty, quartz, empty, copper, redstone, copper, empty, gold, empty));
            var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
            test.assertTrue(recipes.size() == 1 && recipes.getFirst().id().equals(SolarChimney.id("upgrade_card"))
                && recipes.getFirst().value().assemble(grid, level.registryAccess()).is(ModContent.UPGRADE_CARD.get()),
                "The tagged recipe must craft an upgrade card");

            var menu = new TurbineMenu(1, inventory, turbine);
            var firstInventorySlot = menu.getSlot(TurbineMenu.INVENTORY_START);
            var settings = SolarConfig.settings();
            int limit = settings.maxUpgradeCards();
            int perCard = settings.upgradeBonusPerCard();
            int enabledTypes = 1 + (int) settings.upgradeCards().values().stream().filter(UpgradeCards.Definition::enabled).count();
            test.assertTrue(menu.visibleUpgradeSlots().size() == Math.min(limit, enabledTypes),
                "The menu must show one slot per active card type, up to the total card limit");
            int firstCount = Math.min(4, limit);
            int base = turbine.getStatus().potentialFePerTick();
            test.assertTrue(base > 0, "The reference turbine must be generating");
            firstInventorySlot.set(new ItemStack(ModContent.UPGRADE_CARD.get(), 4));
            menu.quickMoveStack(player, firstInventorySlot.index);
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, base * (100 + firstCount * perCard) / 100);
            firstInventorySlot.set(new ItemStack(ModContent.UPGRADE_CARD.get(), limit - firstCount + 2));
            menu.quickMoveStack(player, firstInventorySlot.index);
            test.assertTrue(turbine.upgradeSlot().getStackInSlot(0).getCount() == limit
                && turbine.upgradeSlot().getStackInSlot(1).isEmpty()
                && firstInventorySlot.getItem().getCount() == 2 && turbine.fuelSlot().getStackInSlot(0).isEmpty(),
                "Shift-click must respect the total limit across slots and leave fuel alone");
            int boosted = base * (100 + limit * perCard) / 100;
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, boosted);
            test.assertTrue(turbine.getEnergyOutput().extractEnergy(Integer.MAX_VALUE, true) == boosted,
                "Power available for extraction must use the upgraded budget");

            var saved = new CompoundTag();
            turbine.setOwner(player.getUUID());
            turbine.saveAdditional(saved, level.registryAccess());
            var restored = new TurbineEntity(turbine.getBlockPos(), turbine.getBlockState());
            restored.loadAdditional(saved, level.registryAccess());
            test.assertTrue(restored.upgradeSlot().getStackInSlot(0).getCount() == limit, "Installed cards must survive saving");
            test.assertTrue(player.getUUID().equals(restored.owner()) && TurbineAccess.canOperate(restored, player),
                "A saved owner must keep access to the turbine");
            if (SolarConfig.settings().teamAccessOnly()) {
                var stranger = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Stranger"));
                test.assertTrue(!TurbineAccess.canOperate(restored, stranger), "A private turbine must reject an unrelated player");
            }
            restored.loadAdditional(new CompoundTag(), level.registryAccess());
            test.assertTrue(restored.upgradeSlot().getStackInSlot(0).isEmpty(), "An older turbine must load with an empty upgrade slot");
            test.assertTrue(restored.owner() == null, "Older turbines must keep their public access");

            var legacySlot = new net.neoforged.neoforge.items.ItemStackHandler(1);
            int oldCount = Math.min(net.minecraft.world.item.Item.DEFAULT_MAX_STACK_SIZE, Math.max(10, limit + 1));
            legacySlot.setStackInSlot(0, new ItemStack(ModContent.UPGRADE_CARD.get(), oldCount));
            saved.put("UpgradeSlot", legacySlot.serializeNBT(level.registryAccess()));
            turbine.loadAdditional(saved, level.registryAccess());
            test.assertTrue(menu.installedCards() == oldCount && turbine.upgradeSlot().getSlots() == UpgradeCards.SLOT_COUNT,
                "Migration must preserve cards over the configured limit and add the new slots");
            assertOutput(test, turbine, SolarStructure.Reason.GENERATING, boosted);

            firstInventorySlot.set(new ItemStack(ModContent.COAL_BRIQUETTE.get()));
            menu.quickMoveStack(player, firstInventorySlot.index);
            test.assertTrue(!turbine.fuelSlot().getStackInSlot(0).isEmpty(), "Fuel must still move into its own slot");
            level.setDayTime(18_000L);
            turbine.invalidateStructure();
            assertOutput(test, turbine, SolarStructure.Reason.FUEL_GENERATING, 180 * (100 + limit * perCard) / 100);
            menu.quickMoveStack(player, TurbineMenu.UPGRADE_SLOT);
            test.assertTrue(turbine.upgradeSlot().getStackInSlot(0).isEmpty(), "Cards must be removable from the turbine");
            assertOutput(test, turbine, SolarStructure.Reason.FUEL_GENERATING, 180);
            test.succeed();
        } finally {
            inventory.clearContent();
        }
    }

    @GameTest(template = "test_space", batch = "portable_production_cards", skyAccess = true)
    public static void productionCardsMoveBetweenGenerators(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        var solar = turbine(test);
        var hydroPos = solar.getBlockPos().east(8);
        var brinePos = solar.getBlockPos().south(8);
        level.setBlockAndUpdate(hydroPos, ModContent.HYDRO_TURBINE.get().defaultBlockState());
        level.setBlockAndUpdate(brinePos, ModContent.BRINE_DYNAMO.get().defaultBlockState());
        var hydro = (HydroTurbineEntity) level.getBlockEntity(hydroPos);
        var brine = (SalinityEntity) level.getBlockEntity(brinePos);
        buildDam(test, hydroPos, 1);
        fillHydroIntake(level, hydroPos, 1, HydroIntakeEntity.CAPACITY);
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        var settings = SolarConfig.settings();
        int count = Math.min(10, settings.maxUpgradeCards());
        var expectedBonus = UpgradeCards.Effects.NONE.add(new UpgradeCards.Effects(settings.upgradeBonusPerCard(), 0, 0), count);
        test.runAfterDelay(46, () -> {
            inventory.clearContent();
            try {
                var solarMenu = new TurbineMenu(1, inventory, solar);
                var hydroMenu = new HydroMenu(2, inventory, hydro, hydroPos);
                var brineMenu = new SalinityMenu(3, inventory, brine);
                var card = ModContent.UPGRADE_CARD.get();
                int solarBase = solar.getStatus().potentialFePerTick();
                solarMenu.getSlot(TurbineMenu.INVENTORY_START).set(new ItemStack(card, count));
                solarMenu.quickMoveStack(player, TurbineMenu.INVENTORY_START);
                test.assertTrue(solarBase > 0 && solarMenu.production() == expectedBonus.boost(solarBase),
                    "The standard card scales solar production");
                solarMenu.quickMoveStack(player, TurbineMenu.UPGRADE_SLOT);

                test.assertTrue(hydro.power() == 96 && hydro.tier() == 1, "The hydro test dam must be running at its base rate");
                hydroMenu.quickMoveStack(player, firstCardSlot(hydroMenu));
                test.assertTrue(hydro.upgrades().total() == count && hydroMenu.visibleUpgradeSlots().size() == powerSlots(settings),
                    "The same card stack must fit the hydro menu");
                test.runAfterDelay(2, () -> {
                    try {
                        int expectedHydro = expectedBonus.boost(96);
                        hydroMenu.broadcastChanges();
                        test.assertTrue(hydroMenu.power() == expectedHydro && hydroMenu.upgradeBonusPercent() == expectedBonus.productionPercent()
                            && hydro.energy().extractEnergy(Integer.MAX_VALUE, true) == expectedHydro,
                            "Hydro GUI and FE capability agree on the card's bonus");
                        hydroMenu.quickMoveStack(player, firstCardSlot(hydroMenu));

                        brine.water().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
                        brine.salting().setStackInSlot(0, new ItemStack(ModContent.BRINE_SALT.get()));
                        brineMenu.quickMoveStack(player, firstCardSlot(brineMenu));
                        test.assertTrue(brine.upgrades().total() == count && brineMenu.visibleUpgradeSlots().size() == powerSlots(settings),
                            "The same card stack must fit the brine menu");
                        int expectedBrine = expectedBonus.boost(48);
                        test.assertTrue(brine.output().extractEnergy(Integer.MAX_VALUE, false) == expectedBrine
                            && brineMenu.production() == expectedBrine && brine.brineAmount() == 4,
                            "Cards boost brine FE without changing its water conversion per tick");
                        var tag = brine.saveWithoutMetadata(level.registryAccess());
                        var restored = new SalinityEntity(brinePos, brine.getBlockState());
                        restored.loadAdditional(tag, level.registryAccess());
                        test.assertTrue(restored.upgrades().getStackInSlot(0).getCount() == count && restored.brineAmount() == 4,
                            "Saving retains both cards and brine");
                        brineMenu.quickMoveStack(player, firstCardSlot(brineMenu));
                        test.assertTrue(brine.upgrades().total() == 0 && inventory.countItem(card) == count,
                            "The same cards must return to the player");
                        test.succeed();
                    } finally {
                        inventory.clearContent();
                    }
                });
            } catch (RuntimeException error) {
                inventory.clearContent();
                throw error;
            }
        });
    }

    private static int firstCardSlot(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return menu.slots.stream().filter(slot -> slot.getItem().is(ModContent.UPGRADE_CARD.get())).findFirst().orElseThrow().index;
    }

    private static int powerSlots(SolarConfig.Settings settings) {
        return GeneratorUpgrades.activeSlots(settings, GeneratorUpgrades.Support.PRODUCTION);
    }

    @GameTest(template = "test_space", batch = "upgrade_card_variants", skyAccess = true)
    public static void customCardsCraftStoreAndSaveFuel(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        var turbine = turbine(test);
        var settings = SolarConfig.settings();
        var cards = settings.upgradeCards();
        var recipe = level.getRecipeManager().byKey(SolarChimney.id("upgrade_card_variant")).orElseThrow();
        var variants = new HashMap<String, ItemStack>();
        for (var definition : cards.values()) {
            if (definition.ingredient() == null) {
                continue;
            }
            var material = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().map(ItemStack::new)
                .filter(definition::matches).findFirst().orElseThrow();
            var grid = CraftingInput.of(2, 1, List.of(new ItemStack(ModContent.UPGRADE_CARD.get()), material));
            var crafting = (net.minecraft.world.item.crafting.CraftingRecipe) recipe.value();
            if (!definition.enabled()) {
                test.assertTrue(!crafting.matches(grid, level) && UpgradeCards.effects(definition.createStack(), settings) == null,
                    "A disabled card must have no recipe or effect");
                continue;
            }
            var result = crafting.assemble(grid, level.registryAccess());
            test.assertTrue(crafting.matches(grid, level) && UpgradeCards.variant(result).equals(definition.id()),
                "The configured material must craft " + definition.id());
            variants.put(definition.id(), result);
        }
        com.mojang.logging.LogUtils.getLogger().info("Upgrade config test: limit={}, bonus={}% and variants={}",
            settings.maxUpgradeCards(), settings.upgradeBonusPerCard(), variants.keySet());
        var oldCard = cards.get("efficiency");
        if (oldCard != null && !oldCard.enabled()) {
            int oldSlot = UpgradeCards.SLOT_COUNT - 1;
            turbine.upgradeSlot().setStackInSlot(oldSlot, oldCard.createStack());
            var player = FakePlayerFactory.getMinecraft(level);
            var menu = new TurbineMenu(1, player.getInventory(), turbine);
            test.assertTrue(menu.visibleUpgradeSlots().contains(oldSlot)
                && !menu.getSlot(TurbineMenu.UPGRADE_SLOT + oldSlot).mayPlace(oldCard.createStack()),
                "An old card outside the active slots must still be visible for retrieval");
            test.assertTrue(UpgradeCards.variant(turbine.upgradeSlot().extractItem(oldSlot, 1, false)).equals("efficiency")
                && !menu.visibleUpgradeSlots().contains(oldSlot), "Removing an old card must hide its extra slot");
        }
        if (settings.maxUpgradeCards() > 0 && variants.containsKey("hybrid")) {
            var hybrid = variants.get("hybrid");
            if (cards.get("hybrid").minimumTier() == 2) {
                test.setBlock(TURBINE.above(), ModContent.SHAFT.get());
                turbine.invalidateStructure();
                test.assertTrue(!turbine.upgradeSlot().insertItem(0, hybrid, true).isEmpty(), "T1 must reject a T2 card");
                turbine.upgradeSlot().setStackInSlot(0, hybrid);
                test.assertTrue(turbine.upgradeEffects().equals(UpgradeCards.Effects.NONE), "An installed T2 card must be inactive on T1");
                test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
                turbine.invalidateStructure();
            } else {
                turbine.upgradeSlot().insertItem(0, hybrid, false);
            }
            test.assertTrue(turbine.upgradeEffects().equals(cards.get("hybrid").effects()),
                "A custom card must apply all of its configured effects");
            test.assertTrue(UpgradeCards.tint(variants.get("hybrid")) == (0xFF000000 | cards.get("hybrid").color())
                && UpgradeCards.icon(variants.get("hybrid")) == cards.get("hybrid").icon(),
                "The variant must read its configured tint and texture icon");
            turbine.upgradeSlot().extractItem(0, 1, false);
        }

        if (settings.maxUpgradeCards() >= 2 && variants.containsKey("storage") && variants.containsKey("efficiency")) {
            turbine.upgradeSlot().insertItem(0, variants.get("storage"), false);
            turbine.upgradeSlot().insertItem(1, variants.get("efficiency"), false);
            int solar = turbine.getStatus().potentialFePerTick();
            int capacity = cards.get("storage").effects().storageFe();
            test.assertTrue(turbine.upgradeEffects().storageFe() == capacity
                && turbine.upgradeEffects().fuelSavingPercent() == cards.get("efficiency").effects().fuelSavingPercent(),
                "Storage and efficiency cards must work together");
            TurbineEntity.serverTick(level, turbine.getBlockPos(), turbine.getBlockState(), turbine);
            int stored = Math.min(solar, capacity);
            test.assertTrue(turbine.bufferedEnergy() == stored, "Unused generation must charge the buffer");
            var saved = new CompoundTag();
            turbine.saveAdditional(saved, level.registryAccess());
            var restored = new TurbineEntity(turbine.getBlockPos(), turbine.getBlockState());
            restored.loadAdditional(saved, level.registryAccess());
            test.assertTrue(restored.bufferedEnergy() == stored && UpgradeCards.variant(restored.upgradeSlot().getStackInSlot(1)).equals("efficiency"),
                "The buffer and the second card slot must persist");
            turbine.upgradeSlot().extractItem(0, 1, false);
            level.setDayTime(18_000L);
            turbine.invalidateStructure();
            var output = turbine.getEnergyOutput();
            test.assertTrue(output.extractEnergy(Integer.MAX_VALUE, false) == stored && turbine.bufferedEnergy() == 0,
                "The buffer must supply energy at night after its card is removed");

            test.runAfterDelay(1, () -> {
                turbine.fuelSlot().insertItem(0, new ItemStack(ModContent.COAL_BRIQUETTE.get()), false);
                test.assertTrue(output.extractEnergy(1, false) == 1, "The burner must supply energy after the buffer is empty");
                var fuelSaved = new CompoundTag();
                turbine.saveAdditional(fuelSaved, level.registryAccess());
                int saving = cards.get("efficiency").effects().fuelSavingPercent();
                test.assertTrue(fuelSaved.getInt("FuelTicks") == (saving > 0 ? 400 : 399)
                    && fuelSaved.getInt("FuelCostRemainder") == (100 - saving) % 100,
                    "Efficiency must reduce burn consumption and persist its fractional use");
                test.succeed();
            });
            return;
        }
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "generator_parts", skyAccess = true)
    public static void menuWorksFromDistantGeneratorParts(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T2.get());
        test.setBlock(TURBINE.above(3), ModContent.SHAFT_T3.get());
        test.setBlock(TURBINE.above(4), ModContent.SHAFT_T4.get());
        test.setBlock(TURBINE.above(5), Blocks.PURPLE_STAINED_GLASS);
        for (int height = 6; height <= 10; height++) {
            test.setBlock(TURBINE.above(height), ModContent.SHAFT.get());
        }
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        test.setBlock(TURBINE.above(10).south(), ModContent.CONCENTRATOR_CASING.get());
        var support = TURBINE.east(4);
        var mirror = support.above(MirrorField.ELEVATION);
        for (int height = 0; height < MirrorField.ELEVATION; height++) {
            test.setBlock(support.above(height), ModContent.GANTRY.get());
        }
        test.setBlock(mirror, ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, Direction.WEST));

        var entity = turbine(test);
        for (var part : List.of(TURBINE, TURBINE.north(), TURBINE.above(), TURBINE.above(2), TURBINE.above(3),
            TURBINE.above(4), TURBINE.above(5), TURBINE.above(10), TURBINE.above(10).south(), support, support.above(), mirror)) {
            var pos = test.absolutePos(part);
            test.assertTrue(TurbineAccess.find(level, pos, level.getBlockState(pos)) == entity,
                "The installed part must point to its turbine at " + part);
        }

        var stray = test.absolutePos(TURBINE.east(2));
        level.setBlockAndUpdate(stray, ModContent.CONCENTRATOR_CASING.get().defaultBlockState());
        test.assertTrue(TurbineAccess.find(level, stray, level.getBlockState(stray)) == null,
            "A standalone casing outside the plant must keep its normal interaction");

        var player = FakePlayerFactory.getMinecraft(level);
        var oldPosition = player.position();
        try {
            var entry = test.absolutePos(TURBINE.above(10).south());
            player.setPos(Vec3.atCenterOf(entry.south()));
            test.assertTrue(!player.canInteractWithBlock(entity.getBlockPos(), 4),
                "The original turbine must be out of menu range for this test");
            var upperMenu = new TurbineMenu(1, player.getInventory(), entity, entry);
            test.assertTrue(upperMenu.stillValid(player) && upperMenu.turbinePosition().equals(entity.getBlockPos()),
                "The upper casing must keep the central turbine menu open");
            player.setPos(Vec3.atCenterOf(entry.south(12)));
            test.assertTrue(!upperMenu.stillValid(player), "Walking away from the access point must close the menu");

            var mirrorPos = test.absolutePos(mirror);
            player.setPos(Vec3.atCenterOf(mirrorPos.east(5)));
            var mirrorMenu = new TurbineMenu(2, player.getInventory(), entity, mirrorPos);
            test.assertTrue(!player.canInteractWithBlock(entity.getBlockPos(), 4) && mirrorMenu.stillValid(player),
                "A correctly aimed mirror must keep the menu open beyond the turbine's range");
            test.setBlock(mirror, Blocks.AIR);
            test.assertTrue(!mirrorMenu.stillValid(player), "Removing the access block must close the menu");
            var foot = test.absolutePos(support);
            test.assertTrue(TurbineAccess.find(level, foot, level.getBlockState(foot)) == null,
                "A gantry without a mirror must no longer open the menu");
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
        var menu = new TurbineMenu(1, FakePlayerFactory.getMinecraft(level).getInventory(), turbine);
        test.assertTrue(menu.production() == potential && output.extractEnergy(1, true) == 0,
            "The production counter must retain the full rate after every FE for the tick is sent");
        test.runAfterDelay(1, () -> {
            test.assertTrue(menu.production() == potential && turbine.getStatus().deliveredFePerTick() == potential,
                "The production rate and the completed delivery must report the same full output");
            test.assertTrue(output.extractEnergy(100, false) == 100, "A cable must be able to take part of the output");
            test.runAfterDelay(1, () -> {
                test.assertTrue(menu.production() == potential && turbine.getStatus().deliveredFePerTick() == 100,
                    "The production counter must stay the same when only part of the output was sent");
                test.runAfterDelay(1, () -> {
                    test.assertTrue(menu.production() == potential && turbine.getStatus().deliveredFePerTick() == 0,
                        "A disconnected turbine must show its full production rate");
                    test.assertTrue(output.extractEnergy(Integer.MAX_VALUE, false) == potential,
                        "Idle generation must not stockpile FE between ticks");
                    test.setBlock(TURBINE, Blocks.AIR);
                    test.assertTrue(output.extractEnergy(1, false) == 0,
                        "A removed turbine must not supply FE through a cached handle");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "test_space", batch = "water_cooling", skyAccess = true)
    public static void coolingConsumesWaterOnlyWhenGenerating(GameTestHelper test) {
        var config = SolarConfig.settings().cooling();
        if (!config.enabled()) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            test.setBlock(TURBINE.relative(side, 4).above(MirrorField.ELEVATION),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }
        var turbine = turbine(test);
        var output = turbine.getEnergyOutput();
        var hatch = level.getCapability(Capabilities.FluidHandler.BLOCK, test.absolutePos(TURBINE.north()), Direction.NORTH);
        var side = level.getCapability(Capabilities.FluidHandler.BLOCK, test.absolutePos(TURBINE.east()), Direction.EAST);
        test.assertTrue(hatch != null && side == hatch && hatch.getTankCapacity(0) == TurbineCooling.TANK_CAPACITY,
            "The hatch and the base casing must connect to the same water tank");
        test.assertTrue(hatch.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE) == 0,
            "Cooling inlets must reject lava");
        int coldOutput = turbine.getStatus().potentialFePerTick();
        test.assertTrue(coldOutput == 224, "A cold, dry turbine must start at full output");

        var save = new CompoundTag();
        turbine.saveAdditional(save, level.registryAccess());
        var hot = new CompoundTag();
        hot.putInt("Heat", TurbineCooling.MAX_HEAT);
        hot.putInt("WaterRemainder", config.fePerMillibucket() - 1);
        save.put("Cooling", hot);
        turbine.loadAdditional(save, level.registryAccess());
        int dryOutput = Math.max(1, coldOutput * config.dryOutputPercent() / 100);
        assertOutput(test, turbine, SolarStructure.Reason.GENERATING, dryOutput);
        test.assertTrue(hatch.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 1000,
            "A bucket of water must fit in the cooling tank");
        test.assertTrue(output.extractEnergy(1, false) == 1, "The hot turbine must still be able to produce energy");

        var midTickRestore = new TurbineEntity(test.absolutePos(TURBINE), turbine.getBlockState());
        midTickRestore.loadAdditional(turbine.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        midTickRestore.setLevel(level);
        test.runAfterDelay(1, () -> {
            turbine.getStatus();
            midTickRestore.getStatus();
            test.assertTrue(midTickRestore.cooling().heat() == turbine.cooling().heat()
                && midTickRestore.cooling().coolant().getAmount() == 999,
                "Saving between extraction and cooling must not lose the last generation or charge twice");
            test.assertTrue(turbine.cooling().heat() < TurbineCooling.MAX_HEAT && hatch.getFluidInTank(0).getAmount() == 999,
                "Real generation must consume the accumulated millibucket and cool the turbine");
            test.assertTrue(output.extractEnergy(Integer.MAX_VALUE, true) > 0, "Cables must still be able to simulate output");
            test.runAfterDelay(1, () -> {
                turbine.getStatus();
                test.assertTrue(hatch.getFluidInTank(0).getAmount() == 999, "Simulation and idle cooling must leave water untouched");
                var persisted = new CompoundTag();
                turbine.saveAdditional(persisted, level.registryAccess());
                var restored = new TurbineEntity(turbine.getBlockPos(), turbine.getBlockState());
                restored.loadAdditional(persisted, level.registryAccess());
                test.assertTrue(restored.cooling().coolant().getAmount() == 999 && restored.cooling().heat() == turbine.cooling().heat(),
                    "Both tank contents and temperature must survive a save");
                test.succeed();
            });
        });
    }

    @GameTest(template = "test_space", batch = "industrial_coolant", skyAccess = true)
    public static void highTiersRequireCraftedCoolant(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        build(test, 3, 1);
        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        var turbine = turbine(test);
        var tank = turbine.cooling().tank();
        var water = new FluidStack(Fluids.WATER, 1000);
        var coolant = new FluidStack(ModContent.COOLANT.get(), 1000);
        test.assertTrue(turbine.getStatus().tier().number() == 2, "The starting fixture must be T2");
        test.assertTrue(tank.fill(coolant, IFluidHandler.FluidAction.SIMULATE) == 0
            && tank.fill(water, IFluidHandler.FluidAction.EXECUTE) == 1000,
            "T2 must accept ordinary water and reserve industrial coolant for larger tiers");

        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T3.get());
        turbine.invalidateStructure();
        test.assertTrue(turbine.getStatus().tier().number() == 3 && turbine.incompatibleCoolant()
            && tank.getFluidInTank(0).getAmount() == 1000 && tank.fill(water, IFluidHandler.FluidAction.EXECUTE) == 0,
            "Upgrading to T3 must preserve the water while rejecting further water input");

        var player = FakePlayerFactory.getMinecraft(level);
        var previousPosition = player.position();
        var menu = new TurbineMenu(1, player.getInventory(), turbine);
        try {
            player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(turbine.getBlockPos()).add(0, 0, -2));
            test.assertTrue(menu.clickMenuButton(player, TurbineMenu.PURGE_COOLANT_BUTTON) && tank.getFluidInTank(0).isEmpty(),
                "The menu must allow clearing an incompatible liquid");
        } finally {
            player.setPos(previousPosition);
        }
        test.assertTrue(tank.fill(coolant, IFluidHandler.FluidAction.EXECUTE) == 1000 && !turbine.incompatibleCoolant(),
            "T3 must accept industrial coolant after clearing the water");
        test.assertTrue(!ModContent.COOLANT_TYPE.get().canConvertToSource(coolant),
            "The industrial coolant must not create free source blocks");

        var grid = CraftingInput.of(2, 2, List.of(new ItemStack(Items.BUCKET), new ItemStack(Items.PACKED_ICE),
            new ItemStack(Items.QUARTZ), new ItemStack(Items.REDSTONE)));
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
        test.assertTrue(recipes.size() == 1 && recipes.getFirst().id().equals(SolarChimney.id("coolant_bucket"))
            && recipes.getFirst().value().assemble(grid, level.registryAccess()).is(ModContent.COOLANT_BUCKET.get())
            && recipes.getFirst().value().getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty),
            "The configured recipe must craft one coolant bucket without returning a second bucket");
        test.succeed();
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
        var roofPart = test.absolutePos(TURBINE.offset(2, 1, 0));
        test.assertTrue(TurbineAccess.find(level, roofPart, level.getBlockState(roofPart)) == turbine(test),
            "The original glass canopy must also open its turbine menu");
        var configured = new SolarConfig.Settings(3, 4, 1, 2, 10, 112, 80, 48, 1_500, 60, 30, 10, 10, Map.of(), SolarConfig.DEFAULT_COOLING,
            true, 1, false, java.util.List.of());
        var staged = new SolarConfig.Settings(3, 4, 1, 2, 10, 112, 80, 48, 1_500, 60, 30, 5, 10, Map.of(),
            SolarConfig.DEFAULT_COOLING, true, 1, false, java.util.List.of(320, 640, 1536, 4096));
        test.assertTrue(SolarStructure.calculateOutput(layout, staged, 100) == 320
            && staged.maxOutput(2) == 640 && staged.maxOutput(3) == 1500
            && staged.maxOutput(4) == 1500 && staged.maxOutput(5) == 1500,
            "Solar tier caps must respect the global ceiling and fall back for additional tiers");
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
        var shortLimit = new SolarConfig.Settings(3, 3, 1, 2, 10, 112, 80, 48, 1_500, 60, 30, 10, 10, Map.of(), SolarConfig.DEFAULT_COOLING,
            true, 1, false, java.util.List.of());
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

    @GameTest(template = "test_space", batch = "concentrator", skyAccess = true)
    public static void obstructionOutsideEachLensBlocksItsMirror(GameTestHelper test) {
        var level = test.getLevel();
        clearNoon(level);
        test.setBlock(TURBINE, ModContent.TURBINE.get());
        test.setBlock(TURBINE.above(), ModContent.RECEIVER.get());
        placeCasingRing(test, 0);
        placeCasingRing(test, 1);
        test.setBlock(TURBINE.north(), ModContent.SERVICE_HATCH.get());
        for (var side : Direction.Plane.HORIZONTAL) {
            test.setBlock(TURBINE.above(MirrorField.ELEVATION).relative(side, 4),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, side.getOpposite()));
        }
        var origin = test.absolutePos(TURBINE);
        var settings = SolarConfig.settings();
        for (var side : Direction.Plane.HORIZONTAL) {
            var obstacle = TURBINE.above().relative(side, 2);
            var mirror = origin.above(MirrorField.ELEVATION).relative(side, 4);
            test.setBlock(obstacle, Blocks.STONE);
            var blocked = SolarStructure.scan(level, origin, settings);
            var producer = turbine(test);
            producer.invalidateStructure();
            test.assertTrue(producer.getStatus().sunlitCollectors() == 3, "Cached paths must detect new obstructions");
            test.assertTrue(blocked.assembly().formed() && blocked.collectors() == 4 && blocked.sunlitCollectors() == 3
                && !blocked.mirrorField().rays().contains(mirror), "The block outside the " + side + " lens must stop its ray");
            test.setBlock(obstacle, Blocks.AIR);
            var clear = SolarStructure.scan(level, origin, settings);
            producer.invalidateStructure();
            test.assertTrue(producer.getStatus().sunlitCollectors() == 4, "Cached paths must recover");
            producer.invalidateStructure();
            test.assertTrue(producer.getStatus().sunlitCollectors() == 4, "Reusing clear paths must preserve production");
            test.assertTrue(clear.sunlitCollectors() == 4 && clear.mirrorField().rays().contains(mirror),
                "Removing the block outside the " + side + " lens must restore its ray");
        }
        test.succeed();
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
        var turbine = turbine(test);
        var fuel = turbine.fuelSlot();
        test.assertTrue(fuel.insertItem(0, new ItemStack(Items.CHARCOAL), false).isEmpty(),
            "T1 must accept charcoal as a starter fuel");
        assertOutput(test, turbine, SolarStructure.Reason.FUEL_GENERATING, 90);
        test.assertTrue(turbine.fuelInfo().duration() == 200, "Charcoal must offer 200 burn ticks");
        fuel.extractItem(0, 1, false);

        test.setBlock(TURBINE.above(), ModContent.SHAFT_T2.get());
        test.setBlock(TURBINE.above(2), ModContent.SHAFT_T3.get());
        test.setBlock(TURBINE.above(3), ModContent.SHAFT_T4.get());
        turbine.invalidateStructure();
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
