package com.chaos.gravestone.client;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.chaos.gravestone.block.GravestoneBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import com.chaos.gravestone.mixin.forge.ParticleResourcesInvoker;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.ModList;
import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.ModParticles;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraftforge.event.TickEvent;
public final class ChaosGravestoneForgeClient {
    private static final BlockEntityRendererProvider<GravestoneBlockEntity, GravestoneRenderer.State> GRAVESTONE_RENDERER = GravestoneRenderer::new;
    private ChaosGravestoneForgeClient() {}
    public static void init(BusGroup modBus) {
        // Desde 26.4 los renderers y las partículas son registros del cliente, con el mismo id que su tipo.
        RegisterEvent.getBus(modBus).addListener(event -> {
            event.register(ClientRegistries.BLOCK_ENTITY_RENDERER,
                BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ModBlocks.GRAVESTONE_ENTITY), () -> GRAVESTONE_RENDERER);
            if (event.getRegistryKey().equals(ClientRegistries.PARTICLE_PROVIDER)) {
                Registry<ParticleProvider<?>> registry = event.getVanillaRegistry();
                var providers = (WritableRegistry<ParticleProvider<?>>) registry;
                ParticleResourcesInvoker.chaosgravestone$register(providers, ModParticles.SKULL, SkullParticle.Provider::gray);
                ParticleResourcesInvoker.chaosgravestone$register(providers, ModParticles.GOLD_SKULL, SkullParticle.Provider::gold);
            }
        });
		if (SelfTest.enabled()) {
			if (ModList.isLoaded("ohmega")) {
				SelfTestCompat.bindOhmega();
			}
			TickEvent.ClientTickEvent.Post.BUS.addListener(event -> SelfTest.tick(Minecraft.getInstance()));
			// Simula un mod de revivir: cancela la muerte antes que nadie y deja al jugador con vida.
			LivingDeathEvent.BUS.addListener(Priority.HIGHEST, event -> {
				if (RegressionTest.cancelNextDeath && event.getEntity() instanceof ServerPlayer player) {
					player.setHealth(1.0F);
					return true;
				}
				return false;
			});
		}
    }
}
