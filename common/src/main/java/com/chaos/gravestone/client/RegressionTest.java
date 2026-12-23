package com.chaos.gravestone.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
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

	private static boolean brokenProvider;
	private static int passed;
	private static int failed;

	private RegressionTest() {}

	/** {@code true} si todo pasó (los GameTest de Forge y NeoForge fallan si no). */
	public static boolean run(ServerPlayer p) {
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
		return failed == 0;
	}

	private static void runAll(ServerPlayer p) throws Exception {
		ServerLevel level = p.serverLevel();
		BlockPos spot = p.blockPosition().above(40);

		clear(level, spot);

		// Otro mod cancela la muerte. Va primero: tras una muerte, Minecraft ignora el daño hasta que el cliente recarga.
		prepare(p, spot);
		p.getInventory().setItem(0, new ItemStack(Items.GOLDEN_SWORD));
		cancelNextDeath = true;
		p.invulnerableTime = 0;
		p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
		cancelNextDeath = false;
		check("muerte cancelada: vivo, con su inventario y sin lápida",
				p.isAlive() && p.getHealth() == 1.0F && p.getInventory().getItem(0).is(Items.GOLDEN_SWORD) && find(level, spot) == null);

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

	private static void prepare(ServerPlayer p, BlockPos spot) {
		p.setGameMode(GameType.SURVIVAL);
		p.setHealth(p.getMaxHealth());
		GravestoneCompass.onRespawn(p);
		p.getInventory().clearContent();
		p.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
	}

	/** Muerte real (dispara el evento del cargador) sin pasar por la pantalla de reaparecer. */
	@Nullable
	private static GravestoneBlockEntity die(ServerPlayer p, BlockPos spot) {
		p.die(p.damageSources().genericKill());
		return find(p.serverLevel(), spot);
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
