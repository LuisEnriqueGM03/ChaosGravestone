package com.chaos.gravestone.compat;

import java.util.List;
import java.util.Map;

import com.chaos.gravestone.GravestoneCompass;
import com.chaos.gravestone.storage.SlotProvider;
import com.chaos.gravestone.storage.StoredEntry;

import eu.pb4.trinkets.api.TrinketDropRule;
import eu.pb4.trinkets.api.TrinketInventory;
import eu.pb4.trinkets.api.TrinketsApi;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Ranuras de Trinkets Updated (la continuación de Trinkets en 26.x). Clave: "grupo/ranura#índice" o
 * "grupo/ranura#cosmetic#índice". Respeta las reglas de caída de Trinkets.
 */
public final class TrinketsProvider implements SlotProvider {

	public static final String ID = "trinkets";
	private static final String COSMETIC = "cosmetic#";

	@Override
	public String id() {
		return ID;
	}

	@Override
	public void capture(ServerPlayer player, List<StoredEntry> out) {
		for (Map.Entry<String, Map<String, TrinketInventory>> group : TrinketsApi.getAttachment(player).getInventory().entrySet()) {
			for (Map.Entry<String, TrinketInventory> slot : group.getValue().entrySet()) {
				String key = group.getKey() + "/" + slot.getKey() + "#";
				for (int i = 0; i < slot.getValue().getContainerSize(); i++) {
					capture(player, slot.getValue(), i, false, key, out);
					capture(player, slot.getValue(), i, true, key, out);
				}
			}
		}
	}

	private static void capture(ServerPlayer player, TrinketInventory inv, int index, boolean cosmetic, String key,
			List<StoredEntry> out) {
		ItemStack stack = get(inv, index, cosmetic);
		if (stack.isEmpty()) {
			return;
		}
		// La API ya resuelve la regla del objeto, la de otros mods, la de la ranura y la maldición.
		TrinketDropRule rule = TrinketsApi.getDropRule(stack,
				cosmetic ? inv.getOrCreateCosmeticSlotAccess(index) : inv.getOrCreateSlotAccess(index), player, false);
		if (rule == TrinketDropRule.KEEP) {
			return;
		}
		set(inv, index, cosmetic, ItemStack.EMPTY);
		if (rule == TrinketDropRule.DESTROY) {
			return;
		}
		// Una brújula de lápida en una ranura de accesorio vuelve al reaparecer, como en vanilla.
		if (GravestoneCompass.read(stack).isPresent()) {
			GravestoneCompass.addPending(player, stack);
			return;
		}
		out.add(new StoredEntry(ID, key + (cosmetic ? COSMETIC : "") + index, stack));
	}

	private static ItemStack get(TrinketInventory inv, int index, boolean cosmetic) {
		return cosmetic ? inv.getCosmeticItem(index) : inv.getItem(index);
	}

	private static void set(TrinketInventory inv, int index, boolean cosmetic, ItemStack stack) {
		if (cosmetic) {
			inv.setCosmeticItem(index, stack);
		} else {
			inv.setItem(index, stack);
		}
	}

	@Override
	public boolean restore(ServerPlayer player, StoredEntry entry) {
		String key = entry.slotKey();
		int slash = key.indexOf('/');
		int hash = key.indexOf('#');
		if (slash < 0 || hash < slash) {
			return false;
		}
		String rest = key.substring(hash + 1);
		boolean cosmetic = rest.startsWith(COSMETIC);
		int index;
		try {
			index = Integer.parseInt(cosmetic ? rest.substring(COSMETIC.length()) : rest);
		} catch (NumberFormatException e) {
			return false;
		}
		Map<String, TrinketInventory> slots = TrinketsApi.getAttachment(player).getInventory().get(key.substring(0, slash));
		TrinketInventory inv = slots == null ? null : slots.get(key.substring(slash + 1, hash));
		if (inv == null || index < 0 || index >= inv.getContainerSize() || !get(inv, index, cosmetic).isEmpty()) {
			return false;
		}
		set(inv, index, cosmetic, entry.stack().copy());
		return !get(inv, index, cosmetic).isEmpty();
	}
}
