package com.chaos.gravestone.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.chaos.gravestone.block.GravestoneBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.ModParticles;

import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.bus.api.EventPriority;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.ParticleResources;

/** Parte de cliente de NeoForge: renderer de la lápida, partículas y aguja de las brújulas. */
public final class ChaosGravestoneNeoForgeClient {
	private static final BlockEntityRendererProvider<GravestoneBlockEntity, GravestoneRenderer.State> GRAVESTONE_RENDERER = GravestoneRenderer::new;

	private ChaosGravestoneNeoForgeClient() {}

	public static void init(IEventBus modBus) {
		// Desde 26.4 los renderers y las partículas son registros del cliente, con el mismo id que su tipo.
		modBus.addListener(RegisterEvent.class, event -> {
			event.register(ClientRegistries.BLOCK_ENTITY_RENDERER,
					BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ModBlocks.GRAVESTONE_ENTITY), () -> GRAVESTONE_RENDERER);
			event.register(ClientRegistries.PARTICLE_PROVIDER, BuiltInRegistries.PARTICLE_TYPE.getKey(ModParticles.SKULL),
					() -> ParticleResources.instantiateSpriteParticleRegistration(ModParticles.SKULL, SkullParticle.Provider::gray));
			event.register(ClientRegistries.PARTICLE_PROVIDER, BuiltInRegistries.PARTICLE_TYPE.getKey(ModParticles.GOLD_SKULL),
					() -> ParticleResources.instantiateSpriteParticleRegistration(ModParticles.GOLD_SKULL, SkullParticle.Provider::gold));
		});

		if (SelfTest.enabled()) {
			NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> SelfTest.tick(Minecraft.getInstance()));
			// Simula un mod de revivir: cancela la muerte antes que nadie y deja al jugador con vida.
			NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDeathEvent.class, event -> {
				if (RegressionTest.cancelNextDeath && event.getEntity() instanceof ServerPlayer player) {
					player.setHealth(1.0F);
					event.setCanceled(true);
				}
			});
		}
	}
}
