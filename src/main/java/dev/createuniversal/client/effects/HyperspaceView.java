package dev.createuniversal.client.effects;

import dev.createuniversal.network.HyperspacePayload;
import dev.createuniversal.space.CUDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/**
 * Lo que sabe el cliente del viaje por el hiperespacio (1.1.0-alpha.3.6): hacia dónde va el túnel, dónde está la nave y
 * cuánto falta. Con eso {@code HyperspaceSky} dibuja el túnel y {@link JumpTrails} la estela de la nave y los trazos que
 * pasan rozándola; aquí suena el zumbido del viaje.
 */
public final class HyperspaceView {
    private static final Vector3f DIR = new Vector3f(1, 0, 0);
    private static Vec3 shipCenter;
    private static float shipSize = 12.0F;
    private static int ticksLeft = -1;
    private static int total;
    /** Ticks desde que se entró en el hiperespacio (0 fuera). */
    private static int age;
    private static int ticks;

    private HyperspaceView() {}

    public static void onInfo(HyperspacePayload p) {
        Vector3f d = new Vector3f(p.dx(), p.dy(), p.dz());
        if (d.lengthSquared() > 1e-6F) {
            DIR.set(d.normalize());
        }
        shipCenter = new Vec3(p.x(), p.y(), p.z());
        shipSize = Math.max(3.0F, p.size());
        ticksLeft = p.ticksLeft();
        total = p.total();
    }

    public static boolean inHyperspace() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension() == CUDimensions.HYPERSPACE;
    }

    /** Hacia dónde va la nave (unitario). */
    public static Vector3f direction() {
        return new Vector3f(DIR);
    }

    public static Vec3 shipCenter() {
        return shipCenter;
    }

    public static float shipSize() {
        return shipSize;
    }

    /** Segundos de animación (para que todo se mueva aunque el juego esté en pausa no importa: es solo dibujo). */
    public static float seconds(float partialTick) {
        return (ticks + partialTick) / 20.0F;
    }

    /** 0 → 1 en el primer segundo y pico: el túnel se abre. */
    public static float open(float partialTick) {
        return Mth.clamp((age + partialTick) / 25.0F, 0.0F, 1.0F);
    }

    /** 0 → 1 en el último segundo y medio: la boca del túnel se acerca y lo llena todo de luz. */
    public static float exitGlow(float partialTick) {
        if (ticksLeft < 0) {
            return 0.0F;
        }
        return Mth.clamp(1.0F - (ticksLeft - partialTick) / 30.0F, 0.0F, 1.0F);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (!inHyperspace()) {
            age = 0;
            ticksLeft = -1;
            shipCenter = null;
            return;
        }
        age++;
        if (ticksLeft > 0) {
            ticksLeft--;
        }
        if (mc.isPaused()) {
            return;
        }
        // El zumbido del viaje y algún golpe de viento.
        if (age == 1 || age % 70 == 0) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_AMBIENT, 0.5F, 0.9F));
        }
        if (age == 2 || age % 110 == 0) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PORTAL_AMBIENT, 0.55F, 0.35F));
        }
        if (ticksLeft == 25) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.4F));
        }
    }

    /** Un vector unitario perpendicular a {@code d}. */
    public static Vector3f perpendicular(Vector3f d) {
        Vector3f helper = Math.abs(d.y) < 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        return new Vector3f(d).cross(helper).normalize();
    }
}
