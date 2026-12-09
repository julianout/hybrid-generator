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
    static final DeferredBlock<ShaftBlock> SHAFT = BLOCKS.register("shaft",
        () -> new ShaftBlock(BlockBehaviour.Properties.of().strength(2.4F, 4.0F).sound(SoundType.COPPER)
            .noOcclusion().requiresCorrectToolForDrops()));
    static final DeferredBlock<CollectorBlock> COLLECTOR = BLOCKS.register("collector",
        () -> new CollectorBlock(BlockBehaviour.Properties.of().strength(0.7F, 2.0F).sound(SoundType.GLASS)
            .noOcclusion().isViewBlocking((state, level, pos) -> false)));

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineEntity>> TURBINE_ENTITY =
        ENTITIES.register("turbine", () -> BlockEntityType.Builder.of(TurbineEntity::new, TURBINE.get()).build(null));
    static final DeferredHolder<MenuType<?>, MenuType<TurbineMenu>> TURBINE_MENU = MENUS.register("turbine",
        () -> new MenuType<>(TurbineMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static {
        for (var block : List.of(TURBINE, SHAFT, COLLECTOR)) {
            String id = block.getId().getPath();
            ITEMS.register(id, () -> new PartItem(block.get(), id));
        }
        TABS.register("parts", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.solar_chimney"))
            .icon(() -> new ItemStack(TURBINE.get()))
            .displayItems((parameters, output) -> {
                output.accept(TURBINE.get());
                output.accept(SHAFT.get());
                output.accept(COLLECTOR.get());
            })
            .build());
    }

    private ModContent() {}

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(ModContent::registerEnergy);
    }

    private static void registerEnergy(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TURBINE_ENTITY.get(),
            (turbine, side) -> side == null || side == turbine.getBlockState().getValue(TurbineBlock.FACING)
                ? turbine.getEnergyOutput() : null);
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
