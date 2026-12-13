package fr.modpack.solarchimney;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SolarChimney.ID)
@PrefixGameTestTemplate(false)
public final class HeatRecoveryMenuValidationTests {
    private HeatRecoveryMenuValidationTests() {}

    @GameTest(template = "test_space", batch = "heat_menu")
    public static void menuPredictionUsesSyncedModuleIds(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var menu = new HeatRecoveryMenu(1, inventory);
        var accepted = new ItemStack(Items.COPPER_INGOT);
        var rejected = new ItemStack(Items.IRON_INGOT);
        var module = menu.getSlot(0);
        menu.setData(HeatRecoveryMenu.FEATURES, 1);
        test.assertTrue(!module.mayPlace(accepted), "No item may be predicted before its module ID is synced");

        int id = BuiltInRegistries.ITEM.getId(accepted.getItem()) + 1;
        menu.setData(HeatRecoveryMenu.MODULE_IDS, (short) id);
        menu.setData(HeatRecoveryMenu.MODULE_IDS + 1, (short) (id >>> 16));
        test.assertTrue(module.mayPlace(accepted) && !module.mayPlace(rejected),
            "Only a server-approved module is predicted as insertable");

        inventory.setItem(9, rejected);
        menu.quickMoveStack(player, 1);
        test.assertTrue(!module.hasItem(), "Shift-click must not predict an invalid module going into the machine");
        inventory.setItem(9, accepted);
        menu.quickMoveStack(player, 1);
        test.assertTrue(module.getItem().is(Items.COPPER_INGOT),
            "Shift-click must predict the valid module going into the machine");

        menu.setData(HeatRecoveryMenu.MODULE_IDS, 0);
        menu.setData(HeatRecoveryMenu.MODULE_IDS + 1, 0);
        test.assertTrue(!module.mayPlace(accepted) && module.mayPickup(player),
            "A module removed by a reload cannot be inserted again but remains removable");
        test.succeed();
    }
}
