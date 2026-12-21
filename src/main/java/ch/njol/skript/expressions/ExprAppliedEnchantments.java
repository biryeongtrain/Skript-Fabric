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
import org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo;
import org.skriptlang.skript.bukkit.base.types.EnchantmentTypeClassInfo;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.util.LinkedHashMap;
import java.util.Map;

public class ExprAppliedEnchantments extends SimpleExpression<String> {

	static {
		Skript.registerExpression(ExprAppliedEnchantments.class, String.class, ExpressionType.SIMPLE,
				"[the] applied enchant[ment]s");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.EnchantApply.class);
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
			case SET, ADD, REMOVE, DELETE -> new Class[]{EnchantmentType[].class, String[].class, Enchantment[].class};
			default -> null;
		};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		Object handle = event.handle();
		if (!(handle instanceof FabricEventCompatHandles.EnchantApply apply))
			return;

		Map<Holder<Enchantment>, Integer> enchants = apply.enchantments();
		if (mode == ChangeMode.DELETE) {
			enchants.clear();
			return;
		}
		if (delta == null || delta.length == 0) return;
		var registries = apply.level() != null ? apply.level().registryAccess() : EnchantmentClassInfo.registries(event);
		Map<Holder<Enchantment>, Integer> validated = new LinkedHashMap<>();
		for (Object value : delta) {
			EnchantmentType type = switch (value) {
				case EnchantmentType typed -> typed;
				case Enchantment raw -> new EnchantmentType(raw, 1);
				case String text -> EnchantmentTypeClassInfo.parse(text, registries);
				case null, default -> null;
			};
			if (type == null) return;
			var instance = type.toInstance(registries);
			if (instance == null) return;
			validated.put(instance.enchantment(), instance.level());
		}
		switch (mode) {
			case SET -> {
				enchants.clear();
				enchants.putAll(validated);
			}
			case ADD -> enchants.putAll(validated);
			case REMOVE -> validated.keySet().forEach(enchants::remove);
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
