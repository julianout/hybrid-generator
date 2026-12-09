package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class TurbineMenu extends AbstractContainerMenu {
    static final int ASSEMBLE_BUTTON = 0;
    private static final int REASON = 0;
    private static final int SHAFT = 1;
    private static final int RADIUS = 2;
    private static final int COLLECTORS = 3;
    private static final int SUNLIT = 4;
    private static final int CAPACITY_LOW = 5;
    private static final int CAPACITY_HIGH = 6;
    private static final int DELIVERED_LOW = 7;
    private static final int DELIVERED_HIGH = 8;
    private static final int DIRECTION = 9;
    private static final int TIER = 10;
    private static final int BONUS_LOW = 11;
    private static final int BONUS_HIGH = 12;
    private static final int COLOR_LOW = 13;
    private static final int COLOR_HIGH = 14;
    private static final int FUEL_PROGRESS = 15;
    private static final int FUEL_TIER = 16;
    private static final int FUEL_RATE_LOW = 17;
    private static final int FUEL_RATE_HIGH = 18;
    private static final int USES_MIRRORS = 19;
    private static final int HOUSING_LAYERS = 20;
    private static final int HOUSING_MISSING = 21;
    private static final int POSITION = 22;
    private static final int MINIMUM_MIRRORS = 26;
    private static final int ASSEMBLY_RESULT = 27;
    private static final int ASSEMBLY_REACH = 28;
    private static final int ASSEMBLY_MISSING = 29;
    private static final StarterAssembly.Part[] STARTER_PARTS = StarterAssembly.Part.values();
    private static final int DATA_COUNT = ASSEMBLY_MISSING + STARTER_PARTS.length;

    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final Inventory inventory;
    private final ItemStackHandler fuel;
    @Nullable private final TurbineEntity serverTurbine;
    @Nullable private StarterAssembly.Report assembly;
    @Nullable private StarterAssembly.Result assemblyFeedback;
    private long checkedAssemblyAt = Long.MIN_VALUE;

    TurbineMenu(int id, Inventory inventory) {
        this(id, inventory, null, ContainerLevelAccess.NULL, new ItemStackHandler(1));
    }

    TurbineMenu(int id, Inventory inventory, TurbineEntity entity) {
        this(id, inventory, entity,
            ContainerLevelAccess.create(java.util.Objects.requireNonNull(entity.getLevel()), entity.getBlockPos()), entity.fuelSlot());
    }

    private TurbineMenu(int id, Inventory inventory, @Nullable TurbineEntity entity, ContainerLevelAccess access, ItemStackHandler fuel) {
        super(ModContent.TURBINE_MENU.get(), id);
        this.access = access;
        this.inventory = inventory;
        this.fuel = fuel;
        serverTurbine = entity;
        data = entity == null ? new SimpleContainerData(DATA_COUNT) : serverData(entity);
        addDataSlots(data);
        addSlot(fuelSlot(0, 0));
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            addSlot(inventorySlot(i, 0, 0));
        }
    }

    void positionSlots(int fuelX, int fuelY, int inventoryX, int inventoryY) {
        // Only the client coordinates change. Slot indices and item handlers stay the same.
        slots.set(0, fuelSlot(fuelX, fuelY));
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            Slot slot = inventorySlot(i, inventoryX, inventoryY);
            slot.index = i + 1;
            slots.set(slot.index, slot);
        }
    }

    private Slot fuelSlot(int x, int y) {
        return new SlotItemHandler(fuel, 0, x, y) {
            @Override
            public void setChanged() {
                fuel.setStackInSlot(0, fuel.getStackInSlot(0));
            }
        };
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

    int radius() {
        return data.get(RADIUS);
    }

    int collectors() {
        return data.get(COLLECTORS) & 0xFFFF;
    }

    int sunlit() {
        return data.get(SUNLIT) & 0xFFFF;
    }

    int potential() {
        return decode(CAPACITY_LOW, CAPACITY_HIGH);
    }

    int delivered() {
        return decode(DELIVERED_LOW, DELIVERED_HIGH);
    }

    Direction output() {
        return Direction.from3DDataValue(data.get(DIRECTION));
    }

    int tier() {
        return Math.max(1, data.get(TIER));
    }

    int tierBonus() {
        return decode(BONUS_LOW, BONUS_HIGH);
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

    boolean usesMirrors() {
        return data.get(USES_MIRRORS) != 0;
    }

    int housingLayers() {
        return data.get(HOUSING_LAYERS);
    }

    int missingHousingPieces() {
        return data.get(HOUSING_MISSING);
    }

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

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (action != ASSEMBLE_BUTTON || player != inventory.player || !(player instanceof ServerPlayer serverPlayer)
            || serverTurbine == null || !(serverTurbine.getLevel() instanceof ServerLevel level)
            || !stillValid(player)) {
            return false;
        }
        var result = StarterAssembly.assemble(level, serverPlayer, serverTurbine);
        assemblyFeedback = result == StarterAssembly.Result.PROTECTED || result == StarterAssembly.Result.FAILED ? result : null;
        assembly = null;
        broadcastChanges();
        return true;
    }

    private StarterAssembly.Report assemblyReport(TurbineEntity entity) {
        var level = (ServerLevel) entity.getLevel();
        long now = level.getGameTime();
        if (assembly == null || now < checkedAssemblyAt || now - checkedAssemblyAt >= 4) {
            assembly = StarterAssembly.inspect(level, (ServerPlayer) inventory.player, entity);
            checkedAssemblyAt = now;
        }
        return assembly;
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
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModContent.TURBINE.get())
            && access.evaluate((level, pos) -> level.getBlockEntity(pos) == serverTurbine, true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        var source = slots.get(slot);
        if (!source.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = source.getItem();
        var original = stack.copy();
        boolean moved = slot == 0 ? moveItemStackTo(stack, 1, slots.size(), true)
            : slots.getFirst().mayPlace(stack) && moveItemStackTo(stack, 0, 1, false);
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
                if (index >= ASSEMBLY_MISSING) {
                    return assemblyReport(entity).missing().getOrDefault(STARTER_PARTS[index - ASSEMBLY_MISSING], 0);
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
                var status = entity.getStatus();
                var fuel = index >= FUEL_TIER && index <= FUEL_RATE_HIGH ? entity.fuelInfo() : null;
                return switch (index) {
                    case REASON -> status.reason().ordinal();
                    case SHAFT -> status.height();
                    case RADIUS -> status.radius();
                    case COLLECTORS -> status.collectors();
                    case SUNLIT -> status.sunlitCollectors();
                    case CAPACITY_LOW -> status.potentialFePerTick() & 0xFFFF;
                    case CAPACITY_HIGH -> status.potentialFePerTick() >>> 16;
                    case DELIVERED_LOW -> status.deliveredFePerTick() & 0xFFFF;
                    case DELIVERED_HIGH -> status.deliveredFePerTick() >>> 16;
                    case DIRECTION -> entity.getBlockState().getValue(TurbineBlock.FACING).get3DDataValue();
                    case TIER -> status.tier().number();
                    case BONUS_LOW -> status.tier().bonus() & 0xFFFF;
                    case BONUS_HIGH -> status.tier().bonus() >>> 16;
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
}
