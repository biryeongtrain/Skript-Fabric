package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.util.Map;

public class ExprAppliedEnchantments extends SimpleExpression<String> {

	static {
		Skript.registerExpression(ExprAppliedEnchantments.class, String.class, ExpressionType.SIMPLE,
				"[the] applied enchant[ment]s");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return true;
	}

	@Override
	protected String @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.EnchantApply apply))
			return null;

		return apply.enchantments().entrySet().stream()
				.map(entry -> {
					String name = entry.getKey().getRegisteredName();
					int level = entry.getValue();
					return name + " " + level;
				})
				.toArray(String[]::new);
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		return switch (mode) {
			case SET, ADD, REMOVE, DELETE -> new Class[]{String[].class};
			default -> null;
		};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.EnchantApply apply))
			return;

		Map<Holder<Enchantment>, Integer> enchants = apply.enchantments();
		switch (mode) {
			case DELETE -> enchants.clear();
			case SET -> {
				enchants.clear();
				// Enchantment parsing would be needed for SET/ADD/REMOVE
				// This is a simplified version - full implementation would need
				// an enchantment type parser
			}
		}
	}

	@Override
	public boolean isSingle() {
		return false;
	}

	@Override
	public Class<? extends String> getReturnType() {
		return String.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "applied enchantments";
	}

}
