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
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprMendingRepairAmount extends SimpleExpression<Long> {

	static {
		Skript.registerExpression(ExprMendingRepairAmount.class, Long.class, ExpressionType.SIMPLE,
				"[the] [mending] repair amount");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return true;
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

		int newLevel = delta != null ? ((Number) delta[0]).intValue() : 0;
		switch (mode) {
			case SET -> mending.setRepairAmount(newLevel);
			case ADD -> mending.setRepairAmount(mending.repairAmount() + newLevel);
			case REMOVE -> mending.setRepairAmount(mending.repairAmount() - newLevel);
			case RESET -> {
				int repairAmount = mending.orbExperience() * 2;
				int itemDamage = mending.item().getDamageValue();
				mending.setRepairAmount(Math.min(itemDamage, repairAmount));
			}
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
