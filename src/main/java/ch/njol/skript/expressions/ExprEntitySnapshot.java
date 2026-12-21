package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEntitySnapshot;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEntitySnapshot extends SimpleExpression<FabricEntitySnapshot> {

	static {
		Skript.registerExpression(ExprEntitySnapshot.class, FabricEntitySnapshot.class, ExpressionType.PROPERTY,
				"[the] entity snapshot[s] of %objects%",
				"%objects%'[s] entity snapshot[s]"
		);
	}

	private Expression<?> entities;

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		entities = exprs[0];
		// Players cannot have snapshots (upstream behavior)
		if (ServerPlayer.class.isAssignableFrom(entities.getReturnType())) {
			Skript.error("One or more listed entities can not return an entity snapshot.");
			return false;
		}
		return true;
	}

	@Override
	protected FabricEntitySnapshot @Nullable [] get(SkriptEvent event) {
		Object[] objects = entities.getArray(event);
		java.util.List<FabricEntitySnapshot> snapshots = new java.util.ArrayList<>();
		for (Object obj : objects) {
			if (obj instanceof Entity entity && !(entity instanceof ServerPlayer)) {
				FabricEntitySnapshot snapshot = FabricEntitySnapshot.of(entity);
				if (snapshot != null)
					snapshots.add(snapshot);
			}
		}
		return snapshots.toArray(new FabricEntitySnapshot[0]);
	}

	@Override
	public boolean isSingle() {
		return entities.isSingle();
	}

	@Override
	public Class<? extends FabricEntitySnapshot> getReturnType() {
		return FabricEntitySnapshot.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "entity snapshot of " + entities.toString(event, debug);
	}

}
