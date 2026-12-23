package com.chaos.gravestone;

import com.chaos.gravestone.compat.OhmegaProvider;
import com.chaos.gravestone.storage.ProviderRegistry;
import net.minecraftforge.fml.ModList;
import com.chaos.gravestone.client.ChaosGravestoneForgeClient;

import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

/** Entrada de Forge: registra todo en RegisterEvent y conecta los eventos con el código común. */
@Mod(ChaosGravestone.MOD_ID)
public class ChaosGravestoneForge {

    public ChaosGravestoneForge(FMLJavaModLoadingContext context) {
        ChaosGravestone.init();
		// Mods de ranuras (opcionales): cada clase solo se carga si su mod está.
		if (ModList.isLoaded("ohmega")) {
			ProviderRegistry.register(new OhmegaProvider());
		}
        ForgeNetwork.register();
        RegisterEvent.getBus(context.getModBusGroup()).addListener(ChaosGravestoneForge::register);
		// La lápida se crea aquí, después de que cualquier otro mod haya podido cancelar la muerte.
		GravestoneManager.loaderHandlesDeath = true;
		LivingDeathEvent.BUS.addListener(Priority.LOWEST, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				GravestoneManager.onPlayerDeath(player);
			}
		});
        PlayerEvent.PlayerRespawnEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) GravestoneCompass.onRespawn(player);
        });
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> GravestoneCompass.tick(event.server()));
        net.minecraftforge.event.level.BlockEvent.BreakEvent.BUS.addListener(event ->
            event.getLevel().getBlockEntity(event.getPos()) instanceof com.chaos.gravestone.block.GravestoneBlockEntity grave
                && !grave.isDecorative() && !grave.isOwner(event.getPlayer()));
        if (FMLEnvironment.dist == Dist.CLIENT) ChaosGravestoneForgeClient.init(context.getModBusGroup());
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
}
