package dev.createuniversal.registry;

import dev.createuniversal.CreateUniversal;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Partículas propias del salto interestelar (1.1.0-alpha.3.3), dibujadas en {@code client.effects.JumpParticles}:
 * <ul>
 *   <li>{@link #WARP_SPARK}: chispa que va de cian a violeta y se encoge mientras cae en espiral al motor.</li>
 *   <li>{@link #JUMP_RING}: onda de choque que crece y se apaga (la velocidad X que se le da es su tamaño final).</li>
 *   <li>{@link #STAR_STREAK}: estela de luz estirada en la dirección en que va.</li>
 * </ul>
 */
public final class CUParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, CreateUniversal.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> WARP_SPARK = PARTICLES.register("warp_spark",
            () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> JUMP_RING = PARTICLES.register("jump_ring",
            () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STAR_STREAK = PARTICLES.register("star_streak",
            () -> new SimpleParticleType(true));

    private CUParticles() {}

    public static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
