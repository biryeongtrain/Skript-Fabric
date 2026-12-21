package kim.biryeong.skriptFabric.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {

	/**
	 * After a hopper successfully moves an item, dispatch an inventory move event.
	 */
	@Inject(
			method = "ejectItems",
			at = @At("RETURN")
	)
	private static void skriptFabric$onEjectItems(Level level, BlockPos pos, HopperBlockEntity hopper, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValue()) return;
		if (!(level instanceof ServerLevel serverLevel)) return;

		// The hopper is the initiator; it pulls from source and pushes to destination
		// For ejectItems, the hopper is pushing items out
		SkriptFabricEventBridge.dispatchInventoryMove(
				serverLevel,
				ItemStack.EMPTY, // actual item is already moved
				hopper, // source
				null, // destination determined by hopper direction
				hopper  // initiator is the hopper
		);
	}

}
