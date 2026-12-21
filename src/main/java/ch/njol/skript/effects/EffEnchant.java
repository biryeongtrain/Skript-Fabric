package ch.njol.skript.effects;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.lang.event.SkriptEvent;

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
	private @Nullable Expression<ItemStack> items;
	private @Nullable Expression<EnchantmentType> enchantments;

	@SuppressWarnings("unchecked")
	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		pattern = matchedPattern;
		items = (Expression<ItemStack>) exprs[0];
		if (matchedPattern == ENCHANT) {
			enchantments = (Expression<EnchantmentType>) exprs[1];
		}
		return true;
	}

	@Override
	protected void execute(SkriptEvent event) {
		ItemStack[] stacks = items != null ? items.getArray(event) : null;
		if (stacks == null) return;

		if (pattern == ENCHANT) {
			EnchantmentType[] types = enchantments != null ? enchantments.getArray(event) : null;
			if (types == null) return;

			for (ItemStack stack : stacks) {
				for (EnchantmentType type : types) {
					EnchantmentHelper.updateEnchantments(stack, mutable ->
							mutable.set(Holder.direct(type.enchantment()), type.level())
					);
				}
			}
		} else {
			// DISENCHANT
			for (ItemStack stack : stacks) {
				EnchantmentHelper.setEnchantments(stack, ItemEnchantments.EMPTY);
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
