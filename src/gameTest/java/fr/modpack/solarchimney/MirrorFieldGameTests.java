package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
public final class MirrorFieldGameTests {
    private static final BlockPos CENTER = new BlockPos(5, 1, 5);

    private MirrorFieldGameTests() {}

    @GameTest(template = "test_space", batch = "exclusive_mirrors", skyAccess = true)
    public static void fourMirrorsCannotPowerFourControllers(GameTestHelper test) {
        var level = test.getLevel();
        for (int x = -1; x <= 2; x++) {
            var base = CENTER.east(x);
            test.setBlock(base, ModContent.TURBINE.get());
            test.setBlock(base.above(), ModContent.RECEIVER.get());
            test.setBlock(base.south(4).above(MirrorField.ELEVATION),
                ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, Direction.NORTH));
        }
        for (int x = 2; x >= -1; x--) {
            var origin = test.absolutePos(CENTER.east(x));
            var mirror = origin.south(4).above(MirrorField.ELEVATION);
            var turbine = (TurbineEntity) level.getBlockEntity(origin);
            var layout = SolarStructure.scan(level, origin, SolarConfig.settings());
            test.assertTrue(layout.collectors() == 1 && layout.sunlitCollectors() == 1
                && layout.mirrorField().rays().equals(java.util.List.of(mirror))
                && TurbineAccess.find(level, mirror, level.getBlockState(mirror)) == turbine,
                "Each controller must see only its own mirror and ray");
            turbine.invalidateStructure();
            test.assertTrue(turbine.getStatus().reason() == SolarStructure.Reason.MIRRORS_MISSING
                && turbine.getEnergyOutput().extractEnergy(10_000, false) == 0,
                "One mirror per controller cannot meet the four-mirror minimum");
        }
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "mirror_reassignment", skyAccess = true)
    public static void mirrorOwnershipSurvivesTiesAndClearPathCaching(GameTestHelper test) {
        var level = test.getLevel();
        var east = test.absolutePos(CENTER.east());
        var west = test.absolutePos(CENTER.west());
        var foot = CENTER.south(4);
        var mirror = test.absolutePos(foot.above(MirrorField.ELEVATION));
        test.setBlock(CENTER.east(), ModContent.TURBINE.get());
        test.setBlock(CENTER.east().above(), ModContent.RECEIVER.get());
        test.setBlock(CENTER.west(), ModContent.TURBINE.get());
        for (int i = 0; i < MirrorField.ELEVATION; i++) test.setBlock(foot.above(i), ModContent.GANTRY.get());
        test.setBlock(foot.above(MirrorField.ELEVATION),
            ModContent.HELIOSTAT.get().defaultBlockState().setValue(HeliostatBlock.FACING, Direction.NORTH));
        var first = (TurbineEntity) level.getBlockEntity(east);
        var second = (TurbineEntity) level.getBlockEntity(west);
        var state = level.getBlockState(mirror);
        first.invalidateStructure();
        test.assertTrue(first.getStatus().sunlitCollectors() == 1 && TurbineAccess.find(level, mirror, state) == first,
            "A controller without a receiver is ineligible");
        test.setBlock(CENTER.west().above(), ModContent.RECEIVER.get());
        second.invalidateStructure();
        var support = test.absolutePos(foot);
        test.assertTrue(second.getStatus().sunlitCollectors() == 1 && first.getStatus().collectors() == 0
            && TurbineAccess.find(level, mirror, state) == second && !TurbineAccess.includes(level, first, mirror, state)
            && TurbineAccess.find(level, support, level.getBlockState(support)) == second,
            "A tie must go to the lower X, including the beam, cached generation, menu and support");
        test.setBlock(CENTER.west().above(), Blocks.AIR);
        first.invalidateStructure();
        test.assertTrue(first.getStatus().sunlitCollectors() == 1 && TurbineAccess.find(level, mirror, state) == first,
            "Removing a receiver must free its mirrors");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "large_mirror_plan", skyAccess = true)
    public static void largeStarterLeavesEveryLensPathOpen(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(CENTER);
        test.setBlock(CENTER, ModContent.TURBINE.get().defaultBlockState().setValue(TurbineBlock.FACING, Direction.NORTH));
        for (var piece : StarterAssembly.plan(origin, Direction.NORTH, 1, 32, 8)) {
            level.setBlockAndUpdate(piece.pos(), piece.state());
        }
        var settings = SolarConfig.settings();
        var layout = SolarStructure.scan(level, origin, settings);
        test.assertTrue(layout.problem() == null && layout.assembly().formed() && layout.collectors() == 32
            && layout.sunlitCollectors() == 32 && SolarStructure.calculateOutput(layout, settings, 100) == 1_120,
            "All 32 rays must clear the provided gantries: " + layout);
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "mirror_obstacle", skyAccess = true)
    public static void starterChecksRaysBeforePlacement(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(CENTER, ModContent.TURBINE.get());
        var origin = test.absolutePos(CENTER);
        var turbine = (TurbineEntity) level.getBlockEntity(origin);
        var player = FakePlayerFactory.getMinecraft(level);
        var obstacle = CENTER.east(2).above();
        test.setBlock(obstacle, Blocks.STONE);
        var report = StarterAssembly.inspect(level, player, turbine, StarterAssembly.Design.MIRRORS);
        test.assertTrue(report.result() == StarterAssembly.Result.BLOCKED && report.clearMirrors() == 3
            && origin.east(4).above(MirrorField.ELEVATION).equals(report.blocked())
            && StarterAssembly.assemble(level, player, turbine, StarterAssembly.Design.MIRRORS) == StarterAssembly.Result.BLOCKED
            && level.getBlockState(origin.above()).isAir(), "The blocked reflection must stop assembly before placement");
        var previous = player.position();
        try {
            player.setPos(origin.getX() + .5, origin.getY(), origin.getZ() + 1.5);
            var menu = new TurbineMenu(1, player.getInventory(), turbine);
            test.assertTrue(menu.clickMenuButton(player, TurbineMenu.SWITCH_DESIGN_BUTTON)
                && menu.plannedClearMirrors() == 3 && menu.minimumMirrors() == 4,
                "The menu must report three usable mirrors before consuming materials");
            test.setBlock(obstacle, Blocks.AIR);
            menu.clickMenuButton(player, TurbineMenu.SWITCH_DESIGN_BUTTON);
            menu.clickMenuButton(player, TurbineMenu.SWITCH_DESIGN_BUTTON);
            test.assertTrue(menu.plannedClearMirrors() == 4, "The cleared path must count again in the menu");
        } finally {
            player.setPos(previous);
        }
        var clear = StarterAssembly.inspect(level, player, turbine, StarterAssembly.Design.MIRRORS);
        test.assertTrue(clear.result() == StarterAssembly.Result.MISSING || clear.result() == StarterAssembly.Result.READY,
            "Removing the obstacle must restore the starter plan");
        test.succeed();
    }
}
