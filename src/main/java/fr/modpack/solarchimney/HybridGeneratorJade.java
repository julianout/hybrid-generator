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
import snownee.jade.api.JadeIds;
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
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if (!(accessor instanceof BlockAccessor block) || accessor.showDetails()) return;
            // Keep storage details on demand. Never change a neighbouring cable or an
            // unrelated block which a datapack also happens to use in a structure.
            if (!block.getBlock().builtInRegistryHolder().key().location().getNamespace().equals(SolarChimney.ID)) return;
            var tooltip = box.getTooltip();
            tooltip.remove(JadeIds.UNIVERSAL_ENERGY_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_ITEM_STORAGE);
        });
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
            return GuideSync.isClientShaft(state) || GuideSync.isClientRunner(state);
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getLevel() instanceof ServerLevel level) {
                var block = accessor.getBlockState().getBlock();
                if (block instanceof EvaporationBasinBlock) {
                    if (accessor.getBlockEntity() instanceof EvaporationBasinEntity basin) {
                        var snapshot = new CompoundTag();
                        snapshot.putString("Status", basin.state().name().toLowerCase(Locale.ROOT));
                        data.put(BASIN_DATA, snapshot);
                    }
                    return;
                }
                if (block instanceof HeatRecoveryBlock) {
                    if (accessor.getBlockEntity() instanceof HeatRecoveryEntity recovery) {
                        var snapshot = new CompoundTag();
                        var reading = recovery.reading();
                        snapshot.putInt("Production", reading.production());
                        snapshot.putInt("Tier", recovery.tier());
                        snapshot.putInt("Color", recovery.color());
                        snapshot.putString("Status", reading.state().name().toLowerCase(Locale.ROOT));
                        data.put(HEAT_DATA, snapshot);
                    }
                    return;
                }
                if (block instanceof SalinityBlock) {
                    if (accessor.getBlockEntity() instanceof SalinityEntity dynamo) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Production", dynamo.production());
                        snapshot.putInt("Tier", dynamo.tier());
                        snapshot.putInt("Color", dynamo.tint());
                        snapshot.putString("Status", dynamo.status().name().toLowerCase(Locale.ROOT));
                        data.put(BRINE_DATA, snapshot);
                    }
                    return;
                }
                boolean hydroBlock = block instanceof HydroTurbineBlock || block instanceof HydroPartBlock || block instanceof HydroIntakeBlock;
                if (hydroBlock || HydroStructure.tiers(level).stages().stream().anyMatch(stage -> stage.runner() == block)) {
                    var turbine = accessor.getBlockEntity() instanceof HydroTurbineEntity own ? own
                        : HydroStructure.controllerFor(level, accessor.getPosition());
                    if (turbine != null) {
                        var snapshot = new CompoundTag();
                        snapshot.putInt("Production", turbine.production());
                        snapshot.putInt("Tier", turbine.tier());
                        snapshot.putInt("Color", turbine.color());
                        snapshot.putString("Flow", turbine.flow().name().toLowerCase(Locale.ROOT));
                        data.put(HYDRO_DATA, snapshot);
                        return;
                    }
                    if (hydroBlock) return;
                }
                var turbine = TurbineAccess.find(level, accessor.getPosition(), accessor.getBlockState());
                if (turbine != null) {
                    var status = turbine.getStatus();
                    var snapshot = new CompoundTag();
                    snapshot.putInt("Production", turbine.generatedFePerTick());
                    snapshot.putInt("Tier", status.tier().number());
                    snapshot.putInt("TierColor", status.tier().color());
                    snapshot.putInt("Missing", status.assembly().missing());
                    boolean throttled = status.potentialFePerTick() > 0
                        && turbine.cooling().productionPercent(SolarConfig.settings().cooling()) < 100;
                    snapshot.putString("Status", throttled ? "heat_throttled" : status.reason().name().toLowerCase(Locale.ROOT));
                    data.put(DATA, snapshot);
                }
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var data = accessor.getServerData();
            if (data.contains(BASIN_DATA, Tag.TAG_COMPOUND)) {
                tooltip.add(Component.translatable("message.solar_chimney.basin." + data.getCompound(BASIN_DATA).getString("Status")));
                return;
            }
            if (data.contains(HEAT_DATA, Tag.TAG_COMPOUND)) {
                addReading(tooltip, data.getCompound(HEAT_DATA), "screen.solar_chimney.heat.", "Status", "Color");
            } else if (data.contains(HYDRO_DATA, Tag.TAG_COMPOUND)) {
                addReading(tooltip, data.getCompound(HYDRO_DATA), "screen.solar_chimney.hydro.", "Flow", "Color");
            } else if (data.contains(BRINE_DATA, Tag.TAG_COMPOUND)) {
                addReading(tooltip, data.getCompound(BRINE_DATA), "screen.solar_chimney.brine.", "Status", "Color");
            } else if (data.contains(DATA, Tag.TAG_COMPOUND)) {
                addReading(tooltip, data.getCompound(DATA), "status.solar_chimney.", "Status", "TierColor");
            }
        }

        private static void addReading(ITooltip tooltip, CompoundTag snapshot, String prefix, String stateKey, String colorKey) {
            var state = snapshot.getString(stateKey);
            int production = snapshot.getInt("Production");
            Component reading;
            if (production > 0) {
                var language = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
                var numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(language.replace('_', '-')));
                var power = Component.translatable("tooltip.solar_chimney.jade_production", numbers.format(production));
                reading = state.equals("heat_throttled")
                    ? Component.translatable("tooltip.solar_chimney.jade_hot", power) : power;
            } else {
                reading = switch (state) {
                    case "running", "generating", "fuel_generating", "heat_throttled" ->
                        Component.translatable("screen.solar_chimney.no_energy_demand");
                    default -> Component.translatable(prefix + state, snapshot.getInt("Missing"));
                };
            }
            int tier = snapshot.getInt("Tier");
            tooltip.add(tier > 0 ? Component.translatable("tooltip.solar_chimney.jade_state",
                Component.literal("T" + tier).withColor(snapshot.getInt(colorKey)), reading) : reading);
        }
    }
}
