package fr.modpack.solarchimney;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

final class GeneratorUpgrades extends ItemStackHandler {
    interface Menu {
        GeneratorUpgrades upgrades();
        int maxUpgradeCards();
        int installedCards();
        int upgradeBonusPercent();
        List<Integer> visibleUpgradeSlots();
        void positionUpgradeSlots(List<Integer> page, int left, int top);
        ItemStack getCarried();

        default int bufferedEnergy() { return 0; }
    }

    enum Support {
        ALL, PRODUCTION;

        boolean accepts(UpgradeCards.Effects effects) {
            return effects != null && (effects.productionPercent() > 0
                || this == ALL && (effects.fuelSavingPercent() > 0 || effects.storageFe() > 0));
        }
    }

    private final Support support;
    private final IntSupplier maxCards;
    private final IntSupplier openSlots;
    private final IntSupplier tier;
    private final Runnable changed;
    private SolarConfig.Settings cachedSettings;
    private int cachedTier;
    private UpgradeCards.Effects cachedEffects = UpgradeCards.Effects.NONE;

    GeneratorUpgrades(Support support, IntSupplier tier, Runnable changed) {
        this(support, () -> SolarConfig.settings().maxUpgradeCards(),
            () -> activeSlots(SolarConfig.settings(), support), tier, changed);
    }

    GeneratorUpgrades(Support support, IntSupplier maxCards, IntSupplier openSlots, IntSupplier tier, Runnable changed) {
        super(UpgradeCards.SLOT_COUNT);
        this.support = support;
        this.maxCards = maxCards;
        this.openSlots = openSlots;
        this.tier = tier;
        this.changed = changed;
    }

    static int activeSlots(SolarConfig.Settings settings, Support support) {
        int count = settings.productionCardEnabled() && settings.upgradeBonusPerCard() > 0 ? 1 : 0;
        for (var definition : settings.upgradeCards().values()) {
            if (definition.enabled() && support.accepts(definition.effects())) count++;
        }
        return Math.min(settings.maxUpgradeCards(), count);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        // Slot.safeInsert subtracts the installed count from the slot limit. A negative
        // result would grow the cursor stack when a server lowers its card cap.
        int count = total();
        int limit = maxCards.getAsInt();
        if (count > limit || !compatible(stack)) return false;
        var existing = getStackInSlot(slot);
        if (!existing.isEmpty()) return compatible(existing);
        return count < limit && visibleSlots(openSlots.getAsInt()).contains(slot);
    }

    boolean compatible(ItemStack stack) {
        return support.accepts(UpgradeCards.effects(stack, SolarConfig.settings(), tier.getAsInt()));
    }

    boolean supports(ItemStack stack) {
        return support.accepts(UpgradeCards.effects(stack, SolarConfig.settings()));
    }

    int activeCount(int slot) {
        int remaining = maxCards.getAsInt();
        for (int index = 0; index <= slot && remaining > 0; index++) {
            var stack = getStackInSlot(index);
            if (stack.isEmpty() || !compatible(stack)) continue;
            if (index == slot) return Math.min(stack.getCount(), remaining);
            remaining -= stack.getCount();
        }
        return 0;
    }

    @Override
    public int getSlotLimit(int slot) {
        return getStackInSlot(slot).getCount() + Math.max(0, maxCards.getAsInt() - total());
    }

    int total() {
        int count = 0;
        for (var stack : stacks) count += stack.getCount();
        return count;
    }

    List<Integer> visibleSlots(int active) {
        // Keep physical indices stable for open menus and saves. Occupied, compatible
        // slots take priority even when a config reload reduced the number of types.
        int empty = active;
        for (var stack : stacks) {
            if (!stack.isEmpty() && compatible(stack)) empty--;
        }
        var visible = new ArrayList<Integer>();
        for (int index = 0; index < getSlots(); index++) {
            if (!getStackInSlot(index).isEmpty()) visible.add(index);
            else if (empty > 0) {
                visible.add(index);
                empty--;
            }
        }
        return visible;
    }

    boolean moveIn(ItemStack stack, int active) {
        int oldCount = stack.getCount();
        // Fill existing stacks first, then open a slot for a new card variant.
        var visible = visibleSlots(active);
        for (boolean fillEmpty : new boolean[] {false, true}) {
            for (int slot : visible) {
                if (stack.isEmpty()) break;
                if (getStackInSlot(slot).isEmpty() != fillEmpty) continue;
                stack.setCount(insertItem(slot, stack.copy(), false).getCount());
            }
        }
        return stack.getCount() != oldCount;
    }

    UpgradeCards.Effects effects(SolarConfig.Settings settings, int tier) {
        if (cachedSettings == settings && cachedTier == tier) return cachedEffects;
        int remaining = settings.maxUpgradeCards();
        var result = UpgradeCards.Effects.NONE;
        for (int slot = 0; slot < getSlots() && remaining > 0; slot++) {
            var stack = getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            var card = UpgradeCards.effects(stack, settings, tier);
            if (card == null || !support.accepts(card)) continue;
            int count = Math.min(remaining, stack.getCount());
            result = result.add(card, count);
            remaining -= count;
        }
        cachedSettings = settings;
        cachedTier = tier;
        cachedEffects = support == Support.ALL ? result : new UpgradeCards.Effects(result.productionPercent(), 0, 0);
        return cachedEffects;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (total() > 0) tag.put("UpgradeSlot", serializeNBT(registries));
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        var savedUpgrades = tag.getCompound("UpgradeSlot").copy();
        savedUpgrades.putInt("Size", UpgradeCards.SLOT_COUNT);
        deserializeNBT(registries, savedUpgrades);
        cachedSettings = null;
    }

    void drop(Level level, BlockPos pos) {
        for (int slot = 0; slot < getSlots(); slot++) {
            var stack = extractItem(slot, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
    }

    @Override
    protected void onContentsChanged(int slot) {
        cachedSettings = null;
        changed.run();
    }
}
