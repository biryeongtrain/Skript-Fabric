package ch.njol.skript.lang.function;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.registrations.Classes;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.event.SkriptEvent;

/**
 * Legacy function reference/call binding.
 */
public class FunctionReference<T> {

    final String functionName;
    private @Nullable Signature<? extends T> signature;
    private @Nullable Function<? extends T> function;
    private final Expression<?>[] originalParameters;
    private Expression<?>[] parameters;
    private final @Nullable Class<? extends T>[] returnTypes;
    public final @Nullable String script;

    public FunctionReference(
            String functionName,
            @Nullable String script,
            @Nullable Class<? extends T>[] returnTypes,
            Expression<?>[] params
    ) {
        this.functionName = functionName;
        this.script = script;
        this.returnTypes = returnTypes == null ? null : returnTypes.clone();
        this.originalParameters = params == null ? new Expression<?>[0] : params.clone();
        this.parameters = originalParameters;
    }

    public boolean validateFunction(boolean first) {
        if (signature != null) {
            signature.calls().remove(this);
        }
        function = null;
        signature = null;
        parameters = originalParameters;

        FunctionRegistry registry = FunctionRegistry.getRegistry();
        Signature<?> found = registry.getSignature(script, functionName, parameterTypes()).retrieved();
        if (found == null) {
            return false;
        }
        if (returnTypes != null && returnTypes.length > 0) {
            Class<?> candidate = found.returnType();
            if (candidate == null || !Converters.converterExists(component(candidate), returnTypes)) {
                return false;
            }
        }

        Parameter<?>[] targets = found.getParameters();
        Expression<?>[] converted = new Expression<?>[originalParameters.length];
        for (int i = 0; i < originalParameters.length; i++) {
            Parameter<?> target = targets[targets.length == 1 ? 0 : i];
            Expression<?> expression = originalParameters[i].getConvertedExpression(component(target.type()));
            if (expression == null || (target.isSingle() && !expression.isSingle())) {
                return false;
            }
            converted[i] = expression;
        }

        // Declarations can be validated before their bodies are loaded.
        @SuppressWarnings("unchecked")
        Signature<? extends T> declaration = (Signature<? extends T>) found;
        @SuppressWarnings("unchecked")
        Function<? extends T> implementation = (Function<? extends T>) registry.implementation(found);
        signature = declaration;
        function = implementation;
        parameters = converted;
        signature.addCall(this);
        return true;
    }

    public boolean validate() {
        return validateFunction(false);
    }

    public @Nullable String namespace() {
        return script;
    }

    public @Nullable Signature<? extends T> getRegisteredSignature() {
        return signature;
    }

    public @Nullable Function<? extends T> function() {
        return function;
    }

    public @Nullable Signature<? extends T> signature() {
        return signature;
    }

    public boolean isSingle() {
        return signature != null && signature.isSingle();
    }

    public @Nullable T[] execute(SkriptEvent event) {
        if ((function == null || !FunctionRegistry.getRegistry().isRegistered(function)) && !validateFunction(false)) {
            return null;
        }
        Function<? extends T> bound = function;
        if (bound == null) {
            return null;
        }

        Parameter<?>[] targets = bound.getParameters();
        boolean merging = parameters.length > targets.length;
        Object[][] values = new Object[parameters.length][];
        for (int i = 0; i < parameters.length; i++) {
            values[i] = targets[merging ? 0 : i].evaluate(parameters[i], event, merging);
        }

        T[] result = bound.execute(values);
        if (result == null || returnTypes == null || returnTypes.length == 0) {
            return result;
        }
        @SuppressWarnings("unchecked")
        T[] converted = (T[]) Converters.convert(result, returnTypes, (Class<T>) commonType(returnTypes));
        return converted;
    }

    private static Class<?> commonType(Class<?>[] types) {
        if (types.length == 0) {
            return Object.class;
        }
        Class<?> candidate = types[0];
        for (int i = 1; i < types.length; i++) {
            Class<?> next = types[i];
            if (candidate.isAssignableFrom(next)) {
                continue;
            }
            if (next.isAssignableFrom(candidate)) {
                candidate = next;
                continue;
            }
            return Object.class;
        }
        return candidate;
    }

    private Class<?>[] parameterTypes() {
        Class<?>[] types = new Class<?>[originalParameters.length];
        for (int i = 0; i < originalParameters.length; i++) {
            Expression<?> parameter = originalParameters[i];
            Class<?> returnType = parameter.getReturnType();
            types[i] = parameter.isSingle() ? returnType : returnType.arrayType();
        }
        return types;
    }

    private static Class<?> component(Class<?> type) {
        return type.isArray() ? type.getComponentType() : type;
    }

    public static Object[][] consign(Object... arguments) {
        Object[][] result = new Object[arguments.length][];
        for (int i = 0; i < arguments.length; i++) {
            Object argument = arguments[i];
            if (argument == null) {
                result[i] = null;
            } else if (argument instanceof Object[] row) {
                result[i] = row;
            } else if (argument.getClass().isArray()) {
                Object[] row = new Object[Array.getLength(argument)];
                for (int j = 0; j < row.length; j++) {
                    row[j] = Array.get(argument, j);
                }
                result[i] = row;
            } else {
                result[i] = new Object[]{argument};
            }
        }
        return result;
    }

    public static @Nullable FunctionReference<?> parse(
            String input,
            @Nullable String script,
            @Nullable Class<?>[] returnTypes
    ) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String expression = input.trim();
        int open = expression.indexOf('(');
        String name = open < 0 ? expression : expression.substring(0, open).trim();
        if (!name.matches(Functions.functionNamePattern) || (open >= 0 && !expression.endsWith(")"))) {
            return null;
        }

        String argsPart = open < 0 ? "" : expression.substring(open + 1, expression.length() - 1);
        List<String> tokens = splitArguments(argsPart);
        if (tokens == null) {
            return null;
        }
        Expression<?>[] args = new Expression<?>[tokens.size()];
        for (int i = 0; i < args.length; i++) {
            args[i] = parseLiteralArgument(tokens.get(i));
            if (args[i] == null) {
                return null;
            }
        }
        return new FunctionReference<>(name, script, returnTypes, args);
    }

    // The enclosing parentheses have already been removed. An unmatched ')' here
    // means the call ended before the end of the source.
    static @Nullable List<String> splitArguments(String value) {
        if (value.isBlank()) {
            return List.of();
        }
        List<String> args = new ArrayList<>();
        int start = 0;
        int depth = 0;
        boolean inQuotes = false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (inQuotes && ch == '\\') {
                i++;
            } else if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (ch == '(') {
                    depth++;
                } else if (ch == ')') {
                    if (depth == 0) {
                        return null;
                    }
                    depth--;
                } else if (ch == ',' && depth == 0) {
                    args.add(value.substring(start, i).trim());
                    start = i + 1;
                }
            }
        }
        if (inQuotes || depth != 0) {
            return null;
        }
        args.add(value.substring(start).trim());
        return args;
    }

    static @Nullable String quotedString(String value) {
        int end = value.length() - 1;
        if (end < 1 || value.charAt(0) != '"' || value.charAt(end) != '"') {
            return null;
        }
        StringBuilder result = new StringBuilder();
        for (int i = 1; i < end; i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && (value.charAt(i + 1) == '"' || value.charAt(i + 1) == '\\')) {
                if (++i == end) {
                    return null;
                }
                ch = value.charAt(i);
            } else if (ch == '"') {
                i++;
                if (i == end || value.charAt(i) != '"') {
                    return null;
                }
            }
            result.append(ch);
        }
        return result.toString();
    }

    private static @Nullable Expression<?> parseLiteralArgument(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("\"")) {
            String string = quotedString(value);
            return string == null ? null : new SimpleLiteral<>(string, false);
        }
        String lower = value.toLowerCase(Locale.ENGLISH);
        if ("true".equals(lower) || "false".equals(lower)) {
            return new SimpleLiteral<>(Boolean.valueOf(lower), false);
        }
        Integer integer = Classes.parse(value, Integer.class, ParseContext.DEFAULT);
        if (integer != null) {
            return new SimpleLiteral<>(integer, false);
        }
        Double dbl = Classes.parse(value, Double.class, ParseContext.DEFAULT);
        if (dbl != null) {
            return new SimpleLiteral<>(dbl, false);
        }

        Expression<?> parsed = new SkriptParser(value, SkriptParser.ALL_FLAGS, ParseContext.DEFAULT)
                .parseExpression(new Class[]{Object.class});
        if (parsed != null) {
            return parsed;
        }
        return new SimpleLiteral<>(value, false);
    }

    public String toString(@Nullable SkriptEvent event, boolean debug) {
        StringBuilder builder = new StringBuilder(functionName).append("(");
        for (int i = 0; i < parameters.length; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(parameters[i].toString(event, debug));
        }
        builder.append(")");
        return builder.toString();
    }

    @Override
    public String toString() {
        return toString(null, false);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof FunctionReference<?> other)) {
            return false;
        }
        return functionName.equals(other.functionName)
                && Objects.equals(script, other.script)
                && Arrays.equals(originalParameters, other.originalParameters);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(functionName, script);
        result = 31 * result + Arrays.hashCode(originalParameters);
        return result;
    }
}
