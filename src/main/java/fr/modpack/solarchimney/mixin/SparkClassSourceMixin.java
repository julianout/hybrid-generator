package fr.modpack.solarchimney.mixin;

import fr.modpack.solarchimney.SolarChimney;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "me.lucko.spark.neoforge.NeoForgeClassSourceLookup", remap = false)
abstract class SparkClassSourceMixin {
    @Inject(method = "identify(Ljava/lang/Class;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true, require = 0)
    private void hybridGenerator$displaySource(Class<?> type, CallbackInfoReturnable<String> result) {
        if (SolarChimney.ID.equals(result.getReturnValue())) {
            ModList.get().getModContainerById(SolarChimney.ID)
                .ifPresent(container -> result.setReturnValue(container.getModInfo().getDisplayName()));
        }
    }
}
