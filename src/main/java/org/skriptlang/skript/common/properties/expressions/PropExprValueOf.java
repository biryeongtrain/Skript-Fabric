package org.skriptlang.skript.common.properties.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.Literal;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.lang.properties.Property;
import org.skriptlang.skript.lang.properties.PropertyBaseExpression;
import org.skriptlang.skript.lang.properties.handlers.TypedValueHandler;

public class PropExprValueOf extends PropertyBaseExpression<TypedValueHandler<?, ?>> {

	static {
		Skript.registerExpression(PropExprValueOf.class, Object.class, ExpressionType.PROPERTY,
				"[%-*classinfo%] value of %objects%",
				"%objects%'[s] [%-*classinfo%] value"
		);
	}

	private @Nullable ClassInfo<?> type;

	@Override
	public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		if (expressions.length != 2)
			return false;
		int typeIndex = matchedPattern == 0 ? 0 : 1;
		Expression<?> typeExpr = expressions[typeIndex];
		type = null;
		if (typeExpr != null) {
			if (!(typeExpr instanceof Literal<?> literal) || !(literal.getSingle(SkriptEvent.EMPTY) instanceof ClassInfo<?> info)) {
				Skript.error("The value type must be a literal type name.");
				return false;
			}
			type = info;
		}
		if (!initProperty(expressions[1 - typeIndex]))
			return false;
		if (type != null) {
			returnType = elementType(type.getC());
			returnTypes = new Class<?>[]{returnType};
		}
		return true;
	}

	@Override
	@SuppressWarnings("unchecked")
	protected <T> @Nullable Object convert(SkriptEvent event, TypedValueHandler<?, ?> handler, T source) {
		if (type == null)
			return super.convert(event, handler, source);
		return ((TypedValueHandler<T, ?>) handler).convert(source, event, type);
	}

	@Override
	public boolean isSingle() {
		return (type == null || !type.getC().isArray()) && super.isSingle();
	}

	@Override
	public @NotNull Property<TypedValueHandler<?, ?>> getProperty() {
		return Property.TYPED_VALUE;
	}

}
