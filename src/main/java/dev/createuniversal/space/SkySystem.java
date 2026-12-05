package dev.createuniversal.space;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Un sistema estelar tal como se ve y se recorre: el sistema solar ({@link SolarSystem#SOL}) o uno generado
 * ({@code galaxy.GeneratedSystem}). Las posiciones son de la dimensión donde está (espacio o espacio profundo).
 */
public interface SkySystem {
    List<SolarSystem.Body> bodies();

    SolarSystem.Body get(String id);

    /** La estrella del sistema. */
    SolarSystem.Body sun();

    Vec3 position(SolarSystem.Body body, double time);

    /** Color de la luz de la estrella (RGB de 0 a 1, el Sol = blanco). */
    default float[] starTint() {
        return new float[] {1.0F, 1.0F, 1.0F};
    }

    /** Distancia del mod (bloques) a unidades astronómicas reales, para la fuerza de la luz. */
    double au(double blocks);

    /** Luminosidad de la estrella respecto a la del Sol. */
    default double luminosity() {
        return 1.0;
    }
}
