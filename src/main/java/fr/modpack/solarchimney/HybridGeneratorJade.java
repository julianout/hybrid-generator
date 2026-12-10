package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class HybridGeneratorJade implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(Production.INSTANCE, Block.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Production.INSTANCE, Block.class);
    }

    private enum Production implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final ResourceLocation ID = SolarChimney.id("production");
        private static final String DATA = "solar_chimney:turbine";
        private static final String HYDRO_DATA = "solar_chimney:hydro";
        private static final String BRINE_DATA = "solar_chimney:brine";
        private static final String HEAT_DATA = "solar_chimney:heat";
        private static final String BASIN_DATA = "solar_chimney:basin";

        @Override
        public ResourceLocation getUid() {
            return ID;
        }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            var state = accessor.getBlockState();
            if (state.getBlock() instanceof HydroPartBlock || state.is(ModContent.HYDRO_TURBINE.get()) || state.is(ModContent.HYDRO_INTAKE.get())
                || state.is(ModContent.BRINE_DYNAMO.get())
                || state.is(ModContent.HEAT_RECOVERY.get()) || state.is(ModContent.TURBINE.get()) || state.is(ModContent.EVAPORATION_BASIN.get())
                || state.is(ModContent.SERVICE_HATCH.get()) || state.is(ModContent.GANTRY.get())
                || state.is(ConcentratorAssembly.CASINGS) || state.is(SolarStructure.SHAFTS)
                || state.is(SolarStructure.COLLECTORS) || state.is(MirrorField.HELIOSTATS) || state.is(MirrorField.RECEIVERS)) {
                return true;
            }
            // Datapacks can use any block tag for an additional chimney tier.
            var level = accessor.getLevel();
            var pos = accessor.getPosition();
            if (level.hasChunkAt(pos)) {
                for (var entry : level.getChunkAt(pos).getBlockEntities().entrySet()) {
                    var origin = entry.getKey();
                    int height = pos.getY() - origin.getY();
                    if (entry.getValue() instanceof TurbineEntity && origin.getX() == pos.getX() && origin.getZ() == pos.getZ()
                        && height > 0 && height <= SolarConfig.settings().maxHeight()) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getLevel() instanceof ServerLevel level) {
                var block = accessor.getBlockState().getBlock();
                if (block instanceof EvaporationBasinBlock) {
                    if (accessor.getBlockEntity() instanceof EvaporationBasinEntity basin) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Water", basin.tank().getFluidAmount());
                        snapshot.putInt("Progress", 100 * basin.progress() / EvaporationBasinEntity.PER_CRYSTAL);
                        snapshot.putInt("Crystals", basin.output().getStackInSlot(0).getCount());
                        snapshot.putString("Status", basin.state().name().toLowerCase(Locale.ROOT));
                        data.put(BASIN_DATA, snapshot);
                    }
                    return;
                }
                if (block instanceof HeatRecoveryBlock) {
                    if (accessor.getBlockEntity() instanceof HeatRecoveryEntity recovery) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Production", recovery.production());
                        snapshot.putInt("Potential", recovery.potential());
                        snapshot.putInt("Tier", recovery.tier());
                        snapshot.putInt("Color", recovery.color());
                        snapshot.putString("Status", recovery.status().name().toLowerCase(Locale.ROOT));
                        data.put(HEAT_DATA, snapshot);
                    }
                    return;
                }
                if (block instanceof SalinityBlock) {
                    if (accessor.getBlockEntity() instanceof SalinityEntity dynamo) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Production", dynamo.production());
                        snapshot.putInt("Potential", dynamo.capacityFe());
                        snapshot.putInt("Tier", dynamo.tier());
                        snapshot.putInt("Color", dynamo.tint());
                        snapshot.putString("Status", dynamo.status().name().toLowerCase(Locale.ROOT));
                        data.put(BRINE_DATA, snapshot);
                    }
                    return;
                }
                if (block instanceof HydroTurbineBlock || block instanceof HydroPartBlock || block instanceof HydroIntakeBlock) {
                    var turbine = accessor.getBlockEntity() instanceof HydroTurbineEntity own ? own
                        : HydroStructure.controllerFor(level, accessor.getPosition());
                    if (turbine != null) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Production", turbine.production());
                        snapshot.putInt("Potential", turbine.power());
                        snapshot.putInt("Tier", turbine.tier());
                        snapshot.putInt("Color", turbine.color());
                        snapshot.putString("Flow", turbine.flow().name().toLowerCase(Locale.ROOT));
                        data.put(HYDRO_DATA, snapshot);
                    }
                    return;
                }
                var turbine = TurbineAccess.find(level, accessor.getPosition(), accessor.getBlockState());
                if (turbine != null) {
                    var status = turbine.getStatus();
                    var upgrades = turbine.upgradeEffects();
                    var snapshot = new CompoundTag();
                    snapshot.putInt("Production", status.deliveredFePerTick());
                    snapshot.putInt("Potential", status.potentialFePerTick());
                    snapshot.putInt("Tier", status.tier().number());
                    snapshot.putInt("TierColor", status.tier().color());
                    snapshot.putInt("Missing", status.assembly().missing());
                    boolean throttled = status.potentialFePerTick() > 0
                        && turbine.cooling().productionPercent(SolarConfig.settings().cooling()) < 100;
                    snapshot.putString("Status", throttled ? "heat_throttled" : status.reason().name().toLowerCase(Locale.ROOT));
                    snapshot.putInt("UpgradePower", upgrades.productionPercent());
                    snapshot.putInt("UpgradeFuel", upgrades.fuelSavingPercent());
                    snapshot.putInt("UpgradeStorage", upgrades.storageFe());
                    snapshot.putInt("Buffer", turbine.bufferedEnergy());
                    data.put(DATA, snapshot);
                }
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var data = accessor.getServerData();
            var locale = Locale.forLanguageTag(net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-'));
            var numbers = NumberFormat.getIntegerInstance(locale);
            if (data.contains(BASIN_DATA, Tag.TAG_COMPOUND)) {
                var basin = data.getCompound(BASIN_DATA);
                var key = "message.solar_chimney.basin.";
                tooltip.add(Component.translatable(key + basin.getString("Status")));
                tooltip.add(Component.translatable(key + "amounts", basin.getInt("Water"), basin.getInt("Progress")));
                if (basin.getInt("Crystals") > 0) tooltip.add(Component.translatable(key + "crystals", basin.getInt("Crystals")));
                return;
            }
            boolean heatMachine = data.contains(HEAT_DATA, Tag.TAG_COMPOUND);
            if (heatMachine || data.contains(BRINE_DATA, Tag.TAG_COMPOUND)) {
                var machine = data.getCompound(heatMachine ? HEAT_DATA : BRINE_DATA);
                var state = Component.translatable("screen.solar_chimney." + (heatMachine ? "heat." : "brine.") + machine.getString("Status"));
                if (machine.getInt("Tier") > 0) {
                    var tier = Component.literal("T" + machine.getInt("Tier")).withColor(machine.getInt("Color"));
                    tooltip.add(Component.translatable("tooltip.solar_chimney.jade_state", tier, state));
                } else {
                    tooltip.add(state);
                }
                appendPower(tooltip, machine, numbers);
                return;
            }
            if (data.contains(HYDRO_DATA, Tag.TAG_COMPOUND)) {
                var hydro = data.getCompound(HYDRO_DATA);
                if (hydro.getInt("Tier") > 0) {
                    var tier = Component.literal("T" + hydro.getInt("Tier")).withColor(hydro.getInt("Color"));
                    tooltip.add(Component.translatable("tooltip.solar_chimney.jade_state", tier,
                        Component.translatable("screen.solar_chimney.hydro." + hydro.getString("Flow"))));
                }
                appendPower(tooltip, hydro, numbers);
                return;
            }
            if (!data.contains(DATA, Tag.TAG_COMPOUND)) return;
            var snapshot = data.getCompound(DATA);
            var tier = Component.literal("T" + snapshot.getInt("Tier")).withColor(snapshot.getInt("TierColor"));
            var status = Component.translatable("status.solar_chimney." + snapshot.getString("Status"), snapshot.getInt("Missing"));
            tooltip.add(Component.translatable("tooltip.solar_chimney.jade_state", tier, status));
            appendPower(tooltip, snapshot, numbers);
            if (snapshot.getInt("UpgradePower") > 0) {
                tooltip.add(Component.translatable("screen.solar_chimney.upgrade_power", numbers.format(snapshot.getInt("UpgradePower"))));
            }
            if (snapshot.getInt("UpgradeFuel") > 0) {
                tooltip.add(Component.translatable("screen.solar_chimney.upgrade_fuel", snapshot.getInt("UpgradeFuel")));
            }
            int stored = snapshot.getInt("Buffer");
            int capacity = Math.max(stored, snapshot.getInt("UpgradeStorage"));
            if (capacity > 0) {
                tooltip.add(Component.translatable("screen.solar_chimney.upgrade_storage", numbers.format(stored), numbers.format(capacity)));
            }
        }

        private static void appendPower(ITooltip tooltip, CompoundTag snapshot, NumberFormat numbers) {
            int production = snapshot.getInt("Production");
            int potential = snapshot.getInt("Potential");
            tooltip.add(Component.translatable("tooltip.solar_chimney.jade_production", numbers.format(production)));
            if (potential > production) {
                tooltip.add(Component.translatable("screen.solar_chimney.max_production", numbers.format(potential)));
            }
        }
    }
}
