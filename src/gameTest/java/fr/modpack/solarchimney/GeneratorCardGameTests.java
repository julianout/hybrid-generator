package fr.modpack.solarchimney;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
public final class GeneratorCardGameTests {
    private static final BlockPos CENTER = new BlockPos(5, 1, 5);

    private GeneratorCardGameTests() {}

    @GameTest(template = "test_space", batch = "generator_cards")
    public static void legacyCardsStayRemovableWithFullInventory(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(CENTER);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CardTester"));
        player.setPos(Vec3.atCenterOf(pos.north()));
        var inventory = player.getInventory();
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        test.setBlock(CENTER, ModContent.HYDRO_TURBINE.get());
        var hydro = (HydroTurbineEntity) level.getBlockEntity(pos);
        for (var cell : HydroStructure.parts(pos, Direction.NORTH, HydroStructure.tiers(level).get(1))) {
            level.setBlockAndUpdate(cell.pos(), cell.block().defaultBlockState());
        }
        var inlet = pos.above(HydroTiers.head(1));
        level.setBlockAndUpdate(inlet, ModContent.HYDRO_INTAKE.get().defaultBlockState());
        ((HydroIntakeEntity) level.getBlockEntity(inlet)).inlet().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        hydro.invalidateStructure();
        test.assertTrue(hydro.energy().extractEnergy(100, true) > 0, "Assemble T1 before testing its slots");
        test.setBlock(CENTER.east(4), ModContent.HEAT_RECOVERY.get());
        var heat = (HeatRecoveryEntity) level.getBlockEntity(pos.east(4));
        test.setBlock(CENTER.south(4), ModContent.TURBINE.get());
        var solar = (TurbineEntity) level.getBlockEntity(pos.south(4));
        checkLegacyClicks(test, player, new TurbineMenu(1, inventory, solar), TurbineMenu.UPGRADE_SLOT);
        checkLegacyClicks(test, player, new HydroMenu(2, inventory, hydro, pos), 36);
        checkLegacyClicks(test, player, new HeatRecoveryMenu(3, inventory, heat), 37);
        test.succeed();
    }

    private static void checkLegacyClicks(GameTestHelper test, FakePlayer player, AbstractContainerMenu menu, int slot) {
        var level = test.getLevel();
        var card = ModContent.UPGRADE_CARD.get();
        var upgrades = ((GeneratorUpgrades.Menu) menu).upgrades();
        var legacy = new ItemStackHandler(1);
        legacy.setStackInSlot(0, new ItemStack(card, 12));
        var saved = new CompoundTag();
        saved.put("UpgradeSlot", legacy.serializeNBT(level.registryAccess()));
        upgrades.load(saved, level.registryAccess());
        menu.setCarried(new ItemStack(card, 64));
        for (int button = 0; button <= 1; button++) {
            menu.clicked(slot, button, ClickType.PICKUP, player);
            test.assertTrue(!menu.getSlot(slot).mayPlace(menu.getCarried()) && menu.getCarried().getCount() == 64
                && upgrades.total() == 12, "Over-limit stacks must not grow the cursor on either click");
        }
        var area = new AABB(player.blockPosition()).inflate(4);
        int before = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(card))
            .stream().mapToInt(e -> e.getItem().getCount()).sum();
        menu.removed(player);
        int after = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(card))
            .stream().mapToInt(e -> e.getItem().getCount()).sum();
        test.assertTrue(menu.getCarried().isEmpty() && after - before == 64 && upgrades.total() == 12,
            "Closing with no free inventory slots must return exactly the cursor stack");
        menu.clicked(slot, 0, ClickType.PICKUP, player);
        test.assertTrue(menu.getCarried().getCount() == 12 && upgrades.total() == 0, "All legacy cards must remain recoverable");
    }

    @GameTest(template = "test_space", batch = "generator_cards")
    public static void inactiveCardsDoNotBlockCompatibleStacks(GameTestHelper test) {
        var settings = SolarConfig.settings();
        var upgrades = new GeneratorUpgrades(GeneratorUpgrades.Support.PRODUCTION, () -> 10, () -> 1, () -> 1, () -> {});
        var storage = UpgradeCards.readDefinitions(UpgradeCards.defaults()).get("storage").createStack();
        upgrades.setStackInSlot(0, storage);
        upgrades.setStackInSlot(2, new ItemStack(ModContent.UPGRADE_CARD.get()));
        var held = new ItemStack(ModContent.UPGRADE_CARD.get(), 8);
        test.assertTrue(upgrades.visibleSlots(1).equals(List.of(0, 2)) && !upgrades.isItemValid(0, held)
            && upgrades.moveIn(held, 1) && held.isEmpty() && upgrades.getStackInSlot(2).getCount() == 9
            && upgrades.activeCount(0) == 0 && upgrades.activeCount(2) == 9, "Shift-click must find the installed, active stack");
        test.assertTrue(upgrades.extractItem(0, 1, false).is(ModContent.UPGRADE_CARD.get())
            && upgrades.visibleSlots(1).equals(List.of(2)), "The inactive stack must be removable without shifting slot indices");
        var zero = new SolarConfig.Settings(3, 24, 1, 8, 10, 64, 32, 32, 16384, 50, 25, 10, 0, Map.of(),
            settings.cooling(), true, 1, false, java.util.List.of());
        test.assertTrue(zero.upgradeSlots() == 0 && UpgradeCards.effects(upgrades.getStackInSlot(2), zero) == null,
            "A zero percent card should neither open a slot nor advertise a bonus");
        test.succeed();
    }

    @GameTest(template = "test_space", batch = "generator_cards")
    public static void alternatingCardsPreserveFractionalBrineAcrossSaves(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(CENTER);
        test.setBlock(CENTER, ModContent.HEAT_RECOVERY.get());
        var heat = (HeatRecoveryEntity) level.getBlockEntity(pos);
        heat.coolant().fill(new FluidStack(ModContent.BRINE.get(), 1), IFluidHandler.FluidAction.EXECUTE);
        for (int i = 0; i < 3; i++) {
            int step = i;
            test.runAfterDelay(2 * i + 1, () -> {
                test.setBlock(CENTER.south(), Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true));
                heat.upgrades().setStackInSlot(0, step == 1 ? ItemStack.EMPTY : new ItemStack(ModContent.UPGRADE_CARD.get(), 2));
                int expected = step == 2 ? 20 : 21;
                test.assertTrue(heat.output().extractEnergy(21, true) == expected
                    && heat.output().extractEnergy(21, false) == expected, "After 2/9 + 5/8 mB, only one bonus FE fits");
                var saved = heat.saveWithoutMetadata(level.registryAccess());
                if (step == 2) {
                    test.assertTrue(saved.getInt("CoolantRemainder") == 23 && saved.getInt("CoolantDivisor") == 24,
                        "The accepted bonus costs exactly 2/9 + 5/8 + 1/9 mB");
                    test.succeed();
                } else {
                    heat.loadAdditional(new CompoundTag(), level.registryAccess());
                    heat.loadAdditional(saved, level.registryAccess());
                }
            });
        }
    }

    @GameTest(template = "test_space", batch = "generator_cards", timeoutTicks = 180)
    public static void oneBonusFePerTickCostsTheExactBrineFraction(GameTestHelper test) {
        var level = test.getLevel();
        var machines = new HeatRecoveryEntity[3];
        for (int i = 0; i < machines.length; i++) {
            var pos = CENTER.east(i);
            test.setBlock(pos, ModContent.HEAT_RECOVERY.get());
            machines[i] = (HeatRecoveryEntity) level.getBlockEntity(test.absolutePos(pos));
            machines[i].coolant().fill(new FluidStack(ModContent.BRINE.get(), 18), IFluidHandler.FluidAction.EXECUTE);
        }
        for (int tick = 1; tick <= 144; tick++) {
            int current = tick;
            test.runAfterDelay(tick, () -> {
                for (int i = 0; i < machines.length; i++) {
                    var heat = machines[i];
                    test.setBlock(CENTER.east(i).south(), Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true));
                    boolean boosted = i == 1 || i == 2 && current % 2 == 0;
                    heat.upgrades().setStackInSlot(0, boosted ? new ItemStack(ModContent.UPGRADE_CARD.get(), 2) : ItemStack.EMPTY);
                    int request = boosted ? 20 : 17;
                    test.assertTrue(heat.output().extractEnergy(request, false) == request, "Deliver exactly one cooled FE");
                }
                if (current == 144) {
                    test.assertTrue(machines[0].coolant().getFluidAmount() == 0 && machines[1].coolant().getFluidAmount() == 2
                        && machines[2].coolant().getFluidAmount() == 1, "144/8, 144/9 and 72/8 + 72/9 must cost 18, 16 and 17 mB");
                    test.succeed();
                }
            });
        }
    }
}
