package kim.biryeong.skriptFabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin {

	@Unique private static final String SKRIPT_PREPARE = "lambda$slotsChanged$0(Lnet/minecraft/world/item/ItemStack;"
			+ "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V";
	@Unique private static final String SKRIPT_CLICK = "lambda$clickMenuButton$0(Lnet/minecraft/world/item/ItemStack;I"
			+ "Lnet/minecraft/world/entity/player/Player;ILnet/minecraft/world/item/ItemStack;"
			+ "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V";

	@Shadow @Final public int[] costs;
	@Shadow @Final private Container enchantSlots;
	@Unique private ServerPlayer skript$player;
	@Unique private boolean skript$replacing;

	@Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
			at = @At("RETURN"))
	private void skript$capturePlayer(int id, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
		if (inventory.player instanceof ServerPlayer player) skript$player = player;
	}

	// Vanilla enters this lambda only for container == enchantSlots and an eligible stack.
	// Capture the argument itself. The JVM can discard the bookcase local before broadcastChanges.
	@ModifyArg(method = SKRIPT_PREPARE, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentCost(Lnet/minecraft/util/RandomSource;IILnet/minecraft/world/item/ItemStack;)I"), index = 2)
	private int skript$captureBonus(int bookcases, @Share("bonus") LocalIntRef bonus) {
		bonus.set(bookcases);
		return bookcases;
	}

	@Inject(method = SKRIPT_PREPARE,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/EnchantmentMenu;broadcastChanges()V"))
	private void skript$prepare(ItemStack item, Level level, BlockPos pos, CallbackInfo ci, @Share("bonus") LocalIntRef bonus) {
		if (skript$replacing || !(level instanceof ServerLevel serverLevel) || item != enchantSlots.getItem(0)
				|| item.isEmpty() || !item.isEnchantable()) return;
		var event = SkriptFabricEventBridge.dispatchEnchantPrepare(serverLevel, skript$player, item, bonus.get(), costs);
		if (!ItemStack.matches(item, event.item())) skript$replace(event.item());
	}

	@Unique
	private void skript$replace(ItemStack item) {
		// setItem synchronously recalculates offers. Allow that but do not re-enter the script.
		skript$replacing = true;
		try {
			enchantSlots.setItem(0, item);
		} finally {
			skript$replacing = false;
		}
	}

	@ModifyExpressionValue(method = SKRIPT_CLICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/inventory/EnchantmentMenu;getEnchantmentList(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/item/ItemStack;II)Ljava/util/List;"))
	private List<EnchantmentInstance> skript$apply(List<EnchantmentInstance> generated,
			@Local(index = 1) LocalRef<ItemStack> original, @Local(index = 2) int button,
			@Local(index = 3) Player player, @Local(index = 6) Level level,
			@Local(index = 8) LocalRef<ItemStack> working, @Share("xp") LocalRef<Integer> xp) {
		if (generated.isEmpty() || !(player instanceof ServerPlayer sender) || !(level instanceof ServerLevel serverLevel))
			return generated;

		Map<Holder<Enchantment>, Integer> enchantments = new LinkedHashMap<>();
		for (var entry : generated) enchantments.put(entry.enchantment(), entry.level());

		int displayed = costs[button];
		var event = SkriptFabricEventBridge.dispatchEnchantApply(serverLevel, sender, working.get(), enchantments, displayed);
		int cost = event.expLevelCost();
		if (cost < 0 || (!player.hasInfiniteMaterials() && cost > player.experienceLevel) || event.item().isEmpty())
			return List.of();

		var registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		List<EnchantmentInstance> result = new ArrayList<>(enchantments.size());
		for (var entry : enchantments.entrySet()) {
			Integer strength = entry.getValue();
			if (!(entry.getKey() instanceof Holder.Reference<Enchantment> ref) || !ref.isBound()
					|| registry.get(ref.key()).orElse(null) != ref || strength == null
					|| strength < 1 || strength > Enchantment.MAX_LEVEL) return List.of();
			result.add(new EnchantmentInstance(ref, strength));
		}
		// Vanilla's empty-list branch skips all side effects, including lapis and XP.
		if (result.isEmpty()) return result;
		if (event.costOverridden()) xp.set(cost);
		if (event.item() != working.get()) {
			// Vanilla transmuting a book reads the argument, then enchants the working local.
			original.set(event.item());
			working.set(event.item());
			skript$replace(event.item());
		}
		return result;
	}

	// Vanilla normally charges button + 1. The same local also controls lapis, so only
	// change the two consumers of the XP price.
	@ModifyArg(method = SKRIPT_CLICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;onEnchantmentPerformed(Lnet/minecraft/world/item/ItemStack;I)V"), index = 1)
	private int skript$charge(int vanilla, @Share("xp") LocalRef<Integer> xp) {
		return xp.get() == null ? vanilla : xp.get();
	}

	@ModifyArg(method = SKRIPT_CLICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/advancements/triggers/EnchantedItemTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;I)V"), index = 2)
	private int skript$criterionCost(int vanilla, @Share("xp") LocalRef<Integer> xp) {
		return xp.get() == null ? vanilla : xp.get();
	}
}
