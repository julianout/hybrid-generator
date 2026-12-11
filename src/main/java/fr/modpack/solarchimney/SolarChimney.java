package fr.modpack.solarchimney;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(SolarChimney.ID)
public final class SolarChimney {
    public static final String ID = "solar_chimney";

    public SolarChimney(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SolarConfig.SPEC);
        SolarConfig.registerListeners(modBus);
        ModContent.register(modBus);
        modBus.addListener(GuideSync::register);
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
