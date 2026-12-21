package org.skriptlang.skript.fabric.compat;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo;
import org.skriptlang.skript.lang.event.SkriptEvent;

/** Retain the registry key of parsed enchantments across registry changes. */
public record EnchantmentType(Enchantment enchantment, int level, Holder.@Nullable Reference<Enchantment> holder) {

	public EnchantmentType(Enchantment enchantment, int level) {
		this(enchantment, level, null);
	}

	public EnchantmentType(Holder.Reference<Enchantment> holder, int level) {
		this(holder.value(), level, holder);
	}

	public @Nullable EnchantmentInstance toInstance() {
		return toInstance(EnchantmentClassInfo.registries(SkriptEvent.EMPTY));
	}

	public @Nullable EnchantmentInstance toInstance(HolderLookup.@Nullable Provider provider) {
		if (enchantment == null || level < 1 || level > Enchantment.MAX_LEVEL) return null;
		Holder.Reference<Enchantment> resolved = holder;
		if (provider != null) {
			var lookup = provider.lookup(Registries.ENCHANTMENT).orElse(null);
			if (lookup == null) return null;
			if (holder != null) {
				resolved = lookup.get(holder.key()).orElse(null);
			} else if (lookup instanceof Registry<Enchantment> registry) {
				resolved = registry.getResourceKey(enchantment).flatMap(registry::get).orElse(null);
			} else {
				resolved = lookup.listElements().filter(ref -> ref.isBound() && ref.value() == enchantment)
						.findFirst().orElse(null);
			}
		}
		return resolved != null && resolved.isBound() ? new EnchantmentInstance(resolved, level) : null;
	}
}
