package kim.biryeong.skriptFabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMendingMixin {

	// The second read follows min(modifyDurabilityToRepairFromXp(...), damage).
	// Vanilla uses local 6 for both the durability change and proportional XP consumption.
	@Inject(method = "repairPlayerItems(Lnet/minecraft/server/level/ServerPlayer;I)I",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getDamageValue()I", ordinal = 1),
			cancellable = true)
	private void skript$mend(ServerPlayer player, int experience, CallbackInfoReturnable<Integer> cir,
			@Local(index = 4) ItemStack item, @Local(index = 5) int capacity, @Local(index = 6) LocalIntRef repair) {
		var event = SkriptFabricEventBridge.dispatchMending(player, item, repair.get(), experience);
		int amount = Math.min(event.repairAmount(), item.getDamageValue());
		if (amount <= 0 || capacity <= 0) {
			cir.setReturnValue(experience);
			return;
		}
		// A script can reduce a repair below one XP's worth without fixing the item.
		// Vanilla would recursively select it again with exactly the same XP budget.
		if (amount < repair.get() && (long) amount * experience < capacity) {
			item.setDamageValue(item.getDamageValue() - amount);
			cir.setReturnValue(experience);
			return;
		}
		repair.set(amount);
	}
}
