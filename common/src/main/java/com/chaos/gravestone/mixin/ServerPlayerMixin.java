package com.chaos.gravestone.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.chaos.gravestone.GravestoneManager;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

	/**
	 * Fabric: aquí se crea la lápida (los mods que evitan la muerte ya actuaron antes, en
	 * ALLOW_DEATH). NeoForge y Forge la crean en LivingDeathEvent para respetar a quien la cancele.
	 */
	@Inject(method = "die", at = @At("HEAD"))
	private void chaosgravestone$onDie(DamageSource source, CallbackInfo ci) {
		if (!GravestoneManager.loaderHandlesDeath) {
			GravestoneManager.onPlayerDeath((ServerPlayer) (Object) this);
		}
	}
}
