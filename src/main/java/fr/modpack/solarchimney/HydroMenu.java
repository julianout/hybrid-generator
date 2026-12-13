package fr.modpack.solarchimney;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class HydroMenu extends GeneratorMenu {
    static final int ASSEMBLE = 0;
    static final int MAX_MATERIALS = 3;
    private static final int TIER = 0;
    private static final int FLOW = 1;
    private static final int POWER = 2;
    private static final int COLOR = 4;
    private static final int TARGET = 6;
    private static final int ASSEMBLY = 7;
    private static final int MATERIALS = 8;
    private static final int CARD_LIMIT = MATERIALS + MAX_MATERIALS * 4;
    private static final int CARD_SLOTS = CARD_LIMIT + 1;
    private static final int CARD_BONUS = CARD_SLOTS + 1;
    private static final int DELIVERED = CARD_BONUS + 2;
    private static final int WATER = DELIVERED + 2;
    private static final int FLUID = WATER + 2;
    private static final int WATER_RATE = FLUID + 2;
    private final SimpleContainerData data = new SimpleContainerData(WATER_RATE + 1);
    @Nullable private final HydroTurbineEntity turbine;
    @Nullable private final BlockPos accessed;
    private final Player player;
    private long checkedAt = Long.MIN_VALUE;

    HydroMenu(int id, Inventory inventory) { this(id, inventory, null, null); }

    HydroMenu(int id, Inventory inventory, @Nullable HydroTurbineEntity turbine, @Nullable BlockPos accessed) {
        super(ModContent.HYDRO_MENU.get(), id);
        this.turbine = turbine;
        this.accessed = accessed;
        this.player = inventory.player;
        addDataSlots(data);
        addInventory(inventory, turbine == null ? null : turbine.upgrades());
        refresh();
    }

    @Override int tier() { return data.get(TIER); }
    @Override public int maxUpgradeCards() { return data.get(CARD_LIMIT); }
    @Override int activeCards() { return data.get(CARD_SLOTS); }
    @Override public int upgradeBonusPercent() { return readInt(CARD_BONUS); }
    int target() { return data.get(TARGET); }
    int power() { return readInt(POWER); }
    int production() { return readInt(DELIVERED); }
    int color() { return readInt(COLOR); }
    int waterAmount() { return readInt(WATER); }
    Component fluidName() {
        var fluid = BuiltInRegistries.FLUID.byId(readInt(FLUID));
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) {
            var accepted = BuiltInRegistries.FLUID.getTag(HydroIntakeEntity.FLUIDS);
            if (accepted.isPresent() && accepted.get().size() == 1) {
                return new net.neoforged.neoforge.fluids.FluidStack(accepted.get().get(0).value(), 1).getHoverName();
            }
            return Component.translatable("screen.solar_chimney.hydro.fluid");
        }
        return new net.neoforged.neoforge.fluids.FluidStack(fluid, 1).getHoverName();
    }
    int waterRate() { return data.get(WATER_RATE); }
    HydroStructure.Flow flow() { return HydroStructure.Flow.values()[data.get(FLOW)]; }
    HydroStructure.Assembly assembly() { return HydroStructure.Assembly.values()[data.get(ASSEMBLY)]; }

    ItemStack material(int index) {
        int offset = MATERIALS + index * 4;
        int amount = data.get(offset + 2);
        return amount == 0 ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.byId(readInt(offset)), amount);
    }

    int missing(int index) { return data.get(MATERIALS + index * 4 + 3); }

    @Override
    public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    private void refresh() {
        if (turbine == null || !(turbine.getLevel() instanceof ServerLevel level)) return;
        data.set(TIER, turbine.tier());
        data.set(FLOW, turbine.flow().ordinal());
        data.set(CARD_LIMIT, SolarConfig.settings().maxUpgradeCards());
        data.set(CARD_SLOTS, powerCardSlots());
        writeInt(CARD_BONUS, turbine.upgrades().effects(SolarConfig.settings(), turbine.tier()).productionPercent());
        writeInt(POWER, turbine.power());
        writeInt(DELIVERED, turbine.production());
        writeInt(COLOR, turbine.color());
        writeInt(WATER, turbine.waterAmount());
        writeInt(FLUID, BuiltInRegistries.FLUID.getId(turbine.fluid()));
        data.set(WATER_RATE, turbine.waterRate());
        long now = level.getGameTime();
        if (checkedAt != Long.MIN_VALUE && now >= checkedAt && now - checkedAt < 5) return;
        checkedAt = now;
        int target = turbine.tier() + 1;
        data.set(TARGET, target);
        var report = HydroStructure.assembly(level, turbine.getBlockPos(), turbine.facing(), HydroStructure.tiers(level), target);
        data.set(ASSEMBLY, report.state().ordinal());
        int index = 0;
        for (var entry : report.needed().entrySet()) {
            if (index >= MAX_MATERIALS) break;
            int offset = MATERIALS + index++ * 4;
            writeInt(offset, BuiltInRegistries.ITEM.getId(entry.getKey()));
            data.set(offset + 2, entry.getValue());
            data.set(offset + 3, player.getAbilities().instabuild ? 0
                : Math.max(0, entry.getValue() - HydroStructure.count(player, entry.getKey())));
        }
        while (index < MAX_MATERIALS) {
            int offset = MATERIALS + index++ * 4;
            writeInt(offset, 0);
            data.set(offset + 2, 0);
            data.set(offset + 3, 0);
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (action != ASSEMBLE || turbine == null || !(player instanceof ServerPlayer serverPlayer)
            || !(turbine.getLevel() instanceof ServerLevel level) || !stillValid(player)) return false;
        var report = HydroStructure.assembly(level, turbine.getBlockPos(), turbine.facing(), HydroStructure.tiers(level), turbine.tier() + 1);
        if (HydroStructure.assemble(level, serverPlayer, report)) turbine.invalidateStructure();
        else player.displayClientMessage(Component.translatable("screen.solar_chimney.hydro.assembly_failed"), true);
        checkedAt = Long.MIN_VALUE;
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (turbine == null) return true;
        var pos = Objects.requireNonNull(accessed);
        var level = player.level();
        return !turbine.isRemoved() && turbine.getLevel() == level && player.canInteractWithBlock(pos, 4)
            && (pos.equals(turbine.getBlockPos()) || turbine.usesPart(pos));
    }

    private int readInt(int index) { return data.get(index) & 0xFFFF | (data.get(index + 1) & 0xFFFF) << 16; }
    private void writeInt(int index, int value) {
        data.set(index, value & 0xFFFF);
        data.set(index + 1, value >>> 16);
    }
}
