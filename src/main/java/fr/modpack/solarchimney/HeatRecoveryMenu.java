package fr.modpack.solarchimney;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class HeatRecoveryMenu extends GeneratorMenu {
    static final int MODULE_X = 125;
    static final int MODULE_Y = 72;
    private static final int COOLANT_ID = 13;
    private static final int DATA_COUNT = 15;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    @Nullable private final HeatRecoveryEntity recovery;

    @Nullable private HeatRecoveryEntity.Reading snapshot;

    @Override public void broadcastChanges() {
        if (recovery != null) snapshot = recovery.reading();
        try {
            super.broadcastChanges();
        } finally {
            snapshot = null;
        }
    }

    HeatRecoveryMenu(int id, Inventory inventory) { this(id, inventory, null); }

    HeatRecoveryMenu(int id, Inventory inventory, @Nullable HeatRecoveryEntity recovery) {
        super(ModContent.HEAT_MENU.get(), id);
        this.recovery = recovery;
        data = recovery == null ? new SimpleContainerData(DATA_COUNT) : serverData(recovery);
        access = recovery == null ? ContainerLevelAccess.NULL
            : ContainerLevelAccess.create(java.util.Objects.requireNonNull(recovery.getLevel()), recovery.getBlockPos());
        addDataSlots(data);
        var modules = recovery == null ? new ItemStackHandler(1) : recovery.module();
        addSlot(new SlotItemHandler(modules, 0, MODULE_X, MODULE_Y) {
            @Override public boolean isActive() { return hasModuleSlot(); }
            @Override public boolean mayPlace(ItemStack stack) {
                return hasModuleSlot() && (recovery == null ? stack.is(HeatRecoveryBlock.MODULES) : modules.isItemValid(0, stack));
            }
            @Override public int getMaxStackSize() { return 1; }
        });
        addInventory(inventory, recovery == null ? null : recovery.upgrades());
    }

    @Override protected int machineInput(ItemStack stack) { return getSlot(0).mayPlace(stack) ? 0 : -1; }
    @Override public boolean stillValid(Player player) {
        return recovery == null || access.evaluate((level, pos) ->
            !recovery.isRemoved() && level == player.level() && level.getBlockEntity(pos) == recovery
                && player.canInteractWithBlock(pos, 4), false);
    }
    @Override int tier() { return data.get(0); }
    @Override public int maxUpgradeCards() { return data.get(1); }
    @Override int activeCards() { return data.get(2); }
    @Override public int upgradeBonusPercent() { return read(3); }
    int production() { return read(5); }
    int potential() { return read(7); }
    int coolant() { return data.get(9); }
    Fluid coolantFluid() { return BuiltInRegistries.FLUID.byId(read(COOLANT_ID)); }
    int color() { return read(10) >>> 8; }
    boolean hasModuleSlot() { return (data.get(12) & 1) != 0; }
    boolean hasCoolant() { return (data.get(12) & 2) != 0; }
    HeatRecoveryEntity.State state() { return HeatRecoveryEntity.State.VALUES[data.get(10) & 0xFF]; }
    private int read(int index) { return data.get(index) & 0xFFFF | (data.get(index + 1) & 0xFFFF) << 16; }

    private ContainerData serverData(HeatRecoveryEntity recovery) {
        return new ContainerData() {
            private HeatRecoveryEntity.Reading reading() {
                return snapshot == null ? recovery.reading() : snapshot;
            }

            @Override public int get(int index) {
                var settings = SolarConfig.settings();
                return switch (index) {
                    case 0 -> recovery.tier();
                    case 1 -> settings.maxUpgradeCards();
                    case 2 -> powerCardSlots();
                    case 3 -> recovery.upgrades().effects(settings, recovery.tier()).productionPercent() & 0xFFFF;
                    case 4 -> recovery.upgrades().effects(settings, recovery.tier()).productionPercent() >>> 16;
                    case 5 -> reading().production() & 0xFFFF;
                    case 6 -> reading().production() >>> 16;
                    case 7 -> reading().potential() & 0xFFFF;
                    case 8 -> reading().potential() >>> 16;
                    case 9 -> recovery.coolant().getFluidAmount();
                    case 10 -> ((recovery.color() & 0xFF) << 8) | reading().state().ordinal();
                    case 11 -> recovery.color() >>> 8;
                    case 12 -> (recovery.hasModuleSlot() ? 1 : 0) | (recovery.hasCoolant() ? 2 : 0);
                    case COOLANT_ID -> BuiltInRegistries.FLUID.getId(recovery.coolantFluid()) & 0xFFFF;
                    case COOLANT_ID + 1 -> BuiltInRegistries.FLUID.getId(recovery.coolantFluid()) >>> 16;
                    default -> 0;
                };
            }

            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_COUNT; }
        };
    }
}
