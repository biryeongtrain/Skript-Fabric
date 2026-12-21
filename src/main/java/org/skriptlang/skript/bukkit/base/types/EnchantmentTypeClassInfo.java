package org.skriptlang.skript.bukkit.base.types;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.lang.event.SkriptEvent;

public final class EnchantmentTypeClassInfo {

	public static @Nullable EnchantmentType parse(String input, HolderLookup.@Nullable Provider provider) {
		String name = input.trim();
		if (name.isEmpty()) return null;
		int level = 1;
		int lastSpace = name.lastIndexOf(' ');
		if (lastSpace > 0) {
			try {
				level = Integer.parseInt(name.substring(lastSpace + 1));
				name = name.substring(0, lastSpace).trim();
			} catch (NumberFormatException ignored) {
				// Multi-word enchantment name with no level.
			}
		}
		if (level < 1 || level > Enchantment.MAX_LEVEL) return null;
		var holder = EnchantmentClassInfo.parseHolder(name, provider);
		return holder == null ? null : new EnchantmentType(holder, level);
	}

	public static void register() {
		ClassInfo<EnchantmentType> info = new ClassInfo<>(EnchantmentType.class);
		info.setParser(new ClassInfo.Parser<>() {
			@Override
			public @Nullable EnchantmentType parse(String input, ParseContext context) {
				return EnchantmentTypeClassInfo.parse(input, EnchantmentClassInfo.registries(SkriptEvent.EMPTY));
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
