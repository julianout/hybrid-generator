package fr.modpack.solarchimney;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = SolarChimney.ID, value = Dist.CLIENT)
final class SolarChimneyClient {
    private SolarChimneyClient() {}
    @SubscribeEvent
    static void addConnectedHydroCasing(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        var type = net.minecraft.server.packs.PackType.CLIENT_RESOURCES;
        if (event.getPackType() != type || !net.neoforged.fml.ModList.get().isLoaded("fusion")) return;
        event.addPackFinders(SolarChimney.id("resourcepacks/atelier_fusion"), type,
            net.minecraft.network.chat.Component.literal("Hybrid Generator: connected hydro casing"),
            net.minecraft.server.packs.repository.PackSource.BUILT_IN, true,
            net.minecraft.server.packs.repository.Pack.Position.TOP);
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    static void clearOverlappingShortcuts(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) {
        var screen = event.getScreen();
        if (!(screen instanceof TurbineScreen || screen instanceof HydroScreen || screen instanceof HeatRecoveryScreen)) return;
        var container = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) screen;
        if (container.getGuiLeft() >= 70 || container.getGuiTop() >= 54) return;
        // FTB Library adds its fixed four-column sidebar after init. Leave the user's
        // global setting alone so it reappears on resize and in other inventories.
        for (var widget : event.getListenersList()) {
            if (widget.getClass().getName().equals("dev.ftb.mods.ftblibrary.sidebar.SidebarGroupGuiButton")) {
                event.removeListener(widget);
                break;
            }
        }
    }

    @SubscribeEvent
    static void onModelsBaked(ModelEvent.BakingCompleted event) {
        ConcentratorHousingRenderer.invalidateModels();
    }

    @SubscribeEvent
    static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModContent.TURBINE_MENU.get(), TurbineScreen::new);
        event.register(ModContent.HYDRO_MENU.get(), HydroScreen::new);
        event.register(ModContent.BRINE_MENU.get(), SalinityScreen::new);
        event.register(ModContent.HEAT_MENU.get(), HeatRecoveryScreen::new);
        event.register(ModContent.EVAPORATION_MENU.get(), EvaporationBasinScreen::new);
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModContent.TURBINE_ENTITY.get(), context -> new TurbineRenderer());
        event.registerBlockEntityRenderer(ModContent.HYDRO_ENTITY.get(), context -> new HydroRotorRenderer());
        event.registerBlockEntityRenderer(ModContent.BRINE_ENTITY.get(), context -> new SalinityRenderer());
    }

    @SubscribeEvent
    static void registerCardModels(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModContent.UPGRADE_CARD.get(), SolarChimney.id("upgrade_card_icon"),
            (stack, level, entity, seed) -> UpgradeCards.icon(stack).predicate));
    }

    @SubscribeEvent
    static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> index == 1 ? UpgradeCards.tint(stack) : -1, ModContent.UPGRADE_CARD.get());
        event.register((stack, index) -> index == 0 ? 0xFF000000 | HeatRecoveryTiers.DEFAULT_COLOR : -1,
            ModContent.HEAT_RECOVERY.get());
    }

    @SubscribeEvent
    static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, index) -> {
            if (index != 0) return -1;
            int color = level != null && pos != null && level.getBlockEntity(pos) instanceof HeatRecoveryEntity recovery
                ? recovery.visualColor() : HeatRecoveryTiers.DEFAULT_COLOR;
            return 0xFF000000 | color;
        }, ModContent.HEAT_RECOVERY.get());
    }

    @SubscribeEvent
    static void registerFluidAppearance(RegisterClientExtensionsEvent event) {
        event.registerFluidType(tintedWater(0xFF56DBAB), ModContent.COOLANT_TYPE);
        event.registerFluidType(tintedWater(0xFFE2A74F), ModContent.BRINE_TYPE);
    }

    private static IClientFluidTypeExtensions tintedWater(int color) {
        return new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_still");
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_flow");
            }

            @Override
            public int getTintColor() {
                return color;
            }
        };
    }
}
