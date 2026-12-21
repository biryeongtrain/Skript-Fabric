package kim.biryeong.skriptFabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {

	@Unique private static final String SKRIPT_INSERT = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;"
			+ "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;"
			+ "Lnet/minecraft/core/Direction;)Lnet/minecraft/world/item/ItemStack;";

	@WrapOperation(method = "ejectItems(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z",
			at = @At(value = "INVOKE", target = SKRIPT_INSERT))
	private static ItemStack skript$push(Container source, Container destination, ItemStack stack, Direction side,
			Operation<ItemStack> insert, @Local(argsOnly = true) Level level, @Local(argsOnly = true) HopperBlockEntity hopper) {
		return skript$move(level, hopper, source, destination, stack, side, insert);
	}

	@WrapOperation(method = "tryTakeInItemFromSlot(Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/world/Container;ILnet/minecraft/core/Direction;)Z",
			at = @At(value = "INVOKE", target = SKRIPT_INSERT))
	private static ItemStack skript$pull(Container source, Container destination, ItemStack stack, Direction side,
			Operation<ItemStack> insert, @Local(argsOnly = true) Hopper hopper) {
		Level level = hopper instanceof BlockEntity block ? block.getLevel()
				: hopper instanceof Entity entity ? entity.level() : null;
		return skript$move(level, hopper, source, destination, stack, side, insert);
	}

	@Unique
	private static ItemStack skript$move(Level level, Hopper hopper, Container source, Container destination,
			ItemStack stack, Direction side, Operation<ItemStack> insert) {
		// Insertion may consume the passed stack in place. Only an empty remainder commits the transfer.
		ItemStack moved = stack.copyWithCount(1);
		ItemStack remainder = insert.call(source, destination, stack, side);
		if (level instanceof ServerLevel serverLevel && !moved.isEmpty() && remainder.isEmpty())
			SkriptFabricEventBridge.dispatchInventoryMove(serverLevel, moved, source, destination, hopper);
		return remainder;
	}
}
