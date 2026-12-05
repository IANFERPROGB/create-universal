package dev.createuniversal.space.galaxy;

import java.util.Locale;
import java.util.Random;

/**
 * Nombres de las estrellas y planetas generados.
 *
 * <ul>
 *   <li>De catálogo, como los reales: cada clase de estrella sale en los catálogos que la recogerían (las enanas rojas
 *       cercanas en Gliese, Wolf o Ross; las brillantes en HD o HIP; las de planetas descubiertos por tránsito en Kepler
 *       o TOI). Los planetas llevan el nombre de su estrella y una letra por orden, desde la b.</li>
 *   <li>Propios, para algunas estrellas brillantes y algunos planetas: sílabas que suenan bien juntas.</li>
 * </ul>
 */
public final class Names {
    private static final String[] RED_DWARF = {"Gliese ", "GJ ", "LHS ", "Wolf ", "Ross ", "LP ", "TOI-", "Kepler-", "K2-"};
    private static final String[] SUNLIKE = {"HD ", "HIP ", "Kepler-", "TOI-", "WASP-", "HAT-P-", "K2-", "Gliese "};
    private static final String[] BRIGHT = {"HD ", "HR ", "HIP "};

    private static final String[] ONSET = {"", "b", "c", "d", "f", "g", "k", "l", "m", "n", "p", "r", "s", "t", "v", "z",
            "th", "sh", "kr", "tr", "dr", "br", "vel", "sel", "qu", "x", "y", "h", "gl", "pr", "st"};
    private static final String[] NUCLEUS = {"a", "e", "i", "o", "u", "a", "e", "o", "ae", "ea", "io", "ei", "au", "y"};
    private static final String[] CODA = {"", "", "", "n", "r", "s", "l", "th", "x", "m", "nd", "rn", "ss", "k"};

    private Names() {}

    public static String star(StarType type, Random r) {
        String prefix;
        switch (type) {
            case M -> prefix = RED_DWARF[r.nextInt(RED_DWARF.length)];
            case O, B, A -> prefix = BRIGHT[r.nextInt(BRIGHT.length)];
            case WD -> prefix = r.nextBoolean() ? "WD " : "LP ";
            default -> prefix = SUNLIKE[r.nextInt(SUNLIKE.length)];
        }
        return prefix + number(prefix, type, r);
    }

    private static String number(String prefix, StarType type, Random r) {
        return switch (prefix) {
            case "HD " -> Integer.toString(1_000 + r.nextInt(358_000));
            case "HIP " -> Integer.toString(100 + r.nextInt(118_000));
            case "HR " -> Integer.toString(10 + r.nextInt(9_100));
            case "Gliese ", "Wolf ", "Ross " -> Integer.toString(1 + r.nextInt(1_200));
            case "GJ " -> Integer.toString(1_000 + r.nextInt(3_000));
            case "LHS " -> Integer.toString(1 + r.nextInt(3_500));
            case "LP " -> (100 + r.nextInt(900)) + "-" + (10 + r.nextInt(90));
            case "TOI-" -> Integer.toString(100 + r.nextInt(6_900));
            case "Kepler-" -> Integer.toString(1 + r.nextInt(1_900));
            case "K2-" -> Integer.toString(1 + r.nextInt(400));
            case "WASP-", "HAT-P-" -> Integer.toString(1 + r.nextInt(type == StarType.M ? 80 : 190));
            case "WD " -> String.format(Locale.ROOT, "%04d%s%03d", r.nextInt(2_400), r.nextBoolean() ? "+" : "-", r.nextInt(900));
            default -> Integer.toString(1 + r.nextInt(9_999));
        };
    }

    /** Letra del planeta por orden desde la estrella: b, c, d... */
    public static String planet(String starName, int index) {
        return starName + " " + (char) ('b' + index);
    }

    /** Nombre propio de dos o tres sílabas ("Velaris", "Thoren", "Iaxu"). */
    public static String proper(Random r) {
        for (int attempt = 0; attempt < 8; attempt++) {
            int syllables = r.nextInt(10) < 7 ? 2 : 3;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < syllables; i++) {
                sb.append(ONSET[r.nextInt(ONSET.length)]);
                sb.append(NUCLEUS[r.nextInt(NUCLEUS.length)]);
                if (i == syllables - 1 || r.nextInt(4) == 0) {
                    sb.append(CODA[r.nextInt(CODA.length)]);
                }
            }
            String s = sb.toString();
            if (s.length() >= 4 && s.length() <= 10 && !hasTriple(s)) {
                return Character.toUpperCase(s.charAt(0)) + s.substring(1);
            }
        }
        return "Nova";
    }

    /** Tres vocales o tres consonantes seguidas suenan mal. */
    private static boolean hasTriple(String s) {
        int vowels = 0;
        int consonants = 0;
        for (char c : s.toCharArray()) {
            if ("aeiouy".indexOf(c) >= 0) {
                vowels++;
                consonants = 0;
            } else {
                consonants++;
                vowels = 0;
            }
            if (vowels >= 3 || consonants >= 3) {
                return true;
            }
        }
        return false;
    }
}
