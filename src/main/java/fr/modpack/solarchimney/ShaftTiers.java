package fr.modpack.solarchimney;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

final class ShaftTiers {
    static final int BASE_COLOR = 0xFFA85F;
    private static final Logger LOG = LogUtils.getLogger();
    private final List<Stage> stages;
    private final Set<TagKey<Block>> tierTags;

    private ShaftTiers(List<Stage> stages) {
        this.stages = List.copyOf(stages);
        tierTags = stages.stream().map(Stage::blocks).collect(Collectors.toUnmodifiableSet());
    }

    @Nullable Stage atSection(int section) {
        return section >= 0 && section < stages.size() ? stages.get(section) : null;
    }

    boolean isTierBlock(BlockState state) {
        return state.getTags().anyMatch(tierTags::contains);
    }

    List<ResourceLocation> guideStages() {
        return stages.stream().map(stage -> stage.blocks().location()).toList();
    }

    static ShaftTiers load(ResourceManager resources) {
        var definitions = new TreeMap<Integer, Definition>();
        SolarData.loadFiles(resources, "solar_shaft_tiers", Definition.CODEC,
            id -> id.getNamespace().equals(SolarChimney.ID)).forEach((id, definition) -> {
            String name = id.getPath();
            try {
                int tier = Integer.parseInt(name);
                if (!name.equals(Integer.toString(tier)) || tier < 2 || tier > SolarConfig.SHAFT_LIMIT + 1) {
                    throw new IllegalArgumentException("Expected a tier number between 2 and " + (SolarConfig.SHAFT_LIMIT + 1));
                }
                definitions.put(tier, definition);
            } catch (IllegalArgumentException error) {
                LOG.warn("Invalid solar shaft tier {}: {}", id, error.getMessage());
            }
        });

        var stages = new ArrayList<Stage>();
        for (var entry : definitions.entrySet()) {
            int tier = entry.getKey();
            var definition = entry.getValue();
            if (tier != stages.size() + 2 || !definition.enabled()) {
                LOG.info("Solar shaft tiers end at T{}; T{} and higher are inactive", stages.size() + 1, tier);
                break;
            }
            stages.add(new Stage(TagKey.create(Registries.BLOCK, definition.blockTag()), definition.bonus(),
                definition.color(), SolarData.heat(definition.color())));
        }
        return new ShaftTiers(stages);
    }

    record Stage(TagKey<Block> blocks, int bonus, int color, DustColorTransitionOptions heat) {}

    private record Definition(ResourceLocation blockTag, int bonus, int color, boolean enabled) {
        static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block_tag").forGetter(Definition::blockTag),
            Codec.intRange(0, 1_000_000).fieldOf("bonus_fe_per_tick").forGetter(Definition::bonus),
            SolarData.COLOR.optionalFieldOf("color", BASE_COLOR).forGetter(Definition::color),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new));
    }
}
