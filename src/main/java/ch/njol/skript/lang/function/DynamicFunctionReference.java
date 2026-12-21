package ch.njol.skript.lang.function;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionList;
import ch.njol.skript.lang.util.common.AnyNamed;
import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.lang.script.Script;
import org.skriptlang.skript.util.Validated;

/**
 * Partial reference to a function that can be validated/resolved lazily.
 */
public class DynamicFunctionReference<Result> implements AnyNamed, Validated {

    private final @NotNull String name;
    private final @Nullable Script source;
    private final Reference<Function<? extends Result>> function;
    private final @Nullable Signature<? extends Result> signature;
    private final Map<List<ArgumentType>, Parameter<?>[]> checkedInputs = new HashMap<>();
    private boolean valid = true;

    public DynamicFunctionReference(Function<? extends Result> function) {
        this.function = new WeakReference<>(function);
        this.name = function.getName();
        this.signature = function.getSignature();
        this.source = null;
    }

    public DynamicFunctionReference(@NotNull String name) {
        this(name, null);
    }

    @SuppressWarnings("unchecked")
    public DynamicFunctionReference(@NotNull String name, @Nullable Script source) {
        this.name = name;
        Function<? extends Result> function;
        if (source != null) {
            function = (Function<? extends Result>) Functions.getFunction(name, source.getConfig().getFileName());
        } else {
            function = (Function<? extends Result>) Functions.getFunction(name, null);
        }
        this.function = new WeakReference<>(function);
        this.signature = function != null ? function.getSignature() : null;
        this.source = source;
    }

    public @Nullable Script source() {
        return source;
    }

    @Override
    public @NotNull String name() {
        return name;
    }

    public boolean isSingle(Expression<?>... arguments) {
        if (signature == null) {
            return true;
        }
        return signature.isSingle();
    }

    public @Nullable Class<?> getReturnType(Expression<?>... arguments) {
        if (signature == null) {
            return Object.class;
        }
        return signature.returnType();
    }

    public Result @Nullable [] execute(SkriptEvent event, Object... arguments) {
        if (!valid()) {
            return null;
        }
        Function<? extends Result> function = this.function.get();
        if (function == null) {
            return null;
        }
        Object[][] consigned = FunctionReference.consign(arguments);
        try {
            return function.execute(consigned);
        } finally {
            function.resetReturnValue();
        }
    }

    @Override
    public void invalidate() {
        valid = false;
    }

    @Override
    public boolean valid() {
        Function<?> bound = function.get();
        return valid && bound != null && (source == null || source.valid())
                && FunctionRegistry.getRegistry().isRegistered(bound);
    }

    @Override
    public String toString() {
        if (source != null) {
            return name + "() from " + source.nameAndPath();
        }
        return name + "()";
    }

    public @Nullable Expression<?> validate(Expression<?>[] parameters) {
        Input input = new Input(parameters);
        return validate(input);
    }

    public @Nullable Expression<?> validate(Input input) {
        if (signature == null || !valid()) {
            return null;
        }
        Parameter<?>[] targets = checkedInputs.computeIfAbsent(input.types, this::conversionTargets);
        if (targets == null) {
            return null;
        }
        Expression<?>[] checked = new Expression<?>[targets.length];
        for (int i = 0; i < targets.length; i++) {
            Parameter<?> target = targets[i];
            Expression<?> converted = input.parameters[i].getConvertedExpression(target.getType().getC());
            if (converted == null || (target.isSingle() && !converted.isSingle())) {
                return null;
            }
            checked[i] = converted;
        }
        return new ExpressionList<>(checked, Object.class, true);
    }

    private Parameter<?> @Nullable [] conversionTargets(List<ArgumentType> types) {
        Parameter<?>[] parameters = signature.getParameters();
        boolean varArgs = parameters.length == 1 && !parameters[0].isSingle();
        if (types.size() < signature.getMinParameters() || (!varArgs && types.size() > parameters.length)) {
            return null;
        }
        Parameter<?>[] targets = new Parameter<?>[types.size()];
        for (int i = 0; i < targets.length; i++) {
            Parameter<?> target = parameters[varArgs ? 0 : i];
            if (target.isSingle() && !types.get(i).single()) {
                return null;
            }
            targets[i] = target;
        }
        return targets;
    }

    public static @Nullable DynamicFunctionReference<?> parseFunction(String name) {
        if (name.contains(") from ")) {
            String source = name.substring(name.lastIndexOf(" from ") + 6).trim();
            return resolveFunction(name.substring(0, name.lastIndexOf(" from ")).trim(), source);
        }
        return resolveFunction(name, null);
    }

    public static @Nullable DynamicFunctionReference<?> resolveFunction(String name, @Nullable String sourceScript) {
        String clean = name;
        if (clean.contains("(") && clean.contains(")")) {
            clean = clean.replaceAll("\\(.*\\).*", "").trim();
        }
        if (sourceScript == null || sourceScript.isBlank()) {
            DynamicFunctionReference<Object> reference = new DynamicFunctionReference<>(clean);
            return reference.valid() ? reference : null;
        }
        Function<?> function = Functions.getFunction(clean, sourceScript);
        if (function == null) {
            return null;
        }
        DynamicFunctionReference<Object> reference = new DynamicFunctionReference<>(function);
        return reference.valid() ? reference : null;
    }

    private record ArgumentType(Class<?> type, boolean single) {
    }

    public static final class Input {
        private final List<ArgumentType> types;
        private final Expression<?>[] parameters;

        public Input(Expression<?>... parameters) {
            this.parameters = parameters.clone();
            this.types = Arrays.stream(this.parameters)
                    .map(parameter -> new ArgumentType(parameter.getReturnType(), parameter.isSingle()))
                    .toList();
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof Input input)) {
                return false;
            }
            return types.equals(input.types);
        }

        @Override
        public int hashCode() {
            return types.hashCode();
        }
    }
}
