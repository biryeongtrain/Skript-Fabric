package org.skriptlang.skript.bukkit.base.types;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Registers the Enchantment type so strings like "sharpness" can be parsed
 * into Enchantment instances via the dynamic registry.
 */
public final class EnchantmentClassInfo {

	private static @Nullable MinecraftServer serverRef;

	public static void setServer(@Nullable MinecraftServer server) {
		serverRef = server;
	}

	public static void register() {
		ClassInfo<Enchantment> info = new ClassInfo<>(Enchantment.class);
		info.setParser(new ClassInfo.Parser<>() {
			@Override
			public @Nullable Enchantment parse(String input, ParseContext context) {
				MinecraftServer server = serverRef;
				if (server == null) return null;
				Registry<Enchantment> reg = server.registryAccess()
						.lookupOrThrow(Registries.ENCHANTMENT);
				Identifier id = Identifier.tryParse(input.toLowerCase(Locale.ROOT).replace(" ", "_"));
				if (id == null) return null;
				return reg.getOptional(id).orElse(null);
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
