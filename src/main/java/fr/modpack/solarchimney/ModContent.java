package fr.modpack.solarchimney;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class ModContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SolarChimney.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SolarChimney.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SolarChimney.ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, SolarChimney.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SolarChimney.ID);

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

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineEntity>> TURBINE_ENTITY =
        ENTITIES.register("turbine", () -> BlockEntityType.Builder.of(TurbineEntity::new, TURBINE.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<TurbineMenu>> TURBINE_MENU = MENUS.register("turbine",
        () -> new MenuType<>(TurbineMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<Item, Item> COAL_BRIQUETTE = registerFuel("coal_briquette");
    static final DeferredHolder<Item, Item> METALLURGICAL_COKE = registerFuel("metallurgical_coke");
    static final DeferredHolder<Item, Item> DENSE_CARBON = registerFuel("dense_carbon");

    static {
        var parts = List.of(TURBINE, RECEIVER, CONCENTRATOR_CASING, SERVICE_HATCH, HELIOSTAT, GANTRY,
            SHAFT_T2, SHAFT_T3, SHAFT_T4, SHAFT, COLLECTOR);
        for (var block : parts) {
            String id = block.getId().getPath();
            ITEMS.register(id, () -> new PartItem(block.get(), id));
        }
        TABS.register("parts", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.solar_chimney"))
            .icon(() -> new ItemStack(TURBINE.get()))
            .displayItems((parameters, output) -> {
                parts.forEach(block -> output.accept(block.get()));
                List.of(COAL_BRIQUETTE, METALLURGICAL_COKE, DENSE_CARBON).forEach(item -> output.accept(item.get()));
            })
            .build());
    }

    private ModContent() {}

    private static DeferredBlock<Block> registerShaft(String name) {
        return BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of()
            .strength(2.4F, 4.0F).sound(SoundType.COPPER).noOcclusion().requiresCorrectToolForDrops()));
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
        bus.addListener(ModContent::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TURBINE_ENTITY.get(),
            (turbine, side) -> side == null || side == turbine.getBlockState().getValue(TurbineBlock.FACING)
                ? turbine.getEnergyOutput() : null);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TURBINE_ENTITY.get(), (turbine, side) -> turbine.fuelSlot());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, entity, side) -> {
            var turbine = ServiceHatchBlock.turbineAt(level, pos, state, side);
            return turbine == null ? null : turbine.getEnergyOutput();
        }, SERVICE_HATCH.get());
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) -> {
            var turbine = ServiceHatchBlock.turbineAt(level, pos, state, side);
            return turbine == null ? null : turbine.fuelSlot();
        }, SERVICE_HATCH.get());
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
        }
    }
}
