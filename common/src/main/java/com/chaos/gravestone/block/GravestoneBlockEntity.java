package com.chaos.gravestone.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.chaos.gravestone.ChaosGravestone;
import com.chaos.gravestone.GravestoneCompass;
import com.chaos.gravestone.ModBlocks;
import com.chaos.gravestone.config.GravestoneConfig;
import com.chaos.gravestone.storage.ProviderRegistry;
import com.chaos.gravestone.storage.SlotProvider;
import com.chaos.gravestone.storage.StoredEntry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class GravestoneBlockEntity extends BlockEntity {

	private UUID graveId = UUID.randomUUID();
	private UUID owner;
	private String ownerName = "";
	/** Tiempo de juego al morir (para el desbloqueo). */
	private long deathTime;
	/** Fecha real al morir, en milisegundos (para el grabado). */
	private long deathMillis;
	/** Día del mundo en el que murió. */
	private long deathDay;
	@Nullable
	private Component deathCause;
	/** Número de objetos; en el cliente sustituye a {@link #entries}, que no se sincroniza. */
	private int itemCount;
	/** Puntos de experiencia guardados; se devuelven al abrirla o caen como orbes si se rompe. */
	private int storedXp;
	private final List<StoredEntry> entries = new ArrayList<>();

	public GravestoneBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.GRAVESTONE_ENTITY, pos, state);
	}

	public void init(ServerPlayer player, List<StoredEntry> contents, Component cause, int xp) {
		this.owner = player.getUUID();
		this.ownerName = player.getGameProfile().name();
		this.deathTime = player.level().getGameTime();
		this.deathMillis = System.currentTimeMillis();
		this.deathDay = player.level().getOverworldClockTime() / 24000L + 1;
		this.deathCause = cause;
		this.entries.clear();
		this.entries.addAll(contents);
		this.itemCount = contents.size();
		this.storedXp = xp;
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	public UUID getGraveId() {
		return graveId;
	}

	/** Colocada a mano (sin muerte detrás). Usa el nombre porque es lo que también llega al cliente. */
	public boolean isDecorative() {
		return ownerName.isEmpty();
	}

	/** El dueño de la tumba; el UUID también se sincroniza para que el cliente prediga el picado. */
	public boolean isOwner(Player player) {
		return owner != null && owner.equals(player.getUUID());
	}

	public String getOwnerName() {
		return ownerName;
	}

	public long getDeathMillis() {
		return deathMillis;
	}

	public long getDeathDay() {
		return deathDay;
	}

	@Nullable
	public Component getDeathCause() {
		return deathCause;
	}

	public int getItemCount() {
		return itemCount;
	}

	public int getStoredXp() {
		return storedXp;
	}

	public boolean canOpen(Player player) {
		GravestoneConfig cfg = GravestoneConfig.get();
		if (!cfg.protectedByOwner || owner == null || owner.equals(player.getUUID())) {
			return true;
		}
		if (cfg.opsCanOpen && player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
			return true;
		}
		return cfg.unlockAfterMinutes > 0
				&& level != null
				&& level.getGameTime() - deathTime >= cfg.unlockAfterMinutes * 60L * 20L;
	}

	/** Devuelve cada objeto a su ranura; lo que no cabe va al inventario y, si no, al suelo. */
	public void restoreTo(ServerPlayer player) {
		// Antes de nada: al reaparecer su brújula pudo ocupar la ranura de alguno de los objetos.
		GravestoneCompass.removeFrom(player, graveId);
		List<ItemStack> displaced = new ArrayList<>();
		for (StoredEntry entry : entries) {
			SlotProvider provider = ProviderRegistry.get(entry.providerId());
			boolean placed = false;
			if (provider != null) {
				try {
					placed = provider.restore(player, entry);
				} catch (Throwable t) {
					ChaosGravestone.LOGGER.error("Fallo al restaurar con {}", entry.providerId(), t);
				}
			}
			if (!placed) {
				displaced.add(entry.stack().copy());
			}
		}
		// Al final: si se repartieran sobre la marcha ocuparían la ranura de objetos aún por colocar.
		displaced.forEach(stack -> giveOrDrop(player, stack));
		entries.clear();
		itemCount = 0;
		if (storedXp > 0) {
			player.giveExperiencePoints(storedXp);
			storedXp = 0;
		}
		setChanged();
	}

	/** Suelta todo el contenido en el mundo (lápida rota o provider ausente). */
	public void dropAll() {
		if (level == null || level.isClientSide()) {
			return;
		}
		for (StoredEntry entry : entries) {
			Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
					worldPosition.getZ() + 0.5, entry.stack().copy());
		}
		entries.clear();
		itemCount = 0;
		if (storedXp > 0 && level instanceof ServerLevel serverLevel) {
			ExperienceOrb.award(serverLevel, Vec3.atCenterOf(worldPosition), storedXp);
			storedXp = 0;
		}
	}

	private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack) && !stack.isEmpty()) {
			player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
		}
	}


    private void saveDisplay(net.minecraft.world.level.storage.ValueOutput output) {
        output.storeNullable("owner", net.minecraft.core.UUIDUtil.CODEC, owner);
        output.store("graveId", net.minecraft.core.UUIDUtil.CODEC, graveId);
        output.putString("ownerName", ownerName);
        output.putLong("deathMillis", deathMillis);
        output.putLong("deathDay", deathDay);
        output.putInt("itemCount", itemCount);
        output.storeNullable("deathCause", net.minecraft.network.chat.ComponentSerialization.CODEC, deathCause);
    }
    @Override
    protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        saveDisplay(output);
        output.putLong("deathTime", deathTime);
        output.putInt("storedXp", storedXp);
        output.store("entries", StoredEntry.CODEC.listOf(), entries);
    }
    @Override
    protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        graveId = input.read("graveId", net.minecraft.core.UUIDUtil.CODEC).orElse(graveId);
        ownerName = input.getStringOr("ownerName", "");
        deathTime = input.getLongOr("deathTime", 0L);
        storedXp = input.getIntOr("storedXp", 0);
        deathMillis = input.getLongOr("deathMillis", 0L);
        deathDay = input.getLongOr("deathDay", 0L);
        deathCause = input.read("deathCause", net.minecraft.network.chat.ComponentSerialization.CODEC).orElse(null);
        entries.clear();
        input.read("entries", StoredEntry.CODEC.listOf()).ifPresent(entries::addAll);
        itemCount = input.getIntOr("itemCount", entries.size());
    }
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, registries);
        saveDisplay(output);
        return output.buildResult();
    }
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        dropAll();
        super.preRemoveSideEffects(pos, state);
    }
}
