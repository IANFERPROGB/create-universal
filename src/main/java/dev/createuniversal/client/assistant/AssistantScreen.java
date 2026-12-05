package dev.createuniversal.client.assistant;

import dev.createuniversal.client.ui.CUTheme;
import dev.createuniversal.network.AssistantInfoPayload;
import dev.createuniversal.network.AssistantMarkPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/**
 * Pantalla del Asistente de nave (alpha.12, D61): lo que ha encontrado en la nave (propulsores por tipo y dirección, si
 * funcionan aquí, combustible y masa) y la lista de "Otros" (bloques que parecen motores y no conoce), donde cada tipo se
 * puede marcar como motor.
 */
public class AssistantScreen extends Screen {
    private AssistantInfoPayload info;
    private int scroll;

    private AssistantScreen(AssistantInfoPayload info) {
        super(Component.translatable("block.create_universal.ship_assistant"));
        this.info = info;
    }

    /** Llega la ficha: abre la pantalla o, si ya está abierta para ese asistente, la actualiza. */
    public static void receive(AssistantInfoPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AssistantScreen s && s.info.pos().equals(payload.pos())) {
            s.info = payload;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new AssistantScreen(payload));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() {
        return width / 2 - 160;
    }

    private int othersTop() {
        return 46 + Math.max(1, info.engines().size()) * 11 + 30 + (info.energyCapacity() > 0 || info.solid() > 0 ? 11 : 0);
    }

    @Override
    protected void init() {
        String dest = dev.createuniversal.client.nav.NavClient.destination();
        if (info.piloting()) {
            addRenderableWidget(CUTheme.button(Component.translatable("create_universal.assistant.stop"),
                    b -> PacketDistributor.sendToServer(new dev.createuniversal.network.AssistantCommandPayload(info.pos(), false, "", 0, 0, 0)),
                    width / 2 - 100, height - 52, 200, 20));
        } else {
            Component label = dest != null
                    ? Component.translatable("create_universal.assistant.go", dev.createuniversal.client.nav.NavClient.targetNameOf(dest))
                    : Component.translatable("create_universal.assistant.go_none");
            Button go = CUTheme.button(label, b -> {
                net.minecraft.world.phys.Vec3 p = dev.createuniversal.client.nav.NavClient.targetPosition(dest);
                if (p != null) {
                    PacketDistributor.sendToServer(new dev.createuniversal.network.AssistantCommandPayload(info.pos(), true, dest, p.x, p.y, p.z));
                }
            }, width / 2 - 100, height - 52, 200, 20);
            go.active = dest != null && info.gyroReady() && !info.engines().isEmpty();
            addRenderableWidget(go);
            Button explore = CUTheme.button(Component.translatable("create_universal.assistant.explore"),
                    b -> PacketDistributor.sendToServer(new dev.createuniversal.network.AssistantCommandPayload(info.pos(), true,
                            dev.createuniversal.registry.ShipAssistantBlockEntity.EXPLORE, 0, 0, 0)),
                    width / 2 - 100, height - 74, 200, 20);
            explore.active = info.gyroReady() && !info.engines().isEmpty();
            addRenderableWidget(explore);
        }
        // Velocidad máxima del piloto: − y + a los lados del texto.
        addRenderableWidget(CUTheme.button(Component.literal("−"), b -> PacketDistributor.sendToServer(
                new dev.createuniversal.network.AssistantCommandPayload(info.pos(), false, "speed:-1", 0, 0, 0)),
                width / 2 - 100, height - 96, 20, 20));
        addRenderableWidget(CUTheme.button(Component.literal("+"), b -> PacketDistributor.sendToServer(
                new dev.createuniversal.network.AssistantCommandPayload(info.pos(), false, "speed:1", 0, 0, 0)),
                width / 2 + 80, height - 96, 20, 20));
        int y = othersTop() + 12;
        for (int i = scroll; i < info.others().size() && y < height - 120; i++) {
            AssistantInfoPayload.OtherRow o = info.others().get(i);
            Component label = Component.translatable(o.marked() ? "create_universal.assistant.marked" : "create_universal.assistant.unmarked");
            addRenderableWidget(CUTheme.button(label, b -> PacketDistributor.sendToServer(new AssistantMarkPayload(info.pos(), o.block())),
                    left() + 230, y - 2, 90, 14));
            y += 16;
        }
        addRenderableWidget(CUTheme.button(Component.translatable("gui.done"), b -> onClose(), width / 2 - 50, height - 28, 100, 20));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int max = Math.max(0, info.others().size() - 1);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
        rebuildWidgets();
        return true;
    }

    /** La hoja de pergamino va en el fondo: así los botones quedan encima. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        CUTheme.parchment(g, width / 2 - 178, 4, width / 2 + 178, height - 4);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left();
        CUTheme.plaque(g, font, title, width / 2, 9);
        Component gyro = Component.translatable(info.gyroReady() ? "create_universal.assistant.gyro_ready" : "create_universal.assistant.gyro_off", 64);
        CUTheme.ink(g, font, gyro, width / 2 - font.width(gyro) / 2, 26, info.gyroReady() ? CUTheme.VERDIGRIS : CUTheme.VERMILION);

        int y = 38;
        CUTheme.ink(g, font, Component.translatable("create_universal.assistant.engines_title"), x, y, CUTheme.INK);
        CUTheme.rule(g, x, x + 320, y + 9);
        y += 12;
        if (info.engines().isEmpty()) {
            CUTheme.ink(g, font, Component.translatable("create_universal.assistant.no_engines"), x + 8, y, CUTheme.VERMILION);
            y += 11;
        }
        for (AssistantInfoPayload.EngineRow e : info.engines()) {
            Component line = Component.literal(e.count() + " × ")
                    .append(Component.translatable("create_universal.assistant.kind." + e.kind()))
                    .append(" — ").append(Component.translatable("create_universal.assistant.push", Component.translatable(
                            "create_universal.assistant.dir." + e.push())));
            int color = e.efficiency() >= 100 ? CUTheme.INK : e.efficiency() > 0 ? 0xFF9A5B12 : CUTheme.VERMILION;
            CUTheme.ink(g, font, line, x + 8, y, color);
            String eff = e.efficiency() + "%" + (e.active() ? " ●" : "");
            CUTheme.ink(g, font, eff, x + 320 - font.width(eff), y, e.active() ? CUTheme.VERDIGRIS : color);
            y += 11;
        }
        y += 4;
        String fuel = info.fuelCapacity() > 0
                ? String.format(Locale.ROOT, "%,d / %,d mB", info.fuel(), info.fuelCapacity()) : "—";
        CUTheme.ink(g, font, Component.translatable("create_universal.assistant.fuel_line", fuel,
                String.format(Locale.ROOT, "%.1f", info.mass() / 1000.0)), x, y, CUTheme.INK_SOFT);
        if (info.energyCapacity() > 0 || info.solid() > 0) {
            y += 11;
            String energy = info.energyCapacity() > 0 ? String.format(Locale.ROOT, "%,d / %,d FE", info.energy(), info.energyCapacity()) : "—";
            CUTheme.ink(g, font, Component.translatable("create_universal.assistant.energy_line", energy, info.solid()), x, y, CUTheme.INK_SOFT);
        }

        int oy = othersTop();
        CUTheme.ink(g, font, Component.translatable("create_universal.assistant.others_title"), x, oy, CUTheme.INK);
        CUTheme.rule(g, x, x + 320, oy + 9);
        oy += 12;
        if (info.others().isEmpty()) {
            CUTheme.ink(g, font, Component.translatable("create_universal.assistant.no_others"), x + 8, oy, CUTheme.INK_FAINT);
        }
        for (int i = scroll; i < info.others().size() && oy < height - 120; i++) {
            AssistantInfoPayload.OtherRow o = info.others().get(i);
            ResourceLocation id = ResourceLocation.tryParse(o.block());
            Component name = id != null && BuiltInRegistries.BLOCK.containsKey(id)
                    ? BuiltInRegistries.BLOCK.get(id).getName() : Component.literal(o.block());
            CUTheme.ink(g, font, Component.literal(o.count() + " × ").append(name), x + 8, oy + 1, o.marked() ? CUTheme.VERDIGRIS : CUTheme.INK);
            oy += 16;
        }
        centered(g, Component.translatable("create_universal.assistant.others_help"), height - 120, CUTheme.INK_FAINT);
        centered(g, Component.translatable("create_universal.assistant.max_speed", info.maxSpeed()), height - 90, CUTheme.INK);
        // Por qué no se puede encender el piloto (si no se puede).
        if (!info.piloting()) {
            String why = !info.gyroReady() ? "create_universal.assistant.why.gyro" : info.engines().isEmpty() ? "create_universal.assistant.why.engines"
                    : dev.createuniversal.client.nav.NavClient.destination() == null ? "create_universal.assistant.why.destination" : null;
            if (why != null) {
                centered(g, Component.translatable(why, 64), height - 108, CUTheme.VERMILION);
            }
        }
    }

    private void centered(GuiGraphics g, Component text, int y, int color) {
        CUTheme.ink(g, font, text, width / 2 - font.width(text) / 2, y, color);
    }
}
