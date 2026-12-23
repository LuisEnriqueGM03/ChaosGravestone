package com.chaos.gravestone.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.chaos.gravestone.storage.ProviderRegistry;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;

/**
 * Ohmega suelta los accesorios en LivingDeathEvent, antes de que se cree la lápida y aunque otro mod cancele la
 * muerte después. Si la lápida va a guardarlos no se sueltan aquí: los captura OhmegaProvider.
 * Opcional: si el mod no está, el mixin no se aplica.
 */
@Pseudo
@Mixin(targets = "com.swacky.ohmega.common.dataattachment.AccessoryContainer", remap = false)
public abstract class OhmegaDropsMixin {

	@Inject(method = "onDeath", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private void chaosgravestone$keepForGrave(ServerPlayer player, CallbackInfo ci) {
		// Las mismas condiciones que GravestoneManager.onPlayerDeath: sin lápida, manda Ohmega.
		if (ProviderRegistry.get("ohmega") != null && !player.isSpectator()
				&& !player.server.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
			ci.cancel();
		}
	}
}
