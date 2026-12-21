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

/**
 * Returns the enchantment cost offers in an enchant prepare event.
 * In Fabric, we return the costs array (int[]) as Long[] since there's no
 * EnchantmentOffer class like in Bukkit.
 */
public class ExprEnchantmentOffer extends SimpleExpression<Long> {

	static {
		Skript.registerExpression(ExprEnchantmentOffer.class, Long.class, ExpressionType.SIMPLE,
				"[all [of]] [the] enchant[ment] offer[s]",
				"enchant[ment] offer[s] %numbers%",
				"[the] %number%(st|nd|rd|th) enchant[ment] offer"
		);
	}

	private @Nullable Expression<?> offerNumber;
	private boolean all;

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		if (matchedPattern == 0) {
			all = true;
		} else {
			if (exprs.length == 0 || exprs[0] == null) return false;
			offerNumber = exprs[0];
			all = false;
		}
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.EnchantPrepare.class);
	}

	@Override
	protected Long @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.EnchantPrepare prepare))
			return null;

		int[] costs = prepare.costs();
		if (all) {
			Long[] result = new Long[costs.length];
			for (int i = 0; i < costs.length; i++) {
				result[i] = (long) costs[i];
			}
			return result;
		}

		if (offerNumber == null)
			return new Long[0];

		if (offerNumber.isSingle()) {
			if (!(offerNumber.getSingle(event) instanceof Number num)) return new Long[0];
			int index = num.intValue();
			if (index < 1 || index > costs.length) return new Long[0];
			return new Long[]{(long) costs[index - 1]};
		}

		java.util.List<Long> offers = new java.util.ArrayList<>();
		for (Object value : offerNumber.getArray(event)) {
			if (!(value instanceof Number n)) continue;
			int i = n.intValue();
			if (i >= 1 && i <= costs.length) {
				offers.add((long) costs[i - 1]);
			}
		}
		return offers.toArray(new Long[0]);
	}

	@Override
	public boolean isSingle() {
		return !all && offerNumber != null && offerNumber.isSingle();
	}

	@Override
	public Class<? extends Long> getReturnType() {
		return Long.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return all ? "the enchantment offers" : "enchantment offer(s) " + (offerNumber != null ? offerNumber.toString(event, debug) : "");
	}

}
