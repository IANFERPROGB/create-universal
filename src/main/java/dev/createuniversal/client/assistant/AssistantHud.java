package dev.createuniversal.client.assistant;

import com.mojang.blaze3d.platform.InputConstants;
import dev.createuniversal.client.nav.NavClient;
import dev.createuniversal.client.ui.CUTheme;
import dev.createuniversal.network.AssistantHudPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * El panel del Asistente de nave arriba de la pantalla (alpha.12, D64): lo ven todos los que van a bordo y se oculta con
 * una tecla (H por defecto). Desaparece solo si deja de llegar (al bajar de la nave).
 */
public final class AssistantHud {
    public static final KeyMapping TOGGLE = new KeyMapping("key.create_universal.assistant_hud", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.create_universal");
    private static AssistantHudPayload hud;
    private static long receivedAt;
    private static boolean hidden;

    private AssistantHud() {}

    public static void receive(AssistantHudPayload payload) {
        hud = payload;
        receivedAt = System.currentTimeMillis();
    }

    public static void tick() {
        while (TOGGLE.consumeClick()) {
            hidden = !hidden;
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (hud == null || hidden || mc.options.hideGui || mc.player == null || System.currentTimeMillis() - receivedAt > 3000) {
            return;
        }
        Font font = mc.font;
        int w = 300;
        int x0 = g.guiWidth() / 2 - w / 2;
        int y0 = 14;
        boolean extra = hud.energyCapacity() > 0 || hud.solid() > 0;
        int h = extra ? 50 : 39;
        // Placa de nogal translúcida con filetes de latón y remaches.
        g.fill(x0, y0, x0 + w, y0 + h, 0xD02B1B11);
        g.fill(x0, y0, x0 + w, y0 + 1, CUTheme.BRASS_LIGHT);
        g.fill(x0, y0 + 1, x0 + w, y0 + 2, CUTheme.BRASS_DARK);
        g.fill(x0, y0 + h - 1, x0 + w, y0 + h, CUTheme.BRASS_DARK);
        g.fill(x0 + 2, y0 + 4, x0 + 4, y0 + 6, CUTheme.BRASS);
        g.fill(x0 + w - 4, y0 + 4, x0 + w - 2, y0 + 6, CUTheme.BRASS);

        // Línea 1: estado y destino.
        boolean ready = !hud.status().equals("no_rotation") && !hud.status().equals("not_on_ship") && !hud.status().equals("manual")
                && !hud.status().equals("lost") && !hud.status().equals("not_in_space") && !hud.status().equals("no_engines");
        Component status = Component.translatable("create_universal.assistant.title").append(" · ")
                .append(Component.translatable("create_universal.assistant.status." + hud.status(), 64));
        g.drawString(font, status, x0 + 7, y0 + 5, ready ? CUTheme.VERDIGRIS_LIGHT : CUTheme.AMBER, false);
        if (!hud.target().isEmpty()) {
            Component t = Component.literal("→ ").append(NavClient.targetNameOf(hud.target()));
            if (hud.eta() >= 0) {
                t = t.copy().append(" · " + NavClient.formatTime(hud.eta()));
            }
            g.drawString(font, t, x0 + w - 7 - font.width(t), y0 + 5, CUTheme.GOLD, false);
        }

        // Línea 2: velocidad, motores, aire.
        String speed = String.format(Locale.ROOT, "%.1f b/s", hud.speed());
        g.drawString(font, speed, x0 + 7, y0 + 16, CUTheme.CREAM, false);
        Component engines = Component.translatable("create_universal.assistant.engines", hud.working(), hud.total());
        g.drawString(font, engines, x0 + 80, y0 + 16, hud.working() > 0 ? 0xFFD8C9A6 : CUTheme.VERMILION_LIGHT, false);
        if (hud.cruise()) {
            Component cruise = Component.translatable("create_universal.assistant.cruise");
            g.drawString(font, cruise, x0 + 150, y0 + 16, CUTheme.VIOLET, false);
        }
        Component air = Component.translatable(hud.air() ? "create_universal.assistant.air_ok" : "create_universal.assistant.air_none");
        g.drawString(font, air, x0 + w - 7 - font.width(air), y0 + 16, hud.air() ? CUTheme.VERDIGRIS_LIGHT : CUTheme.VERMILION_LIGHT, false);

        // Línea 3: combustible y casco, como manómetros.
        int fuelPct = hud.fuelCapacity() > 0 ? (int) Math.round(100.0 * hud.fuel() / hud.fuelCapacity()) : -1;
        CUTheme.gauge(g, font, x0 + 7, y0 + 27, 60, Component.translatable("create_universal.assistant.fuel"), fuelPct, CUTheme.AMBER, true);
        CUTheme.gauge(g, font, x0 + 157, y0 + 27, 60, Component.translatable("create_universal.assistant.hull"), hud.hull(),
                CUTheme.VERDIGRIS_LIGHT, true);
        // Línea 4: energía (FE) y combustible sólido, si los hay.
        if (hud.energyCapacity() > 0) {
            CUTheme.gauge(g, font, x0 + 7, y0 + 38, 60, Component.translatable("create_universal.assistant.energy"),
                    (int) Math.round(100.0 * hud.energy() / hud.energyCapacity()), CUTheme.VIOLET, true);
        }
        if (hud.solid() > 0) {
            g.drawString(font, Component.translatable("create_universal.assistant.solid", hud.solid()), x0 + 157, y0 + 38, CUTheme.AMBER, false);
        }
    }
}
