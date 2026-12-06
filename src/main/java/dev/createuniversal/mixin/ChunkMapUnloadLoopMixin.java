package dev.createuniversal.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.function.BooleanSupplier;

/**
 * El juego se quedaba colgado para siempre al guardar y salir (1.1.0-alpha.3.4, visto con un volcado de hilos):
 *
 * <p>Al cerrar, el servidor repite {@code ServerChunkCache.tick(() -> true)} hasta que no queden chunks por descargar.
 * {@code ChunkMap.processUnloads} vacía su cola de descargas "mientras quede tiempo", y con {@code () -> true} siempre
 * queda. Si un chunk que se está descargando todavía lo usa la generación de un vecino ({@code getGenerationRefCount() >
 * 0}), su tarea se vuelve a poner en la misma cola y se saca enseguida, una y otra vez, sin salir nunca del bucle: la
 * generación del vecino, que es lo que lo liberaría, no llega a avanzar. En el espacio pasa mucho más porque al volar
 * deprisa siempre hay chunks nuevos generándose.
 *
 * <p>Arreglo: en cada pasada solo se atiende lo que ya estaba en la cola al empezar; lo que se vuelve a poner espera a
 * la siguiente pasada, y entre medias la generación termina.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapUnloadLoopMixin {
    @Shadow
    @Final
    private Queue<Runnable> unloadQueue;

    @Unique
    private int create_universal$unloadBudget;

    @Inject(method = "processUnloads", at = @At("HEAD"))
    private void create_universal$startBudget(BooleanSupplier hasMoreTime, CallbackInfo ci) {
        create_universal$unloadBudget = unloadQueue.size();
    }

    @WrapOperation(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"),
            require = 0)
    private Object create_universal$pollWithinBudget(Queue<Runnable> queue, Operation<Object> original) {
        if (create_universal$unloadBudget-- <= 0) {
            return null;
        }
        return original.call(queue);
    }
}
