package fr.modpack.solarchimney;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;
import org.slf4j.Logger;

record SolarData(ShaftTiers tiers, Fuels fuels, Coolants coolants, HydroTiers hydroTiers, SalinityTiers salinityTiers,
                 HeatRecoveryTiers heatRecoveryTiers) {
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(text ->
        text.matches("#[0-9a-fA-F]{6}") ? DataResult.success(Integer.parseInt(text.substring(1), 16))
            : DataResult.error(() -> "Expected an RGB color in #RRGGBB format"),
        color -> "#%06X".formatted(color));
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<ResourceManager, SolarData> PROFILES = new WeakHashMap<>();

    static synchronized SolarData forResources(ResourceManager resources) {
        // The server swaps resource managers only after a successful reload.
        return PROFILES.computeIfAbsent(resources,
            manager -> new SolarData(ShaftTiers.load(manager), Fuels.load(manager), Coolants.load(manager),
                HydroTiers.load(manager), SalinityTiers.load(manager), HeatRecoveryTiers.load(manager)));
    }

    static <T> Map<ResourceLocation, T> loadFiles(ResourceManager resources, String directory, Codec<T> codec,
                                                 Predicate<ResourceLocation> include) {
        var files = FileToIdConverter.json(directory);
        var contents = new TreeMap<ResourceLocation, T>();
        files.listMatchingResources(resources).forEach((path, resource) -> {
            var id = files.fileToId(path);
            if (!include.test(id)) {
                return;
            }
            try (var reader = resource.openAsReader()) {
                contents.put(id, codec.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow());
            } catch (IOException | RuntimeException error) {
                LOG.warn("Unable to load generator data {}: {}", path, error.getMessage());
            }
        });
        return contents;
    }

    static DustColorTransitionOptions heat(int color) {
        var hot = new Vector3f((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F);
        var cool = new Vector3f(hot).lerp(new Vector3f(1F, 0.9F, 0.68F), 0.65F);
        return new DustColorTransitionOptions(hot, cool, 0.9F);
    }
}
