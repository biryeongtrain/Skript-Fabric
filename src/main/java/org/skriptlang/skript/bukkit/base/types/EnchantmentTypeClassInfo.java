package org.skriptlang.skript.bukkit.base.types;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.EnchantmentType;

/**
 * Registers the EnchantmentType type so strings like "sharpness 5" can be parsed.
 * Delegates enchantment name parsing to the Enchantment ClassInfo parser.
 * If no level is specified, defaults to 1.
 */
public final class EnchantmentTypeClassInfo {

	public static void register() {
		ClassInfo<EnchantmentType> info = new ClassInfo<>(EnchantmentType.class);
		info.setParser(new ClassInfo.Parser<>() {
			@Override
			public @Nullable EnchantmentType parse(String input, ParseContext context) {
				String trimmed = input.trim();
				if (trimmed.isEmpty()) return null;

				// Try to split off trailing number as level
				String enchantName = trimmed;
				int level = 1;

				int lastSpace = trimmed.lastIndexOf(' ');
				if (lastSpace > 0) {
					String possibleLevel = trimmed.substring(lastSpace + 1);
					try {
						level = Integer.parseInt(possibleLevel);
						enchantName = trimmed.substring(0, lastSpace).trim();
					} catch (NumberFormatException ignored) {
						// Entire string is the enchantment name, level stays 1
					}
				}

				if (level < 1) level = 1;

				Enchantment enchantment = Classes.parse(enchantName, Enchantment.class, ParseContext.DEFAULT);
				if (enchantment == null) return null;

				return new EnchantmentType(enchantment, level);
			}

			@Override
			public boolean canParse(ParseContext context) {
				return context == ParseContext.DEFAULT || context == ParseContext.CONFIG;
			}
		});
		Classes.registerClassInfo(info);
	}

	private EnchantmentTypeClassInfo() {}
}
