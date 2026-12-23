package com.chaos.gravestone.client;

import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.ModParticles;
import com.chaos.gravestone.network.TotemSkullPayload;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.server.level.ServerPlayer;
import com.chaos.gravestone.block.GravestoneBlockEntity;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class ChaosGravestoneFabricClient implements ClientModInitializer {

	private static final BlockEntityRendererProvider<GravestoneBlockEntity, GravestoneRenderer.State> GRAVESTONE_RENDERER = GravestoneRenderer::new;

	@Override
	public void onInitializeClient() {
		// Desde 26.4 los renderers son un registro del cliente, con el mismo id que su tipo.
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
				BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ModBlocks.GRAVESTONE_ENTITY), GRAVESTONE_RENDERER);
		ParticleProviderRegistry.getInstance().register(ModParticles.SKULL, SkullParticle.Provider::gray);
		ParticleProviderRegistry.getInstance().register(ModParticles.GOLD_SKULL, SkullParticle.Provider::gold);
		ClientPlayNetworking.registerGlobalReceiver(TotemSkullPayload.TYPE, (payload, context) ->
				context.client().execute(ChaosGravestoneClient::showTotemSkull));

		if (SelfTest.enabled()) {
			ClientTickEvents.END_CLIENT_TICK.register(SelfTest::tick);
			// Simula un mod de revivir: cancela la muerte y deja al jugador con vida.
			ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
				if (RegressionTest.cancelNextDeath && entity instanceof ServerPlayer) {
					entity.setHealth(1.0F);
					return false;
				}
				return true;
			});
		}
	}
}
