package kim.biryeong.skriptFabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMendingMixin {

	@Shadow
	public abstract int getValue();

	/**
	 * Intercept when a player touches an experience orb to dispatch mending events.
	 */
	@Inject(method = "playerTouch", at = @At("HEAD"))
	private void skriptFabric$onPlayerTouch(Player player, CallbackInfo ci) {
		if (!(player instanceof ServerPlayer serverPlayer)) return;

		int orbValue = getValue();
		// Check all equipment slots for mending items
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = player.getItemBySlot(slot);
			if (stack.isEmpty() || !stack.isDamaged()) continue;

			// Check if item has mending enchantment
			boolean hasMending = stack.getEnchantments().entrySet().stream()
					.anyMatch(entry -> entry.getKey().is(Enchantments.MENDING));
			if (hasMending) {
				int repairAmount = Math.min(orbValue * 2, stack.getDamageValue());
				SkriptFabricEventBridge.dispatchMending(serverPlayer, stack, repairAmount, orbValue);
				break; // Only one item gets mended per orb
			}
		}
	}

}
