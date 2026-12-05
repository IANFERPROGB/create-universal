package dev.createuniversal.space.galaxy;

import java.util.Set;

/**
 * Un planeta generado. Sus rasgos salen al azar pero encadenados como en la realidad: la estrella y la distancia dan la
 * temperatura; el tamaño, la gravedad; la gravedad, la temperatura y la estrella, si conserva aire; y todo junto, el
 * tipo de terreno, los peligros y los colores del suelo.
 *
 * @param star          su estrella
 * @param index         orden desde la estrella (0 = el más cercano)
 * @param name          nombre de catálogo: la estrella y una letra por orden ("TOI-700 d")
 * @param properName    nombre propio, o null
 * @param orbitAu       radio de la órbita, unidades astronómicas
 * @param periodDays    año del planeta, días terrestres
 * @param radiusEarth   radios terrestres
 * @param massEarth     masas terrestres
 * @param gravity       gravedad en la superficie respecto a la de la Tierra
 * @param kind          tipo de mundo
 * @param atmosphere    composición del aire
 * @param pressure      presión en el suelo, atmósferas (0 = sin aire)
 * @param temperature   temperatura media del suelo, kelvin
 * @param hazards       peligros (cada uno pide una mejora del traje)
 * @param soilColor     color RGB del suelo suelto
 * @param rockColor     color RGB de la roca
 * @param skyColor      color RGB del cielo de día (0 = cielo negro)
 * @param surfaceRadius radio del mapa de su superficie en metros (bloques); más pequeño que el real para que quepa
 * @param seed          semilla de su relieve
 */
public record Planet(Star star, int index, String name, String properName, double orbitAu, double periodDays,
                     double radiusEarth, double massEarth, double gravity, Kind kind, Atmosphere atmosphere, double pressure,
                     double temperature, Set<Hazard> hazards, int soilColor, int rockColor, int skyColor,
                     double surfaceRadius, long seed) {

    public enum Kind {
        /** Roca gris llena de cráteres, como la Luna o Mercurio. */
        ROCKY(true),
        /** Polvo y dunas, como Marte. */
        DESERT(true),
        /** Hielo y escarcha. */
        ICE(true),
        /** Volcanes y coladas negras. */
        VOLCANIC(true),
        /** Tan caliente que la roca se funde: mares de lava. */
        LAVA(true),
        /** Abrasado bajo un aire espeso, como Venus. */
        SCORCHED(true),
        /** Agua líquida con islas. */
        OCEAN(true),
        GAS_GIANT(false),
        ICE_GIANT(false);

        public final boolean landable;

        Kind(boolean landable) {
            this.landable = landable;
        }
    }

    public enum Atmosphere {
        NONE(false),
        /** Dióxido de carbono, como Marte (fina) o Venus (espesa). */
        CARBON_DIOXIDE(false),
        /** Nitrógeno y metano, como Titán. */
        NITROGEN_METHANE(false),
        /** Ácido sulfúrico y dióxido de carbono, espesa y corrosiva. */
        SULFURIC(false),
        /** Nitrógeno con algo de oxígeno: se respira, pero escuece. */
        NITROGEN(false),
        /** Nitrógeno y oxígeno: se puede respirar. */
        BREATHABLE(true),
        /** Hidrógeno y helio de los gigantes. */
        HYDROGEN(false);

        public final boolean breathable;

        Atmosphere(boolean breathable) {
            this.breathable = breathable;
        }
    }

    /** Peligros del planeta; cada uno corresponde a una mejora del traje espacial. */
    public enum Hazard {
        COLD, HEAT, RADIATION, CORROSIVE
    }

    public boolean landable() {
        return kind.landable;
    }

    public boolean airless() {
        return pressure < 0.001;
    }

    public boolean breathable() {
        return atmosphere.breathable;
    }

    /** Nombre para mostrar: el propio, si lo tiene, con el de catálogo. */
    public String displayName() {
        return properName == null ? name : properName + " (" + name + ")";
    }

    /** Clave corta y estable: la de la estrella y el número del planeta ("s1x9k2a.3"). */
    public String key() {
        return star.key() + "." + index;
    }

    public double temperatureCelsius() {
        return temperature - 273.15;
    }
}
