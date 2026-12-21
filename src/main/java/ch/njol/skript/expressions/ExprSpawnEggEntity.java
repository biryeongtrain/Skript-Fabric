package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.TypedEntityData;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEntitySnapshot;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprSpawnEggEntity extends SimpleExpression<FabricEntitySnapshot> {

	static {
		Skript.registerExpression(ExprSpawnEggEntity.class, FabricEntitySnapshot.class, ExpressionType.PROPERTY,
				"[the] spawn egg entity [snapshot] of %objects%",
				"%objects%'[s] spawn egg entity [snapshot]"
		);
	}

	private Expression<?> items;

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		items = exprs[0];
		return true;
	}

	@Override
	protected FabricEntitySnapshot @Nullable [] get(SkriptEvent event) {
		Object[] objects = items.getArray(event);
		java.util.List<FabricEntitySnapshot> snapshots = new java.util.ArrayList<>();
		for (Object obj : objects) {
			if (obj instanceof ItemStack stack && stack.getItem() instanceof SpawnEggItem) {
				TypedEntityData<EntityType<?>> entityData = stack.get(DataComponents.ENTITY_DATA);
				EntityType<?> type = entityData != null ? entityData.type() : SpawnEggItem.getType(stack);
				if (type == null) {
					continue;
				}
				CompoundTag tag = entityData != null ? entityData.copyTagWithoutId() : new CompoundTag();
				tag.putString("id", EntityType.getKey(type).toString());
				snapshots.add(FabricEntitySnapshot.of(tag, type));
			}
		}
		return snapshots.toArray(new FabricEntitySnapshot[0]);
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		if (mode == ChangeMode.SET)
			return new Class[]{FabricEntitySnapshot.class, Entity.class};
		return null;
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (delta == null || delta.length == 0) return;

		FabricEntitySnapshot snapshot = null;
		if (delta[0] instanceof FabricEntitySnapshot snap) {
			snapshot = snap;
		} else if (delta[0] instanceof Entity entity) {
			snapshot = FabricEntitySnapshot.of(entity);
		}
		if (snapshot == null) return;

		for (Object obj : items.getArray(event)) {
			if (obj instanceof ItemStack stack && stack.getItem() instanceof SpawnEggItem) {
				stack.set(DataComponents.ENTITY_DATA, TypedEntityData.of(snapshot.getEntityType(), snapshot.getData()));
			}
		}
	}

	@Override
	public boolean isSingle() {
		return items.isSingle();
	}

	@Override
	public Class<? extends FabricEntitySnapshot> getReturnType() {
		return FabricEntitySnapshot.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "spawn egg entity of " + items.toString(event, debug);
	}

}
