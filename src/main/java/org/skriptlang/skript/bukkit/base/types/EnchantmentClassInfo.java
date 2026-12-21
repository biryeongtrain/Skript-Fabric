package org.skriptlang.skript.bukkit.base.types;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.util.Locale;

public final class EnchantmentClassInfo {

	private static volatile @Nullable HolderLookup.Provider registries;

	public static void setServer(@Nullable MinecraftServer server) {
		setRegistries(server == null ? null : server.registryAccess());
	}

	public static void setRegistries(HolderLookup.@Nullable Provider provider) {
		registries = provider;
	}

	public static HolderLookup.@Nullable Provider registries(SkriptEvent event) {
		if (event.level() != null) return event.level().registryAccess();
		if (event.server() != null) return event.server().registryAccess();
		return registries;
	}

	public static Holder.@Nullable Reference<Enchantment> parseHolder(String input, HolderLookup.@Nullable Provider provider) {
		if (provider == null) return null;
		Identifier id = Identifier.tryParse(input.trim().toLowerCase(Locale.ROOT).replace(' ', '_'));
		if (id == null) return null;
		return provider.lookup(Registries.ENCHANTMENT)
				.flatMap(registry -> registry.get(ResourceKey.create(Registries.ENCHANTMENT, id)))
				.filter(Holder::isBound).orElse(null);
	}

	public static void register() {
		ClassInfo<Enchantment> info = new ClassInfo<>(Enchantment.class);
		info.setParser(new ClassInfo.Parser<>() {
			@Override
			public @Nullable Enchantment parse(String input, ParseContext context) {
				var holder = parseHolder(input, registries);
				return holder == null ? null : holder.value();
			}

			@Override
			public boolean canParse(ParseContext context) {
				return context == ParseContext.DEFAULT || context == ParseContext.CONFIG;
			}
		});
		Classes.registerClassInfo(info);
	}

	private EnchantmentClassInfo() {}
}
