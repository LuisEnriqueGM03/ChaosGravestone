package com.chaos.gravestone.compat;

import com.chaos.gravestone.storage.FixedSlotsProvider;
import com.swacky.ohmega.api.AccessoryHelper;
import com.swacky.ohmega.api.event.EquipContext;
import com.swacky.ohmega.config.OhmegaConfig;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Ranuras de accesorio de Ohmega. Respeta su opción de conservar los accesorios al morir. */
public final class OhmegaProvider extends FixedSlotsProvider {

	public static final String ID = "ohmega";

	@Override
	public String id() {
		return ID;
	}

	@Override
	protected boolean keepsOnDeath(ServerPlayer player) {
		return OhmegaConfig.Server.keepAccessoriesBehaviour().name().equals("ALWAYS_ON");
	}

	@Override
	protected int size(ServerPlayer player) {
		return AccessoryHelper.getContainer(player).getSlots();
	}

	@Override
	protected ItemStack get(ServerPlayer player, int slot) {
		return AccessoryHelper.getContainer(player).getStackInSlot(slot);
	}

	@Override
	protected void set(ServerPlayer player, int slot, ItemStack stack) {
		AccessoryHelper.getContainer(player).setStackInSlot(player, slot, stack, EquipContext.GENERIC);
	}
}
