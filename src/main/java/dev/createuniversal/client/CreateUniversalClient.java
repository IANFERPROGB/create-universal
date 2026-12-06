package dev.createuniversal.client;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.client.compat.AtmosphericsCompat;
import dev.createuniversal.client.sky.SpaceSkyEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = CreateUniversal.MOD_ID, dist = Dist.CLIENT)
public final class CreateUniversalClient {
    public CreateUniversalClient(IEventBus modBus) {
        dev.createuniversal.client.machines.CUPartials.init();
        // Partículas y efectos del salto interestelar.
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(dev.createuniversal.registry.CUParticles.WARP_SPARK.get(),
                    dev.createuniversal.client.effects.JumpParticles.SparkProvider::new);
            e.registerSpriteSet(dev.createuniversal.registry.CUParticles.JUMP_RING.get(),
                    dev.createuniversal.client.effects.JumpParticles.RingProvider::new);
            e.registerSpriteSet(dev.createuniversal.registry.CUParticles.STAR_STREAK.get(),
                    dev.createuniversal.client.effects.JumpParticles.StreakProvider::new);
        });
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.effects.JumpEffects.class);
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.effects.HyperspaceView.class);
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.effects.JumpTrails.class);
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.ShipResync.class);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerAboveAll(CreateUniversal.id("jump"), dev.createuniversal.client.effects.JumpEffects::render));
        modBus.addListener(CreateUniversalClient::registerDimensionEffects);
        modBus.addListener(PlanetBlockColors::registerBlocks);
        modBus.addListener(PlanetBlockColors::registerItems);
        // Fluidos del salto: la textura del agua de Minecraft teñida con su color.
        modBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent e) -> {
            for (dev.createuniversal.registry.CUFluids.Def def : dev.createuniversal.registry.CUFluids.ALL) {
                e.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
                    @Override
                    public net.minecraft.resources.ResourceLocation getStillTexture() {
                        return net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_still");
                    }

                    @Override
                    public net.minecraft.resources.ResourceLocation getFlowingTexture() {
                        return net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_flow");
                    }

                    @Override
                    public int getTintColor() {
                        return def.tint;
                    }
                }, def.type.get());
            }
        });
        modBus.addListener(CreateUniversalClient::registerShaders);
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.ORBITAL_STABILIZER_BE.get(),
                        dev.createuniversal.client.machines.MachineRenderers.OrbitalStabilizer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.SHIP_ASSISTANT_BE.get(),
                        dev.createuniversal.client.machines.MachineRenderers.ShipAssistant::new));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                        .builder(dev.createuniversal.registry.CUMachines.SHIP_ASSISTANT_BE.get())
                        .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft)
                        .skipVanillaRender(be -> false)
                        .apply()));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.CRUISE_DRIVE_BE.get(),
                        dev.createuniversal.client.machines.MachineRenderers.CruiseDrive::new));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                        .builder(dev.createuniversal.registry.CUMachines.CRUISE_DRIVE_BE.get())
                        .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft)
                        .skipVanillaRender(be -> false)
                        .apply()));
        // Ponder (beta.1, D65): mantener W sobre el asistente, la mesa, el proyector, el estabilizador de gravedad, el motor
        // de crucero o la pechera.
        net.createmod.ponder.foundation.PonderIndex.addPlugin(new dev.createuniversal.client.ponder.CUPonderPlugin());
        // Descripciones con Shift al estilo de Create (beta, D66): todo objeto del mod que tenga texto ".tooltip.summary".
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() -> {
            for (var reg : java.util.List.of(dev.createuniversal.registry.CUBlocks.ITEMS, dev.createuniversal.registry.CUSuit.ITEMS,
                    dev.createuniversal.registry.CUMinerals.ITEMS, dev.createuniversal.registry.CUMachines.ITEMS)) {
                for (var holder : reg.getEntries()) {
                    net.minecraft.world.item.Item item = holder.get();
                    com.simibubi.create.foundation.item.TooltipModifier.REGISTRY.register(item,
                            new com.simibubi.create.foundation.item.ItemDescription.Modifier(item,
                                    net.createmod.catnip.lang.FontHelper.Palette.STANDARD_CREATE));
                }
            }
        }));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) ->
                e.register(dev.createuniversal.client.assistant.AssistantHud.TOGGLE));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) ->
                dev.createuniversal.client.assistant.AssistantHud.tick());
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CHAT, CreateUniversal.id("assistant_hud"),
                        dev.createuniversal.client.assistant.AssistantHud::render));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.GRAVITY_STABILIZER_BE.get(),
                        dev.createuniversal.client.machines.MachineRenderers.GravityStabilizer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.MAP_TABLE_BE.get(),
                        dev.createuniversal.client.nav.MapTableRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(dev.createuniversal.registry.CUMachines.HOLO_PROJECTOR_BE.get(),
                        dev.createuniversal.client.nav.HoloProjectorRenderer::new));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) ->
                dev.createuniversal.space.Gravity.clearClient());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) -> {
            if (e.getEntity() == net.minecraft.client.Minecraft.getInstance().player
                    && e.getEntity() instanceof net.minecraft.client.player.LocalPlayer local) {
                ShipCarry.afterTick(local);
                ShipGravityAnchor.afterTick(local);
            }
        });
        if (net.neoforged.fml.ModList.get().isLoaded("aero_cam_sync")) {
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) ->
                    dev.createuniversal.client.compat.AeroCamSyncCompat.tick());
        }
        // Con Flywheel activo (lo normal) Create dibuja los ejes con su "visual", no con el renderizador de arriba.
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                        .builder(dev.createuniversal.registry.CUMachines.ORBITAL_STABILIZER_BE.get())
                        .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft)
                        .skipVanillaRender(be -> false)
                        .apply()));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                        .builder(dev.createuniversal.registry.CUMachines.GRAVITY_STABILIZER_BE.get())
                        .factory(com.simibubi.create.content.kinetics.base.OrientedRotatingVisual.of(com.simibubi.create.AllPartialModels.SHAFT_HALF))
                        .skipVanillaRender(be -> false)
                        .apply()));
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.sky.SpaceClock.class);
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.sky.RockRenderer.class);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) ->
                dev.createuniversal.client.nav.NavClient.tick());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) ->
                dev.createuniversal.client.compat.XaeroCompat.tick());
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CHAT, CreateUniversal.id("nav_destination"),
                        dev.createuniversal.client.nav.NavClient::renderHud));
        NeoForge.EVENT_BUS.register(AtmosphericsCompat.class);
        NeoForge.EVENT_BUS.register(dev.createuniversal.client.effects.TransitionEffects.class);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerAboveAll(CreateUniversal.id("transition"), dev.createuniversal.client.effects.TransitionEffects::render));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.AIR_LEVEL, CreateUniversal.id("suit_air"),
                        dev.createuniversal.client.effects.SuitAirOverlay::render));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CHAT, CreateUniversal.id("debris_markers"),
                        dev.createuniversal.client.effects.DebrisMarkers::render));
        if (net.neoforged.fml.ModList.get().isLoaded("distanthorizons")) {
            try {
                dev.createuniversal.client.compat.DistantHorizonsCompat.register();
            } catch (LinkageError | RuntimeException e) {
                CreateUniversal.LOGGER.warn("No se pudo enganchar Distant Horizons (¿versión distinta?): seguirá activo en el espacio", e);
            }
        }
    }

    private static void registerShaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        try {
            event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(), CreateUniversal.id("planet"),
                    com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX), dev.createuniversal.client.sky.PlanetRenderer::setShader);
            event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(), CreateUniversal.id("stars"),
                    com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR), dev.createuniversal.client.sky.SpaceSky::setStarShader);
        } catch (java.io.IOException e) {
            CreateUniversal.LOGGER.error("No se pudo cargar el shader de los planetas", e);
        }
    }

    private static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(CreateUniversal.id("space"), new SpaceSkyEffects());
        event.register(CreateUniversal.id("hyperspace"), new dev.createuniversal.client.sky.HyperspaceSkyEffects());
        event.register(CreateUniversal.id("planets"), new dev.createuniversal.client.sky.GeneratedSurfaceSkyEffects());
        for (dev.createuniversal.space.surface.PlanetSurface surface : dev.createuniversal.space.surface.PlanetSurface.ALL) {
            event.register(surface.dimension().location(), new dev.createuniversal.client.sky.SurfaceSkyEffects(surface));
        }
    }
}
