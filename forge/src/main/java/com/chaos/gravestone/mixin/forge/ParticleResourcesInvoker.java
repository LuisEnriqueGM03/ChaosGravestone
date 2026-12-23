package com.chaos.gravestone.mixin.forge;

import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Forge 26.4 no ofrece un evento para partículas con sprites: se usa el registro del propio juego. */
@Mixin(ParticleResources.class)
public interface ParticleResourcesInvoker {

	@Invoker("register")
	static <T extends ParticleOptions> void chaosgravestone$register(WritableRegistry<ParticleProvider<?>> registry,
			ParticleType<T> type, ParticleResources.SpriteParticleRegistration<T> provider) {
		throw new AssertionError();
	}
}
