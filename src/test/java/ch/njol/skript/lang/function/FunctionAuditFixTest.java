package ch.njol.skript.lang.function;

import static ch.njol.skript.lang.function.FunctionRegistry.RetrievalResult.AMBIGUOUS;
import static ch.njol.skript.lang.function.FunctionRegistry.RetrievalResult.NOT_REGISTERED;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.skriptlang.skript.lang.event.SkriptEvent.EMPTY;

import ch.njol.skript.SkriptAPIException;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.KeyProviderExpression;
import ch.njol.skript.lang.KeyedValue;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.lang.util.SimpleLiteral;
import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.lang.event.SkriptEvent;

class FunctionAuditFixTest {

    private static final ClassInfo<String> TEXT = new ClassInfo<>(String.class);
    private static final Parameter<String> VALUE = new Parameter<>("value", TEXT, true, null);
    private static final Parameter<String> LIST = new Parameter<>("values", TEXT, false, null);
    private static final Parameter<Integer> NUMBER = new Parameter<>("number", new ClassInfo<>(Integer.class), true, null);
    private final FunctionRegistry registry = FunctionRegistry.getRegistry();
    private final boolean executeWithNulls = Function.executeWithNulls;

    @BeforeEach
    @AfterEach
    void clear() {
        Functions.clear();
        Function.executeWithNulls = executeWithNulls;
    }

    private static Signature<String> signature(String name, Parameter<?>... parameters) {
        return new Signature<>(null, name, parameters, false, TEXT, true);
    }

    private static Probe register(String name, Parameter<?>... parameters) {
        Probe function = new Probe(signature(name, parameters));
        Functions.register(function);
        return function;
    }

    private Probe script(String owner, boolean local, String name, Parameter<?>... parameters) {
        Signature<String> declaration = new Signature<>(owner, name, parameters, local, TEXT, true);
        Probe function = new Probe(declaration);
        assertSame(declaration, Functions.registerSignature(declaration));
        Functions.getScriptNamespace(owner).addFunction(function);
        registry.register(local ? owner : null, function);
        return function;
    }

    private static FunctionReference<String> call(String name, Expression<?>... args) {
        return new FunctionReference<>(name, "caller.sk", null, args);
    }

    private static SimpleLiteral<String> text(String value) {
        return new SimpleLiteral<>(value, false);
    }

    @Test
    void unloadRemovesAllLocalAndGlobalOverloadsBeforeRevalidatingCallers() {
        Probe first = script("a.sk", false, "f", VALUE);
        script("a.sk", false, "f", NUMBER);
        script("a.sk", true, "local", VALUE);
        Probe other = script("b.sk", false, "f", LIST);
        FunctionReference<String> caller = call("f", new SimpleLiteral<>(42, false));
        assertTrue(caller.validate());
        Namespace unloaded = Functions.getScriptNamespace("a.sk");

        assertEquals(3, Functions.clearFunctions("a.sk"));
        assertNull(Functions.getScriptNamespace("a.sk"));
        assertTrue(unloaded.getSignatures().isEmpty());
        assertTrue(unloaded.getFunctions().isEmpty());
        for (Class<?> type : List.of(String.class, Integer.class)) {
            assertEquals(NOT_REGISTERED, registry.getExactSignature(null, "f", type).result());
            assertEquals(NOT_REGISTERED, registry.getExactFunction(null, "f", type).result());
        }
        assertEquals(NOT_REGISTERED, registry.getSignature("a.sk", "local", String.class).result());
        assertEquals(NOT_REGISTERED, registry.getFunction("a.sk", "local", String.class).result());
        assertSame(other, Functions.getGlobalFunction("f"));
        assertSame(other.getSignature(), Functions.getGlobalSignature("f"));
        assertFalse(registry.elements().contains(first));
        Functions.validateFunctions();
        assertNull(caller.function());
        assertNull(caller.signature());
        assertNull(caller.execute(EMPTY));
        assertEquals(0, Functions.clearFunctions("a.sk"));
    }

    @Test
    void unloadAlsoFindsDirectRegistryEntriesAndPendingDeclarations() {
        Signature<String> declaration = new Signature<>("a.sk", "pending", new Parameter<?>[0], false, TEXT, true);
        registry.register(null, declaration);
        registry.register("a.sk", new Probe(new Signature<>("a.sk", "direct", new Parameter<?>[0], true, TEXT, true)));
        assertEquals(2, Functions.clearFunctions("a.sk"));
        assertEquals(NOT_REGISTERED, registry.getSignature(null, "pending").result());
        assertEquals(NOT_REGISTERED, registry.getFunction("a.sk", "direct").result());
    }

    @Test
    void failedRevalidationDropsBothBindingsAndOldCallTracking() {
        Probe old = register("f", VALUE);
        FunctionReference<?> caller = FunctionReference.parse("f(\"x\")", "caller.sk", new Class<?>[]{String.class});
        assertTrue(caller.validateFunction(true));
        assertSame(old, caller.function());
        Functions.unregisterFunction(old.getSignature());
        Signature<String> noReturn = new Signature<>(null, "f", new Parameter<?>[]{VALUE}, false, null, true);
        Functions.register(new Probe(noReturn));

        assertFalse(caller.validate());
        assertNull(caller.function());
        assertNull(caller.getRegisteredSignature());
        assertFalse(caller.isSingle());
        assertFalse(old.getSignature().calls().contains(caller));
        assertFalse(noReturn.calls().contains(caller));
        assertNull(caller.execute(EMPTY));
        assertNull(old.params);
    }

    @Test
    void equalCallsHaveIndependentWeakIdentityAndBothRebindOnReload() {
        Probe old = script("a.sk", false, "f");
        FunctionReference<String> first = call("f");
        FunctionReference<String> second = call("f");
        assertEquals(first, second);
        assertTrue(first.validate());
        assertTrue(second.validate());
        assertTrue(second.validate());
        assertEquals(2, old.getSignature().calls().size());
        assertFalse(old.getSignature().calls().contains(call("f")));

        Functions.clearFunctions("a.sk");
        Probe replacement = script("a.sk", false, "f");
        Functions.validateFunctions();
        assertSame(replacement, first.function());
        assertSame(replacement, second.function());
        assertTrue(replacement.getSignature().calls().remove(first));
        assertFalse(replacement.getSignature().calls().contains(first));
        assertTrue(replacement.getSignature().calls().contains(second));
    }

    @Test
    void collectingAnEqualCallCannotUntrackTheSurvivor() {
        Signature<String> signature = register("f").getSignature();
        FunctionReference<String> survivor = call("f");
        FunctionReference<String> temporary = call("f");
        assertTrue(temporary.validate());
        assertTrue(survivor.validate());
        assertEquals(2, signature.calls().size());
        var weak = new WeakReference<>(temporary);
        temporary = null;
        System.gc();
        // Explicit GC is a hint. The live call must remain tracked in either case.
        assertTrue(signature.calls().stream().anyMatch(call -> call == survivor));
        if (weak.refersTo(null)) {
            assertEquals(List.of(survivor), List.copyOf(signature.calls()));
        }
        Reference.reachabilityFence(survivor);
    }

    @Test
    void dynamicReferencesExpireDespiteStrongOwnersAndEqualReplacements() {
        Probe java = register("f");
        DynamicFunctionReference<String> byName = new DynamicFunctionReference<>("f");
        assertTrue(byName.valid());
        Functions.unregisterFunction(java.getSignature());
        register("f");
        assertFalse(byName.valid());
        assertNull(byName.execute(EMPTY));
        assertNull(java.params);

        Probe local = script("a.sk", true, "local");
        DynamicFunctionReference<String> direct = new DynamicFunctionReference<>(local);
        assertTrue(direct.valid());
        Functions.clearFunctions("a.sk");
        assertFalse(direct.valid());
        assertNull(direct.execute(EMPTY));
        assertNull(local.params);

        Probe last = register("last");
        DynamicFunctionReference<String> cleared = new DynamicFunctionReference<>(last);
        assertTrue(cleared.valid());
        Functions.clear();
        assertFalse(cleared.valid());
        assertNull(cleared.execute(EMPTY));
        assertNull(last.params);
    }

    @Test
    void namespaceRemovalRequiresIdentityAndRemovesImplementationToo() {
        Namespace namespace = new Namespace();
        Probe function = new Probe(signature("f", VALUE));
        namespace.addFunction(function);
        assertFalse(namespace.removeSignature(signature("f", VALUE)));
        assertSame(function, namespace.getFunction("f"));
        assertTrue(namespace.removeSignature(function.getSignature()));
        assertNull(namespace.getSignature("f"));
        assertNull(namespace.getFunction("f"));
        assertTrue(namespace.getFunctions().isEmpty());
    }

    @Test
    void obsoleteSignatureCannotRemoveEqualReplacement() {
        Probe first = register("f", VALUE);
        Functions.unregisterFunction(first.getSignature());
        Probe second = register("f", VALUE);
        assertEquals(first.getSignature(), second.getSignature());
        Functions.unregisterFunction(first.getSignature());
        assertSame(second.getSignature(), registry.getSignature(null, "f", String.class).retrieved());
        assertSame(second, registry.getFunction(null, "f", String.class).retrieved());
        assertSame(second, Functions.getGlobalFunction("f"));
    }

    @Test
    void scriptAndJavaNamespacesKeepEveryOverloadAndIndexTheSurvivors() {
        Probe number = script("a.sk", false, "f", NUMBER);
        Probe string = script("a.sk", false, "f", VALUE);
        Probe local = script("a.sk", true, "f", VALUE);
        Namespace namespace = Functions.getScriptNamespace("a.sk");
        assertEquals(3, namespace.getSignatures().size());
        assertEquals(3, namespace.getFunctions().size());
        assertTrue(namespace.getFunctions().containsAll(List.of(number, string, local)));
        assertSame(local, namespace.getFunction("f"));
        assertNull(Functions.registerSignature(new Signature<>("a.sk", "f", new Parameter<?>[]{VALUE}, false, TEXT, true)));
        Functions.unregisterFunction(number.getSignature());
        assertSame(string, Functions.getGlobalFunction("f"));
        assertSame(string.getSignature(), Functions.getGlobalSignature("f"));
        assertSame(local, namespace.getFunction("f"));

        Probe one = register("javaOverload", NUMBER);
        Probe two = register("javaOverload", VALUE);
        assertTrue(Functions.getFunctions().containsAll(List.of(one, two)));
        Functions.unregisterFunction(one.getSignature());
        assertSame(two, Functions.getGlobalFunction("javaOverload"));
        assertEquals(List.of(two), List.copyOf(Functions.getFunctions()));
    }

    @Test
    void recursiveReturnExpressionKeepsOuterValuesKeysAndFirstReturnGuard() {
        class Body extends Probe {
            ScriptFunction<String> script;
            boolean inside;
            boolean fail;

            Body() {
                super(signature("body"));
            }

            @Override
            public String[] execute(FunctionEvent<?> event, Object[][] params) {
                if (inside) {
                    script.returnValues(EMPTY, new KeyedText("inner", "innerKey"));
                } else {
                    script.returnValues(EMPTY, new KeyedText("outer", "outerKey") {
                        @Override
                        protected String[] get(SkriptEvent context) {
                            if (fail) {
                                throw new IllegalStateException("return failed");
                            }
                            inside = true;
                            try {
                                FunctionReference<String> nested = call("recursive");
                                assertTrue(nested.validate());
                                ExprFunctionCall<String> inner = new ExprFunctionCall<>(nested);
                                String[] result = inner.getArray(context);
                                assertArrayEquals(new String[]{"inner"}, result);
                                assertArrayEquals(new String[]{"innerKey"}, inner.getArrayKeys(context));
                                return new String[]{"outer:" + result[0]};
                            } finally {
                                inside = false;
                            }
                        }
                    });
                }
                script.returnValues(EMPTY, text("must not overwrite"));
                return null;
            }
        }

        Body body = new Body();
        Functions.register(body);
        SectionNode node = new SectionNode("function recursive:");
        node.add(new Node("body()"));
        body.script = new ScriptFunction<>(new Signature<>(null, "recursive", new Parameter<?>[0], false, TEXT, false), node);
        Functions.register(body.script);
        body.fail = true;
        // TriggerItem.walk contains runtime execution exceptions; the failed return must not poison subsequent calls.
        assertNull(body.script.execute(new Object[0][]));
        body.fail = false;
        for (int i = 0; i < 2; i++) {
            assertArrayEquals(new String[]{"outer:inner"}, body.script.execute(new Object[0][]));
            assertArrayEquals(new String[]{"outerKey"}, body.script.returnedKeys());
            body.script.resetReturnValue();
            assertNull(body.script.returnedKeys());
        }
    }

    @Test
    void dynamicValidationUsesFreshExpressionsAndIncludesPluralityInInputShape() {
        register("f", VALUE);
        DynamicFunctionReference<String> dynamic = new DynamicFunctionReference<>("f");
        var first = new DynamicFunctionReference.Input(text("one"));
        var second = new DynamicFunctionReference.Input(text("two"));
        var plural = new DynamicFunctionReference.Input(new SimpleLiteral<>(new String[]{"a", "b"}, String.class, true));
        assertEquals(first, second);
        assertNotEquals(first, plural);
        Expression<?> a = dynamic.validate(first);
        assertNotNull(a);
        assertNull(dynamic.validate(plural));
        Expression<?> b = dynamic.validate(second);
        assertNotNull(b);
        assertNotSame(a, b);
        assertArrayEquals(new Object[]{"one"}, a.getArray(EMPTY));
        assertArrayEquals(new Object[]{"two"}, b.getArray(EMPTY));
    }

    @Test
    void dynamicConversionFailureDoesNotPoisonNextValueOfSameType() {
        register("f", VALUE);
        DynamicFunctionReference<String> dynamic = new DynamicFunctionReference<>("f");
        assertNull(dynamic.validate(new Expression<?>[]{objectLiteral(123)}));
        Expression<?> valid = dynamic.validate(new Expression<?>[]{objectLiteral("ok")});
        assertNotNull(valid);
        assertArrayEquals(new Object[]{"ok"}, valid.getArray(EMPTY));
        assertNull(dynamic.validate(new Expression<?>[]{objectLiteral(456)}));
    }

    @Test
    void dynamicAndDirectCallsMergeRowsForOnePluralParameter() {
        Probe probe = register("collect", LIST);
        DynamicFunctionReference<String> dynamic = new DynamicFunctionReference<>(probe);
        dynamic.execute(EMPTY, "one", new String[]{"two", "three"}, new KeyedValue<>("1", "four"));
        assertEquals(1, probe.params.length);
        assertArrayEquals(new KeyedValue<?>[]{
                new KeyedValue<>("2", "one"), new KeyedValue<>("3", "two"),
                new KeyedValue<>("4", "three"), new KeyedValue<>("1", "four")
        }, probe.params[0]);
        probe.execute(new Object[][]{{"a"}, null, {"b"}});
        assertEquals(1, probe.params.length);
        assertArrayEquals(new Object[]{new KeyedValue<>("1", "a"), new KeyedValue<>("2", "b")}, probe.params[0]);
    }

    @Test
    void closingParenthesisMustTerminateTheTrimmedCall() {
        register("echo", VALUE);
        for (String source : List.of("echo(\"abc\") unexpected text", "echo(\"a\") other()", "echo(\"x\"))",
                "echo(\"a\"", "echo(\"a)", "echo)")) {
            assertNull(FunctionReference.parse(source, null, null), source);
            assertNull(EffFunctionCall.parse(source), source);
        }
        FunctionReference<?> nested = FunctionReference.parse("  echo(echo(\"x),y\"))  ", null, null);
        assertNotNull(nested);
        assertTrue(nested.validate());
        assertArrayEquals(new Object[]{"x),y"}, nested.execute(EMPTY));
    }

    @Test
    void localShadowsOnlyIdenticalGlobalOverloadEvenWhileBodyIsPending() {
        Probe global = new Probe(signature("f", VALUE));
        Probe other = new Probe(signature("f", NUMBER));
        registry.register(null, global);
        registry.register(null, other);
        Signature<String> local = new Signature<>("a.sk", "f", new Parameter<?>[]{VALUE}, true, TEXT, true);
        registry.register("a.sk", local);
        assertSame(local, registry.getSignature("a.sk", "f", String.class).retrieved());
        assertEquals(NOT_REGISTERED, registry.getFunction("a.sk", "f", String.class).result());
        assertEquals(NOT_REGISTERED, registry.getExactFunction("a.sk", "f", String.class).result());
        FunctionReference<String> caller = new FunctionReference<>("f", "a.sk", null, new Expression<?>[]{text("x")});
        assertTrue(caller.validate());
        assertNull(caller.function());
        Probe body = new Probe(local);
        registry.register("a.sk", body);
        assertSame(body, registry.getFunction("a.sk", "f", String.class).retrieved());
        assertSame(global, registry.getFunction("b.sk", "f", String.class).retrieved());
        assertSame(other, registry.getFunction("a.sk", "f", Integer.class).retrieved());
        assertArrayEquals(new String[]{"x"}, caller.execute(EMPTY));
        assertSame(body, caller.function());
        assertNull(global.params);
    }

    @Test
    void differentMatchingLocalAndGlobalTypesRemainAmbiguous() {
        register("f", new Parameter<>("a", new ClassInfo<>(Object.class), true, null));
        script("a.sk", true, "f", new Parameter<>("b", new ClassInfo<>(Number.class), true, null));
        assertEquals(AMBIGUOUS, registry.getSignature("a.sk", "f", Integer.class).result());
        assertEquals(AMBIGUOUS, registry.getFunction("a.sk", "f", Integer.class).result());
    }

    @Test
    void pluralArgumentsNeverMatchScalarSlots() {
        registry.register(null, new Probe(signature("f", VALUE)));
        Probe plural = new Probe(signature("f", LIST));
        registry.register(null, plural);
        assertSame(plural.getSignature(), registry.getSignature(null, "f", String[].class).retrieved());
        assertSame(plural, registry.getFunction(null, "f", String[].class).retrieved());
        register("two", NUMBER, VALUE);
        assertEquals(NOT_REGISTERED, registry.getFunction(null, "two", Integer.class, String[].class).result());
        assertEquals(NOT_REGISTERED, registry.getSignature(null, "two", Integer.class, String[].class).result());
    }

    @Test
    void rejectedRegistrationCannotLeakOrOverwriteFacadeEntries() {
        Probe script = script("a.sk", false, "f", VALUE);
        assertThrows(SkriptAPIException.class, () -> register("f", VALUE));
        assertSame(script, Functions.getGlobalFunction("f"));
        assertSame(script.getSignature(), Functions.getGlobalSignature("f"));
        assertSame(script, registry.getExactFunction(null, "f", String.class).retrieved());
        Probe local = new Probe(new Signature<>("a.sk", "local", new Parameter<?>[0], true, TEXT, true));
        assertThrows(IllegalArgumentException.class, () -> Functions.register(local));
        assertTrue(Functions.getFunctions().isEmpty());
        assertNull(Functions.getGlobalSignature("local"));
        assertEquals(NOT_REGISTERED, registry.getSignature(null, "local").result());
    }

    @Test
    void javaNamespaceStaysUsableAfterRepeatedRemoveAndRegisterCycles() {
        for (int i = 0; i < 3; i++) {
            Probe java = register("f");
            assertSame(java, Functions.getGlobalFunction("f"));
            Functions.unregisterFunction(java.getSignature());
            assertTrue(Functions.getFunctions().isEmpty());
            assertNull(Functions.getGlobalSignature("f"));
            assertNull(Functions.getGlobalFunction("f"));
            assertEquals(NOT_REGISTERED, registry.getFunction(null, "f").result());
        }
    }

    @Test
    void rejectsReturnTypeAndPluralityMismatchesWithoutReplacingDeclaration() {
        Signature<Integer> declaration = new Signature<>(null, "f", new Parameter<?>[0], false,
                new ClassInfo<>(Integer.class), true);
        registry.register(null, declaration);
        assertThrows(SkriptAPIException.class, () -> registry.register(null, new Probe(signature("f"))));
        assertSame(declaration, registry.getSignature(null, "f").retrieved());
        assertEquals(NOT_REGISTERED, registry.getFunction(null, "f").result());

        registry.register(null, signature("g"));
        Probe plural = new Probe(new Signature<>(null, "g", new Parameter<?>[0], false, TEXT, false));
        assertThrows(SkriptAPIException.class, () -> registry.register(null, plural));
        assertEquals(NOT_REGISTERED, registry.getFunction(null, "g").result());
        Probe compatible = new Probe(signature("g"));
        registry.register(null, compatible);
        assertSame(compatible, registry.getFunction(null, "g").retrieved());
    }

    @Test
    void optionalityIsCheckedAtEachPositionEvenWithSameMinimumArity() {
        Parameter<String> optional = new Parameter<>("value", TEXT, true, text("default"));
        Signature<String> declared = signature("f", optional, NUMBER);
        Signature<String> required = signature("f", VALUE, NUMBER);
        assertEquals(declared.getMinParameters(), required.getMinParameters());
        registry.register(null, declared);
        assertThrows(SkriptAPIException.class, () -> registry.register(null, new Probe(required)));
        assertEquals(NOT_REGISTERED, registry.getFunction(null, "f", String.class, Integer.class).result());
        registry.register(null, signature("g", VALUE));
        assertThrows(SkriptAPIException.class, () -> registry.register(null, new Probe(signature("g", optional))));
    }

    @Test
    void revalidationAlwaysConvertsOriginalExpressionsAfterSuccessOrPartialFailure() {
        Expression<?> original = objectLiteral("start");
        Expression<?>[] supplied = {original, objectLiteral("end")};
        FunctionReference<String> caller = call("f", supplied);
        Parameter<String> second = new Parameter<>("other", TEXT, true, null);
        Probe first = register("f", VALUE, second);
        assertTrue(caller.validate());
        assertSame(original, supplied[0]);
        supplied[0] = text("caller mutation");
        assertArrayEquals(new String[]{"start"}, caller.execute(EMPTY));
        Functions.unregisterFunction(first.getSignature());

        Probe bad = register("f", VALUE, NUMBER);
        assertFalse(caller.validate());
        assertNull(caller.signature());
        assertNull(caller.function());
        assertTrue(bad.getSignature().calls().isEmpty());
        Functions.unregisterFunction(bad.getSignature());

        Parameter<Object> any = new Parameter<>("any", new ClassInfo<>(Object.class), true, null);
        Probe last = register("f", any, second);
        assertTrue(caller.validate());
        assertArrayEquals(new String[]{"start"}, caller.execute(EMPTY));
        assertSame(Object[].class, last.params[0].getClass());
        assertArrayEquals(new String[]{"end"}, last.params[1]);
    }

    @Test
    void pluralReturnChecksComponentTypeIndependentlyOfCardinality() {
        Probe function = new Probe(new Signature<>(null, "f", new Parameter<?>[]{LIST}, false, TEXT, false));
        Functions.register(function);
        FunctionReference<?> caller = FunctionReference.parse("f(\"a\", \"b\")", null, new Class<?>[]{String.class});
        assertTrue(caller.validate());
        assertFalse(caller.isSingle());
        assertArrayEquals(new String[]{"a", "b"}, caller.execute(EMPTY));
        assertFalse(FunctionReference.parse("f(\"a\")", null, new Class<?>[]{Integer.class}).validate());
    }

    @Test
    void everyKeyedParameterPreservesItsOwnKeys() {
        Parameter<String> second = new Parameter<>("right", TEXT, false, null);
        Probe function = register("f", LIST, NUMBER, second);
        FunctionReference<String> caller = call("f", new KeyedText("a", "leftKey"),
                new SimpleLiteral<>(5, false), new KeyedText("b", "rightKey"));
        assertTrue(caller.validate());
        caller.execute(EMPTY);
        assertArrayEquals(new KeyedValue<?>[]{new KeyedValue<>("leftKey", "a")}, function.params[0]);
        assertArrayEquals(new Object[]{5}, function.params[1]);
        assertArrayEquals(new KeyedValue<?>[]{new KeyedValue<>("rightKey", "b")}, function.params[2]);
    }

    @Test
    void nestedFunctionKeysSurviveAsAnIndependentPluralParameter() {
        Functions.register(new Probe(new Signature<>(null, "source", new Parameter<?>[]{LIST}, false, TEXT, false)));
        FunctionReference<String> source = call("source", new KeyedText("inner", "original"));
        assertTrue(source.validate());
        ExprFunctionCall<String> nested = new ExprFunctionCall<>(source);
        Probe target = register("target", NUMBER, LIST);
        FunctionReference<String> caller = call("target", new SimpleLiteral<>(1, false), nested);
        assertTrue(caller.validate());
        caller.execute(EMPTY);
        assertArrayEquals(new Object[]{new KeyedValue<>("original", "inner")}, target.params[1]);
    }

    @Test
    void numericKeysAreReservedBeforeGeneratingKeysWithoutReorderingValues() {
        Probe function = register("collect", LIST);
        FunctionReference<String> caller = call("collect", text("a"), new KeyedText("b", "1"),
                text("c"), new KeyedText("d", "3"), new KeyedText("duplicate", "1"));
        assertTrue(caller.validate());
        assertArrayEquals(new String[]{"a", "b", "c", "d"}, caller.execute(EMPTY));
        assertArrayEquals(new Object[]{
                new KeyedValue<>("2", "a"), new KeyedValue<>("1", "b"),
                new KeyedValue<>("4", "c"), new KeyedValue<>("3", "d")
        }, function.params[0]);
    }

    @Test
    void effectResetsReturnStateOnFailureAndSuccess() {
        Probe function = register("f", VALUE);
        EffFunctionCall effect = EffFunctionCall.parse("f(\"x\")");
        assertNotNull(effect);
        function.fail = true;
        assertThrows(IllegalStateException.class, () -> effect.execute(EMPTY));
        assertNull(function.returnedKeys());
        assertEquals(1, function.resets);
        function.fail = false;
        effect.execute(EMPTY);
        assertNull(function.returnedKeys());
        assertEquals(2, function.resets);
    }

    @Test
    void expressionCopiesKeysBeforeResetAndDiscardsStaleKeysAfterFailure() {
        Probe function = register("f", LIST);
        FunctionReference<String> caller = call("f", new KeyedText("x", "explicit"));
        assertTrue(caller.validate());
        ExprFunctionCall<String> expression = new ExprFunctionCall<>(caller);
        assertArrayEquals(new String[]{"x"}, expression.getArray(EMPTY));
        assertArrayEquals(new String[]{"explicit"}, expression.getArrayKeys(EMPTY));
        expression.getArray(EMPTY);
        function.fail = true;
        assertThrows(IllegalStateException.class, () -> expression.getArray(EMPTY));
        assertNull(function.returnedKeys());
        assertThrows(IllegalStateException.class, () -> expression.getArrayKeys(EMPTY));
        assertEquals(3, function.resets);
        function.fail = false;
        assertArrayEquals(new String[]{"x"}, expression.getArray(EMPTY));
        assertArrayEquals(new String[]{"explicit"}, expression.getArrayKeys(EMPTY));
    }

    @Test
    void singleScalarRejectsExcessRowsBeforeInvokingBody() {
        Probe function = register("f", VALUE);
        assertNull(function.execute(new Object[][]{{"a"}, {"b"}}));
        assertNull(new DynamicFunctionReference<>(function).execute(EMPTY, "a", "b"));
        assertNull(function.params);
    }

    @Test
    void defaultAndKeyNormalizationNeverModifyCallerOwnedRows() {
        Parameter<String> optional = new Parameter<>("value", TEXT, true, text("default"));
        Probe function = register("f", optional, LIST);
        String[] original = {"argument"};
        String[][] caller = {null, original};
        assertArrayEquals(new String[]{"default"}, function.execute(caller));
        assertNotSame(caller, function.params);
        assertNull(caller[0]);
        assertSame(original, caller[1]);
        assertArrayEquals(new String[]{"argument"}, original);
        assertArrayEquals(new Object[]{new KeyedValue<>("1", "argument")}, function.params[1]);
    }

    @Test
    void nullPluralElementsFollowMissingValueAndDefaultRules() {
        Probe function = register("f", LIST);
        Function.executeWithNulls = false;
        assertNull(function.execute(new Object[][]{{null}}));
        assertNull(function.params);
        assertArrayEquals(new String[]{"a", "b"}, function.execute(new Object[][]{{null, "a", null, "b"}}));

        Probe withDefault = register("g", new Parameter<>("values", TEXT, false, text("fallback")));
        assertArrayEquals(new String[]{"fallback"}, withDefault.execute(new Object[][]{{null}}));
        assertArrayEquals(new Object[]{new KeyedValue<>("1", "fallback")}, withDefault.params[0]);
        Function.executeWithNulls = true;
        function.execute(new Object[][]{{null}});
        assertNotNull(function.params);
        assertNull(function.params[0]);
    }

    @Test
    void duplicateParameterNamesFailParsingAndBothSignatureConstructors() {
        assertNull(Parameter.parse("x: text, x: integer"));
        Parameter<Integer> duplicate = new Parameter<>("value", new ClassInfo<>(Integer.class), true, null);
        assertThrows(IllegalArgumentException.class, () -> signature("f", VALUE, duplicate));
        assertThrows(IllegalArgumentException.class, () -> new Signature<>(null, "f",
                Map.of("one", VALUE, "two", duplicate), String.class, false));
    }

    @Test
    void quotedDefaultsPreserveCommasSpacesAndEscapedQuotesJustLikeCalls() {
        List<Parameter<?>> parameters = Parameter.parse("x: text = \" a, b \", count: integer = 2");
        assertNotNull(parameters);
        assertEquals(2, parameters.size());
        assertEquals(" a, b ", parameters.getFirst().getDefaultExpression().getSingle(EMPTY));
        assertEquals(2, parameters.getLast().getDefaultExpression().getSingle(EMPTY));
        assertEquals("", Parameter.newInstance("x", TEXT, true, "\"\"").getDefaultExpression().getSingle(EMPTY));
        String literal = "\"a, \\\"b\\\"\"";
        Parameter<String> optional = Parameter.newInstance("x", TEXT, true, literal);
        assertNotNull(optional);
        register("echo", optional);
        FunctionReference<?> implicit = FunctionReference.parse("echo()", null, null);
        FunctionReference<?> explicit = FunctionReference.parse("echo(" + literal + ")", null, null);
        assertArrayEquals(new String[]{"a, \"b\""}, implicit.execute(EMPTY));
        assertArrayEquals(implicit.execute(EMPTY), explicit.execute(EMPTY));
        assertNull(Parameter.parse("x: text = \"unterminated, y: integer"));
    }

    @Test
    void consignBoxesAllPrimitiveArrayTypesAndPreservesReferenceRows() {
        String[] strings = {"x"};
        Object[][] result = FunctionReference.consign(new int[]{1, 2}, new double[]{3.5}, new boolean[]{true},
                new long[]{4}, new char[]{'a'}, new byte[]{5}, new short[]{6}, new float[]{7.5f},
                new int[0], strings, null, "scalar");
        assertArrayEquals(new Object[][]{{1, 2}, {3.5}, {true}, {4L}, {'a'}, {(byte) 5}, {(short) 6},
                {7.5f}, {}, {"x"}, null, {"scalar"}}, result);
        assertSame(strings, result[9]);
    }

    @Test
    void rejectsEmptyTokensIncludingTrailingCommasButAllowsQuotedCommas() {
        for (String args : List.of("\"x\",", "\"x\",   ", ",", ",\"x\"", "\"a\",,\"b\"")) {
            assertNull(FunctionReference.parse("echo(" + args + ")", null, null), args);
        }
        for (String args : List.of("x: text,", "x: text,   ", ",", ",x: text", "x: text,,y: integer")) {
            assertNull(Parameter.parse(args), args);
        }
        assertNotNull(FunctionReference.parse("echo(\"x,\")", null, null));
        assertNotNull(Parameter.parse("x: text = \"x,\""));
        assertNotNull(FunctionReference.parse("echo( )", null, null));
        assertTrue(Parameter.parse(" ").isEmpty());
    }

    private static SimpleLiteral<Object> objectLiteral(Object value) {
        return new SimpleLiteral<>(new Object[]{value}, Object.class, true);
    }

    private static class KeyedText extends SimpleExpression<String> implements KeyProviderExpression<String> {
        private final String value;
        private final String key;

        KeyedText(String value, String key) {
            this.value = value;
            this.key = key;
        }

        @Override
        protected String[] get(SkriptEvent event) {
            return new String[]{value};
        }

        @Override
        public String[] getArrayKeys(SkriptEvent event) {
            return new String[]{key};
        }

        @Override
        public Class<String> getReturnType() {
            return String.class;
        }
    }

    private static class Probe extends Function<String> {
        Object[][] params;
        String[] keys;
        boolean fail;
        int resets;

        Probe(Signature<String> signature) {
            super(signature);
        }

        @Override
        public String[] execute(FunctionEvent<?> event, Object[][] params) {
            this.params = params;
            Object[] row = params.length == 0 || params[0] == null ? new Object[0] : params[0];
            String[] values = new String[row.length];
            keys = new String[row.length];
            for (int i = 0; i < row.length; i++) {
                if (row[i] instanceof KeyedValue<?> pair) {
                    values[i] = pair.value().toString();
                    keys[i] = pair.key();
                } else {
                    values[i] = String.valueOf(row[i]);
                    keys[i] = String.valueOf(i + 1);
                }
            }
            if (fail) {
                throw new IllegalStateException("body failed");
            }
            return values;
        }

        @Override
        public String[] returnedKeys() {
            return keys;
        }

        @Override
        public boolean resetReturnValue() {
            resets++;
            if (keys != null) {
                Arrays.fill(keys, null);
                keys = null;
            }
            return true;
        }
    }
}
