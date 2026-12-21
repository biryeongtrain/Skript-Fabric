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
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEnchantItem extends SimpleExpression<ItemStack> {

	static {
		Skript.registerExpression(ExprEnchantItem.class, ItemStack.class, ExpressionType.SIMPLE,
				"[the] enchant[ed] item");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.EnchantPrepare.class, FabricEventCompatHandles.EnchantApply.class);
	}

	@Override
	protected ItemStack @Nullable [] get(SkriptEvent event) {
		return event.handle() instanceof FabricEventCompatHandles.Enchant enchant
				? new ItemStack[]{enchant.item()} : null;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		if (mode == ChangeMode.SET)
			return new Class[]{ItemStack.class};
		return null;
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (mode != ChangeMode.SET || delta == null || delta.length == 0 || !(delta[0] instanceof ItemStack item)) return;
		if (event.handle() instanceof FabricEventCompatHandles.Enchant enchant) enchant.setItem(item);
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
