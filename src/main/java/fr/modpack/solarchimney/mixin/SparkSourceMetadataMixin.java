package fr.modpack.solarchimney.mixin;

import fr.modpack.solarchimney.SolarChimney;
import java.util.function.Function;
import net.neoforged.neoforgespi.language.IModInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "me.lucko.spark.neoforge.plugin.NeoForgeSparkPlugin", remap = false)
abstract class SparkSourceMetadataMixin {
    @ModifyArg(method = "getKnownSources", at = @At(value = "INVOKE", target =
        "Lme/lucko/spark/common/sampler/source/SourceMetadata;gather(Ljava/util/Collection;"
            + "Ljava/util/function/Function;Ljava/util/function/Function;Ljava/util/function/Function;"
            + "Ljava/util/function/Function;)Ljava/util/List;"), index = 1, require = 0)
    private Function<IModInfo, String> hybridGenerator$displayMetadata(Function<IModInfo, String> sourceName) {
        return mod -> SolarChimney.ID.equals(mod.getModId()) ? mod.getDisplayName() : sourceName.apply(mod);
    }
}
