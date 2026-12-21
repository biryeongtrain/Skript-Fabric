package org.skriptlang.skript.fabric.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Fabric replacement for Bukkit's EntitySnapshot.
 * Stores an entity's NBT data and entity type for later restoration.
 */
public final class FabricEntitySnapshot {

	private final CompoundTag data;
	private final EntityType<?> entityType;

	private FabricEntitySnapshot(CompoundTag data, EntityType<?> entityType) {
		this.data = data;
		this.entityType = entityType;
	}

	/**
	 * Creates a snapshot from an existing entity.
	 */
	public static @Nullable FabricEntitySnapshot of(Entity entity) {
		if (entity.level() instanceof ServerLevel serverLevel) {
			TagValueOutput output = TagValueOutput.createWithContext(
					ProblemReporter.DISCARDING, serverLevel.registryAccess());
			if (!entity.save(output) && (!entity.isPassenger() || !entity.saveAsPassenger(output))) {
				return null;
			}
			return new FabricEntitySnapshot(output.buildResult(), entity.getType());
		}
		return null;
	}

	/**
	 * Creates a snapshot from raw NBT data and an entity type.
	 */
	public static FabricEntitySnapshot of(CompoundTag data, EntityType<?> entityType) {
		CompoundTag copy = data.copy();
		copy.putString("id", EntityType.getKey(entityType).toString());
		return new FabricEntitySnapshot(copy, entityType);
	}

	/**
	 * Spawns the entity from this snapshot into the given level.
	 */
	public @Nullable Entity spawn(ServerLevel level) {
		Entity entity = EntityType.loadEntityRecursive(copyForSpawn(false), level,
				new EntitySpawnRequest(EntitySpawnReason.LOAD, false), EntityProcessor.NOP);
		return entity != null && level.tryAddFreshEntityWithPassengers(entity) ? entity : null;
	}

	public CompoundTag copyForSpawnEgg() {
		return copyForSpawn(true);
	}

	private CompoundTag copyForSpawn(boolean egg) {
		CompoundTag copy = data.copy();
		sanitize(copy, egg);
		return copy;
	}

	private static void sanitize(CompoundTag tag, boolean egg) {
		tag.remove("UUID");
		if (egg) {
			tag.remove("Pos");
			tag.remove("Motion");
			tag.remove("Rotation");
		}
		for (var passenger : tag.getListOrEmpty("Passengers")) {
			if (passenger instanceof CompoundTag child) sanitize(child, egg);
		}
	}

	/**
	 * Returns a copy of the stored NBT data.
	 */
	public CompoundTag getData() {
		return data.copy();
	}

	/**
	 * Returns the entity type of this snapshot.
	 */
	public EntityType<?> getEntityType() {
		return entityType;
	}

	@Override
	public String toString() {
		return "EntitySnapshot[" + EntityType.getKey(entityType) + "]";
	}

}
