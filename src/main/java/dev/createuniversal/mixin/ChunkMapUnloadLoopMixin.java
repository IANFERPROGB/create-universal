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
 *
 * <p>alpha.3.5: el cuelgue seguía. La causa de verdad era otra: {@code ShipKeeper} forzaba con tickets normales los
 * chunks de la zona interna de las naves, que son de Sable y nunca están "listos para guardar"; al cerrar se intentaba
 * descargarlos para siempre. Ahora las naves se mantienen cargadas con los tickets de Sable. Esto se queda como ayuda, y
 * {@link dev.createuniversal.space.StopWatchdog} como red de seguridad: si algo vuelve a atascar el cierre, se sale a
 * los 20 s y se escribe en el registro qué chunk era.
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
        if (create_universal$unloadBudget-- <= 0 && !dev.createuniversal.space.StopWatchdog.DISABLED) {
            return null;
        }
        return original.call(queue);
    }

    /**
     * El cierre repite su bucle mientras algún mundo "tenga trabajo". Si un chunk no termina nunca, eso es para siempre:
     * pasado el límite de {@link dev.createuniversal.space.StopWatchdog} se sale y se guarda lo demás.
     */
    @Inject(method = "hasWork", at = @At("HEAD"), cancellable = true)
    private void create_universal$noWorkAfterWatchdog(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (dev.createuniversal.space.StopWatchdog.expired()) {
            if (!create_universal$reported) {
                create_universal$reported = true;
                // Para encontrar la causa: qué chunks seguían "en uso" y no dejaban cerrar.
                StringBuilder stuck = new StringBuilder();
                int n = 0;
                for (net.minecraft.server.level.ChunkHolder h : pendingUnloads.values()) {
                    if (!h.isReadyForSaving() || h.getGenerationRefCount() > 0 || !h.getSaveSyncFuture().isDone()) {
                        if (n++ < 12) {
                            stuck.append(' ').append(h.getPos()).append("[ref ").append(h.getGenerationRefCount())
                                    .append(h.getSaveSyncFuture().isDone() ? "" : ", guardado pendiente").append(']');
                        }
                    }
                }
                dev.createuniversal.CreateUniversal.LOGGER.warn(
                        "Cierre atascado en {}: pendientes de descargar {} ({} sin terminar{}), actualizando {}, para soltar {}, cola {}, "
                                + "luz {}, poi {}, tickets {}", level.dimension().location(), pendingUnloads.size(), n, stuck,
                        updatingChunkMap.size(), toDrop.size(), unloadQueue.size(), lightEngine.hasLightWork(), poiManager.hasWork(),
                        create_universal$hasTickets());
            }
            cir.setReturnValue(false);
        }
    }

    @Shadow
    @Final
    private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.level.ChunkHolder> pendingUnloads;

    @Shadow
    @Final
    net.minecraft.server.level.ServerLevel level;

    @Shadow
    @Final
    private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.level.ChunkHolder> updatingChunkMap;

    @Shadow
    @Final
    it.unimi.dsi.fastutil.longs.LongSet toDrop;

    @Shadow
    @Final
    private net.minecraft.server.level.ThreadedLevelLightEngine lightEngine;

    @Shadow
    @Final
    private net.minecraft.world.entity.ai.village.poi.PoiManager poiManager;

    /** Si quedan tickets (el gestor de distancias es una clase interna no pública: se lee por reflexión). */
    @Unique
    private boolean create_universal$hasTickets() {
        try {
            java.lang.reflect.Field f = net.minecraft.server.level.ChunkMap.class.getDeclaredField("distanceManager");
            f.setAccessible(true);
            return ((net.minecraft.server.level.DistanceManager) f.get(this)).hasTickets();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @Unique
    private boolean create_universal$reported;
}
