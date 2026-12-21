package ch.njol.skript.util;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionList;
import ch.njol.skript.lang.Literal;
import ch.njol.skript.lang.LiteralList;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.lang.UnparsedLiteral;
import java.util.Arrays;
import org.jetbrains.annotations.Nullable;

/**
 * Resolves unparsed literals before an expression is used at runtime.
 */
public final class LiteralUtils {

    private LiteralUtils() {
    }

    public static boolean hasUnparsedLiteral(@Nullable Expression<?> expression) {
        return expression instanceof UnparsedLiteral || expression instanceof ExpressionList<?> list
                && Arrays.stream(list.getExpressions()).anyMatch(LiteralUtils::hasUnparsedLiteral);
    }

    @SuppressWarnings("unchecked")
    public static @Nullable Expression<?> defendExpression(@Nullable Expression<?> expression) {
        if (expression instanceof UnparsedLiteral unparsed) {
            // Object covers registered parsers. The built-in numeric and boolean parsers need explicit types.
            Literal<?> parsed = unparsed.getConvertedExpression(
                    ParseContext.DEFAULT, Object.class, Integer.class, Double.class, Boolean.class);
            return parsed == null ? unparsed : parsed;
        }
        if (!(expression instanceof ExpressionList<?> list) || !hasUnparsedLiteral(list)) {
            return expression;
        }
        Expression<?>[] children = Arrays.stream(list.getExpressions())
                .map(LiteralUtils::defendExpression).toArray(Expression<?>[]::new);
        Class<?>[] types = Arrays.stream(children).flatMap(child -> Arrays.stream(child.possibleReturnTypes()))
                .distinct().toArray(Class<?>[]::new);
        Class<Object> common = (Class<Object>) Utils.getSuperType(types);
        if (list instanceof LiteralList<?>) {
            return new LiteralList<>(Arrays.copyOf(children, children.length, Literal[].class), common, types, list.getAnd());
        }
        return new ExpressionList<>(children, common, types, list.getAnd());
    }

    public static boolean canInitSafely(@Nullable Expression<?> expression) {
        return expression != null && !hasUnparsedLiteral(expression);
    }
}
