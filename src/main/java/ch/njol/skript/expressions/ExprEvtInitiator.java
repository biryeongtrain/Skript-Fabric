package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.world.Container;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprEvtInitiator extends SimpleExpression<Container> {

	static {
		Skript.registerExpression(ExprEvtInitiator.class, Container.class, ExpressionType.SIMPLE,
				"[the] [event-]initiator[( |-)inventory]");
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricEventCompatHandles.InventoryMove.class);
	}

	@Override
	protected Container @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (handle instanceof FabricEventCompatHandles.InventoryMove move) {
			Container initiator = move.initiator();
			if (initiator != null) {
				return new Container[]{initiator};
			}
		}
		return new Container[0];
	}

	@Override
	public boolean isSingle() {
		return true;
	}

	@Override
	public Class<? extends Container> getReturnType() {
		return Container.class;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "event-initiator-inventory";
	}

}
