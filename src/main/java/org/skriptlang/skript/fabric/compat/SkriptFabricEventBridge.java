package org.skriptlang.skript.fabric.compat;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.util.event.EventRegistry;

import java.util.Map;
import java.util.Set;

/**
 * Central dispatch point for Fabric events that map to Skript events.
 * Mixins call these methods to fire events into the Skript event system.
 */
public final class SkriptFabricEventBridge {

	private SkriptFabricEventBridge() {}

	// Enchant events
	public static final EventRegistry<SkriptEvent> ENCHANT_PREPARE = new EventRegistry<>();
	public static final EventRegistry<SkriptEvent> ENCHANT_APPLY = new EventRegistry<>();

	// Mending event
	public static final EventRegistry<SkriptEvent> MENDING = new EventRegistry<>();

	// Inventory move event
	public static final EventRegistry<SkriptEvent> INVENTORY_MOVE = new EventRegistry<>();

	// Chat event
	public static final EventRegistry<SkriptEvent> CHAT = new EventRegistry<>();

	public static void dispatchEnchantPrepare(ServerLevel level, ServerPlayer player, ItemStack item, int bonus, int[] costs) {
		var handle = new FabricEventCompatHandles.EnchantPrepare(level, player, item, bonus, costs);
		var event = new SkriptEvent(handle, level.getServer(), level, player);
		ENCHANT_PREPARE.fire(event);
	}

	public static void dispatchEnchantApply(ServerLevel level, ServerPlayer player, ItemStack item,
											Map<Holder<Enchantment>, Integer> enchantments, int expCost) {
		var handle = new FabricEventCompatHandles.EnchantApply(level, player, item, enchantments, expCost);
		var event = new SkriptEvent(handle, level.getServer(), level, player);
		ENCHANT_APPLY.fire(event);
	}

	public static FabricEventCompatHandles.Mending dispatchMending(ServerPlayer player, ItemStack item, int repairAmount, int orbExperience) {
		var handle = new FabricEventCompatHandles.Mending(player, item, repairAmount, orbExperience);
		var level = player.level();
		var event = new SkriptEvent(handle, level.getServer(), level, player);
		MENDING.fire(event);
		return handle;
	}

	public static void dispatchInventoryMove(ServerLevel level, ItemStack item,
											 @Nullable Container source, @Nullable Container destination,
											 @Nullable Container initiator) {
		var handle = new FabricEventCompatHandles.InventoryMove(level, item, source, destination, initiator);
		var event = new SkriptEvent(handle, level.getServer(), level, null);
		INVENTORY_MOVE.fire(event);
	}

	public static FabricPlayerEventHandles.Chat dispatchChat(ServerPlayer player, String message) {
		var level = player.level();
		var recipients = new java.util.HashSet<>(level.getServer().getPlayerList().getPlayers());
		var handle = new FabricPlayerEventHandles.Chat(player, message, "<%1$s> %2$s", recipients);
		var event = new SkriptEvent(handle, level.getServer(), level, player);
		CHAT.fire(event);
		return handle;
	}

}
