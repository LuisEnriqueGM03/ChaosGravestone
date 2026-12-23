package com.chaos.gravestone.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.chaos.gravestone.ChaosGravestone;
import com.chaos.gravestone.GravestoneCompass;
import com.chaos.gravestone.GravestoneVariant;
import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.block.GravestoneBlockEntity;
import com.chaos.gravestone.config.GravestoneConfig;
import com.chaos.gravestone.platform.Services;
import com.chaos.gravestone.storage.ProviderRegistry;
import com.chaos.gravestone.storage.SlotProvider;
import com.chaos.gravestone.storage.StoredEntry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Regresiones de pérdida o descolocado de objetos (parte de SelfTest, solo en desarrollo). Usa muertes
 * reales, así que también comprueba el evento de muerte de cada cargador. Sale en el log como "[regression]".
 */
public final class RegressionTest {

	/** El listener de prueba de cada cargador cancela la siguiente muerte (simula un mod de revivir). */
	public static boolean cancelNextDeath;

	private static final Item[] STACKS = {Items.DIAMOND, Items.EMERALD, Items.BREAD, Items.TORCH, Items.STONE,
			Items.STICK, Items.COAL, Items.STRING, Items.ARROW, Items.BONE};

	/** Un accesorio válido para Ohmega; lo registra la clase de cliente de Forge. */
	public static Item ohmegaItem = Items.DIAMOND;

	private static boolean brokenProvider;
	private static int passed;
	private static int failed;

	private RegressionTest() {}

	public static void run(ServerPlayer p) {
		passed = 0;
		failed = 0;
		try {
			runAll(p);
		} catch (Throwable t) {
			failed++;
			ChaosGravestone.LOGGER.error("[regression] excepción -> FALLO", t);
		} finally {
			brokenProvider = false;
			cancelNextDeath = false;
		}
		ChaosGravestone.LOGGER.info("[regression] resumen ({}): {} OK, {} FALLO", Services.PLATFORM.name(), passed, failed);
	}

	private static void runAll(ServerPlayer p) throws Exception {
		ServerLevel level = p.level();
		BlockPos spot = p.blockPosition().above(40);

		clear(level, spot);

		// Otro mod cancela la muerte. Va primero: tras una muerte, Minecraft ignora el daño hasta que el cliente recarga.
		prepare(p, spot);
		p.getInventory().setItem(0, new ItemStack(Items.GOLDEN_SWORD));
		cancelNextDeath = true;
		p.damageCooldownTime = 0;
		markLoaded(p);
		p.hurtServer(level, p.damageSources().genericKill(), Float.MAX_VALUE);
		cancelNextDeath = false;
		check("muerte cancelada: vivo, con su inventario y sin lápida",
				p.isAlive() && p.getHealth() == 1.0F && p.getInventory().getItem(0).is(Items.GOLDEN_SWORD) && find(level, spot) == null);

		// La siguiente muerte es la única con el flujo completo (hurt): ahí es donde sueltan sus objetos los mods.
		compatTest(p, spot);

		// Una ranura ocupada no descoloca el resto.
		prepare(p, spot);
		for (int i = 0; i < STACKS.length; i++) {
			p.getInventory().setItem(i, new ItemStack(STACKS[i]));
		}
		GravestoneBlockEntity grave = die(p, spot);
		check("ranuras: la muerte crea la lápida con todo", grave != null && grave.getItemCount() == STACKS.length);
		if (grave != null) {
			// Las brújulas pendientes ocupan las primeras ranuras, como al reaparecer; y un objeto ajeno, la 4.
			GravestoneCompass.onRespawn(p);
			p.getInventory().setItem(4, new ItemStack(Items.DIRT));
			grave.restoreTo(p);
			int right = 0;
			for (int i = 0; i < STACKS.length; i++) {
				if (i != 4 && p.getInventory().getItem(i).is(STACKS[i])) {
					right++;
				}
			}
			check("ranuras: 9 de 9 en su sitio [" + right + "]", right == 9);
			check("ranuras: el desplazado no se pierde", p.getInventory().countItem(STACKS[4]) == 1);
			level.removeBlock(grave.getBlockPos(), false);
		}

		// Hundido en lava: a la superficie si está abierta, dentro si está tapada.
		for (boolean covered : new boolean[] {false, true}) {
			fill(level, spot, covered);
			prepare(p, spot);
			p.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
			// La piscina rompe plantas del terreno: no son objetos del jugador.
			clearItems(level, spot);
			grave = die(p, spot);
			String name = covered ? "lava tapada" : "lava abierta";
			check(name + ": hay lápida con el objeto", grave != null && grave.getItemCount() == 1);
			check(name + ": en el sitio esperado", grave != null
					&& grave.getBlockPos().equals(covered ? spot : spot.above(6)));
			check(name + ": nada suelto", level.getEntitiesOfClass(ItemEntity.class, new AABB(spot).inflate(8)).isEmpty());
			if (grave != null) {
				grave.restoreTo(p);
			}
			clear(level, spot);
		}

		// Un provider que falla a medias no pierde lo que ya había sacado.
		if (ProviderRegistry.get("regression") == null) {
			ProviderRegistry.register(new BrokenProvider());
		}
		prepare(p, spot);
		p.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
		brokenProvider = true;
		grave = die(p, spot);
		brokenProvider = false;
		check("provider roto: se guarda lo ya sacado", grave != null && grave.getItemCount() == 2);
		if (grave != null) {
			grave.restoreTo(p);
			level.removeBlock(grave.getBlockPos(), false);
		}

		// La XP va a la lápida (aunque no haya objetos), vuelve al abrirla y cae en orbes si se rompe.
		AABB area = new AABB(spot).inflate(8);
		for (boolean broken : new boolean[] {false, true}) {
			prepare(p, spot);
			level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);
			p.setExperienceLevels(20);
			grave = die(p, spot);
			check("XP: 550 puntos en la lápida [" + (grave == null ? -1 : grave.getStoredXp()) + "]",
					grave != null && grave.getStoredXp() == 550);
			check("XP: sin orbes y jugador a cero", p.experienceLevel == 0
					&& level.getEntitiesOfClass(ExperienceOrb.class, area).isEmpty());
			if (grave == null) {
				continue;
			}
			if (!broken) {
				grave.restoreTo(p);
				check("XP: vuelve entera al abrirla", Math.abs(p.experienceLevel + p.experienceProgress - 20) < 0.05F);
			}
			level.removeBlock(grave.getBlockPos(), false);
			check("XP: orbes solo si se rompe llena [" + broken + "]",
					level.getEntitiesOfClass(ExperienceOrb.class, area).isEmpty() != broken);
		}
		level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);

		boolean immune = true;
		for (GravestoneVariant v : GravestoneVariant.values()) {
			BlockState state = ModBlocks.get(v).defaultBlockState();
			immune &= !WitherBoss.canDestroy(state) && state.is(BlockTags.DRAGON_IMMUNE);
		}
		check("todas las variantes inmunes al Wither y al Dragón", immune);

		configTest();
		prepare(p, spot);
	}

	private static void configTest() throws Exception {
		Path file = Services.PLATFORM.configDir().resolve("chaosgravestone.json");
		byte[] original = Files.exists(file) ? Files.readAllBytes(file) : null;
		String broken = "{ \"unlockAfterMinutes\": 5, \"variant\": ";
		try {
			Files.writeString(file, broken);
			GravestoneConfig.load();
			check("config inválida: el archivo no se toca", Files.readString(file).equals(broken));
			check("config inválida: valores por defecto", GravestoneConfig.get().unlockAfterMinutes == 0);
		} finally {
			if (original != null) {
				Files.write(file, original);
			} else {
				Files.deleteIfExists(file);
			}
			GravestoneConfig.load();
		}
	}

	/** Ranuras con las que se prueba cada mod instalado (las de Trinkets y Curios salen de src/compat/resources). */
	private static final Map<String, List<String>> COMPAT_SLOTS = Map.of(
			"trinkets", List.of("hand/ring#0", "hand/ring#cosmetic#0"),
			"curios", List.of("ring#0", "ring#cosmetic#0"),
			"accessories", List.of("ring#0", "ring#cosmetic#0"),
			"travelersbackpack", List.of("slot#0"),
			"cosmeticarmor", List.of("slot#3"),
			"ohmega", List.of("slot#0"));

	/** Equipa cada mod de accesorios, muere una vez de verdad y comprueba que nada se pierde ni se duplica. */
	private static void compatTest(ServerPlayer p, BlockPos spot) {
		ServerLevel level = p.level();
		prepare(p, spot);
		List<StoredEntry> equipped = new ArrayList<>();
		for (SlotProvider provider : ProviderRegistry.all()) {
			if (provider.id().equals("vanilla") || provider.id().equals("regression")) {
				continue;
			}
			// Vacía lo que hubiera de una prueba anterior.
			provider.capture(p, new ArrayList<>());
			for (String slot : COMPAT_SLOTS.getOrDefault(provider.id(), List.of("slot#0"))) {
				StoredEntry entry = new StoredEntry(provider.id(), slot, compatItem(provider.id()));
				boolean ok = provider.restore(p, entry);
				if (ok) {
					equipped.add(entry);
				}
				// No todas las ranuras tienen hueco cosmético.
				if (ok || !slot.contains("cosmetic#")) {
					check("compat " + provider.id() + ": se equipa en " + slot, ok);
				}
			}
		}
		if (equipped.isEmpty()) {
			return;
		}
		clearItems(level, spot);
		p.damageCooldownTime = 0;
		markLoaded(p);
		p.hurtServer(level, p.damageSources().genericKill(), Float.MAX_VALUE);
		GravestoneBlockEntity grave = find(level, spot);
		check("compat: la lápida guarda los " + equipped.size() + " [" + (grave == null ? -1 : grave.getItemCount()) + "]",
				grave != null && grave.getItemCount() == equipped.size());
		check("compat: nada suelto", clearItems(level, spot) == 0);
		check("compat: ranuras vacías tras morir", captureCompat(p).isEmpty());
		if (grave == null) {
			return;
		}
		p.setHealth(p.getMaxHealth());
		grave.restoreTo(p);
		level.removeBlock(grave.getBlockPos(), false);
		List<StoredEntry> back = captureCompat(p);
		for (StoredEntry entry : equipped) {
			check("compat " + entry.providerId() + ": vuelve a " + entry.slotKey(), back.stream()
					.filter(e -> e.providerId().equals(entry.providerId()) && e.slotKey().equals(entry.slotKey())
							&& e.stack().is(entry.stack().getItem()) && e.stack().getCount() == 1
							&& e.stack().getHoverName().getString().equals("prueba")).count() == 1);
		}
		check("compat: sin duplicados [" + back.size() + "]", back.size() == equipped.size());
	}

	private static List<StoredEntry> captureCompat(ServerPlayer p) {
		List<StoredEntry> out = new ArrayList<>();
		for (SlotProvider provider : ProviderRegistry.all()) {
			if (!provider.id().equals("vanilla")) {
				provider.capture(p, out);
			}
		}
		return out;
	}

	private static ItemStack compatItem(String provider) {
		ItemStack stack = new ItemStack(switch (provider) {
			case "travelersbackpack" -> BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("travelersbackpack", "standard"));
			case "cosmeticarmor" -> Items.DIAMOND_HELMET;
			case "ohmega" -> ohmegaItem;
			default -> Items.DIAMOND;
		});
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("prueba"));
		return stack;
	}

	private static int clearItems(ServerLevel level, BlockPos spot) {
		List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, new AABB(spot).inflate(12));
		items.forEach(ItemEntity::discard);
		return items.size();
	}

	/** Hasta que el cliente avisa de que ha cargado, Minecraft ignora el daño. */
	private static void markLoaded(ServerPlayer p) {
		try {
			java.lang.reflect.Method method = p.connection.getClass().getDeclaredMethod("markClientLoaded");
			method.setAccessible(true);
			method.invoke(p.connection);
			java.lang.reflect.Field waiting = p.connection.getClass().getDeclaredField("waitingForRespawn");
			waiting.setAccessible(true);
			waiting.setBoolean(p.connection, false);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void prepare(ServerPlayer p, BlockPos spot) {
		p.setGameMode(GameType.SURVIVAL);
		p.setHealth(p.getMaxHealth());
		GravestoneCompass.onRespawn(p);
		p.getInventory().clearContent();
		p.setExperienceLevels(0);
		p.setExperiencePoints(0);
		p.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
	}

	/** Muerte real (dispara el evento del cargador) sin pasar por la pantalla de reaparecer. */
	@Nullable
	private static GravestoneBlockEntity die(ServerPlayer p, BlockPos spot) {
		p.die(p.damageSources().genericKill());
		return find(p.level(), spot);
	}

	@Nullable
	private static GravestoneBlockEntity find(ServerLevel level, BlockPos spot) {
		for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-7, -7, -7), spot.offset(7, 7, 7))) {
			if (level.getBlockEntity(pos) instanceof GravestoneBlockEntity grave) {
				return grave;
			}
		}
		return null;
	}

	/** Cubo de lava con paredes de piedra: 5 bloques por encima y por debajo de {@code spot}. */
	private static void fill(ServerLevel level, BlockPos spot, boolean covered) {
		for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-6, -6, -6), spot.offset(6, 6, 6))) {
			int dy = pos.getY() - spot.getY();
			boolean wall = Math.abs(pos.getX() - spot.getX()) == 6 || Math.abs(pos.getZ() - spot.getZ()) == 6 || dy == -6;
			BlockState state = wall || dy == 6 && covered ? Blocks.STONE.defaultBlockState()
					: dy == 6 ? Blocks.AIR.defaultBlockState() : Blocks.LAVA.defaultBlockState();
			level.setBlock(pos, state, 2);
		}
	}

	private static void clear(ServerLevel level, BlockPos spot) {
		for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-6, -6, -6), spot.offset(6, 6, 6))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
		}
	}

	private static void check(String name, boolean ok) {
		if (ok) {
			passed++;
		} else {
			failed++;
		}
		ChaosGravestone.LOGGER.info("[regression] {} -> {}", name, ok ? "OK" : "FALLO");
	}

	/** Saca un objeto y falla con el siguiente. */
	private static final class BrokenProvider implements SlotProvider {

		@Override
		public String id() {
			return "regression";
		}

		@Override
		public void capture(ServerPlayer player, List<StoredEntry> out) {
			if (brokenProvider) {
				out.add(new StoredEntry(id(), "slot#0", new ItemStack(Items.EMERALD)));
				throw new IllegalStateException("fallo simulado");
			}
		}

		@Override
		public boolean restore(ServerPlayer player, StoredEntry entry) {
			return false;
		}
	}
}
