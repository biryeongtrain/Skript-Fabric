package ch.njol.skript.lang.util;

import ch.njol.skript.lang.Expression;
import java.util.Arrays;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

public abstract class SimpleExpression<T> implements Expression<T> {

    protected abstract T @Nullable [] get(SkriptEvent event);

    @Override
    public Stream<? extends T> stream(SkriptEvent event) {
        T[] values = get(event);
        if (values == null || values.length == 0) {
            return Stream.empty();
        }
        return Arrays.stream(values);
    }

    @Override
    public @Nullable T getSingle(SkriptEvent event) {
        T[] values = get(event);
        if (values == null || values.length == 0) {
            return null;
        }
        return values[0];
    }

    @Override
    public String toString(SkriptEvent event, boolean debug) {
        return getClass().getSimpleName();
    }
}
