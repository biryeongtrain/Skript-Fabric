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

import java.util.function.Function;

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
				FabricEntitySnapshot snapshot = read(stack);
				if (snapshot != null) snapshots.add(snapshot);
			}
		}
		return snapshots.toArray(new FabricEntitySnapshot[0]);
	}

	private static @Nullable FabricEntitySnapshot read(ItemStack stack) {
		TypedEntityData<EntityType<?>> data = stack.get(DataComponents.ENTITY_DATA);
		EntityType<?> type = data != null ? data.type() : SpawnEggItem.getType(stack);
		if (type == null) return null;
		return FabricEntitySnapshot.of(data != null ? data.copyTagWithoutId() : new CompoundTag(), type);
	}

	private static @Nullable FabricEntitySnapshot snapshotOf(@Nullable Object value) {
		if (value instanceof FabricEntitySnapshot snapshot) return snapshot;
		return value instanceof Entity entity ? FabricEntitySnapshot.of(entity) : null;
	}

	private static void write(ItemStack stack, FabricEntitySnapshot snapshot) {
		stack.set(DataComponents.ENTITY_DATA, TypedEntityData.of(snapshot.getEntityType(), snapshot.copyForSpawnEgg()));
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		if (mode == ChangeMode.SET)
			return new Class[]{FabricEntitySnapshot.class, Entity.class};
		return null;
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (mode != ChangeMode.SET || delta == null || delta.length == 0) return;
		FabricEntitySnapshot snapshot = snapshotOf(delta[0]);
		if (snapshot == null) return;
		for (Object obj : items.getArray(event)) {
			if (obj instanceof ItemStack stack && stack.getItem() instanceof SpawnEggItem) write(stack, snapshot);
		}
	}

	@Override
	public <R> void changeInPlace(SkriptEvent event, Function<FabricEntitySnapshot, R> changeFunction, boolean getAll) {
		for (Object obj : getAll ? items.getAll(event) : items.getArray(event)) {
			if (!(obj instanceof ItemStack stack && stack.getItem() instanceof SpawnEggItem)) continue;
			FabricEntitySnapshot current = read(stack);
			if (current == null) continue;
			FabricEntitySnapshot next = snapshotOf(changeFunction.apply(current));
			if (next != null) write(stack, next);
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
