package fr.modpack.solarchimney;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class HeatRecoveryMenu extends GeneratorMenu {
    static final int MODULE_X = 125;
    static final int MODULE_Y = 72;
    static final int FEATURES = 12;
    private static final int COOLANT_ID = FEATURES + 1;
    private static final int SOURCE = COOLANT_ID + 2;
    private static final int BASE = SOURCE + 2;
    private static final int BOOST = BASE + 2;
    private static final int ACCEPTED_FLUID = BOOST + 2;
    private static final int RATE = ACCEPTED_FLUID + 2;
    private static final int AMOUNT_HIGH = RATE + 1;
    static final int MODULE_IDS = AMOUNT_HIGH + 1;
    private static final int MODULE_COUNT = HeatRecoveryTiers.LIMIT - 1;
    private static final int DATA_COUNT = MODULE_IDS + MODULE_COUNT * 2;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final ItemStackHandler modules;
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
        modules = recovery == null ? new ItemStackHandler(1) : recovery.module();
        addSlot(moduleSlot(MODULE_X, MODULE_Y));
        addInventory(inventory, recovery == null ? null : recovery.upgrades());
    }

    void positionModule(int x, int y) {
        slots.set(0, moduleSlot(x, y));
    }

    private SlotItemHandler moduleSlot(int x, int y) {
        return new SlotItemHandler(modules, 0, x, y) {
            @Override public boolean isActive() { return hasModuleSlot(); }
            @Override public boolean mayPlace(ItemStack stack) {
                return hasModuleSlot() && (recovery == null ? syncedModule(stack) : modules.isItemValid(0, stack));
            }
            @Override public int getMaxStackSize() { return 1; }
        };
    }

    private boolean syncedModule(ItemStack stack) {
        if (stack.isEmpty()) return false;
        int id = BuiltInRegistries.ITEM.getId(stack.getItem()) + 1;
        if (id <= 0) return false;
        for (int i = 0; i < MODULE_COUNT; i++) {
            if (read(MODULE_IDS + 2 * i) == id) return true;
        }
        return false;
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
    int coolant() { return (data.get(9) & 0xFFFF) | data.get(AMOUNT_HIGH) << 16; }
    Fluid coolantFluid() { return BuiltInRegistries.FLUID.byId(read(COOLANT_ID)); }
    Block exampleSource() { return BuiltInRegistries.BLOCK.byId(read(SOURCE)); }
    Fluid acceptedFluid() { return BuiltInRegistries.FLUID.byId(read(ACCEPTED_FLUID)); }
    int coolantRate() { return data.get(RATE); }
    int basePower() { return new UpgradeCards.Effects(upgradeBonusPercent(), 0, 0).boost(read(BASE)); }
    int bonusPower() { return new UpgradeCards.Effects(upgradeBonusPercent(), 0, 0).boost(read(BASE) + read(BOOST)) - basePower(); }
    int color() { return read(10) >>> 8; }
    boolean hasModuleSlot() { return (data.get(FEATURES) & 1) != 0; }
    boolean hasCoolant() { return (data.get(FEATURES) & 2) != 0; }
    HeatRecoveryEntity.State state() { return HeatRecoveryEntity.State.VALUES[data.get(10) & 0xFF]; }
    private int read(int index) { return data.get(index) & 0xFFFF | (data.get(index + 1) & 0xFFFF) << 16; }

    private ContainerData serverData(HeatRecoveryEntity recovery) {
        return new ContainerData() {
            private @Nullable HeatRecoveryTiers.Tier guideTier;
            private int source;
            private int fluid;
            private @Nullable HeatRecoveryTiers moduleTiers;
            private final int[] moduleIds = new int[MODULE_COUNT];

            private int moduleIdPart(int index) {
                var tiers = recovery.configuredTiers();
                if (moduleTiers != tiers) {
                    java.util.Arrays.fill(moduleIds, 0);
                    if (tiers != null) {
                        tiers.modules().forEach((item, tier) -> {
                            if (recovery.module().isItemValid(0, item.getDefaultInstance())) {
                                // Zero means no entry, even before the first menu sync.
                                moduleIds[tier.number() - 2] = BuiltInRegistries.ITEM.getId(item) + 1;
                            }
                        });
                    }
                    moduleTiers = tiers;
                }
                int part = index - MODULE_IDS;
                int value = moduleIds[part / 2];
                return (part & 1) == 0 ? value & 0xFFFF : value >>> 16;
            }

            private int guide(int index) {
                var tier = recovery.tierData();
                if (tier == null) return 0;
                var coolant = tier.coolant().orElse(null);
                // The tank may still contain the previous tier's fluid after a module change.
                if (guideTier != tier) {
                    guideTier = tier;
                    source = BuiltInRegistries.BLOCK.getId(BuiltInRegistries.BLOCK.getTag(tier.heatSources()).stream()
                        .flatMap(tag -> tag.stream()).map(holder -> holder.value()).findFirst().orElse(Blocks.AIR));
                    fluid = BuiltInRegistries.FLUID.getId(coolant == null ? Fluids.EMPTY
                        : BuiltInRegistries.FLUID.getOptional(coolant.fluid()).orElse(Fluids.EMPTY));
                }
                int value = switch (index) {
                    case SOURCE, SOURCE + 1 -> source;
                    case BASE, BASE + 1 -> tier.power();
                    case BOOST, BOOST + 1 -> coolant == null ? 0 : coolant.boost();
                    case ACCEPTED_FLUID, ACCEPTED_FLUID + 1 -> fluid;
                    case RATE -> coolant == null ? 0 : coolant.amount();
                    default -> throw new IndexOutOfBoundsException(index);
                };
                return (index - SOURCE) % 2 == 0 ? value & 0xFFFF : value >>> 16;
            }

            private HeatRecoveryEntity.Reading reading() {
                return snapshot == null ? recovery.reading() : snapshot;
            }

            @Override public int get(int index) {
                if (index >= MODULE_IDS) return moduleIdPart(index);
                if (index == AMOUNT_HIGH) return recovery.coolant().getFluidAmount() >>> 16;
                if (index >= SOURCE) return guide(index);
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
                    case 9 -> recovery.coolant().getFluidAmount() & 0xFFFF;
                    case 10 -> ((recovery.color() & 0xFF) << 8) | reading().state().ordinal();
                    case 11 -> recovery.color() >>> 8;
                    case FEATURES -> (recovery.hasModuleSlot() ? 1 : 0) | (recovery.hasCoolant() ? 2 : 0);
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
