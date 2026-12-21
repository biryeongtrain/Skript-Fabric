package org.skriptlang.skript.fabric;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bootstrap class that force-initializes all Skript expression, condition, and event classes.
 * This ensures their static registration blocks execute during mod initialization.
 */
public final class SkriptFabricBootstrap {

	private static final Logger LOGGER = LoggerFactory.getLogger("skript-fabric-bootstrap");

	private SkriptFabricBootstrap() {}

	public static void initialize() {
		LOGGER.info("Initializing Skript-Fabric syntax registrations...");

		// ClassInfo registrations (order matters: enchantment before enchantmenttype)
		org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo.register();
		org.skriptlang.skript.bukkit.base.types.EnchantmentTypeClassInfo.register();

		// Lane A: Properties
		forceInitialize(org.skriptlang.skript.common.properties.expressions.PropExprValueOf.class);
		forceInitialize(org.skriptlang.skript.common.properties.conditions.PropCondContains.class);

		// Lane B: Metadata
		forceInitialize(ch.njol.skript.expressions.ExprMetadata.class);

		// Lane C: Entity Snapshots
		forceInitialize(ch.njol.skript.expressions.ExprEntitySnapshot.class);
		forceInitialize(ch.njol.skript.expressions.ExprSpawnEggEntity.class);

		// Lane D: Enchantment expressions
		forceInitialize(ch.njol.skript.expressions.ExprEnchantItem.class);
		forceInitialize(ch.njol.skript.expressions.ExprEnchantmentBonus.class);
		forceInitialize(ch.njol.skript.expressions.ExprEnchantmentOffer.class);
		forceInitialize(ch.njol.skript.expressions.ExprAppliedEnchantments.class);
		forceInitialize(ch.njol.skript.expressions.ExprEnchantingExpCost.class);

		// Lane D2: Enchantment effect
		forceInitialize(ch.njol.skript.effects.EffEnchant.class);

		// Lane E: Mending
		forceInitialize(ch.njol.skript.expressions.ExprMendingRepairAmount.class);

		// Lane F: Inventory move initiator
		forceInitialize(ch.njol.skript.expressions.ExprEvtInitiator.class);

		// Lane G: Chat
		forceInitialize(ch.njol.skript.expressions.ExprChatRecipients.class);
		forceInitialize(ch.njol.skript.expressions.ExprChatFormat.class);

		LOGGER.info("Skript-Fabric syntax registrations complete.");
	}

	private static void forceInitialize(Class<?> clazz) {
		try {
			Class.forName(clazz.getName(), true, clazz.getClassLoader());
		} catch (ClassNotFoundException e) {
			LOGGER.error("Failed to initialize class: {}", clazz.getName(), e);
		}
	}

}
