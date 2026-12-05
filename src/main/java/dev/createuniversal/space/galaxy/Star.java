package dev.createuniversal.space.galaxy;

/**
 * Una estrella de la galaxia generada. Todo sale de su {@link #id} y de la semilla del mundo, así que se puede volver a
 * calcular en cualquier momento (servidor o cliente) sin guardar nada.
 *
 * @param id          identificador estable (sector y número dentro del sector, ver {@link Galaxy})
 * @param name        nombre de catálogo, como los de verdad ("Gliese 4071", "HD 118203", "TOI-2257")
 * @param properName  nombre propio, o null (solo algunas estrellas brillantes)
 * @param type        clase espectral
 * @param subclass    0 (la más caliente de su clase) a 9
 * @param x           posición en años luz respecto al Sol (+Y = norte de la galaxia)
 * @param temperature kelvin
 * @param mass        masas solares
 * @param radius      radios solares
 * @param luminosity  luminosidades solares
 * @param color       color RGB de su luz
 */
public record Star(long id, String name, String properName, StarType type, int subclass, double x, double y, double z,
                   double temperature, double mass, double radius, double luminosity, int color) {

    /** Clave corta para comandos, mapas y archivos ("s" más el id en base 36). */
    public String key() {
        return Galaxy.key(id);
    }

    /** Tipo espectral como en los catálogos: "G2 V", "M4 V", "DA3" (enanas blancas). */
    public String spectralClass() {
        return type.dwarf() ? "DA" + subclass : type.letter + subclass + " V";
    }

    public double distanceLy() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public double distanceTo(Star other) {
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Nombre para mostrar: el propio, si lo tiene, con el de catálogo. */
    public String displayName() {
        return properName == null ? name : properName + " (" + name + ")";
    }

    /** Distancia (UA) de la zona habitable: donde un planeta como la Tierra tendría agua líquida. */
    public double habitableInner() {
        return 0.95 * Math.sqrt(luminosity);
    }

    public double habitableOuter() {
        return 1.67 * Math.sqrt(luminosity);
    }

    /** Línea de la nieve (UA): más allá, el agua se congela y se forman los gigantes. */
    public double snowLine() {
        return 2.7 * Math.sqrt(luminosity);
    }
}
