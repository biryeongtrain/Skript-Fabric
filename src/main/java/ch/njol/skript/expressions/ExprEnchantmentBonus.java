package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEnchantmentBonus extends SimpleExpression<Long> {

	static {
		Skript.registerExpression(ExprEnchantmentBonus.class, Long.class, ExpressionType.SIMPLE,
				"[the] enchantment bonus");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.EnchantPrepare.class);
	}

	@Override
	protected Long @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.EnchantPrepare prepare) {
			return new Long[]{(long) prepare.bonus()};
		}
		return null;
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
		return "enchantment bonus";
	}

}
