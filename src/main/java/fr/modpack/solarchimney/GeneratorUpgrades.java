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
            return this == ALL || effects.productionPercent() > 0;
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
        int count = settings.productionCardEnabled()
            && (support == Support.ALL || settings.upgradeBonusPerCard() > 0) ? 1 : 0;
        for (var definition : settings.upgradeCards().values()) {
            if (definition.enabled() && support.accepts(definition.effects())) count++;
        }
        return Math.min(settings.maxUpgradeCards(), count);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot >= openSlots.getAsInt() || getSlotLimit(slot) == 0) return false;
        var effects = UpgradeCards.effects(stack, SolarConfig.settings(), tier.getAsInt());
        return effects != null && support.accepts(effects);
    }

    @Override
    public int getSlotLimit(int slot) {
        return Math.max(0, maxCards.getAsInt() - total() + getStackInSlot(slot).getCount());
    }

    int total() {
        int count = 0;
        for (var stack : stacks) count += stack.getCount();
        return count;
    }

    List<Integer> visibleSlots(int active) {
        var visible = new ArrayList<Integer>();
        for (int index = 0; index < getSlots(); index++) {
            if (index < active || !getStackInSlot(index).isEmpty()) visible.add(index);
        }
        return visible;
    }

    boolean moveIn(ItemStack stack, int active) {
        int oldCount = stack.getCount();
        // Fill existing stacks first, then open a slot for a new card variant.
        for (boolean fillEmpty : new boolean[] {false, true}) {
            for (int slot = 0; slot < active && !stack.isEmpty(); slot++) {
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
