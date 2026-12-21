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
 * Event handles for Fabric events that don't have direct Bukkit equivalents.
 */
public final class FabricEventCompatHandles {

	private FabricEventCompatHandles() {}

	public abstract static class Enchant {
		private final ServerLevel level;
		private final ServerPlayer player;
		private ItemStack item;

		private Enchant(ServerLevel level, ServerPlayer player, ItemStack item) {
			this.level = level;
			this.player = player;
			this.item = item;
		}

		public ServerLevel level() { return level; }
		public ServerPlayer player() { return player; }
		public ItemStack item() { return item; }

		public void setItem(ItemStack replacement) {
			if (replacement != null && !replacement.isEmpty()) item = replacement.copyWithCount(1);
		}
	}

	public static final class EnchantPrepare extends Enchant {
		private final int bonus;
		private final int[] costs;

		public EnchantPrepare(ServerLevel level, ServerPlayer player, ItemStack item, int bonus, int[] costs) {
			super(level, player, item);
			this.bonus = bonus;
			this.costs = costs;
		}

		public int bonus() { return bonus; }
		public int[] costs() { return costs; }
	}

	public static final class EnchantApply extends Enchant {
		private final Map<Holder<Enchantment>, Integer> enchantments;
		private int expLevelCost;
		private boolean costOverridden;

		public EnchantApply(ServerLevel level, ServerPlayer player, ItemStack item,
							Map<Holder<Enchantment>, Integer> enchantments, int expLevelCost) {
			super(level, player, item);
			this.enchantments = enchantments;
			this.expLevelCost = expLevelCost;
		}

		public Map<Holder<Enchantment>, Integer> enchantments() { return enchantments; }
		public int expLevelCost() { return expLevelCost; }
		public boolean costOverridden() { return costOverridden; }

		public void setExpLevelCost(int cost) {
			expLevelCost = cost;
			costOverridden = true;
		}
	}

	/**
	 * Mending event handle.
	 * Dispatched when an experience orb repairs an item via Mending enchantment.
	 */
	public static final class Mending {
		private final ServerPlayer player;
		private final ItemStack item;
		private final int originalRepairAmount;
		private int repairAmount;
		private final int orbExperience;

		public Mending(ServerPlayer player, ItemStack item, int repairAmount, int orbExperience) {
			this.player = player;
			this.item = item;
			this.originalRepairAmount = repairAmount;
			this.repairAmount = repairAmount;
			this.orbExperience = orbExperience;
		}

		public ServerPlayer player() { return player; }
		public ItemStack item() { return item; }
		public int originalRepairAmount() { return originalRepairAmount; }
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
