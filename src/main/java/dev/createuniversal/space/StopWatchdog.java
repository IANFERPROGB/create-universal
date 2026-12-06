package dev.createuniversal.space;

import dev.createuniversal.CreateUniversal;

/**
 * Red de seguridad al cerrar el servidor (1.1.0-alpha.3.5): si guardar y salir tarda más de {@link #LIMIT_NANOS}, se deja
 * de esperar a los chunks que no terminan (un chunk que nunca está "listo para guardar", como los de las naves de Sable
 * cuando algo los fuerza con tickets normales) y se guarda todo lo demás. Antes el juego se quedaba colgado y había que
 * cerrarlo a la fuerza, perdiendo todo lo que no estuviera guardado.
 *
 * <p>Lo miran {@code ChunkMapUnloadLoopMixin} (el bucle de cierre deja de esperar trabajo pendiente) y
 * {@code ChunkHolderSaveWatchdogMixin} (los chunks se dan por listos para guardar).
 */
public final class StopWatchdog {
    private static final long LIMIT_NANOS = 20_000_000_000L;
    /** Solo para comprobar el arreglo: con -Dcu.noStopFix=true se comporta como sin él. */
    public static final boolean DISABLED = Boolean.getBoolean("cu.noStopFix");
    private static volatile long started;
    private static volatile boolean warned;

    private StopWatchdog() {}

    /** Empieza el cierre del servidor. */
    public static void begin() {
        started = System.nanoTime();
        warned = false;
    }

    public static void end() {
        started = 0L;
    }

    /** ¿Lleva el cierre más del límite? */
    public static boolean expired() {
        long s = started;
        if (DISABLED || s == 0L || System.nanoTime() - s < LIMIT_NANOS) {
            return false;
        }
        if (!warned) {
            warned = true;
            CreateUniversal.LOGGER.warn("El guardado al cerrar lleva más de {} s: se deja de esperar a los chunks que no terminan y "
                    + "se guarda el resto", LIMIT_NANOS / 1_000_000_000L);
        }
        return true;
    }
}
