package ch.njol.skript.effects;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Enchant or disenchant items.
 *
 * @name Enchant/Disenchant
 * @type Effect
 * @pattern enchant %itemstacks% with %enchantmenttypes%
 * @pattern disenchant %itemstacks%
 */
public class EffEnchant extends Effect {

	private static final int ENCHANT = 0;
	private static final int DISENCHANT = 1;

	static {
		Skript.registerEffect(EffEnchant.class,
				"enchant %itemstacks% with %enchantmenttypes%",
				"disenchant %itemstacks%"
		);
	}

	private int pattern;
	private @Nullable Expression<?> items;
	private @Nullable Expression<?> enchantments;

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		if (matchedPattern != ENCHANT && matchedPattern != DISENCHANT) return false;
		if (exprs.length == 0 || exprs[0] == null || !ItemStack.class.isAssignableFrom(exprs[0].getReturnType()))
			return false;
		if (matchedPattern == ENCHANT && (exprs.length < 2 || exprs[1] == null
				|| !EnchantmentType.class.isAssignableFrom(exprs[1].getReturnType()))) return false;
		pattern = matchedPattern;
		items = exprs[0];
		enchantments = pattern == ENCHANT ? exprs[1] : null;
		return true;
	}

	@Override
	protected void execute(SkriptEvent event) {
		Object[] stacks = items == null ? null : items.getArray(event);
		if (stacks == null || stacks.length == 0) return;

		List<EnchantmentInstance> resolved = new ArrayList<>();
		if (pattern == ENCHANT) {
			Object[] types = enchantments == null ? null : enchantments.getArray(event);
			if (types == null) return;
			var registries = EnchantmentClassInfo.registries(event);
			for (Object value : types) {
				if (!(value instanceof EnchantmentType type)) continue;
				EnchantmentInstance instance = type.toInstance(registries);
				if (instance != null) resolved.add(instance);
			}
			if (resolved.isEmpty()) return;
		}

		for (Object value : stacks) {
			if (!(value instanceof ItemStack stack) || stack.isEmpty()) continue;
			if (pattern == DISENCHANT) {
				EnchantmentHelper.setEnchantments(stack, ItemEnchantments.EMPTY);
			} else {
				EnchantmentHelper.updateEnchantments(stack, mutable -> {
					for (EnchantmentInstance instance : resolved) mutable.set(instance.enchantment(), instance.level());
				});
			}
		}
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		if (pattern == DISENCHANT) {
			return "disenchant " + (items != null ? items.toString(event, debug) : "");
		}
		return "enchant " + (items != null ? items.toString(event, debug) : "")
				+ " with " + (enchantments != null ? enchantments.toString(event, debug) : "");
	}

}
