package fr.modpack.solarchimney;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

final class TurbineMenu extends AbstractContainerMenu {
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
    private static final int DATA_COUNT = 10;

    private final ContainerData data;
    private final ContainerLevelAccess access;

    TurbineMenu(int id, Inventory inventory) {
        this(id, new SimpleContainerData(DATA_COUNT), ContainerLevelAccess.NULL);
    }

    TurbineMenu(int id, Inventory inventory, TurbineEntity entity) {
        this(id, serverData(entity), ContainerLevelAccess.create(java.util.Objects.requireNonNull(entity.getLevel()), entity.getBlockPos()));
    }

    private TurbineMenu(int id, ContainerData data, ContainerLevelAccess access) {
        super(ModContent.TURBINE_MENU.get(), id);
        this.data = data;
        this.access = access;
        addDataSlots(data);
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

    private int decode(int low, int high) {
        // Vanilla menu data sends each value as a signed short.
        return (data.get(high) & 0xFFFF) << 16 | data.get(low) & 0xFFFF;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModContent.TURBINE.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private static ContainerData serverData(TurbineEntity entity) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                var status = entity.getStatus();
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
