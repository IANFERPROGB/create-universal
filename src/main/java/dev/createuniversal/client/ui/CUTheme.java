package dev.createuniversal.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * El aspecto de todas las pantallas del mod (1.1.0-alpha.3.2): un instrumento astronómico antiguo de latón, como el
 * planetario mecánico del logo.
 *
 * <ul>
 *   <li>Mapas: tinta violeta muy oscura, como una carta celeste vieja, con la cuadrícula y las órbitas en latón.</li>
 *   <li>Fichas: pergamino envejecido con letra de tinta, en un marco de nogal con filete de latón y remaches.</li>
 *   <li>Botones: placas de latón con la letra grabada.</li>
 *   <li>Acentos: verdín (cobre oxidado) para lo bueno, bermellón para los avisos y ámbar para el combustible.</li>
 * </ul>
 */
public final class CUTheme {
    // Carta celeste
    public static final int CHART_TOP = 0xFF1D1530;
    public static final int CHART_BOTTOM = 0xFF0B0812;
    public static final int GRID = 0x26D9B25F;
    public static final int GRID_STRONG = 0x48D9B25F;
    public static final int ORBIT = 0x66C9A14A;

    // Latón y nogal
    public static final int BRASS = 0xFFC9A14A;
    public static final int BRASS_LIGHT = 0xFFF0D48C;
    public static final int BRASS_DARK = 0xFF7A5A22;
    public static final int BRASS_DEEP = 0xFF4A3412;
    public static final int WALNUT = 0xFF2B1B11;
    public static final int WALNUT_LIGHT = 0xFF45301F;

    // Pergamino y tinta
    public static final int PARCHMENT = 0xFFEAD9B0;
    public static final int PARCHMENT_EDGE = 0xFFC9AF7C;
    public static final int INK = 0xFF34230F;
    public static final int INK_SOFT = 0xFF6B5333;
    public static final int INK_FAINT = 0xFF8E7754;

    // Acentos
    public static final int VERDIGRIS = 0xFF2F7F6C;
    public static final int VERDIGRIS_LIGHT = 0xFF6FD1B4;
    public static final int VERMILION = 0xFFB23A22;
    public static final int VERMILION_LIGHT = 0xFFF06A4A;
    public static final int AMBER = 0xFFE39B2F;
    public static final int GOLD = 0xFFFFCF5A;
    public static final int CREAM = 0xFFF5E8C8;
    public static final int VIOLET = 0xFFB792F0;

    private CUTheme() {}

    // ---------------------------------------------------------------- fondos

    /** Fondo de carta celeste: degradado de tinta con unas motas de polvo de estrellas fijas. */
    public static void chart(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fillGradient(x0, y0, x1, y1, CHART_TOP, CHART_BOTTOM);
        long seed = 0x5EEDL;
        for (int i = 0; i < (x1 - x0) * (y1 - y0) / 2600; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int x = x0 + (int) ((seed >>> 33) % Math.max(1, x1 - x0));
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int y = y0 + (int) ((seed >>> 33) % Math.max(1, y1 - y0));
            int a = 0x18 + (int) ((seed >>> 20) & 0x1F);
            g.fill(x, y, x + 1, y + 1, a << 24 | 0xE8D9B0);
        }
    }

    /** Marco de nogal con filete de latón y un remache en cada esquina. */
    public static void frame(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, WALNUT);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, WALNUT_LIGHT);
        g.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, WALNUT_LIGHT);
        // Filete de latón, con luz arriba a la izquierda.
        g.fill(x0 + 3, y0 + 3, x1 - 3, y0 + 4, BRASS_LIGHT);
        g.fill(x0 + 3, y0 + 3, x0 + 4, y1 - 3, BRASS_LIGHT);
        g.fill(x0 + 3, y1 - 4, x1 - 3, y1 - 3, BRASS_DARK);
        g.fill(x1 - 4, y0 + 3, x1 - 3, y1 - 3, BRASS_DARK);
        rivet(g, x0 + 1, y0 + 1);
        rivet(g, x1 - 4, y0 + 1);
        rivet(g, x0 + 1, y1 - 4);
        rivet(g, x1 - 4, y1 - 4);
    }

    private static void rivet(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, BRASS_DARK);
        g.fill(x, y, x + 2, y + 2, BRASS);
        g.fill(x, y, x + 1, y + 1, BRASS_LIGHT);
    }

    /** Ficha de pergamino en su marco. Devuelve nada: el contenido empieza 8 píxeles dentro. */
    public static void parchment(GuiGraphics g, int x0, int y0, int x1, int y1) {
        frame(g, x0, y0, x1, y1);
        int ix0 = x0 + 4;
        int iy0 = y0 + 4;
        int ix1 = x1 - 4;
        int iy1 = y1 - 4;
        g.fill(ix0, iy0, ix1, iy1, PARCHMENT);
        // Bordes tostados, como el papel viejo.
        g.fillGradient(ix0, iy0, ix1, iy0 + 6, PARCHMENT_EDGE, PARCHMENT);
        g.fillGradient(ix0, iy1 - 6, ix1, iy1, PARCHMENT, PARCHMENT_EDGE);
        g.fill(ix0, iy0, ix0 + 1, iy1, PARCHMENT_EDGE);
        g.fill(ix1 - 1, iy0, ix1, iy1, PARCHMENT_EDGE);
    }

    /** Placa de latón con un título grabado, centrada en {@code cx}. */
    public static void plaque(GuiGraphics g, Font font, Component text, int cx, int y) {
        int w = font.width(text) + 16;
        int x0 = cx - w / 2;
        int x1 = x0 + w;
        g.fill(x0, y, x1, y + 14, BRASS_DARK);
        g.fillGradient(x0 + 1, y + 1, x1 - 1, y + 13, BRASS_LIGHT, BRASS);
        g.fill(x0 + 1, y + 12, x1 - 1, y + 13, BRASS_DARK);
        rivet(g, x0 + 2, y + 5);
        rivet(g, x1 - 5, y + 5);
        engraved(g, font, text, cx - font.width(text) / 2, y + 3);
    }

    /** Letra grabada en latón: oscura con un reflejo claro debajo. */
    public static void engraved(GuiGraphics g, Font font, Component text, int x, int y) {
        g.drawString(font, text, x, y + 1, 0x80FFF2C8, false);
        g.drawString(font, text, x, y, BRASS_DEEP, false);
    }

    /** Texto de tinta (sin sombra), para el pergamino. */
    public static void ink(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    public static void ink(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    /** Texto de tinta partido en líneas; devuelve la altura usada. */
    public static int inkWrapped(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        int dy = 0;
        for (FormattedCharSequence line : font.split(text, width)) {
            g.drawString(font, line, x, y + dy, color, false);
            dy += 10;
        }
        return dy;
    }

    /** Separador fino de tinta con un rombo en el centro. */
    public static void rule(GuiGraphics g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, INK_FAINT);
        int c = (x0 + x1) / 2;
        g.fill(c - 1, y - 1, c + 2, y + 2, INK_SOFT);
    }

    /** Indicador tipo manómetro: etiqueta, tubo de latón y relleno; {@code pct} < 0 = sin dato. */
    public static int gauge(GuiGraphics g, Font font, int x, int y, int width, Component label, int pct, int color, boolean onDark) {
        int textColor = onDark ? CREAM : INK;
        g.drawString(font, label, x, y, textColor, false);
        int bx = x + font.width(label) + 4;
        g.fill(bx, y, bx + width, y + 8, BRASS_DARK);
        g.fill(bx + 1, y + 1, bx + width - 1, y + 7, onDark ? 0xFF1A120B : 0xFFD7C493);
        if (pct >= 0) {
            int fill = Math.max(0, Math.min(width - 2, (width - 2) * pct / 100));
            int c = pct < 20 ? VERMILION_LIGHT : color;
            g.fill(bx + 1, y + 1, bx + 1 + fill, y + 7, c);
            g.fill(bx + 1, y + 1, bx + 1 + fill, y + 2, 0x55FFFFFF);
            // Marcas de cuarto en el tubo.
            for (int k = 1; k < 4; k++) {
                int mx = bx + width * k / 4;
                g.fill(mx, y + 5, mx + 1, y + 7, BRASS_DARK);
            }
            String p = pct + "%";
            g.drawString(font, p, bx + width + 4, y, textColor, false);
            return bx + width + 4 + font.width(p);
        }
        g.drawString(font, "—", bx + width + 4, y, onDark ? INK_FAINT : INK_SOFT, false);
        return bx + width + 12;
    }

    /** Anillo de puntos (para elegir algo en un mapa). */
    public static void ring(GuiGraphics g, double cx, double cy, double r, int color) {
        int n = Math.max(16, (int) (r * 6));
        for (int k = 0; k < n; k++) {
            double a = 2.0 * Math.PI * k / n;
            int x = (int) Math.round(cx + Math.cos(a) * r);
            int y = (int) Math.round(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** Retícula de elegido: cuatro marcas alrededor, como en el visor de un sextante. */
    public static void reticle(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r - 4, y, x - r, y + 1, color);
        g.fill(x + r + 1, y, x + r + 5, y + 1, color);
        g.fill(x, y - r - 4, x + 1, y - r, color);
        g.fill(x, y + r + 1, x + 1, y + r + 5, color);
        ring(g, x + 0.5, y + 0.5, r, color);
    }

    // ---------------------------------------------------------------- botones

    public static Button button(Component text, Button.OnPress onPress, int x, int y, int w, int h) {
        return new BrassButton(x, y, w, h, text, onPress);
    }

    /** Placa de latón: con luz al pasar por encima, hundida al pulsar y oscurecida (bronce viejo) si no se puede usar. */
    public static class BrassButton extends Button {
        public BrassButton(int x, int y, int w, int h, Component message, OnPress onPress) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x0 = getX();
            int y0 = getY();
            int x1 = x0 + width;
            int y1 = y0 + height;
            boolean hover = active && isHoveredOrFocused();
            g.fill(x0, y0, x1, y1, active ? BRASS_DEEP : 0xFF2E2418);
            if (active) {
                int top = hover ? 0xFFFFE4A6 : BRASS_LIGHT;
                int bottom = hover ? 0xFFD8B35E : BRASS;
                g.fillGradient(x0 + 1, y0 + 1, x1 - 1, y1 - 1, top, bottom);
                g.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, BRASS_DARK);
                g.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, BRASS_DARK);
                if (hover) {
                    g.fill(x0 + 2, y0 + 2, x0 + 4, y1 - 2, VERDIGRIS);
                    g.fill(x1 - 4, y0 + 2, x1 - 2, y1 - 2, VERDIGRIS);
                }
            } else {
                g.fillGradient(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF6B5B40, 0xFF544630);
            }
            Font font = Minecraft.getInstance().font;
            Component msg = getMessage();
            int tx = x0 + (width - font.width(msg)) / 2;
            int ty = y0 + (height - 8) / 2;
            if (active) {
                engraved(g, font, msg, tx, ty);
            } else {
                g.drawString(font, msg, tx, ty, 0xFF9C8C6E, false);
            }
        }
    }
}
