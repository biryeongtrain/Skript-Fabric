package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.util.StringMode;
import ch.njol.skript.util.Utils;
import ch.njol.skript.variables.Variables;
import ch.njol.util.Kleenean;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.event.SkriptEvent;

/**
 * Legacy compatibility implementation of Skript variables.
 */
public class Variable<T> implements Expression<T>, KeyReceiverExpression<T>, KeyProviderExpression<T> {

    private static final String SINGLE_SEPARATOR_CHAR = ":";
    public static final String SEPARATOR = SINGLE_SEPARATOR_CHAR + SINGLE_SEPARATOR_CHAR;
    public static final String LOCAL_VARIABLE_TOKEN = "_";
    public static final String EPHEMERAL_VARIABLE_TOKEN = "-";
    private static final char[] RESERVED_TOKENS = {'~', '.', '+', '$', '!', '&', '^', '*'};

    private final VariableString name;
    private final Class<T> superType;
    private final Class<? extends T>[] types;

    private final boolean local;
    private final boolean ephemeral;
    private final boolean list;

    private final @Nullable Variable<?> source;
    private final ThreadLocal<PendingKeys> pendingKeys = new ThreadLocal<>();

    private record PendingKeys(WeakReference<SkriptEvent> event, long revision, String[] keys) {
    }

    private record ListSnapshot<T>(T[] values, String[] keys) {
    }

    @SuppressWarnings("unchecked")
    private Variable(
            VariableString name,
            Class<? extends T>[] types,
            boolean local,
            boolean ephemeral,
            boolean list,
            @Nullable Variable<?> source
    ) {
        if (types == null || types.length == 0) {
            throw new IllegalArgumentException("Variable types must not be empty");
        }
        this.name = name;
        this.types = Arrays.copyOf(types, types.length);
        this.superType = (Class<T>) Utils.getSuperType(types);
        this.local = local;
        this.ephemeral = ephemeral;
        this.list = list;
        this.source = source;
    }

    /**
     * Checks whether a string is a valid variable name.
     *
     * @param name name to test
     * @param allowListVariable whether list variables are allowed
     * @param printErrors whether parsing errors should be logged
     * @return true if valid
     */
    public static boolean isValidVariableName(String name, boolean allowListVariable, boolean printErrors) {
        if (name == null || name.isBlank()) {
            if (printErrors) {
                Skript.error("A variable's name must not be empty");
            }
            return false;
        }

        char first = name.charAt(0);
        for (char token : RESERVED_TOKENS) {
            if (first == token && printErrors) {
                Skript.warning("The character '" + token + "' is reserved at the start of variable names.");
            }
        }

        String strippedName = stripVariablePrefix(name).trim();
        if (strippedName.isEmpty()) {
            if (printErrors) {
                Skript.error("A variable's name must not be empty");
            }
            return false;
        }

        if (!allowListVariable && strippedName.contains(SEPARATOR)) {
            if (printErrors) {
                Skript.error("List variables are not allowed here (error in variable {" + strippedName + "})");
            }
            return false;
        }
        if (strippedName.startsWith(SEPARATOR) || strippedName.endsWith(SEPARATOR)) {
            if (printErrors) {
                Skript.error("A variable's name must neither start nor end with '" + SEPARATOR + "' (error in variable {"
                        + strippedName + "})");
            }
            return false;
        }
        int asteriskIndex = strippedName.indexOf('*');
        if (asteriskIndex >= 0) {
            boolean validListAsterisk = allowListVariable
                    && asteriskIndex == strippedName.length() - 1
                    && strippedName.endsWith(SEPARATOR + "*")
                    && strippedName.indexOf('*', asteriskIndex + 1) < 0;
            if (!validListAsterisk) {
                if (printErrors) {
                    Skript.error("A variable's name must not contain asterisks except as '"
                            + SEPARATOR + "*' at the end (error in variable {" + strippedName + "})");
                }
                return false;
            }
        }
        if (strippedName.contains(SEPARATOR + SEPARATOR)) {
            if (printErrors) {
                Skript.error("A variable's name must not contain '" + SEPARATOR + "' multiple times in a row (error in variable {"
                        + strippedName + "})");
            }
            return false;
        }
        if (strippedName.replace(SEPARATOR, "").contains(SINGLE_SEPARATOR_CHAR) && printErrors) {
            Skript.warning("If you meant to create a list variable, use '" + SEPARATOR + "' instead of a single ':'.");
        }
        return true;
    }

    /**
     * Creates a variable with logging enabled.
     */
    public static <T> @Nullable Variable<T> newInstance(String name, Class<? extends T>[] types) {
        String rawName = name == null ? "" : name.trim();
        if (!isValidVariableName(rawName, true, true)) {
            return null;
        }

        boolean isLocal = rawName.startsWith(LOCAL_VARIABLE_TOKEN);
        boolean isEphemeral = rawName.startsWith(EPHEMERAL_VARIABLE_TOKEN);
        boolean isPlural = rawName.endsWith(SEPARATOR + "*");

        String stripped = stripVariablePrefix(rawName).trim();
        VariableString variableString = VariableString.newInstance(stripped, StringMode.VARIABLE_NAME);
        if (variableString == null) {
            return null;
        }

        return new Variable<>(variableString, types, isLocal, isEphemeral, isPlural, null);
    }

    private static String stripVariablePrefix(String name) {
        if (name.startsWith(LOCAL_VARIABLE_TOKEN) || name.startsWith(EPHEMERAL_VARIABLE_TOKEN)) {
            return name.substring(1);
        }
        return name;
    }

    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        throw new UnsupportedOperationException();
    }

    public boolean isLocal() {
        return local;
    }

    public boolean isEphemeral() {
        return ephemeral;
    }

    public boolean isList() {
        return list;
    }

    public VariableString getName() {
        return name;
    }

    @Override
    public boolean isSingle() {
        return !list;
    }

    @Override
    public Class<? extends T> getReturnType() {
        return superType;
    }

    @Override
    public Class<? extends T>[] possibleReturnTypes() {
        return Arrays.copyOf(types, types.length);
    }

    @Override
    public String toString(@Nullable SkriptEvent event, boolean debug) {
        StringBuilder stringBuilder = new StringBuilder().append("{");
        if (local) {
            stringBuilder.append(LOCAL_VARIABLE_TOKEN);
        } else if (ephemeral) {
            stringBuilder.append(EPHEMERAL_VARIABLE_TOKEN);
        }
        stringBuilder.append(name.toString(event, debug)).append("}");
        if (debug) {
            stringBuilder.append(" as ").append(superType.getName());
        }
        return stringBuilder.toString();
    }

    @Override
    public String toString() {
        return toString(null, false);
    }

    @Override
    public @Nullable T getSingle(SkriptEvent event) {
        if (list) {
            T[] values = getArray(event);
            return values.length == 0 ? null : values[0];
        }
        Object value = Variables.getVariable(name.toString(event), event, local);
        return convertValue(value);
    }

    @Override
    public T[] getArray(SkriptEvent event) {
        if (!list) {
            T single = getSingle(event);
            if (single == null) {
                return emptyArray();
            }
            T[] one = newArray(1);
            one[0] = single;
            return one;
        }
        long revision = Variables.modificationCount();
        ListSnapshot<T> snapshot = snapshot(event);
        pendingKeys.set(new PendingKeys(new WeakReference<>(event), revision, snapshot.keys()));
        return snapshot.values();
    }

    private ListSnapshot<T> snapshot(SkriptEvent event) {
        String prefix = listPrefix(event);
        Map<String, Object> entries = Variables.getVariablesWithPrefix(prefix, event, local);
        List<T> values = new ArrayList<>(entries.size());
        List<String> keys = new ArrayList<>(entries.size());
        entries.forEach((key, value) -> {
            T converted = convertValue(value);
            if (converted != null) {
                values.add(converted);
                keys.add(key.substring(prefix.length()));
            }
        });
        return new ListSnapshot<>(values.toArray(this::newArray), keys.toArray(String[]::new));
    }

    @Override
    public T[] getAll(SkriptEvent event) {
        return getArray(event);
    }

    @Override
    public @NotNull String[] getArrayKeys(SkriptEvent event) throws IllegalStateException {
        if (!list) {
            throw new IllegalStateException("Non-list variables do not expose keys");
        }
        // Pair a value read with its keys once, unless another writer invalidated it.
        PendingKeys pending = pendingKeys.get();
        pendingKeys.remove();
        if (pending != null && pending.event().refersTo(event) && pending.revision() == Variables.modificationCount()) {
            return pending.keys();
        }
        return snapshot(event).keys();
    }

    @Override
    public Iterator<KeyedValue<T>> keyedIterator(SkriptEvent event) {
        if (!list) {
            throw new IllegalStateException("Non-list variables do not expose keys");
        }
        ListSnapshot<T> snapshot = snapshot(event);
        return Arrays.asList(KeyedValue.zip(snapshot.values(), snapshot.keys())).iterator();
    }

    @Override
    public boolean canReturnKeys() {
        return list;
    }

    @Override
    public boolean areKeysRecommended() {
        return list;
    }

    @Override
    public Class<?>[] acceptChange(ChangeMode mode) {
        return new Class[]{Object.class};
    }

    @Override
    public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
        if (list) {
            changeList(event, delta, mode, null);
            return;
        }
        changeSingle(event, delta, mode);
    }

    @Override
    public void change(SkriptEvent event, Object @NotNull [] delta, ChangeMode mode, @NotNull String @NotNull [] keys) {
        if (!list) {
            change(event, delta, mode);
            return;
        }
        changeList(event, delta, mode, keys);
    }

    @Override
    public boolean setTime(int time) {
        return false;
    }

    @Override
    public int getTime() {
        return 0;
    }

    @Override
    public boolean isDefault() {
        return false;
    }

    @Override
    public Expression<?> getSource() {
        return source == null ? this : source;
    }

    @Override
    public Expression<T> simplify() {
        return this;
    }

    @Override
    public boolean isLoopOf(String input) {
        return list && input != null && input.equalsIgnoreCase("index");
    }

    @Override
    public <R> void changeInPlace(SkriptEvent event, Function<T, R> changeFunction, boolean getAll) {
        if (!list) {
            String key = name.toString(event);
            Variables.runAtomically(event, local, () ->
                    transform(key, Variables.getVariable(key, event, local), event, changeFunction));
            return;
        }
        String prefix = listPrefix(event);
        Variables.runAtomically(event, local, () -> Variables.getVariablesWithPrefix(prefix, event, local)
                .forEach((key, value) -> transform(key, value, event, changeFunction)));
    }

    private <R> void transform(String key, @Nullable Object current, SkriptEvent event, Function<T, R> changeFunction) {
        T value = convertValue(current);
        if (value != null) {
            changeKey(event, key, changeFunction.apply(value), ChangeMode.SET);
        }
    }

    private void changeSingle(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
        changeKey(event, name.toString(event), delta == null || delta.length == 0 ? null : delta[0], mode);
    }

    private void changeKey(SkriptEvent event, String key, @Nullable Object delta, ChangeMode mode) {
        switch (mode) {
            case RESET, DELETE -> Variables.setVariable(key, null, event, local);
            case SET -> {
                T converted = convertValue(delta);
                if (delta == null || converted != null) {
                    Variables.setVariable(key, converted, event, local);
                }
            }
            case ADD, REMOVE -> Variables.updateVariable(key, current -> changeValue(current, delta, mode), event, local);
        }
    }

    private void changeList(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode, @Nullable String[] keys) {
        String prefix = listPrefix(event);
        boolean clear = mode == ChangeMode.RESET || mode == ChangeMode.DELETE;
        if (clear && (keys == null || keys.length == 0)) {
            Variables.removePrefix(prefix, event, local);
            return;
        }
        if (keys != null) {
            boolean broadcast = delta != null && delta.length == 1 && keys.length > 0;
            if (!clear && !broadcast && (delta == null || delta.length != keys.length)) {
                throw new IllegalArgumentException("Expected one value per key or one broadcast value");
            }
            Variables.runAtomically(event, local, () -> {
                for (int i = 0; i < keys.length; i++) {
                    Object value = clear ? null : delta[broadcast ? 0 : i];
                    changeKey(event, prefix + keys[i], value, mode);
                }
            });
            return;
        }
        Object[] values = delta == null ? new Object[0] : Arrays.stream(delta)
                .map(this::convertValue).filter(Objects::nonNull).toArray();
        Variables.runAtomically(event, local, () -> {
            if (mode == ChangeMode.REMOVE) {
                List<Object> removed = Arrays.asList(values);
                Variables.getVariablesWithPrefix(prefix, event, local).forEach((key, value) -> {
                    if (removed.contains(value)) {
                        Variables.setVariable(key, null, event, local);
                    }
                });
                return;
            }
            if (mode == ChangeMode.SET) {
                Variables.removePrefix(prefix, event, local);
            }
            Variables.appendList(prefix, values, event, local);
        });
    }

    private @Nullable Object changeValue(@Nullable Object current, @Nullable Object delta, ChangeMode mode) {
        if (current == null) {
            return mode == ChangeMode.ADD ? convertValue(delta) : null;
        }
        if (delta == null) {
            return mode == ChangeMode.REMOVE ? null : current;
        }
        T value = convertValue(current);
        if (value instanceof Number left && delta instanceof Number right) {
            return arithmetic(left, right, mode == ChangeMode.ADD);
        }
        if (mode == ChangeMode.ADD && value instanceof String text) {
            return text + delta;
        }
        return mode == ChangeMode.REMOVE && Objects.equals(value, delta) ? null : current;
    }

    private Number arithmetic(Number left, Number right, boolean add) {
        boolean floating = left instanceof Double || left instanceof Float || right instanceof Double || right instanceof Float;
        // Keep Skript's Long/Double promotion for general Number variables. Narrow only
        // when the declared types require it, without wrapping or truncating integers.
        for (Class<?> type : types) {
            try {
                if (type == Double.class || floating && type.isAssignableFrom(Double.class)) {
                    return add ? left.doubleValue() + right.doubleValue() : left.doubleValue() - right.doubleValue();
                }
                if (type == Float.class) {
                    return add ? left.floatValue() + right.floatValue() : left.floatValue() - right.floatValue();
                }
                if (!floating && type.isAssignableFrom(Long.class)) {
                    return add ? Math.addExact(left.longValue(), right.longValue())
                            : Math.subtractExact(left.longValue(), right.longValue());
                }
                BigDecimal a = new BigDecimal(left.toString());
                BigDecimal b = new BigDecimal(right.toString());
                BigDecimal result = add ? a.add(b) : a.subtract(b);
                if (type == Integer.class) return result.intValueExact();
                if (type == Long.class) return result.longValueExact();
                if (type == Short.class) return result.shortValueExact();
                if (type == Byte.class) return result.byteValueExact();
                if (type == BigInteger.class) return result.toBigIntegerExact();
                if (type == BigDecimal.class) return result;
            } catch (ArithmeticException | NumberFormatException ignored) {
                // A different declared numeric type may still fit.
            }
        }
        return left;
    }

    private String listPrefix(SkriptEvent event) {
        String resolved = name.toString(event);
        if (resolved.endsWith(SEPARATOR + "*")) {
            return resolved.substring(0, resolved.length() - 1);
        }
        if (resolved.endsWith(SEPARATOR)) {
            return resolved;
        }
        return resolved + SEPARATOR;
    }

    private @Nullable T convertValue(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        for (Class<? extends T> type : types) {
            if (type.isInstance(value)) {
                return type.cast(value);
            }
        }
        return Converters.convert(value, types);
    }

    @SuppressWarnings("unchecked")
    private T[] newArray(int size) {
        return (T[]) Array.newInstance(superType, size);
    }

    private T[] emptyArray() {
        return newArray(0);
    }
}
