package fr.modpack.solarchimney;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class ModContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SolarChimney.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SolarChimney.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SolarChimney.ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, SolarChimney.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SolarChimney.ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES =
        DeferredRegister.create(Registries.RECIPE_SERIALIZER, SolarChimney.ID);
    private static final DeferredRegister<FluidType> FLUID_TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, SolarChimney.ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, SolarChimney.ID);

    static final DeferredBlock<TurbineBlock> TURBINE = BLOCKS.register("turbine",
        () -> new TurbineBlock(BlockBehaviour.Properties.of().strength(3.5F, 6.0F).sound(SoundType.METAL)
            .noOcclusion().pushReaction(PushReaction.BLOCK).requiresCorrectToolForDrops()
            .lightLevel(state -> state.getValue(TurbineBlock.ACTIVE) ? 5 : 0)));
    static final DeferredBlock<Block> SHAFT = registerShaft("shaft");
    static final DeferredBlock<Block> SHAFT_T2 = registerShaft("shaft_t2");
    static final DeferredBlock<Block> SHAFT_T3 = registerShaft("shaft_t3");
    static final DeferredBlock<Block> SHAFT_T4 = registerShaft("shaft_t4");
    static final DeferredBlock<CollectorBlock> COLLECTOR = BLOCKS.register("collector",
        () -> new CollectorBlock(BlockBehaviour.Properties.of().strength(0.7F, 2.0F).sound(SoundType.GLASS)
            .noOcclusion().isViewBlocking((state, level, pos) -> false)));
    static final DeferredBlock<Block> RECEIVER = BLOCKS.register("receiver",
        () -> new Block(BlockBehaviour.Properties.of().strength(3F, 5F).sound(SoundType.METAL)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<HeliostatBlock> HELIOSTAT = BLOCKS.register("heliostat",
        () -> new HeliostatBlock(BlockBehaviour.Properties.of().strength(1.3F, 3F).sound(SoundType.METAL)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<GantryBlock> GANTRY = BLOCKS.register("gantry",
        () -> new GantryBlock(BlockBehaviour.Properties.of().strength(2F, 4F).sound(SoundType.METAL)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<ConcentratorCasingBlock> CONCENTRATOR_CASING = BLOCKS.register("concentrator_casing",
        () -> new ConcentratorCasingBlock(BlockBehaviour.Properties.of().strength(3F, 6F).sound(SoundType.METAL)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<ServiceHatchBlock> SERVICE_HATCH = BLOCKS.register("service_hatch",
        () -> new ServiceHatchBlock(BlockBehaviour.Properties.of().strength(3F, 6F).sound(SoundType.METAL)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<HydroTurbineBlock> HYDRO_TURBINE = BLOCKS.register("hydro_turbine",
        () -> new HydroTurbineBlock(hydroMetal().lightLevel(state -> state.getValue(TurbineBlock.ACTIVE) ? 5 : 0)));
    static final DeferredBlock<Block> HYDRO_CASING = BLOCKS.register("hydro_casing", () -> new HydroPartBlock(hydroMetal()));
    static final DeferredBlock<HydroIntakeBlock> HYDRO_INTAKE = BLOCKS.register("hydro_intake", () -> new HydroIntakeBlock(hydroMetal()));
    static final DeferredBlock<Block> HYDRO_WINDOW = BLOCKS.register("hydro_window", () -> new HydroPartBlock(
        BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).pushReaction(PushReaction.BLOCK)));
    static final DeferredBlock<Block> HYDRO_RUNNER_T1 = registerHydroRunner("hydro_runner_t1");
    static final DeferredBlock<Block> HYDRO_RUNNER_T2 = registerHydroRunner("hydro_runner_t2");
    static final DeferredBlock<Block> HYDRO_RUNNER_T3 = registerHydroRunner("hydro_runner_t3");
    static final DeferredBlock<SalinityBlock> BRINE_DYNAMO = BLOCKS.register("brine_dynamo",
        () -> new SalinityBlock(hydroMetal().noOcclusion().lightLevel(state -> state.getValue(TurbineBlock.ACTIVE) ? 5 : 0)));
    static final DeferredBlock<HeatRecoveryBlock> HEAT_RECOVERY = BLOCKS.register("heat_recovery",
        () -> new HeatRecoveryBlock(hydroMetal().noOcclusion().lightLevel(state -> state.getValue(TurbineBlock.ACTIVE) ? 3 : 0)));
    static final DeferredBlock<EvaporationBasinBlock> EVAPORATION_BASIN = BLOCKS.register("evaporation_basin",
        () -> new EvaporationBasinBlock(hydroMetal().noOcclusion()));

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineEntity>> TURBINE_ENTITY =
        ENTITIES.register("turbine", () -> BlockEntityType.Builder.of(TurbineEntity::new, TURBINE.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<TurbineMenu>> TURBINE_MENU = MENUS.register("turbine",
        () -> new MenuType<>(TurbineMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HydroTurbineEntity>> HYDRO_ENTITY = ENTITIES.register("hydro_turbine",
        () -> BlockEntityType.Builder.of(HydroTurbineEntity::new, HYDRO_TURBINE.get()).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HydroIntakeEntity>> HYDRO_INTAKE_ENTITY = ENTITIES.register("hydro_intake",
        () -> BlockEntityType.Builder.of(HydroIntakeEntity::new, HYDRO_INTAKE.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<HydroMenu>> HYDRO_MENU = MENUS.register("hydro_turbine",
        () -> new MenuType<>(HydroMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SalinityEntity>> BRINE_ENTITY = ENTITIES.register("brine_dynamo",
        () -> BlockEntityType.Builder.of(SalinityEntity::new, BRINE_DYNAMO.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<SalinityMenu>> BRINE_MENU = MENUS.register("brine_dynamo",
        () -> new MenuType<>(SalinityMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatRecoveryEntity>> HEAT_ENTITY = ENTITIES.register("heat_recovery",
        () -> BlockEntityType.Builder.of(HeatRecoveryEntity::new, HEAT_RECOVERY.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<HeatRecoveryMenu>> HEAT_MENU = MENUS.register("heat_recovery",
        () -> new MenuType<>(HeatRecoveryMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EvaporationBasinEntity>> EVAPORATION_ENTITY =
        ENTITIES.register("evaporation_basin", () -> BlockEntityType.Builder.of(EvaporationBasinEntity::new, EVAPORATION_BASIN.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<EvaporationBasinMenu>> EVAPORATION_MENU = MENUS.register("evaporation_basin",
        () -> new MenuType<>(EvaporationBasinMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<Item, Item> BRINE_SALT = ITEMS.register("brine_salt", () -> new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> BRINE_MEMBRANE_T2 = ITEMS.register("brine_membrane_t2",
        () -> new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> BRINE_MEMBRANE_T3 = ITEMS.register("brine_membrane_t3",
        () -> new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> COAL_BRIQUETTE = registerFuel("coal_briquette");
    static final DeferredHolder<Item, Item> METALLURGICAL_COKE = registerFuel("metallurgical_coke");
    static final DeferredHolder<Item, Item> DENSE_CARBON = registerFuel("dense_carbon");
    static final DeferredHolder<Item, Item> UPGRADE_CARD =
        ITEMS.register("upgrade_card", () -> new UpgradeCards.CardItem(new Item.Properties()));
    static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<UpgradeCardRecipe>> UPGRADE_CARD_RECIPE =
        RECIPES.register("upgrade_card_variant", () -> new SimpleCraftingRecipeSerializer<>(UpgradeCardRecipe::new));
    static final DeferredHolder<FluidType, FluidType> COOLANT_TYPE = FLUID_TYPES.register("coolant",
        () -> new FluidType(FluidType.Properties.create().descriptionId("fluid.solar_chimney.coolant")
            .canConvertToSource(false).density(1150).viscosity(1400)));
    static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COOLANT =
        FLUIDS.register("coolant", () -> new BaseFlowingFluid.Source(coolantProperties()));
    private static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_COOLANT =
        FLUIDS.register("flowing_coolant", () -> new BaseFlowingFluid.Flowing(coolantProperties()));
    private static final DeferredBlock<LiquidBlock> COOLANT_BLOCK = BLOCKS.register("coolant",
        () -> new LiquidBlock(COOLANT.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
    static final DeferredHolder<Item, BucketItem> COOLANT_BUCKET = ITEMS.register("coolant_bucket",
        () -> new BucketItem(COOLANT.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    static final DeferredHolder<FluidType, FluidType> BRINE_TYPE = FLUID_TYPES.register("brine",
        () -> new FluidType(FluidType.Properties.create().descriptionId("fluid.solar_chimney.brine")
            .canConvertToSource(false).density(1070).viscosity(1130)));
    static final DeferredHolder<Fluid, BaseFlowingFluid.Source> BRINE =
        FLUIDS.register("brine", () -> new BaseFlowingFluid.Source(brineProperties()));
    private static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_BRINE =
        FLUIDS.register("flowing_brine", () -> new BaseFlowingFluid.Flowing(brineProperties()));
    private static final DeferredBlock<LiquidBlock> BRINE_BLOCK = BLOCKS.register("brine",
        () -> new LiquidBlock(BRINE.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
    static final DeferredHolder<Item, BucketItem> BRINE_BUCKET = ITEMS.register("brine_bucket",
        () -> new BucketItem(BRINE.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

    static {
        var parts = List.of(TURBINE, RECEIVER, CONCENTRATOR_CASING, SERVICE_HATCH, HELIOSTAT, GANTRY,
            SHAFT_T2, SHAFT_T3, SHAFT_T4, SHAFT, COLLECTOR, HYDRO_TURBINE, HYDRO_CASING, HYDRO_WINDOW, HYDRO_INTAKE,
            HYDRO_RUNNER_T1, HYDRO_RUNNER_T2, HYDRO_RUNNER_T3, BRINE_DYNAMO, HEAT_RECOVERY, EVAPORATION_BASIN);
        for (var block : parts) {
            String id = block.getId().getPath();
            ITEMS.register(id, () -> new PartItem(block.get(), id));
        }
        TABS.register("parts", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.solar_chimney"))
            .icon(() -> new ItemStack(TURBINE.get()))
            .displayItems((parameters, output) -> {
                parts.stream().filter(block -> block != BRINE_DYNAMO && block != EVAPORATION_BASIN)
                    .forEach(block -> output.accept(block.get()));
                List.of(COAL_BRIQUETTE, METALLURGICAL_COKE, DENSE_CARBON).forEach(item -> output.accept(item.get()));
                output.accept(UPGRADE_CARD.get());
                output.accept(COOLANT_BUCKET.get());
                output.accept(BRINE_BUCKET.get());
                SolarConfig.settings().upgradeCards().values().stream().filter(UpgradeCards.Definition::enabled)
                    .forEach(card -> output.accept(card.createStack()));
            })
            .build());
    }

    private ModContent() {}

    private static BaseFlowingFluid.Properties coolantProperties() {
        return new BaseFlowingFluid.Properties(COOLANT_TYPE, COOLANT, FLOWING_COOLANT)
            .block(COOLANT_BLOCK).bucket(COOLANT_BUCKET);
    }

    private static BaseFlowingFluid.Properties brineProperties() {
        return new BaseFlowingFluid.Properties(BRINE_TYPE, BRINE, FLOWING_BRINE)
            .block(BRINE_BLOCK).bucket(BRINE_BUCKET);
    }

    private static DeferredBlock<Block> registerShaft(String name) {
        return BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of()
            .strength(2.4F, 4.0F).sound(SoundType.COPPER).noOcclusion().requiresCorrectToolForDrops()));
    }

    private static DeferredBlock<Block> registerHydroRunner(String name) {
        return BLOCKS.register(name, () -> new HydroPartBlock(hydroMetal()));
    }

    private static BlockBehaviour.Properties hydroMetal() {
        return BlockBehaviour.Properties.of().strength(3F, 6F).sound(SoundType.METAL)
            .pushReaction(PushReaction.BLOCK).requiresCorrectToolForDrops();
    }

    private static DeferredHolder<Item, Item> registerFuel(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.fuel").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        });
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        RECIPES.register(bus);
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        bus.addListener(ModContent::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BRINE_ENTITY.get(),
            (dynamo, side) -> side == null || side == dynamo.outputFace() ? dynamo.output() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, BRINE_ENTITY.get(),
            (dynamo, side) -> side == dynamo.outputFace() ? null : side == dynamo.brineFace() ? dynamo.brine() : dynamo.water());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BRINE_ENTITY.get(),
            (dynamo, side) -> side != dynamo.outputFace() ? dynamo.saltInlet() : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HEAT_ENTITY.get(),
            (recovery, side) -> side == null || side == recovery.outputFace() ? recovery.output() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HEAT_ENTITY.get(),
            (recovery, side) -> side == null || side == recovery.outputFace().getClockWise()
                || side == recovery.outputFace().getCounterClockWise() ? recovery.coolant() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, EVAPORATION_ENTITY.get(),
            (basin, side) -> side == Direction.DOWN ? null : basin.inlet());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, EVAPORATION_ENTITY.get(),
            (basin, side) -> side == Direction.UP ? null : basin.outlet());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HYDRO_ENTITY.get(),
            (turbine, side) -> side == null || side == turbine.outputFace() ? turbine.energy() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HYDRO_INTAKE_ENTITY.get(),
            (intake, side) -> side == Direction.DOWN ? null : intake.inlet());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TURBINE_ENTITY.get(),
            (turbine, side) -> side == null || side == turbine.getBlockState().getValue(TurbineBlock.FACING)
                ? turbine.getEnergyOutput() : null);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TURBINE_ENTITY.get(), TurbineEntity::fuelPort);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TURBINE_ENTITY.get(), (turbine, side) -> turbine.cooling().tank());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, entity, side) -> {
            var turbine = ServiceHatchBlock.turbineAt(level, pos, state, side);
            return turbine == null ? null : turbine.getEnergyOutput();
        }, SERVICE_HATCH.get());
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) -> {
            if (side != null && side != Direction.UP && side != Direction.DOWN && side != state.getValue(TurbineBlock.FACING)) return null;
            var turbine = ServiceHatchBlock.turbineAt(level, pos, state, null);
            return turbine == null ? null : turbine.fuelPort(side);
        }, SERVICE_HATCH.get());
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) -> {
            // The outward faces of the two base grilles leave all four lenses unobstructed.
            for (var outward : Direction.Plane.HORIZONTAL) {
                if (side != null && side != outward) continue;
                var center = pos.relative(outward.getOpposite());
                if (level.hasChunkAt(center) && level.getBlockState(center).is(TURBINE.get())
                    && level.getBlockEntity(center) instanceof TurbineEntity turbine
                    && turbine.getBlockState().getValue(TurbineBlock.FACING).getAxis() != outward.getAxis()) {
                    return turbine.fuelPort(outward);
                }
            }
            // Keep the original fitting above the hatch for existing installations.
            var hatchPos = pos.below();
            var hatch = level.getBlockState(hatchPos);
            if (!hatch.is(SERVICE_HATCH.get())) return null;
            if (side != null && side != Direction.UP && side != hatch.getValue(TurbineBlock.FACING)) return null;
            var turbine = ServiceHatchBlock.turbineAt(level, hatchPos, hatch, null);
            return turbine == null ? null : turbine.fuelPort(Direction.UP);
        }, CONCENTRATOR_CASING.get());
        event.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, entity, side) -> {
            if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
                return null;
            }
            var turbine = TurbineAccess.coolingInlet(serverLevel, pos, state);
            return turbine == null ? null : turbine.cooling().tank();
        }, SERVICE_HATCH.get(), CONCENTRATOR_CASING.get());
    }

    private static final class PartItem extends BlockItem {
        private final String tooltipKey;

        private PartItem(Block block, String id) {
            super(block, new Item.Properties());
            tooltipKey = "tooltip.solar_chimney." + id;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable(tooltipKey).withStyle(net.minecraft.ChatFormatting.GRAY));
            if (getBlock() == SHAFT.get() || getBlock() == SHAFT_T2.get() || getBlock() == SHAFT_T3.get() || getBlock() == SHAFT_T4.get()) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.housed_shaft").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    }
}
