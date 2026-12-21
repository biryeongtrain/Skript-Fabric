package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEnchantItem extends SimpleExpression<ItemStack> {

	static {
		Skript.registerExpression(ExprEnchantItem.class, ItemStack.class, ExpressionType.SIMPLE,
				"[the] enchant[ed] item");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return true;
	}

	@Override
	protected ItemStack @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.EnchantPrepare prepare) {
			return new ItemStack[]{prepare.item()};
		} else if (handle instanceof FabricEventCompatHandles.EnchantApply apply) {
			return new ItemStack[]{apply.item()};
		}
		return null;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		if (mode == ChangeMode.SET)
			return new Class[]{ItemStack.class};
		return null;
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (delta == null || !(delta[0] instanceof ItemStack newItem)) return;
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.EnchantPrepare prepare) {
			ItemStack target = prepare.item();
			target.setCount(newItem.getCount());
		} else if (handle instanceof FabricEventCompatHandles.EnchantApply apply) {
			ItemStack target = apply.item();
			target.setCount(newItem.getCount());
		}
	}

	@Override
	public boolean isSingle() {
		return true;
	}

	@Override
	public Class<? extends ItemStack> getReturnType() {
		return ItemStack.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "enchanted item";
	}

}
