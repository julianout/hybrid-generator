package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
public final class HydroRegressionTests {
    private static final BlockPos BASE = new BlockPos(5, 1, 5);

    private HydroRegressionTests() {}

    @GameTest(template = "test_space", batch = "hydro_pack")
    public static void customLayersAndSmallerTanks(GameTestHelper test) {
        test.assertTrue(HydroTiers.validLayers(1, java.util.List.of(".C./C.C/...", "CCC/G.G/CGC", ".R./C.C/.G.")),
            "A compact T1 with glass is allowed");
        test.assertTrue(!HydroTiers.validLayers(2, java.util.List.of("CCC/CCC/CGC", ".R./C.C/.G."))
            && !HydroTiers.validLayers(2, java.util.List.of("CCC/C.C/CGC", ".C./C.C/.G.")),
            "Plans must keep the central channel and rotor");
        var limit = new java.util.concurrent.atomic.AtomicInteger(120000);
        var tank = new MachineTank(limit::get, fluid -> true);
        var water = new FluidStack(Fluids.WATER, 100000);
        var execute = IFluidHandler.FluidAction.EXECUTE;
        test.assertTrue(tank.fill(water, execute) == 100000, "Large fill");
        limit.set(4000);
        test.assertTrue(tank.getTankCapacity(0) == 4000 && tank.fill(water, execute) == 0
            && tank.getFluidAmount() == 100000, "Shrinking a tank must not delete its contents");
        tank.drain(98000, execute);
        test.assertTrue(tank.fill(water, IFluidHandler.FluidAction.SIMULATE) == 2000
            && tank.fill(water, execute) == 2000, "Resume filling below the new capacity");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_moving_inlet")
    public static void moveFullInletInSurvival(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BASE);
        var top = pos.above(HydroTiers.head(1));
        level.setBlockAndUpdate(top, ModContent.HYDRO_INTAKE.get().defaultBlockState());
        var intake = (HydroIntakeEntity) level.getBlockEntity(top);
        var empty = Block.getDrops(intake.getBlockState(), level, top, intake);
        test.assertTrue(empty.size() == 1 && !empty.getFirst().has(DataComponents.BLOCK_ENTITY_DATA),
            "Empty inlets must stack with newly crafted ones");
        intake.inlet().fill(new FluidStack(Fluids.WATER, 8000), IFluidHandler.FluidAction.EXECUTE);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        test.assertTrue(!player.canUseGameMasterBlocks(), "Test must run without operator privileges");
        for (int tier = 2; tier <= 3; tier++) {
            int amount = intake.amount();
            var drops = Block.getDrops(intake.getBlockState(), level, top, intake);
            test.assertTrue(drops.size() == 1 && drops.getFirst().getCount() == 1 && intake.amount() == amount,
                "A loot preview must not change the tank or create extra items");
            level.removeBlock(top, false);
            test.assertTrue(!intake.consume(1), "A removed inlet cannot pay for more FE");
            top = pos.above(HydroTiers.head(tier));
            var stack = drops.getFirst();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var hit = new BlockHitResult(Vec3.atCenterOf(top), Direction.UP, top, false);
            var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
            test.assertTrue(((BlockItem) stack.getItem()).place(context).consumesAction() && stack.isEmpty(),
                "Survival placement must consume exactly one filled inlet");
            intake = (HydroIntakeEntity) level.getBlockEntity(top);
            test.assertTrue(intake.amount() == amount && intake.consume(25), "Moving the inlet must preserve every mB");
        }
        test.assertTrue(intake.amount() == 7950, "Full and partial tank round trips must conserve water");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_immediate_stop")
    public static void stopAndResumeWithinOneTick(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BASE);
        var tiers = HydroStructure.tiers(level);
        test.setBlock(BASE, ModContent.HYDRO_TURBINE.get());
        var turbine = (HydroTurbineEntity) level.getBlockEntity(pos);
        for (int i = 1; i <= 3; i++) {
            for (var cell : HydroStructure.parts(pos, Direction.NORTH, tiers.get(i))) {
                level.setBlockAndUpdate(cell.pos(), cell.block().defaultBlockState());
            }
        }
        var top = pos.above(HydroTiers.head(3));
        level.setBlockAndUpdate(top, ModContent.HYDRO_INTAKE.get().defaultBlockState());
        var intake = (HydroIntakeEntity) level.getBlockEntity(top);
        intake.inlet().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        var power = turbine.energy();
        test.assertTrue(power.extractEnergy(1000, true) == 864, "Expected a working T3");
        turbine.upgrades().setStackInSlot(0, new ItemStack(ModContent.UPGRADE_CARD.get(), 10));
        test.assertTrue(power.extractEnergy(2000, true) == 1728, "Adding cards must change simulated FE within the same tick");
        turbine.upgrades().setStackInSlot(0, ItemStack.EMPTY);
        test.assertTrue(power.extractEnergy(2000, true) == 864 && intake.amount() == 1000,
            "Removing cards must take effect within the same tick without consuming fluid on simulation");
        for (var block : new BlockPos[] {pos.above(5), pos.above().north(2), top.south(), top.east()}) {
            var saved = level.getBlockState(block);
            level.setBlock(block, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            test.assertTrue(power.extractEnergy(1000, true) == 0 && power.extractEnergy(1000, false) == 0,
                "Changing channel, outlet, runner or casing must stop both simulation and extraction immediately");
            HydroTurbineEntity.serverTick(level, pos, turbine.getBlockState(), turbine);
            test.assertTrue(intake.amount() == 1000, "Blocked machines must not pay for a tick of flow");
            level.setBlock(block, saved, Block.UPDATE_CLIENTS);
            test.assertTrue(power.extractEnergy(1000, true) == 864, "Repair must restore the correct tier immediately");
        }
        test.assertTrue(power.extractEnergy(64, false) == 64 && intake.amount() == 950, "Expected one water debit");
        level.removeBlock(top, false);
        test.assertTrue(power.extractEnergy(1000, true) == 0 && power.extractEnergy(1000, false) == 0
            && turbine.flow() == HydroStructure.Flow.NO_SOURCE, "A removed inlet must invalidate the paid tick too");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_assembly_channel")
    public static void assemblyRejectsWaterThatBlocksOperation(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BASE);
        var tiers = HydroStructure.tiers(level);
        test.setBlock(BASE, ModContent.HYDRO_TURBINE.get());
        test.assertTrue(HydroStructure.assembly(level, pos, Direction.NORTH, tiers, 1).state() == HydroStructure.Assembly.READY,
            "The empty footprint must be eligible for assembly");
        for (var blocked : new BlockPos[] {pos.above(2), pos.above().north(2)}) {
            level.setBlock(blocked, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            test.assertTrue(HydroStructure.assembly(level, pos, Direction.NORTH, tiers, 1).state() == HydroStructure.Assembly.BLOCKED,
                "Assembly must reject water in a passage that operation requires to be empty");
            level.setBlock(blocked, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "hydro_chunks")
    public static void onlyCheckChunksUsedByThePlan(GameTestHelper test) {
        var level = test.getLevel();
        var tiers = HydroStructure.tiers(level);
        for (var facing : Direction.Plane.HORIZONTAL) {
            int valid = 0;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    var plan = HydroStructure.plan(new BlockPos(x, 64, z), facing, tiers);
                    if (plan.chunks().size() == 1) valid++;
                }
            }
            test.assertTrue(valid == 182, "All 14 × 13 footprints inside a chunk must fit for " + facing);
        }
        var far = new BlockPos(25_000_001, 64, 25_000_008);
        var plan = HydroStructure.plan(far, Direction.NORTH, tiers);
        test.assertTrue(plan.chunks().size() == 1 && !level.hasChunkAt(far)
            && HydroStructure.inspect(level, far, plan).flow() == HydroStructure.Flow.UNLOADED && !level.hasChunkAt(far),
            "An absent required chunk must be diagnosed without loading it");
        test.succeed();
    }
}
