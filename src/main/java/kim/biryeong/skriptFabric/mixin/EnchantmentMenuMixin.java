package kim.biryeong.skriptFabric.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin {

	@Shadow @Final public int[] costs;
	@Shadow @Final public int[] enchantClue;
	@Shadow @Final public int[] levelClue;
	@Shadow @Final private ContainerLevelAccess access;
	@Shadow @Final private net.minecraft.world.Container enchantSlots;

	@Unique
	private Player skript$player;

	/**
	 * Capture the player from the Inventory parameter in the constructor.
	 */
	@Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
			at = @At("RETURN"))
	private void skriptFabric$capturePlayer(int containerId, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
		this.skript$player = inventory.player;
	}

	/**
	 * After the enchantment menu recalculates its offerings (slotsChanged),
	 * dispatch an enchant prepare event.
	 */
	@Inject(method = "slotsChanged", at = @At("RETURN"))
	private void skriptFabric$onSlotsChanged(net.minecraft.world.Container container, CallbackInfo ci) {
		access.execute((level, pos) -> {
			if (!(level instanceof ServerLevel serverLevel)) return;

			ItemStack item = this.enchantSlots.getItem(0);
			if (item.isEmpty()) return;

			// Calculate approximate bookshelf bonus from costs
			int bonus = 0;
			for (int cost : costs) {
				if (cost > 0) bonus = Math.max(bonus, cost);
			}

			ServerPlayer serverPlayer = (skript$player instanceof ServerPlayer sp) ? sp : null;
			SkriptFabricEventBridge.dispatchEnchantPrepare(serverLevel, serverPlayer, item, bonus, costs);
		});
	}

	/**
	 * After a player clicks a button to enchant, dispatch an enchant apply event
	 * with the actual enchantment data from enchantClue/levelClue.
	 */
	@Inject(method = "clickMenuButton", at = @At("RETURN"))
	private void skriptFabric$onClickMenuButton(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValue()) return;
		if (!(player instanceof ServerPlayer serverPlayer)) return;

		ServerLevel level = (ServerLevel) serverPlayer.level();
		ItemStack item = this.enchantSlots.getItem(0);

		int expCost = (id >= 0 && id < costs.length) ? costs[id] : 0;

		// Build the enchantment map from enchantClue/levelClue
		Map<Holder<Enchantment>, Integer> enchantments = new HashMap<>();
		if (id >= 0 && id < enchantClue.length) {
			int clueId = enchantClue[id];
			int clueLevel = (id < levelClue.length) ? levelClue[id] : 1;
			if (clueId >= 0) {
				Registry<Enchantment> reg = level.registryAccess()
						.lookupOrThrow(Registries.ENCHANTMENT);
				Optional<Holder.Reference<Enchantment>> holder = reg.get(clueId);
				holder.ifPresent(ref -> enchantments.put(ref, clueLevel));
			}
		}

		SkriptFabricEventBridge.dispatchEnchantApply(level, serverPlayer, item, enchantments, expCost);
	}

}
