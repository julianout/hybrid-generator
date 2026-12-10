package fr.modpack.solarchimney;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

record HydroTiers(List<Stage> stages) {
    static final int LIMIT = 12;
    static final int DEFAULT_COLOR = 0x54C7DD;

    static HydroTiers load(ResourceManager resources) {
        var files = SolarData.loadFiles(resources, "hydro_tiers", Definition.CODEC,
            id -> id.getNamespace().equals(SolarChimney.ID));
        var stages = new ArrayList<Stage>();
        for (int tier = 1; tier <= LIMIT; tier++) {
            var definition = files.get(SolarChimney.id(Integer.toString(tier)));
            if (definition == null || !definition.enabled()) break;
            var block = BuiltInRegistries.BLOCK.getOptional(definition.runner()).orElse(null);
            if (block == null || block == Blocks.AIR || block.asItem() == net.minecraft.world.item.Items.AIR
                || block.defaultBlockState().hasBlockEntity() || !block.defaultBlockState().getFluidState().isEmpty()) {
                LogUtils.getLogger().warn("Invalid runner for hydro tier {}: {}", tier, definition.runner());
                break;
            }
            stages.add(new Stage(tier, block, definition.power(), definition.color(), definition.water()));
        }
        return new HydroTiers(List.copyOf(stages));
    }

    Stage get(int tier) {
        return stages.get(tier - 1);
    }

    static int head(int tier) {
        return tier * 2 + 1;
    }

    record Stage(int number, Block runner, int power, int color, int water) {}

    private record Definition(ResourceLocation runner, int power, int color, int water, boolean enabled) {
        private static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("runner").forGetter(Definition::runner),
            Codec.intRange(1, 1_000_000).fieldOf("fe_per_tick").forGetter(Definition::power),
            SolarData.COLOR.optionalFieldOf("color", DEFAULT_COLOR).forGetter(Definition::color),
            Codec.intRange(1, HydroIntakeEntity.CAPACITY).optionalFieldOf("water_mb_per_tick", 10).forGetter(Definition::water),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new));
    }
}
