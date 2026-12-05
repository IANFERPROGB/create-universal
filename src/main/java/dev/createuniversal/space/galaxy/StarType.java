package dev.createuniversal.space.galaxy;

/**
 * Clases espectrales de las estrellas generadas, con sus rangos reales (secuencia principal) y lo frecuentes que son en
 * la vecindad del Sol: casi tres de cada cuatro son enanas rojas (M), y las azules (O, B) son rarísimas.
 *
 * @param minTemp  temperatura de la superficie, kelvin
 * @param minMass  masas solares
 * @param minRadius radios solares
 * @param share    proporción de sistemas de esta clase
 * @param planets  planetas de media
 */
public enum StarType {
    O("O", 30_000, 45_000, 16.0, 60.0, 6.6, 15.0, 0.00003, 1.0),
    B("B", 10_000, 30_000, 2.1, 16.0, 1.8, 6.6, 0.0013, 1.5),
    A("A", 7_500, 10_000, 1.4, 2.1, 1.4, 1.8, 0.006, 2.5),
    F("F", 6_000, 7_500, 1.04, 1.4, 1.15, 1.4, 0.03, 4.0),
    G("G", 5_200, 6_000, 0.8, 1.04, 0.96, 1.15, 0.076, 4.5),
    K("K", 3_700, 5_200, 0.45, 0.8, 0.7, 0.96, 0.121, 4.0),
    M("M", 2_400, 3_700, 0.08, 0.45, 0.1, 0.7, 0.725, 2.8),
    /** Enana blanca: el resto de una estrella como el Sol, pequeña como la Tierra y todavía caliente. */
    WD("D", 5_000, 25_000, 0.5, 0.8, 0.008, 0.02, 0.04, 0.6);

    public final String letter;
    public final double minTemp;
    public final double maxTemp;
    public final double minMass;
    public final double maxMass;
    public final double minRadius;
    public final double maxRadius;
    public final double share;
    public final double planets;

    StarType(String letter, double minTemp, double maxTemp, double minMass, double maxMass, double minRadius,
             double maxRadius, double share, double planets) {
        this.letter = letter;
        this.minTemp = minTemp;
        this.maxTemp = maxTemp;
        this.minMass = minMass;
        this.maxMass = maxMass;
        this.minRadius = minRadius;
        this.maxRadius = maxRadius;
        this.share = share;
        this.planets = planets;
    }

    private static final double TOTAL;

    static {
        double total = 0.0;
        for (StarType t : values()) {
            total += t.share;
        }
        TOTAL = total;
    }

    /** Elige una clase según lo frecuente que es ({@code u} entre 0 y 1). */
    public static StarType pick(double u) {
        double acc = 0.0;
        for (StarType t : values()) {
            acc += t.share / TOTAL;
            if (u < acc) {
                return t;
            }
        }
        return M;
    }

    public boolean dwarf() {
        return this == WD;
    }
}
