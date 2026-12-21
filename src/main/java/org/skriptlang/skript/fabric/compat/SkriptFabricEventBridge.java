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

/**
 * Central dispatch point for Fabric events that map to Skript events.
 * Mixins call these methods to fire events into the Skript event system.
 */
public final class SkriptFabricEventBridge {

	private SkriptFabricEventBridge() {}

	private static SkriptEvent context(Object handle, @Nullable ServerLevel level, @Nullable ServerPlayer player) {
		return new SkriptEvent(handle, level != null ? level.getServer() : null, level, player);
	}

	// Enchant events
	public static final EventRegistry<SkriptEvent> ENCHANT_PREPARE = new EventRegistry<>();
	public static final EventRegistry<SkriptEvent> ENCHANT_APPLY = new EventRegistry<>();

	// Mending event
	public static final EventRegistry<SkriptEvent> MENDING = new EventRegistry<>();

	// Inventory move event
	public static final EventRegistry<SkriptEvent> INVENTORY_MOVE = new EventRegistry<>();

	// Chat event
	public static final EventRegistry<SkriptEvent> CHAT = new EventRegistry<>();

	public static FabricEventCompatHandles.EnchantPrepare dispatchEnchantPrepare(ServerLevel level, ServerPlayer player, ItemStack item, int bonus, int[] costs) {
		var handle = new FabricEventCompatHandles.EnchantPrepare(level, player, item, bonus, costs.clone());
		ENCHANT_PREPARE.fire(context(handle, level, player));
		return handle;
	}

	public static FabricEventCompatHandles.EnchantApply dispatchEnchantApply(ServerLevel level, ServerPlayer player, ItemStack item,
											Map<Holder<Enchantment>, Integer> enchantments, int expCost) {
		var handle = new FabricEventCompatHandles.EnchantApply(level, player, item, enchantments, expCost);
		ENCHANT_APPLY.fire(context(handle, level, player));
		return handle;
	}

	public static FabricEventCompatHandles.Mending dispatchMending(ServerPlayer player, ItemStack item, int repairAmount, int orbExperience) {
		var handle = new FabricEventCompatHandles.Mending(player, item, repairAmount, orbExperience);
		MENDING.fire(context(handle, player.level(), player));
		return handle;
	}

	public static void dispatchInventoryMove(ServerLevel level, ItemStack item,
											 @Nullable Container source, @Nullable Container destination,
											 @Nullable Container initiator) {
		var handle = new FabricEventCompatHandles.InventoryMove(level, item, source, destination, initiator);
		INVENTORY_MOVE.fire(context(handle, level, null));
	}

	public static FabricPlayerEventHandles.Chat dispatchChat(ServerPlayer player, String message) {
		var level = player.level();
		var recipients = level.getServer().getPlayerList().getPlayers();
		var handle = new FabricPlayerEventHandles.Chat(player, message, FabricPlayerEventHandles.Chat.DEFAULT_FORMAT, recipients);
		CHAT.fire(context(handle, level, player));
		return handle;
	}

}
