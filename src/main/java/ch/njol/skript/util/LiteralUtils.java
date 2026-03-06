package ch.njol.skript.util;

import ch.njol.skript.lang.Expression;

public final class LiteralUtils {

    private LiteralUtils() {
    }

    public static <T> Expression<T> defendExpression(Expression<T> expression) {
        return expression;
    }

    public static boolean canInitSafely(Expression<?> expression) {
        return true;
    }
}
