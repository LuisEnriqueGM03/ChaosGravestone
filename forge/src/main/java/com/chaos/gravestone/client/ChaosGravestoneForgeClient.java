package com.chaos.gravestone.client;
import net.minecraftforge.fml.ModList;
import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.ModParticles;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.TickEvent;
public final class ChaosGravestoneForgeClient {
    private ChaosGravestoneForgeClient() {}
    public static void init() {
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(event ->
            event.registerBlockEntityRenderer(ModBlocks.GRAVESTONE_ENTITY, GravestoneRenderer::new));
        RegisterParticleProvidersEvent.BUS.addListener(event -> {
            event.registerSpriteSet(ModParticles.SKULL, SkullParticle.Provider::gray);
            event.registerSpriteSet(ModParticles.GOLD_SKULL, SkullParticle.Provider::gold);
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
