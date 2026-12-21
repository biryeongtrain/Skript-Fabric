package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEnchantingExpCost extends SimpleExpression<Long> {

	static {
		Skript.registerExpression(ExprEnchantingExpCost.class, Long.class, ExpressionType.SIMPLE,
				"[the] [displayed] ([e]xp[erience]|enchanting) cost");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.EnchantApply.class);
	}

	@Override
	protected Long @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.EnchantApply apply) {
			return new Long[]{(long) apply.expLevelCost()};
		}
		return null;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		return switch (mode) {
			case SET, ADD, REMOVE -> new Class[]{Number.class};
			default -> null;
		};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (delta == null || delta.length == 0 || !(delta[0] instanceof Number number)) return;
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.EnchantApply apply)) return;

		int cost = number.intValue();
		switch (mode) {
			case SET -> apply.setExpLevelCost(cost);
			case ADD -> apply.setExpLevelCost(apply.expLevelCost() + cost);
			case REMOVE -> apply.setExpLevelCost(apply.expLevelCost() - cost);
		}
	}

	@Override
	public boolean isSingle() {
		return true;
	}

	@Override
	public Class<? extends Long> getReturnType() {
		return Long.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "the displayed cost of enchanting";
	}

}
