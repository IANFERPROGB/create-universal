package dev.createuniversal.mixin;

import dev.createuniversal.space.StopWatchdog;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marca cuándo empieza y acaba el cierre del servidor, para {@link StopWatchdog}. */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerStopWatchdogMixin {
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void create_universal$stopBegins(CallbackInfo ci) {
        StopWatchdog.begin();
    }

    @Inject(method = "stopServer", at = @At("RETURN"))
    private void create_universal$stopEnds(CallbackInfo ci) {
        StopWatchdog.end();
    }
}
