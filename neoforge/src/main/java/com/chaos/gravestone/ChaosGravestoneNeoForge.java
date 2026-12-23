package com.chaos.gravestone;

import com.chaos.gravestone.compat.CuriosProvider;
import com.chaos.gravestone.compat.TrinketsProvider;
import com.chaos.gravestone.compat.TravelersBackpackProvider;
import com.chaos.gravestone.storage.ProviderRegistry;
import net.neoforged.fml.ModList;
import com.chaos.gravestone.client.ChaosGravestoneClient;
import com.chaos.gravestone.client.ChaosGravestoneNeoForgeClient;
import com.chaos.gravestone.network.TotemSkullPayload;

import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.bus.api.EventPriority;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Entrada de NeoForge: registra todo en RegisterEvent y conecta los eventos con el código común. */
@Mod(ChaosGravestone.MOD_ID)
public class ChaosGravestoneNeoForge {

	public ChaosGravestoneNeoForge(IEventBus modBus, Dist dist) {
		ChaosGravestone.init();
		// Mods de ranuras (opcionales): cada clase solo se carga si su mod está.
		if (ModList.get().isLoaded("curios")) {
			ProviderRegistry.register(new CuriosProvider());
		}
		if (ModList.get().isLoaded("trinkets_updated")) {
			ProviderRegistry.register(new TrinketsProvider());
		}
		if (ModList.get().isLoaded("travelersbackpack")) {
			ProviderRegistry.register(new TravelersBackpackProvider());
		}

		modBus.addListener(RegisterEvent.class, ChaosGravestoneNeoForge::register);
		modBus.addListener(RegisterPayloadHandlersEvent.class, ChaosGravestoneNeoForge::registerPayloads);

		// La lápida se crea aquí, después de que cualquier otro mod haya podido cancelar la muerte.
		GravestoneManager.loaderHandlesDeath = true;
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				GravestoneManager.onPlayerDeath(player);
			}
		});
		NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				GravestoneCompass.onRespawn(player);
			}
		});
		NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> GravestoneCompass.tick(event.getServer()));

        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.block.BreakBlockEvent.class, event -> {
            if (event.getLevel().getBlockEntity(event.getPos()) instanceof com.chaos.gravestone.block.GravestoneBlockEntity grave
                    && !grave.isDecorative() && !grave.isOwner(event.getPlayer())) event.setCanceled(true);
        });
        if (dist.isClient()) {
			ChaosGravestoneNeoForgeClient.init(modBus);
		}
	}

	/** Se dispara una vez por registro; cada llamada solo actúa sobre el suyo. */
	private static void register(RegisterEvent event) {
		event.register(Registries.BLOCK, helper -> ModBlocks.registerBlocks(helper::register));
		event.register(Registries.ITEM, helper -> ModBlocks.registerItems(helper::register));
		event.register(Registries.BLOCK_ENTITY_TYPE, helper -> ModBlocks.registerBlockEntities(helper::register));
		event.register(Registries.RECIPE_SERIALIZER, helper -> ModBlocks.registerRecipeSerializers(helper::register));
		event.register(Registries.CREATIVE_MODE_TAB, helper -> ModBlocks.registerCreativeTabs(helper::register));
		event.register(Registries.PARTICLE_TYPE, helper -> ModParticles.register(helper::register));
	}

	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		// La referencia a la clase de cliente solo se resuelve al recibir el paquete (nunca en un servidor dedicado).
		event.registrar("1").playToClient(TotemSkullPayload.TYPE, TotemSkullPayload.CODEC,
				(payload, context) -> context.enqueueWork(ChaosGravestoneClient::showTotemSkull));
	}
}
