package dev.createuniversal.mixin;

import dev.createuniversal.space.StopWatchdog;
import net.minecraft.server.level.ChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Al cerrar, guardar espera a que cada chunk esté "listo para guardar" ({@code isReadyForSaving}), y uno que una generación
 * a medias deja en uso no lo está nunca. Pasado el límite de {@link StopWatchdog}, se da por listo y se guarda como esté.
 */
@Mixin(ChunkHolder.class)
public abstract class ChunkHolderSaveWatchdogMixin {
    @Inject(method = "isReadyForSaving", at = @At("HEAD"), cancellable = true)
    private void create_universal$readyAfterWatchdog(CallbackInfoReturnable<Boolean> cir) {
        if (StopWatchdog.expired()) {
            cir.setReturnValue(true);
        }
    }
}
