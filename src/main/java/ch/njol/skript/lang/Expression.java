package ch.njol.skript.lang;

import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.parser.ParserInstance;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

public interface Expression<T> extends SyntaxElement {

    @SuppressWarnings("unchecked")
    default Class<? extends T> getReturnType() {
        return (Class<? extends T>) Object.class;
    }

    default Class<?>[] possibleReturnTypes() {
        return new Class[]{getReturnType()};
    }

    default boolean isSingle() {
        return false;
    }

    @SuppressWarnings("unchecked")
    default T @Nullable [] getArray(SkriptEvent event) {
        T single = getSingle(event);
        if (single == null) {
            return null;
        }
        return (T[]) new Object[]{single};
    }

    default @Nullable T getSingle(SkriptEvent event) {
        T[] values = getArray(event);
        if (values == null || values.length == 0) {
            return null;
        }
        return values[0];
    }

    default Stream<? extends T> stream(SkriptEvent event) {
        T[] values = getArray(event);
        if (values == null || values.length == 0) {
            return Stream.empty();
        }
        return Arrays.stream(values);
    }

    default boolean check(SkriptEvent event, Predicate<? super T> predicate, boolean negated) {
        boolean result = stream(event).anyMatch(predicate);
        return negated ? !result : result;
    }

    @SuppressWarnings("unchecked")
    default <R> @Nullable Expression<? extends R> getConvertedExpression(Class<? extends R>[] targetTypes) {
        for (Class<? extends R> targetType : targetTypes) {
            if (targetType.isAssignableFrom(getReturnType())) {
                return (Expression<? extends R>) this;
            }
        }
        return null;
    }

    default Class<?> @Nullable [] acceptChange(ChangeMode mode) {
        return null;
    }

    default void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
    }

    default void changeInPlace(SkriptEvent event, Function<Object, Object> mapper) {
    }

    @Override
    default ParserInstance getParser() {
        return ParserInstance.get();
    }
}
