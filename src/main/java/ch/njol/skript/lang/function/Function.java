package ch.njol.skript.lang.function;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.KeyedValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Legacy function abstraction for script and Java function calls.
 */
public abstract class Function<T> {

    /**
     * Execute functions even when some parameters are missing.
     */
    public static boolean executeWithNulls = true;

    private final Signature<T> signature;

    public Function(Signature<T> signature) {
        this.signature = signature;
    }

    public Signature<T> getSignature() {
        return signature;
    }

    public String getName() {
        return signature.getName();
    }

    public Parameter<?>[] getParameters() {
        return signature.getParameters();
    }

    public Parameter<?> getParameter(int index) {
        return signature.getParameter(index);
    }

    public boolean isSingle() {
        return signature.isSingle();
    }

    public @Nullable ClassInfo<T> getReturnType() {
        return signature.getReturnType();
    }

    public @Nullable Class<T> type() {
        return signature.returnType();
    }

    public final T @Nullable [] execute(Object[][] params) {
        Parameter<?>[] parameters = signature.getParameters();
        Object[][] values = new Object[parameters.length][];
        if (params.length > parameters.length) {
            if (parameters.length != 1 || parameters[0].isSingle()) {
                return null;
            }
            // Both static and dynamic calls supply a row per argument.
            values[0] = Arrays.stream(params).filter(Objects::nonNull).flatMap(Arrays::stream).toArray();
        } else {
            System.arraycopy(params, 0, values, 0, params.length);
        }

        FunctionEvent<? extends T> event = new FunctionEvent<>(this);
        for (int i = 0; i < parameters.length; i++) {
            Parameter<?> parameter = parameters[i];
            Object[] row = withoutNulls(values[i]);
            if ((row == null || row.length == 0) && parameter.getDefaultExpression() != null) {
                row = withoutNulls(parameter.evaluate(parameter.getDefaultExpression(), event.getContext()));
            }
            if (!executeWithNulls && (row == null || row.length == 0)) {
                return null;
            }
            values[i] = row != null && parameter.hasModifier(Parameter.Modifier.KEYED) ? convertToKeyed(row) : row;
        }

        T[] returned = execute(event, values);
        if (signature.getReturnType() == null) {
            return null;
        }
        if (returned != null && returned.length == 0) {
            return null;
        }
        return returned;
    }

    private static Object @Nullable [] withoutNulls(Object @Nullable [] row) {
        if (row != null) {
            for (Object value : row) {
                if (value == null) {
                    Object[] present = Arrays.stream(row).filter(Objects::nonNull).toArray();
                    return present.length == 0 ? null : present;
                }
            }
        }
        return row;
    }

    private static KeyedValue<?>[] convertToKeyed(Object[] values) {
        // Explicit keys from later arguments must take precedence over generated numbers.
        Set<String> reserved = new HashSet<>();
        for (Object value : values) {
            if (value instanceof KeyedValue<?> pair) {
                reserved.add(pair.key());
            }
        }
        if (reserved.isEmpty()) {
            return KeyedValue.zip(values, null);
        }
        List<KeyedValue<?>> result = new ArrayList<>(values.length);
        Set<String> emitted = new HashSet<>();
        int next = 1;
        for (Object value : values) {
            if (value instanceof KeyedValue<?> pair) {
                if (emitted.add(pair.key())) {
                    result.add(pair);
                }
            } else {
                String key;
                do {
                    key = String.valueOf(next++);
                } while (reserved.contains(key));
                result.add(new KeyedValue<>(key, value));
            }
        }
        return result.toArray(KeyedValue[]::new);
    }

    public abstract T @Nullable [] execute(FunctionEvent<?> event, Object[][] params);

    public @Nullable String[] returnedKeys() {
        return null;
    }

    public abstract boolean resetReturnValue();

    @Override
    public String toString() {
        return (signature.isLocal() ? "local " : "") + "function " + signature.getName();
    }
}
