package ch.njol.skript.lang.function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.registrations.Classes;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.lang.event.SkriptEvent;

class FunctionCallCompatibilityTest {

    @AfterEach
    void cleanup() {
        FunctionRegistry.getRegistry().clear();
        Functions.clear();
    }

    @Test
    void functionReferenceParsesValidatesAndExecutes() {
        EchoFunction function = registerEchoFunction();

        FunctionReference<?> reference = FunctionReference.parse("echo(\"abc\")", null, new Class[]{String.class});
        assertNotNull(reference);
        assertTrue(reference.validateFunction(true));

        Object[] result = reference.execute(SkriptEvent.EMPTY);
        assertNotNull(result);
        assertArrayEquals(new Object[]{"abc"}, result);
        assertEquals(1, function.calls.get());
    }

    @Test
    void exprFunctionCallConvertsValuesAndExposesKeys() {
        registerEchoFunction();
        FunctionReference<String> reference = new FunctionReference<>(
                "echo",
                null,
                new Class[]{String.class},
                new Expression[]{new SimpleLiteral<>("xyz", false)}
        );
        assertTrue(reference.validateFunction(true));

        ExprFunctionCall<String> expression = new ExprFunctionCall<>(reference);
        String[] values = expression.getArray(SkriptEvent.EMPTY);
        assertArrayEquals(new String[]{"xyz"}, values);
        assertArrayEquals(new String[]{"arg0"}, expression.getArrayKeys(SkriptEvent.EMPTY));
    }

    @Test
    void effectFunctionCallRunsAndIgnoresReturnValue() {
        EchoFunction function = registerEchoFunction();
        EffFunctionCall effect = EffFunctionCall.parse("echo(\"run\")");

        assertNotNull(effect);
        effect.execute(SkriptEvent.EMPTY);
        assertEquals(1, function.calls.get());
    }

    @Test
    void dynamicFunctionReferenceResolvesAndExecutes() {
        registerEchoFunction();

        DynamicFunctionReference<?> reference = new DynamicFunctionReference<>("echo");
        assertTrue(reference.valid());

        Object[] values = reference.execute(SkriptEvent.EMPTY, "hello");
        assertNotNull(values);
        assertArrayEquals(new Object[]{"hello"}, values);

        Expression<?> validated = reference.validate(new Expression[]{new SimpleLiteral<>("value", false)});
        assertNotNull(validated);
    }

    @Test
    void dynamicFunctionReferenceResolvesLocalFunctionUsingSourceScript() {
        registerLocalEchoFunction("local.sk", "localEcho");

        DynamicFunctionReference<?> reference = DynamicFunctionReference.resolveFunction("localEcho", "local.sk");
        assertNotNull(reference);
        assertTrue(reference.valid());

        Object[] values = reference.execute(SkriptEvent.EMPTY, "local");
        assertNotNull(values);
        assertArrayEquals(new Object[]{"local"}, values);
    }

    @Test
    void parseFunctionResolvesStringifiedLocalReference() {
        registerLocalEchoFunction("local.sk", "stringifiedLocal");

        DynamicFunctionReference<?> reference = DynamicFunctionReference.parseFunction("stringifiedLocal() from local.sk");
        assertNotNull(reference);
        assertTrue(reference.valid());
    }

    @Test
    void functionReferenceTracksValidatedSignatureCalls() {
        EchoFunction function = registerEchoFunction();

        FunctionReference<?> reference = new FunctionReference<>(
                "echo",
                "caller.sk",
                new Class[]{String.class},
                new Expression[]{new SimpleLiteral<>("track", false)}
        );

        assertTrue(reference.validateFunction(true));
        assertSame(function.getSignature(), reference.getRegisteredSignature());
        assertTrue(function.getSignature().calls().contains(reference));
    }

    private static EchoFunction registerEchoFunction() {
        ClassInfo<String> stringInfo = Classes.getSuperClassInfo(String.class);
        Signature<String> signature = new Signature<>(
                null,
                "echo",
                new Parameter[]{new Parameter<>("value", stringInfo, true, null)},
                false,
                stringInfo,
                true
        );
        EchoFunction function = new EchoFunction(signature);
        Functions.register(function);
        return function;
    }

    private static EchoFunction registerLocalEchoFunction(String script, String name) {
        ClassInfo<String> stringInfo = Classes.getSuperClassInfo(String.class);
        Signature<String> signature = new Signature<>(
                script,
                name,
                new Parameter[]{new Parameter<>("value", stringInfo, true, null)},
                true,
                stringInfo,
                true
        );
        EchoFunction function = new EchoFunction(signature);
        Functions.registerSignature(signature);
        Namespace namespace = Functions.getScriptNamespace(script);
        assertNotNull(namespace);
        namespace.addFunction(function);
        FunctionRegistry.getRegistry().register(script, function);
        return function;
    }

    private static class EchoFunction extends Function<String> {

        private final AtomicInteger calls = new AtomicInteger();
        private String[] returnedKeys;

        private EchoFunction(Signature<String> signature) {
            super(signature);
        }

        @Override
        public String[] execute(FunctionEvent<?> event, Object[][] params) {
            calls.incrementAndGet();
            if (params.length == 0 || params[0] == null || params[0].length == 0) {
                returnedKeys = new String[0];
                return new String[0];
            }
            String[] values = new String[params[0].length];
            String[] keys = new String[params[0].length];
            for (int i = 0; i < params[0].length; i++) {
                values[i] = String.valueOf(params[0][i]);
                keys[i] = "arg" + i;
            }
            returnedKeys = keys;
            return values;
        }

        @Override
        public String[] returnedKeys() {
            return returnedKeys;
        }

        @Override
        public boolean resetReturnValue() {
            returnedKeys = null;
            return true;
        }
    }
}
