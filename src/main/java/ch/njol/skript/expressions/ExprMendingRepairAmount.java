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

public class ExprMendingRepairAmount extends SimpleExpression<Long> {

	static {
		Skript.registerExpression(ExprMendingRepairAmount.class, Long.class, ExpressionType.SIMPLE,
				"[the] [mending] repair amount");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.Mending.class);
	}

	@Override
	protected Long @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.Mending mending) {
			return new Long[]{(long) mending.repairAmount()};
		}
		return null;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		return switch (mode) {
			case SET, ADD, REMOVE, RESET -> new Class[]{Number.class};
			default -> null;
		};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.Mending mending)) return;

		if (mode == ChangeMode.RESET) {
			mending.setRepairAmount(mending.originalRepairAmount());
			return;
		}
		if (delta == null || delta.length == 0 || !(delta[0] instanceof Number number)) return;
		int amount = number.intValue();
		switch (mode) {
			case SET -> mending.setRepairAmount(amount);
			case ADD -> mending.setRepairAmount(mending.repairAmount() + amount);
			case REMOVE -> mending.setRepairAmount(mending.repairAmount() - amount);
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
		return "the mending repair amount";
	}

}
