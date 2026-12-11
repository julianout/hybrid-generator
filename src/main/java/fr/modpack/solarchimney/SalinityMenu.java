package fr.modpack.solarchimney;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class SalinityMenu extends GeneratorMenu {
    static final int MEMBRANE_X = 122;
    static final int SALT_X = 144;
    static final int INPUT_Y = 65;
    private static final int SALT_SLOT = 0;
    private static final int MEMBRANE_SLOT = 1;
    private static final int CARD_LIMIT = 8;
    private static final int CARD_SLOTS = 9;
    private static final int CARD_BONUS = 10;
    private static final int POTENTIAL = 12;
    private static final int DATA_COUNT = 14;
    private static final SalinityEntity.Status[] STATUSES = SalinityEntity.Status.values();
    private final ContainerData data;
    private final ContainerLevelAccess access;
    @Nullable private final SalinityEntity dynamo;

    SalinityMenu(int id, Inventory inventory) {
        this(id, inventory, new ItemStackHandler(1), new ItemStackHandler(1), null, null, new SimpleContainerData(DATA_COUNT),
            ContainerLevelAccess.NULL);
    }

    SalinityMenu(int id, Inventory inventory, SalinityEntity dynamo) {
        this(id, inventory, dynamo.salting(), dynamo.membrane(), dynamo.upgrades(), dynamo, serverData(dynamo),
            ContainerLevelAccess.create(java.util.Objects.requireNonNull(dynamo.getLevel()), dynamo.getBlockPos()));
    }

    private SalinityMenu(int id, Inventory inventory, ItemStackHandler salts, ItemStackHandler membrane,
                         GeneratorUpgrades installed, @Nullable SalinityEntity dynamo, ContainerData data, ContainerLevelAccess access) {
        super(ModContent.BRINE_MENU.get(), id);
        this.data = data;
        this.access = access;
        this.dynamo = dynamo;
        addDataSlots(data);
        addSlot(new SlotItemHandler(salts, 0, SALT_X, INPUT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.is(SalinityBlock.SALTS); }
        });
        addSlot(new SlotItemHandler(membrane, 0, MEMBRANE_X, INPUT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.is(SalinityBlock.MEMBRANES); }
            @Override public int getMaxStackSize() { return 1; }
        });
        addInventory(inventory, installed);
    }

    int water() { return data.get(0); }
    int waterCapacity() { return SalinityEntity.CAPACITY; }
    int charge() { return data.get(1); }
    int maxCharge() { return SalinityEntity.CHARGE_PER_SALT; }
    int brine() { return data.get(2); }
    @Override int tier() { return data.get(3); }
    @Override public int maxUpgradeCards() { return data.get(CARD_LIMIT); }
    @Override int activeCards() { return data.get(CARD_SLOTS); }
    @Override public int upgradeBonusPercent() { return readInt(CARD_BONUS); }
    int production() { return readInt(4); }
    int potential() { return readInt(POTENTIAL); }
    int color() { return tier() == 0 ? SalinityTiers.BASE_COLOR : readInt(6) >>> 8; }
    SalinityEntity.Status status() { return STATUSES[(data.get(6) & 0xFF)]; }

    private int readInt(int index) {
        return (data.get(index) & 0xFFFF) | ((data.get(index + 1) & 0xFFFF) << 16);
    }

    @Override public boolean stillValid(Player player) {
        return dynamo == null || access.evaluate((level, pos) ->
            !dynamo.isRemoved() && level == player.level() && level.getBlockEntity(pos) == dynamo
                && player.canInteractWithBlock(pos, 4), false);
    }

    @Override
    protected int machineInput(ItemStack stack) {
        if (stack.is(SalinityBlock.MEMBRANES)) return MEMBRANE_SLOT;
        if (stack.is(SalinityBlock.SALTS)) return SALT_SLOT;
        return -1;
    }

    private static ContainerData serverData(SalinityEntity dynamo) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case 0 -> dynamo.water().getFluidAmount();
                    case 1 -> dynamo.charge();
                    case 2 -> dynamo.brineAmount();
                    case 3 -> dynamo.tier();
                    case 4 -> dynamo.production() & 0xFFFF;
                    case 5 -> dynamo.production() >>> 16;
                    case 6 -> ((dynamo.tint() & 0xFF) << 8) | dynamo.status().ordinal();
                    case 7 -> dynamo.tint() >>> 8;
                    case CARD_LIMIT -> SolarConfig.settings().maxUpgradeCards();
                    case CARD_SLOTS -> powerCardSlots();
                    case CARD_BONUS -> bonus() & 0xFFFF;
                    case CARD_BONUS + 1 -> bonus() >>> 16;
                    case POTENTIAL -> dynamo.capacityFe() & 0xFFFF;
                    case POTENTIAL + 1 -> dynamo.capacityFe() >>> 16;
                    default -> 0;
                };
            }

            private int bonus() {
                return dynamo.upgrades().effects(SolarConfig.settings(), dynamo.tier()).productionPercent();
            }

            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_COUNT; }
        };
    }
}
