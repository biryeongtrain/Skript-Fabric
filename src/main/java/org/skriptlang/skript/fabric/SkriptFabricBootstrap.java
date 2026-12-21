package org.skriptlang.skript.fabric;

import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.arithmetic.Arithmetics;
import org.skriptlang.skript.lang.arithmetic.Operation;
import org.skriptlang.skript.lang.arithmetic.Operator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bootstrap class that force-initializes all Skript expression, condition, and event classes.
 * This ensures their static registration blocks execute during mod initialization.
 */
public final class SkriptFabricBootstrap {

	private static final Logger LOGGER = LoggerFactory.getLogger("skript-fabric-bootstrap");

	private static boolean numbersRegistered;

	private SkriptFabricBootstrap() {}

	public static synchronized void initialize() {
		LOGGER.info("Initializing Skript-Fabric syntax registrations...");

		if (!numbersRegistered) {
			registerNumber(Long.class, 0L, Long::sum, (a, b) -> a - b);
			registerNumber(Integer.class, 0, Integer::sum, (a, b) -> a - b);
			registerNumber(Double.class, 0.0, Double::sum, (a, b) -> a - b);
			registerNumber(Number.class, 0L, (a, b) -> calculate(a, b, true), (a, b) -> calculate(a, b, false));
			numbersRegistered = true;
		}
		FabricScriptEvent.register();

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

	private static Number calculate(Number a, Number b, boolean add) {
		// Avoid losing precision when adding an Integer to a Long (or vice versa).
		if ((a instanceof Integer || a instanceof Long) && (b instanceof Integer || b instanceof Long))
			return add ? a.longValue() + b.longValue() : a.longValue() - b.longValue();
		return add ? a.doubleValue() + b.doubleValue() : a.doubleValue() - b.doubleValue();
	}

	private static <T extends Number> void registerNumber(Class<T> type, T zero,
			Operation<T, T, T> add, Operation<T, T, T> subtract) {
		if (!Arithmetics.exactOperationExists(Operator.ADDITION, type, type))
			Arithmetics.registerOperation(Operator.ADDITION, type, add);
		if (!Arithmetics.exactOperationExists(Operator.SUBTRACTION, type, type))
			Arithmetics.registerOperation(Operator.SUBTRACTION, type, subtract);
		Arithmetics.registerDefaultValue(type, () -> zero);
	}

	private static void forceInitialize(Class<?> clazz) {
		try {
			Class.forName(clazz.getName(), true, clazz.getClassLoader());
		} catch (ClassNotFoundException e) {
			LOGGER.error("Failed to initialize class: {}", clazz.getName(), e);
		}
	}

}
