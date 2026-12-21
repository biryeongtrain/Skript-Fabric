package ch.njol.skript.lang.function;

import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.KeyProviderExpression;
import ch.njol.skript.lang.KeyedValue;
import ch.njol.skript.lang.ReturnHandler;
import ch.njol.skript.lang.Trigger;
import ch.njol.skript.lang.util.SimpleEvent;
import ch.njol.skript.util.Utils;
import ch.njol.skript.variables.Variables;
import java.util.Arrays;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

/**
 * Script-backed function implementation.
 */
public class ScriptFunction<T> extends Function<T> implements ReturnHandler<T> {

    private final Trigger trigger;

    private static final class ReturnFrame<T> {
        boolean set;
        T @Nullable [] values;
        String @Nullable [] keys;
    }

    private final ThreadLocal<ReturnFrame<T>> activeFrame = new ThreadLocal<>();
    private final ThreadLocal<String @Nullable []> returnedKeys = new ThreadLocal<>();

    public ScriptFunction(Signature<T> signature, SectionNode node) {
        super(signature);
        Functions.currentFunction = this;
        try {
            trigger = loadReturnableTrigger(node, "function " + signature.getName(), new SimpleEvent());
        } finally {
            Functions.currentFunction = null;
        }
        trigger.setLineNumber(node.getLine());
    }

    @Override
    public T @Nullable [] execute(FunctionEvent<?> event, Object[][] params) {
        SkriptEvent callContext = new SkriptEvent(event, null, null, null);

        int index = 0;
        for (Parameter<?> parameter : getSignature().getParameters()) {
            Object[] values = index < params.length ? params[index] : null;
            if (values == null) {
                index++;
                continue;
            }
            if (parameter.isSingle()) {
                if (values.length > 0) {
                    Variables.setVariable(parameter.name(), values[0], callContext, true);
                }
                index++;
                continue;
            }

            boolean keyed = Arrays.stream(values).allMatch(it -> it instanceof KeyedValue<?>);
            if (keyed) {
                for (Object value : values) {
                    KeyedValue<?> keyedValue = (KeyedValue<?>) value;
                    Variables.setVariable(
                            parameter.name() + ch.njol.skript.lang.Variable.SEPARATOR + keyedValue.key(),
                            keyedValue.value(),
                            callContext,
                            true
                    );
                }
            } else {
                for (int i = 0; i < values.length; i++) {
                    Variables.setVariable(
                            parameter.name() + ch.njol.skript.lang.Variable.SEPARATOR + i,
                            values[i],
                            callContext,
                            true
                    );
                }
            }
            index++;
        }

        // The Java call stack holds the parent while a return expression calls us recursively.
        ReturnFrame<T> parent = activeFrame.get();
        ReturnFrame<T> frame = new ReturnFrame<>();
        activeFrame.set(frame);
        try {
            trigger.execute(callContext);
            return type() != null ? frame.values : null;
        } finally {
            if (parent == null) {
                activeFrame.remove();
            } else {
                activeFrame.set(parent);
            }
            if (frame.keys == null) {
                returnedKeys.remove();
            } else {
                returnedKeys.set(frame.keys);
            }
        }
    }

    @Override
    public @Nullable String[] returnedKeys() {
        return type() != null ? returnedKeys.get() : null;
    }

    @Override
    public boolean resetReturnValue() {
        returnedKeys.remove();
        return true;
    }

    @Override
    public final void returnValues(SkriptEvent event, Expression<? extends T> value) {
        ReturnFrame<T> frame = activeFrame.get();
        if (frame == null || frame.set) {
            return;
        }
        frame.set = true;
        frame.values = value.getArray(event);
        if (KeyProviderExpression.canReturnKeys(value)) {
            frame.keys = ((KeyProviderExpression<?>) value).getArrayKeys(event);
        }
    }

    @Override
    public final boolean isSingleReturnValue() {
        return isSingle();
    }

    @Override
    public final @Nullable Class<? extends T> returnValueType() {
        //noinspection unchecked
        return (Class<? extends T>) Utils.getComponentType(type());
    }
}
