package fr.modpack.solarchimney;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class TurbineMenu extends AbstractContainerMenu implements GeneratorUpgrades.Menu {
    static final int ASSEMBLE_BUTTON = 0;
    static final int PURGE_COOLANT_BUTTON = 1;
    static final int SWITCH_DESIGN_BUTTON = 2;
    static final int PREPARE_EXTENSION_BUTTON = 3;
    static final int FUEL_SLOT = 0;
    static final int FUEL_RETURN_SLOT = 1;
    static final int UPGRADE_SLOT = 2;
    static final int INVENTORY_START = UPGRADE_SLOT + UpgradeCards.SLOT_COUNT;
    private static final int REASON = 0;
    private static final int SHAFT = 1;
    private static final int COLLECTORS = 2;
    private static final int PRODUCTION_LOW = 3;
    private static final int PRODUCTION_HIGH = 4;
    private static final int DIRECTION = 5;
    private static final int TIER = 6;
    private static final int COLOR_LOW = 7;
    private static final int COLOR_HIGH = 8;
    private static final int FUEL_PROGRESS = 9;
    private static final int FUEL_TIER = 10;
    private static final int FUEL_RATE_LOW = 11;
    private static final int FUEL_RATE_HIGH = 12;
    private static final int USES_MIRRORS = 13;
    private static final int HOUSING_LAYERS = 14;
    private static final int HOUSING_MISSING = 15;
    private static final int POSITION = 16;
    private static final int MINIMUM_MIRRORS = 20;
    private static final int ASSEMBLY_RESULT = 21;
    private static final int ASSEMBLY_REACH = 22;
    private static final int UPGRADE_LIMIT = 23;
    private static final int UPGRADE_SLOTS = UPGRADE_LIMIT + 1;
    private static final int UPGRADE_POWER_LOW = UPGRADE_SLOTS + 1;
    private static final int UPGRADE_POWER_HIGH = UPGRADE_POWER_LOW + 1;
    private static final int UPGRADE_FUEL = UPGRADE_POWER_HIGH + 1;
    private static final int UPGRADE_STORAGE_LOW = UPGRADE_FUEL + 1;
    private static final int UPGRADE_STORAGE_HIGH = UPGRADE_STORAGE_LOW + 1;
    private static final int BUFFER_LOW = UPGRADE_STORAGE_HIGH + 1;
    private static final int BUFFER_HIGH = BUFFER_LOW + 1;
    private static final int COOLING_ENABLED = BUFFER_HIGH + 1;
    private static final int COOLANT_AMOUNT = COOLING_ENABLED + 1;
    private static final int COOLANT_HIGH = COOLANT_AMOUNT + 1;
    private static final int COOLANT_HEAT = COOLANT_HIGH + 1;
    private static final int COOLANT_OUTPUT_PERCENT = COOLANT_HEAT + 1;
    private static final int COOLANT_ID_LOW = COOLANT_OUTPUT_PERCENT + 1;
    private static final int COOLANT_ID_HIGH = COOLANT_ID_LOW + 1;
    private static final int COOLANT_COLOR_LOW = COOLANT_ID_HIGH + 1;
    private static final int COOLANT_COLOR_HIGH = COOLANT_COLOR_LOW + 1;
    private static final int COOLANT_INCOMPATIBLE = COOLANT_COLOR_HIGH + 1;
    private static final int ASSEMBLY_DESIGN = COOLANT_INCOMPATIBLE + 1;
    private static final int ASSEMBLY_HEIGHT = ASSEMBLY_DESIGN + 1;
    private static final int ASSEMBLY_POWER = ASSEMBLY_HEIGHT + 1;
    private static final int DELIVERED = ASSEMBLY_POWER + 2;
    private static final int EXTENSION = DELIVERED + 2;
    private static final int EXTENSION_COST = EXTENSION + 1;
    private static final int EXTENSION_MISSING = EXTENSION_COST + 1;
    private static final int PLANNED_CLEAR = EXTENSION_MISSING + 1;
    private static final int ASSEMBLY_MISSING = PLANNED_CLEAR + 1;
    private static final StarterAssembly.Part[] STARTER_PARTS = StarterAssembly.Part.values();
    private static final int ASSEMBLY_REQUIRED = ASSEMBLY_MISSING + STARTER_PARTS.length;
    private static final int GENERATED = ASSEMBLY_REQUIRED + STARTER_PARTS.length;
    private static final int DISCHARGED = GENERATED + 2;
    private static final int EXTENSION_SHAFT = DISCHARGED + 2;
    private static final int EXTENSION_SHAFT_MISSING = EXTENSION_SHAFT + 2;
    private static final int DATA_COUNT = EXTENSION_SHAFT_MISSING + 1;

    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final Inventory inventory;
    private final ItemStackHandler fuel;
    private final ItemStackHandler returns;
    private final GeneratorUpgrades upgrades;
    @Nullable private final TurbineEntity serverTurbine;
    @Nullable private StarterAssembly.Report assembly;
    @Nullable private StarterAssembly.Report extension;
    @Nullable private StarterAssembly.Result assemblyFeedback;
    @Nullable private ProductionSnapshot broadcastSnapshot;
    private long checkedAssemblyAt = Long.MIN_VALUE;
    private long checkedExtensionAt = Long.MIN_VALUE;
    private StarterAssembly.Design selectedDesign;

    TurbineMenu(int id, Inventory inventory) {
        this(id, inventory, null, ContainerLevelAccess.NULL, new ItemStackHandler(1));
    }

    TurbineMenu(int id, Inventory inventory, TurbineEntity entity) {
        this(id, inventory, entity, entity.getBlockPos());
    }

    TurbineMenu(int id, Inventory inventory, TurbineEntity entity, BlockPos accessedPos) {
        this(id, inventory, entity,
            ContainerLevelAccess.create(java.util.Objects.requireNonNull(entity.getLevel()), accessedPos.immutable()),
            entity.fuelSlot());
    }

    private TurbineMenu(int id, Inventory inventory, @Nullable TurbineEntity entity, ContainerLevelAccess access,
                        ItemStackHandler fuel) {
        super(ModContent.TURBINE_MENU.get(), id);
        this.access = access;
        this.inventory = inventory;
        this.fuel = fuel;
        returns = entity == null ? new ItemStackHandler(1) : entity.fuelReturns();
        serverTurbine = entity;
        selectedDesign = entity != null && entity.getStatus().usesMirrors()
            ? StarterAssembly.Design.MIRRORS : StarterAssembly.Design.CANOPY;
        data = entity == null ? new SimpleContainerData(DATA_COUNT) : serverData(entity);
        upgrades = entity == null ? new GeneratorUpgrades(GeneratorUpgrades.Support.ALL,
            this::maxUpgradeCards, this::activeUpgradeSlots, this::tier, () -> {})
            : entity.upgradeSlot();
        addDataSlots(data);
        addSlot(machineSlot(fuel, 0, 0, 0, FUEL_SLOT));
        addSlot(machineSlot(returns, 0, 0, 0, FUEL_RETURN_SLOT));
        for (int index = 0; index < UpgradeCards.SLOT_COUNT; index++) {
            addSlot(machineSlot(upgrades, index, 0, 0, UPGRADE_SLOT + index));
        }
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            addSlot(inventorySlot(i, 0, 0));
        }
    }

    void positionSlots(int fuelX, int machineY, int inventoryX, int inventoryY) {
        // Only the client coordinates change. Slot indices and item handlers stay the same.
        slots.set(FUEL_SLOT, machineSlot(fuel, 0, fuelX, machineY, FUEL_SLOT));
        slots.set(FUEL_RETURN_SLOT, machineSlot(returns, 0, fuelX + 30, machineY, FUEL_RETURN_SLOT));
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            Slot slot = inventorySlot(i, inventoryX, inventoryY);
            slot.index = i + INVENTORY_START;
            slots.set(slot.index, slot);
        }
    }

    @Override
    public void positionUpgradeSlots(List<Integer> page, int left, int top) {
        int nextVisible = 0;
        for (int index = 0; index < UpgradeCards.SLOT_COUNT; index++) {
            int slot = UPGRADE_SLOT + index;
            boolean visible = nextVisible < page.size() && page.get(nextVisible) == index;
            int x = visible ? left + 18 * nextVisible++ : -10_000;
            slots.set(slot, machineSlot(upgrades, index, x, visible ? top : -10_000, slot));
        }
    }

    private Slot machineSlot(ItemStackHandler handler, int handlerIndex, int x, int y, int menuIndex) {
        Slot slot = new SlotItemHandler(handler, handlerIndex, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return menuIndex != FUEL_RETURN_SLOT && super.mayPlace(stack);
            }

            @Override
            public boolean isActive() {
                return x >= 0;
            }

            @Override
            public void setChanged() {
                handler.setStackInSlot(handlerIndex, handler.getStackInSlot(handlerIndex));
            }
        };
        slot.index = menuIndex;
        return slot;
    }

    private Slot inventorySlot(int index, int left, int top) {
        boolean hotbar = index >= 27;
        int inventoryIndex = hotbar ? index - 27 : 9 + index;
        return new Slot(inventory, inventoryIndex, left + 18 * (index % 9), top + (hotbar ? 58 : 18 * (index / 9)));
    }

    SolarStructure.Reason reason() {
        return SolarStructure.Reason.values()[data.get(REASON)];
    }

    int height() {
        return data.get(SHAFT);
    }

    int collectors() {
        return data.get(COLLECTORS) & 0xFFFF;
    }

    int production() {
        return decode(PRODUCTION_LOW, PRODUCTION_HIGH);
    }

    Direction output() {
        return Direction.from3DDataValue(data.get(DIRECTION));
    }

    int tier() {
        return Math.max(1, data.get(TIER));
    }

    int tierColor() {
        return data.get(TIER) > 0 ? decode(COLOR_LOW, COLOR_HIGH) : ShaftTiers.BASE_COLOR;
    }

    int fuelProgress() {
        return data.get(FUEL_PROGRESS);
    }

    int fuelTier() {
        return data.get(FUEL_TIER);
    }

    int fuelRate() {
        return decode(FUEL_RATE_LOW, FUEL_RATE_HIGH);
    }

    boolean coolingEnabled() {
        return data.get(COOLING_ENABLED) != 0;
    }

    int coolantAmount() {
        return decode(COOLANT_AMOUNT, COOLANT_HIGH);
    }

    Fluid coolantFluid() {
        return BuiltInRegistries.FLUID.byId(decode(COOLANT_ID_LOW, COOLANT_ID_HIGH));
    }

    int coolantColor() {
        return decode(COOLANT_COLOR_LOW, COOLANT_COLOR_HIGH);
    }

    boolean incompatibleCoolant() {
        return data.get(COOLANT_INCOMPATIBLE) != 0;
    }

    int coolingHeat() {
        return data.get(COOLANT_HEAT);
    }

    boolean throttledByHeat() {
        return coolingEnabled() && data.get(COOLANT_OUTPUT_PERCENT) < 100;
    }

    @Override
    public int upgradeBonusPercent() {
        return decode(UPGRADE_POWER_LOW, UPGRADE_POWER_HIGH);
    }

    int fuelSavingPercent() {
        return data.get(UPGRADE_FUEL);
    }

    @Override
    public int maxUpgradeCards() {
        return data.get(UPGRADE_LIMIT);
    }

    int activeUpgradeSlots() {
        return data.get(UPGRADE_SLOTS);
    }

    @Override
    public List<Integer> visibleUpgradeSlots() {
        return upgrades.visibleSlots(activeUpgradeSlots());
    }

    @Override
    public int installedCards() {
        return upgrades.total();
    }

    @Override public GeneratorUpgrades upgrades() { return upgrades; }

    int storageCapacity() {
        return decode(UPGRADE_STORAGE_LOW, UPGRADE_STORAGE_HIGH);
    }

    @Override
    public int bufferedEnergy() {
        return decode(BUFFER_LOW, BUFFER_HIGH);
    }

    boolean usesMirrors() {
        return data.get(USES_MIRRORS) != 0;
    }

    int housingLayers() {
        return data.get(HOUSING_LAYERS);
    }

    int missingHousingPieces() {
        return data.get(HOUSING_MISSING);
    }

    int plannedClearMirrors() { return data.get(PLANNED_CLEAR) - 1; }

    int minimumMirrors() {
        return Math.max(4, data.get(MINIMUM_MIRRORS));
    }

    StarterAssembly.Result assemblyResult() {
        return StarterAssembly.Result.values()[data.get(ASSEMBLY_RESULT)];
    }

    int assemblyReach() {
        return Math.max(3, data.get(ASSEMBLY_REACH));
    }

    int missing(StarterAssembly.Part part) {
        return data.get(ASSEMBLY_MISSING + part.ordinal());
    }

    int required(StarterAssembly.Part part) { return data.get(ASSEMBLY_REQUIRED + part.ordinal()); }
    int assemblyHeight() { return Math.max(1, data.get(ASSEMBLY_HEIGHT)); }
    int assemblyPower() { return decode(ASSEMBLY_POWER, ASSEMBLY_POWER + 1); }
    int delivered() { return decode(DELIVERED, DELIVERED + 1); }
    int generated() { return decode(GENERATED, GENERATED + 1); }
    int discharged() { return decode(DISCHARGED, DISCHARGED + 1); }
    StarterAssembly.Design design() {
        return data.get(ASSEMBLY_DESIGN) == 1 ? StarterAssembly.Design.MIRRORS : StarterAssembly.Design.CANOPY;
    }
    StarterAssembly.Result extensionResult() { return StarterAssembly.Result.values()[data.get(EXTENSION)]; }
    ItemStack extensionShaft() {
        return new ItemStack(BuiltInRegistries.ITEM.byId(decode(EXTENSION_SHAFT, EXTENSION_SHAFT + 1)));
    }
    boolean extensionShaftMissing() { return data.get(EXTENSION_SHAFT_MISSING) != 0; }
    int extensionCost() { return data.get(EXTENSION_COST); }
    int extensionMissing() { return data.get(EXTENSION_MISSING); }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (player != inventory.player || !(player instanceof ServerPlayer serverPlayer)
            || serverTurbine == null || !(serverTurbine.getLevel() instanceof ServerLevel level)
            || !stillValid(player)) {
            return false;
        }
        if (action == PURGE_COOLANT_BUTTON && serverTurbine.incompatibleCoolant()) {
            serverTurbine.cooling().tank().drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
            broadcastChanges();
            return true;
        }
        if (action == SWITCH_DESIGN_BUTTON) {
            selectedDesign = selectedDesign == StarterAssembly.Design.CANOPY ? StarterAssembly.Design.MIRRORS : StarterAssembly.Design.CANOPY;
            assembly = null;
            assemblyFeedback = null;
            broadcastChanges();
            return true;
        }
        if (action != ASSEMBLE_BUTTON && action != PREPARE_EXTENSION_BUTTON) {
            return false;
        }
        var result = action == PREPARE_EXTENSION_BUTTON ? StarterAssembly.assembleExtension(level, serverPlayer, serverTurbine)
            : StarterAssembly.assemble(level, serverPlayer, serverTurbine, selectedDesign);
        assemblyFeedback = result == StarterAssembly.Result.PROTECTED || result == StarterAssembly.Result.FAILED ? result : null;
        assembly = null;
        extension = null;
        if (action == PREPARE_EXTENSION_BUTTON && assemblyFeedback != null) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.solar_chimney.assembly."
                + result.name().toLowerCase(java.util.Locale.ROOT)), true);
        }
        broadcastChanges();
        return true;
    }

    private StarterAssembly.Report assemblyReport(TurbineEntity entity) {
        var level = (ServerLevel) entity.getLevel();
        long now = level.getGameTime();
        if (assembly == null || now < checkedAssemblyAt || now - checkedAssemblyAt >= 4) {
            assembly = StarterAssembly.inspect(level, (ServerPlayer) inventory.player, entity, selectedDesign);
            checkedAssemblyAt = now;
        }
        return assembly;
    }

    private StarterAssembly.Report extensionReport(TurbineEntity entity) {
        var level = (ServerLevel) entity.getLevel();
        long now = level.getGameTime();
        if (extension == null || now < checkedExtensionAt || now - checkedExtensionAt >= 4) {
            extension = StarterAssembly.inspectExtension(level, (ServerPlayer) inventory.player, entity);
            checkedExtensionAt = now;
        }
        return extension;
    }

    BlockPos turbinePosition() {
        long packed = 0;
        for (int part = 0; part < 4; part++) {
            packed |= (data.get(POSITION + part) & 0xFFFFL) << (16 * part);
        }
        return BlockPos.of(packed);
    }

    private int decode(int low, int high) {
        // Vanilla menu data sends each value as a signed short.
        return (data.get(high) & 0xFFFF) << 16 | data.get(low) & 0xFFFF;
    }

    @Override
    public void broadcastChanges() {
        var turbine = serverTurbine;
        if (turbine == null || broadcastSnapshot != null) {
            super.broadcastChanges();
            return;
        }
        // All fields sent in this update use the same production snapshot.
        broadcastSnapshot = new ProductionSnapshot(turbine.getStatus(), turbine.upgradeEffects(),
            turbine.fuelInfo(), turbine.coolantTint(), turbine.generatedFePerTick(), turbine.dischargedFePerTick());
        try {
            super.broadcastChanges();
        } finally {
            broadcastSnapshot = null;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        var turbine = serverTurbine;
        if (turbine == null) {
            return true;
        }
        return access.evaluate((level, pos) -> level == player.level() && level instanceof ServerLevel serverLevel
            && !turbine.isRemoved() && player.canInteractWithBlock(pos, 4)
            && TurbineAccess.canOperate(turbine, player)
            && level.hasChunkAt(pos) && level.hasChunkAt(turbine.getBlockPos())
            && level.getBlockEntity(turbine.getBlockPos()) == turbine
            && TurbineAccess.includes(serverLevel, turbine, pos, level.getBlockState(pos)), false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        var source = slots.get(slot);
        if (!source.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = source.getItem();
        var original = stack.copy();
        boolean moved;
        if (slot < INVENTORY_START) {
            moved = moveItemStackTo(stack, INVENTORY_START, slots.size(), true);
        } else if (stack.is(ModContent.UPGRADE_CARD.get())) {
            moved = upgrades.moveIn(stack, activeUpgradeSlots());
        } else {
            moved = slots.get(FUEL_SLOT).mayPlace(stack) && moveItemStackTo(stack, FUEL_SLOT, FUEL_RETURN_SLOT, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else {
            source.setChanged();
        }
        source.onTake(player, stack);
        return original;
    }

    private ContainerData serverData(TurbineEntity entity) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                var snapshot = broadcastSnapshot;
                if (index >= EXTENSION_SHAFT) {
                    var report = extensionReport(entity);
                    if (index == EXTENSION_SHAFT_MISSING) return report.missing().getOrDefault(StarterAssembly.Part.SHAFT, 0);
                    int id = BuiltInRegistries.ITEM.getId(StarterAssembly.material(StarterAssembly.Part.SHAFT, report.pieces()));
                    return index == EXTENSION_SHAFT ? id & 0xFFFF : id >>> 16;
                }
                if (index >= GENERATED) {
                    int rate = index >= DISCHARGED
                        ? (snapshot == null ? entity.dischargedFePerTick() : snapshot.discharged())
                        : (snapshot == null ? entity.generatedFePerTick() : snapshot.generated());
                    return index == GENERATED || index == DISCHARGED ? rate & 0xFFFF : rate >>> 16;
                }
                if (index >= ASSEMBLY_DESIGN && index < ASSEMBLY_MISSING) {
                    var settings = SolarConfig.settings();
                    var status = snapshot == null ? entity.getStatus() : snapshot.status();
                    return switch (index) {
                        case ASSEMBLY_DESIGN -> selectedDesign.ordinal();
                        case ASSEMBLY_HEIGHT -> settings.minHeight();
                        case ASSEMBLY_POWER, ASSEMBLY_POWER + 1 -> {
                            int side = 2 * Math.max(settings.minRadius(), status.radius()) + 1;
                            int height = selectedDesign == StarterAssembly.Design.CANOPY
                                ? Math.max(settings.minHeight(), status.height()) : Math.max(1, status.height());
                            int cells = selectedDesign == StarterAssembly.Design.CANOPY ? side * side - 1 : 4 * settings.minRadius();
                            long estimate = settings.baseOutput() + (long) settings.collectorOutput() * cells
                                + (long) settings.shaftOutput() * height + status.tier().bonus();
                            int rate = (int) Math.min(settings.maxOutput(status.tier().number()), estimate);
                            yield index == ASSEMBLY_POWER ? rate & 0xFFFF : rate >>> 16;
                        }
                        case DELIVERED -> status.deliveredFePerTick() & 0xFFFF;
                        case DELIVERED + 1 -> status.deliveredFePerTick() >>> 16;
                        case EXTENSION -> extensionReport(entity).result().ordinal();
                        case EXTENSION_COST -> extensionReport(entity).required().getOrDefault(StarterAssembly.Part.CASING, 0);
                        case PLANNED_CLEAR -> assemblyReport(entity).clearMirrors() + 1;
                        case EXTENSION_MISSING -> extensionReport(entity).missing().getOrDefault(StarterAssembly.Part.CASING, 0);
                        default -> 0;
                    };
                }
                if (index >= ASSEMBLY_REQUIRED) {
                    return assemblyReport(entity).required().getOrDefault(STARTER_PARTS[index - ASSEMBLY_REQUIRED], 0);
                }
                if (index >= ASSEMBLY_MISSING) {
                    return assemblyReport(entity).missing().getOrDefault(STARTER_PARTS[index - ASSEMBLY_MISSING], 0);
                }
                if (index >= UPGRADE_LIMIT) {
                    var effects = UpgradeCards.Effects.NONE;
                    if (index >= UPGRADE_POWER_LOW && index <= UPGRADE_STORAGE_HIGH) {
                        effects = snapshot == null ? entity.upgradeEffects() : snapshot.upgrades();
                    }
                    return switch (index) {
                        case UPGRADE_LIMIT -> SolarConfig.settings().maxUpgradeCards();
                        case UPGRADE_SLOTS -> SolarConfig.settings().upgradeSlots();
                        case UPGRADE_POWER_LOW -> effects.productionPercent() & 0xFFFF;
                        case UPGRADE_POWER_HIGH -> effects.productionPercent() >>> 16;
                        case UPGRADE_FUEL -> effects.fuelSavingPercent();
                        case UPGRADE_STORAGE_LOW -> effects.storageFe() & 0xFFFF;
                        case UPGRADE_STORAGE_HIGH -> effects.storageFe() >>> 16;
                        case BUFFER_LOW -> entity.bufferedEnergy() & 0xFFFF;
                        case BUFFER_HIGH -> entity.bufferedEnergy() >>> 16;
                        case COOLING_ENABLED -> SolarConfig.settings().cooling().enabled() ? 1 : 0;
                        case COOLANT_AMOUNT -> entity.cooling().coolant().getAmount() & 0xFFFF;
                        case COOLANT_HIGH -> entity.cooling().coolant().getAmount() >>> 16;
                        case COOLANT_HEAT -> entity.cooling().heat();
                        case COOLANT_OUTPUT_PERCENT -> entity.cooling().productionPercent(SolarConfig.settings().cooling());
                        case COOLANT_ID_LOW -> BuiltInRegistries.FLUID.getId(entity.cooling().coolant().getFluid()) & 0xFFFF;
                        case COOLANT_ID_HIGH -> BuiltInRegistries.FLUID.getId(entity.cooling().coolant().getFluid()) >>> 16;
                        case COOLANT_COLOR_LOW -> (snapshot == null ? entity.coolantTint() : snapshot.coolantTint()) & 0xFFFF;
                        case COOLANT_COLOR_HIGH -> (snapshot == null ? entity.coolantTint() : snapshot.coolantTint()) >>> 16;
                        case COOLANT_INCOMPATIBLE -> entity.incompatibleCoolant() ? 1 : 0;
                        default -> throw new IndexOutOfBoundsException(index);
                    };
                }
                if (index == ASSEMBLY_REACH) {
                    return SolarConfig.settings().maxRadius() + 2;
                }
                if (index == ASSEMBLY_RESULT) {
                    var result = assemblyReport(entity).result();
                    return (result == StarterAssembly.Result.READY && assemblyFeedback != null ? assemblyFeedback : result).ordinal();
                }
                if (index == MINIMUM_MIRRORS) {
                    return 4 * SolarConfig.settings().minRadius();
                }
                if (index >= POSITION) {
                    return (int) (entity.getBlockPos().asLong() >>> (16 * (index - POSITION))) & 0xFFFF;
                }
                var status = snapshot == null ? entity.getStatus() : snapshot.status();
                var fuel = index >= FUEL_TIER && index <= FUEL_RATE_HIGH
                    ? (snapshot == null ? entity.fuelInfo() : snapshot.fuel()) : null;
                return switch (index) {
                    case REASON -> status.reason().ordinal();
                    case SHAFT -> status.height();
                    case COLLECTORS -> status.collectors();
                    case PRODUCTION_LOW -> status.potentialFePerTick() & 0xFFFF;
                    case PRODUCTION_HIGH -> status.potentialFePerTick() >>> 16;
                    case DIRECTION -> entity.getBlockState().getValue(TurbineBlock.FACING).get3DDataValue();
                    case TIER -> status.tier().number();
                    case COLOR_LOW -> status.tier().color() & 0xFFFF;
                    case COLOR_HIGH -> status.tier().color() >>> 16;
                    case FUEL_PROGRESS -> entity.fuelProgress();
                    case FUEL_TIER -> fuel == null ? 0 : fuel.minimumTier();
                    case FUEL_RATE_LOW -> fuel == null ? 0 : fuel.output() & 0xFFFF;
                    case FUEL_RATE_HIGH -> fuel == null ? 0 : fuel.output() >>> 16;
                    case USES_MIRRORS -> status.usesMirrors() ? 1 : 0;
                    case HOUSING_LAYERS -> status.assembly().layers();
                    case HOUSING_MISSING -> status.assembly().missing();
                    default -> throw new IndexOutOfBoundsException(index);
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    private record ProductionSnapshot(SolarStructure.Status status, UpgradeCards.Effects upgrades, @Nullable Fuels.Heat fuel,
                                      int coolantTint, int generated, int discharged) {}
}
