package org.skriptlang.skript.fabric.compat;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Event handle records for Fabric events that don't have direct Bukkit equivalents.
 */
public final class FabricEventCompatHandles {

	private FabricEventCompatHandles() {}

	/**
	 * Enchantment prepare event handle.
	 * Dispatched when a player places an item in an enchanting table.
	 */
	public record EnchantPrepare(
			ServerLevel level,
			ServerPlayer player,
			ItemStack item,
			int bonus,
			int[] costs
	) {}

	/**
	 * Enchantment apply event handle.
	 * Dispatched when a player selects an enchantment in the enchanting table.
	 */
	public static final class EnchantApply {
		private final ServerLevel level;
		private final ServerPlayer player;
		private final ItemStack item;
		private final Map<Holder<Enchantment>, Integer> enchantments;
		private int expLevelCost;

		public EnchantApply(ServerLevel level, ServerPlayer player, ItemStack item,
							Map<Holder<Enchantment>, Integer> enchantments, int expLevelCost) {
			this.level = level;
			this.player = player;
			this.item = item;
			this.enchantments = enchantments;
			this.expLevelCost = expLevelCost;
		}

		public ServerLevel level() { return level; }
		public ServerPlayer player() { return player; }
		public ItemStack item() { return item; }
		public Map<Holder<Enchantment>, Integer> enchantments() { return enchantments; }
		public int expLevelCost() { return expLevelCost; }
		public void setExpLevelCost(int cost) { this.expLevelCost = cost; }
	}

	/**
	 * Mending event handle.
	 * Dispatched when an experience orb repairs an item via Mending enchantment.
	 */
	public static final class Mending {
		private final ServerPlayer player;
		private final ItemStack item;
		private int repairAmount;
		private final int orbExperience;

		public Mending(ServerPlayer player, ItemStack item, int repairAmount, int orbExperience) {
			this.player = player;
			this.item = item;
			this.repairAmount = repairAmount;
			this.orbExperience = orbExperience;
		}

		public ServerPlayer player() { return player; }
		public ItemStack item() { return item; }
		public int repairAmount() { return repairAmount; }
		public void setRepairAmount(int amount) { this.repairAmount = amount; }
		public int orbExperience() { return orbExperience; }
	}

	/**
	 * Inventory item move event handle.
	 * Dispatched when a hopper moves an item between inventories.
	 */
	public record InventoryMove(
			ServerLevel level,
			ItemStack item,
			@Nullable Container source,
			@Nullable Container destination,
			@Nullable Container initiator
	) {}

}
