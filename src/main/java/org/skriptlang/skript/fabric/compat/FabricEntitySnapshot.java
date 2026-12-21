package org.skriptlang.skript.fabric.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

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
			if (!entity.save(output)) {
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
		return new FabricEntitySnapshot(data.copy(), entityType);
	}

	/**
	 * Spawns the entity from this snapshot into the given level.
	 */
	public @Nullable Entity spawn(ServerLevel level) {
		CompoundTag spawnData = data.copy();
		if (!spawnData.contains("id")) {
			spawnData.putString("id", EntityType.getKey(entityType).toString());
		}
		ValueInput input = TagValueInput.create(
				ProblemReporter.DISCARDING, level.registryAccess(), spawnData);
		Optional<Entity> opt = EntityType.create(
				input, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false));
		if (opt.isEmpty()) return null;
		Entity entity = opt.get();
		level.addFreshEntity(entity);
		return entity;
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
