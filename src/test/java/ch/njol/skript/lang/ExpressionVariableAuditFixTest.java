package ch.njol.skript.lang;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.njol.skript.Skript;
import ch.njol.skript.SkriptAPIException;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.classes.Changer.ChangerUtils;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.lang.util.ConvertedExpression;
import ch.njol.skript.lang.util.ConvertedKeyProviderExpression;
import ch.njol.skript.lang.util.ConvertedLiteral;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.lang.util.common.AnyValued;
import ch.njol.skript.registrations.Classes;
import ch.njol.skript.util.LiteralUtils;
import ch.njol.skript.util.StringMode;
import ch.njol.skript.variables.Variables;
import java.lang.ref.Reference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.registration.SyntaxRegistry;

@SuppressWarnings("removal")
class ExpressionVariableAuditFixTest {

    private static final SkriptEvent EVENT = SkriptEvent.EMPTY;

    @AfterEach
    void cleanup() {
        Variables.clearAll();
        Classes.clearClassInfos();
    }

    @SafeVarargs
    private static <T> Variable<T> variable(String name, Class<? extends T>... types) {
        return Objects.requireNonNull(Variable.newInstance(name, types));
    }

    private static SkriptEvent event(Object handle) {
        return new SkriptEvent(handle, null, null, null);
    }

    @Test
    void localsUseIdentityForBothHandlesAndHandlelessEvents() {
        record Move(int count) {}
        var first = event(new Move(2));
        var second = event(new Move(2));
        assertEquals(first, second);
        var local = variable("_value", String.class);
        local.change(first, new Object[]{"first"}, ChangeMode.SET);
        assertNull(local.getSingle(second));
        assertEquals("first", local.getSingle(event(first.handle())));

        var one = event(null);
        var two = event(null);
        assertEquals(one, two);
        local.change(one, new Object[]{"one"}, ChangeMode.SET);
        local.change(two, new Object[]{"two"}, ChangeMode.SET);
        assertEquals("one", local.getSingle(one));
        assertEquals("two", local.getSingle(two));
    }

    @Test
    void missingLocalReadsAndPrefixRemovalDrainDeadScopesWithoutCreatingOne() throws ReflectiveOperationException {
        Variables.clearAll();
        // The public read results are identical for an absent scope and an allocated empty one.
        var field = Variables.class.getDeclaredField("LOCAL_VARIABLES");
        field.setAccessible(true);
        Map<?, ?> scopes = (Map<?, ?>) field.get(null);
        Variables.setVariable("old", 1, EVENT, true);
        assertEquals(1, scopes.size());
        // Simulate collection deterministically instead of depending on GC timing.
        assertTrue(((Reference<?>) scopes.keySet().iterator().next()).enqueue());

        var missing = event(new Object());
        assertNull(Variables.getVariable("items::1", missing, true));
        assertTrue(scopes.isEmpty());
        assertTrue(Variables.getVariablesWithPrefix("items::", missing, true).isEmpty());
        assertTrue(scopes.isEmpty());
        Variables.removePrefix("items::", missing, true);
        assertTrue(scopes.isEmpty());

        Variables.appendList("items::", new Object[]{42}, missing, true);
        assertEquals(1, scopes.size());
        assertEquals(42, Variables.getVariable("items::1", missing, true));
    }

    @Test
    void listOrderComparesEachPathComponentNumericallyWithoutMergingKeys() {
        var scores = variable("scores::*", String.class);
        String[] keys = {"10", "2::10", "11", "bob", "1", "2::3", "2", "alice", "01", "10::1"};
        scores.change(EVENT, keys, ChangeMode.SET, keys);
        String[] expected = {"01", "1", "2", "2::3", "2::10", "10", "10::1", "11", "alice", "bob"};
        assertArrayEquals(expected, scores.getArray(EVENT));
        assertArrayEquals(expected, scores.getArrayKeys(EVENT));
    }

    @Test
    void appendUsesLongIndicesAndRejectsOverflowBeforeWriting() {
        var list = variable("long::*", Integer.class);
        Variables.setVariable("long::2147483647", 1, EVENT, false);
        list.change(EVENT, new Object[]{2}, ChangeMode.ADD);
        assertArrayEquals(new String[]{"2147483647", "2147483648"}, list.getArrayKeys(EVENT));
        Variables.setVariable("long::" + (Long.MAX_VALUE - 1), 3, EVENT, false);
        assertThrows(ArithmeticException.class, () -> list.change(EVENT, new Object[]{4, 5}, ChangeMode.ADD));
        assertArrayEquals(new Integer[]{1, 2, 3}, list.getArray(EVENT));
        list.change(EVENT, new Object[]{4}, ChangeMode.ADD);
        assertEquals(4, Variables.getVariable("long::" + Long.MAX_VALUE, EVENT, false));
        assertThrows(ArithmeticException.class, () -> list.change(EVENT, new Object[]{5}, ChangeMode.ADD));
    }

    @Test
    void appendRejectsOversizedPositiveIndicesWithoutPartialWrites() {
        var list = variable("large::*", Integer.class);
        for (String index : List.of("9223372036854775808", "99999999999999999999999999", "+99999999999999999999")) {
            String key = "large::" + index;
            Variables.setVariable(key, 1, EVENT, false);
            long revision = Variables.modificationCount();
            assertThrows(ArithmeticException.class, () -> list.change(EVENT, new Object[]{2, 3}, ChangeMode.ADD));
            assertEquals(revision, Variables.modificationCount());
            assertEquals(Map.of(key, 1), Variables.getVariablesWithPrefix("large::", EVENT, false));
            Variables.removePrefix("large::", EVENT, false);
        }

        Variables.setVariable("large::+00000000000000000000000002", 1, EVENT, false);
        list.change(EVENT, new Object[]{2}, ChangeMode.ADD);
        assertEquals(2, Variables.getVariable("large::3", EVENT, false));
    }

    @Test
    void concurrentWritersKeepEveryScalarIncrementKeyedIncrementAndAppend() throws Exception {
        int workers = 4;
        int perWorker = 100;
        var start = new CountDownLatch(1);
        List<Future<?>> jobs = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(workers)) {
            for (int i = 0; i < workers; i++) {
                int offset = i * perWorker;
                jobs.add(pool.submit(() -> {
                    var count = variable("_count", Integer.class);
                    var keyed = variable("totals::*", Integer.class);
                    var list = variable("items::*", Integer.class);
                    start.await();
                    for (int j = 0; j < perWorker; j++) {
                        count.change(EVENT, new Object[]{1}, ChangeMode.ADD);
                        keyed.change(EVENT, new Object[]{1}, ChangeMode.ADD, new String[]{"alice"});
                        list.change(EVENT, new Object[]{offset + j}, ChangeMode.ADD);
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var job : jobs) {
                job.get();
            }
        }
        int expected = workers * perWorker;
        assertEquals(expected, Variables.getVariable("count", EVENT, true));
        assertEquals(expected, Variables.getVariable("totals::alice", EVENT, false));
        var items = variable("items::*", Integer.class);
        assertArrayEquals(IntStream.range(0, expected).toArray(),
                items.stream(EVENT).mapToInt(Integer::intValue).sorted().toArray());
        assertArrayEquals(IntStream.rangeClosed(1, expected).mapToObj(Integer::toString).toArray(),
                items.getArrayKeys(EVENT));
    }

    @Test
    void typedListFiltersKeysAndSeesExternalWrites() {
        var scores = variable("scores::*", Integer.class);
        var writer = variable("scores::*", Object.class);
        writer.change(EVENT, new Object[]{1, "invalid", 3}, ChangeMode.SET);
        assertArrayEquals(new Integer[]{1, 3}, scores.getArray(EVENT));
        assertArrayEquals(new String[]{"1", "3"}, scores.getArrayKeys(EVENT));
        var pairs = scores.keyedStream(EVENT);

        scores.getArray(EVENT);
        writer.change(EVENT, new Object[]{4}, ChangeMode.ADD);
        assertEquals(List.of(new KeyedValue<>("1", 1), new KeyedValue<>("3", 3)), pairs.toList());
        assertArrayEquals(new String[]{"1", "3", "4"}, scores.getArrayKeys(EVENT));
        scores.getArray(EVENT);
        Variables.setVariable("scores::1", null, EVENT, false);
        assertArrayEquals(new String[]{"3", "4"}, scores.getArrayKeys(EVENT));
        Variables.setVariable("scores::2", 2, EVENT, false);
        assertArrayEquals(new Integer[]{2, 3, 4}, scores.getAll(EVENT));
        assertArrayEquals(new String[]{"2", "3", "4"}, scores.getAllKeys(EVENT));
    }

    @Test
    void inPlaceTransformsKeepCustomKeysAndRemoveOnlyNullResults() {
        var list = variable("scores::*", Integer.class);
        list.change(EVENT, new Object[]{2, 3}, ChangeMode.SET, new String[]{"alice", "bob"});
        Variables.setVariable("scores::other", "hidden", EVENT, false);
        list.changeInPlace(EVENT, n -> n + 1);
        assertArrayEquals(new String[]{"alice", "bob"}, list.getArrayKeys(EVENT));
        assertArrayEquals(new Integer[]{3, 4}, list.getArray(EVENT));
        list.changeInPlace(EVENT, n -> n == 3 ? null : n * 2, true);
        list.changeInPlace(EVENT, n -> "invalid");
        assertEquals(Map.of("scores::bob", 8, "scores::other", "hidden"),
                Variables.getVariablesWithPrefix("scores::", EVENT, false));
    }

    @Test
    void scalarInPlaceMapperCanWriteAnotherKeyInTheSameScope() {
        var count = variable("count", Integer.class);
        count.change(EVENT, new Object[]{7}, ChangeMode.SET);
        count.changeInPlace(EVENT, value -> {
            Variables.setVariable("previous", value, EVENT, false);
            return value + 1;
        });
        assertEquals(7, Variables.getVariable("previous", EVENT, false));
        assertEquals(8, count.getSingle(EVENT));
    }

    @Test
    void typedArithmeticPreservesIntegralAndFloatingDeclarations() {
        var count = variable("count", Integer.class);
        count.change(EVENT, new Object[]{5}, ChangeMode.SET);
        count.change(EVENT, new Object[]{3L}, ChangeMode.ADD);
        assertEquals(8, Variables.getVariable("count", EVENT, false));
        count.change(EVENT, new Object[]{2}, ChangeMode.REMOVE);
        assertEquals(6, count.getSingle(EVENT));
        count.change(EVENT, new Object[]{Integer.MAX_VALUE}, ChangeMode.ADD);
        assertEquals(6, count.getSingle(EVENT));

        var keyed = variable("ratios::*", Float.class);
        keyed.change(EVENT, new Object[]{1.5f}, ChangeMode.SET, new String[]{"a"});
        keyed.change(EVENT, new Object[]{0.25}, ChangeMode.REMOVE, new String[]{"a"});
        assertEquals(1.25f, Variables.getVariable("ratios::a", EVENT, false));
    }

    @Test
    void objectCommonSupertypeDoesNotOverrideDeclaredAlternatives() {
        Variable<Object> value = variable("choice", Integer.class, String.class);
        value.change(EVENT, new Object[]{true}, ChangeMode.SET);
        assertNull(Variables.getVariable("choice", EVENT, false));
        Variables.setVariable("choice", false, EVENT, false);
        assertNull(value.getSingle(EVENT));
        value.change(EVENT, new Object[]{"good"}, ChangeMode.SET);
        assertEquals("good", value.getSingle(EVENT));
        value.change(EVENT, new Object[]{4}, ChangeMode.SET);
        value.change(EVENT, new Object[]{3}, ChangeMode.ADD);
        assertEquals(7, value.getSingle(EVENT));
    }

    @Test
    void keyedWritesRequireMatchingLengthsOrOneBroadcastValue() {
        var list = variable("scores::*", Integer.class);
        String[] keys = {"a", "b", "c"};
        list.change(EVENT, new Object[]{1, 2, 3}, ChangeMode.SET, keys);
        list.change(EVENT, new Object[]{2}, ChangeMode.ADD, keys);
        assertThrows(IllegalArgumentException.class, () -> list.change(EVENT, new Object[]{4, 5}, ChangeMode.SET, keys));
        assertThrows(IllegalArgumentException.class, () -> list.change(EVENT, new Object[]{6, 7}, ChangeMode.ADD, new String[]{"a"}));
        assertThrows(IllegalArgumentException.class, () -> list.change(EVENT, new Object[]{1}, ChangeMode.SET, new String[0]));
        assertThrows(IllegalArgumentException.class, () -> list.change(EVENT, new Object[0], ChangeMode.SET, keys));
        assertArrayEquals(new Integer[]{3, 4, 5}, list.getArray(EVENT));
        list.change(EVENT, new Object[0], ChangeMode.RESET, new String[]{"b"});
        assertArrayEquals(new String[]{"a", "c"}, list.getArrayKeys(EVENT));
        list.change(EVENT, new Object[0], ChangeMode.DELETE, new String[0]);
        assertEquals(0, list.getArray(EVENT).length);
    }

    private static final class EventPlayer extends SimpleExpression<String> {
        @Override
        protected String[] get(SkriptEvent event) {
            return new String[]{(String) event.handle()};
        }

        @Override
        public Class<String> getReturnType() {
            return String.class;
        }

        @Override
        public boolean isSingle() {
            return true;
        }
    }

    @Test
    void variableNameParsesOnceAndEvaluatesAgainstEachEvent() {
        var registry = Skript.instance().syntaxRegistry();
        var original = registry.syntaxes(SyntaxRegistry.EXPRESSION);
        registry.clear(SyntaxRegistry.EXPRESSION);
        Variable<Integer> balance;
        try {
            Skript.registerExpression(EventPlayer.class, String.class, ExpressionType.EVENT, "player");
            balance = variable("balance::%player%", Integer.class);
        } finally {
            registry.clear(SyntaxRegistry.EXPRESSION);
            original.forEach(info -> registry.register(SyntaxRegistry.EXPRESSION, info));
        }
        assertFalse(balance.getName().isSimple());
        assertEquals("balance::%player%", balance.getName().toString(null, false));
        var alice = event("alice");
        var bob = event("bob");
        balance.change(alice, new Object[]{10}, ChangeMode.SET);
        balance.change(bob, new Object[]{20}, ChangeMode.SET);
        assertEquals(10, balance.getSingle(alice));
        assertEquals(20, Variables.getVariable("balance::bob", bob, false));
        assertEquals("balance::alice", balance.getName().toString(alice, true));
        assertNull(Variables.getVariable("balance::%player%", EVENT, false));
    }

    @Test
    void variableNamesKeepUnknownOrIncompleteSegmentsAndResolveLocalReferences() {
        var simple = VariableString.newInstance("plain", StringMode.VARIABLE_NAME);
        assertTrue(simple.isSimple());
        assertEquals("plain", simple.toString(EVENT));
        var mixed = VariableString.newInstance("a%{_key}%::%unknown%::%{_key}%-%", StringMode.VARIABLE_NAME);
        Variables.setVariable("key", "abc", EVENT, true);
        assertEquals("aabc::%unknown%::abc-%", mixed.toString(EVENT));
        Variables.setVariable("key", "xyz", EVENT, true);
        assertEquals("axyz::%unknown%::xyz-%", mixed.toString(EVENT, true));
    }

    private record SingleString(String value) implements Expression<String> {
        @Override
        public String getSingle(SkriptEvent event) {
            return value;
        }

        @Override
        public Class<String> getReturnType() {
            return String.class;
        }

        @Override
        public String toString(SkriptEvent event, boolean debug) {
            return value;
        }
    }

    @Test
    void expressionDefaultsCreateTypedArraysAndRejectMissingImplementations() {
        String[] present = new SingleString("text").getArray(EVENT);
        String[] absent = new SingleString(null).getArray(EVENT);
        assertArrayEquals(new String[]{"text"}, present);
        assertArrayEquals(new String[0], absent);
        Expression<String> missing = (event, debug) -> "missing";
        assertThrows(UnsupportedOperationException.class, () -> missing.getSingle(EVENT));
        assertThrows(UnsupportedOperationException.class, () -> missing.getArray(EVENT));
    }

    @SafeVarargs
    private static <T> ExpressionList<T> list(Class<T> type, boolean and, Expression<? extends T>... children) {
        return new ExpressionList<>(children, type, and);
    }

    private static void checkBothOverloads(Expression<Integer> expr, Predicate<Integer> checker, boolean expected) {
        assertEquals(expected, expr.check(EVENT, checker));
        assertEquals(expected, expr.check(EVENT, checker, false));
        assertEquals(!expected, expr.check(EVENT, checker, true));
    }

    @Test
    void checksCombineEveryAndChildBeforeApplyingNegation() {
        var both = new SimpleLiteral<>(new Integer[]{1, 2}, Integer.class, true);
        var either = new SimpleLiteral<>(new Integer[]{1, 2}, Integer.class, false);
        var and = list(Integer.class, true, new SimpleLiteral<>(1, false), new SimpleLiteral<>(2, false));
        Predicate<Integer> even = n -> n % 2 == 0;
        checkBothOverloads(both, even, false);
        checkBothOverloads(either, even, true);
        checkBothOverloads(and, even, false);
        checkBothOverloads(and, n -> n > 0, true);
        checkBothOverloads(and, n -> n < 0, false);
        and.invertAnd();
        checkBothOverloads(and, even, true);
        checkBothOverloads(list(Integer.class, true, and, new SimpleLiteral<>(4, false)), even, true);
    }

    @Test
    void expressionListsTrackInversionAndUseChildSelectionForArrays() {
        var choice = list(String.class, false, LiteralString.of("a"), LiteralString.of("b"));
        var parent = list(String.class, false, choice, LiteralString.of("c"));
        assertTrue(parent.isSingle());
        choice.invertAnd();
        assertFalse(choice.isSingle());
        assertFalse(parent.isSingle());
        assertThrows(UnsupportedOperationException.class, () -> choice.getSingle(EVENT));
        choice.invertAnd();
        assertTrue(choice.isSingle());
        assertTrue(List.of("a", "b").contains(choice.getSingle(EVENT)));
        parent.invertAnd();
        assertFalse(parent.isSingle());
        String[] selected = parent.getArray(EVENT);
        assertEquals(2, selected.length);
        assertTrue(List.of("a", "b").contains(selected[0]));
        assertEquals("c", selected[1]);
        assertArrayEquals(new String[]{"a", "b", "c"}, parent.getAll(EVENT));
    }

    @Test
    void allLiteralListConstructorsKeepAnEmptyLiteralArrayForNullInput() {
        for (var empty : List.of(
                new LiteralList<>(null, String.class, true),
                new LiteralList<>(null, String.class, new Class<?>[]{String.class}, true),
                new LiteralList<>(null, String.class, true, null),
                new LiteralList<>(null, String.class, new Class<?>[]{String.class}, true, null))) {
            assertEquals(0, empty.getExpressions().length);
            assertEquals(Literal[].class, empty.getExpressions().getClass());
        }
    }

    @Test
    void orExpressionsAndLiteralsSelectOneButExposeAllAlternatives() {
        var choices = new SimpleExpression<Integer>() {
            @Override
            protected Integer[] get(SkriptEvent event) {
                return new Integer[]{1, 2, 3};
            }

            @Override
            public Class<Integer> getReturnType() {
                return Integer.class;
            }

            @Override
            public boolean getAnd() {
                return false;
            }
        };
        var literal = new SimpleLiteral<>(new Integer[]{1, 2, 3}, Integer.class, false);
        for (Expression<Integer> expression : List.of(choices, literal)) {
            assertEquals(1, expression.getArray(EVENT).length);
            assertTrue(List.of(1, 2, 3).contains(expression.getSingle(EVENT)));
            var iterator = expression.iterator(EVENT);
            assertTrue(List.of(1, 2, 3).contains(iterator.next()));
            assertFalse(iterator.hasNext());
            assertArrayEquals(new Integer[]{1, 2, 3}, expression.getAll(EVENT));
        }
    }

    @Test
    void convertedExpressionsPreserveAllChoicesAndKeyProviderCapabilities() {
        var choice = new SimpleLiteral<>(new Integer[]{3, 4}, Integer.class, false);
        var converted = ConvertedExpression.newInstance(choice, Number.class);
        assertEquals(1, converted.getArray(EVENT).length);
        assertArrayEquals(new Number[]{3, 4}, converted.getAll(EVENT));

        var keyed = variable("items::*", Object.class);
        keyed.change(EVENT, new Object[]{1, "bad", 3}, ChangeMode.SET, new String[]{"a", "b", "c"});
        var convertedKeys = ConvertedExpression.newInstance(keyed, Integer.class);
        assertInstanceOf(ConvertedKeyProviderExpression.class, convertedKeys);
        var provider = (KeyProviderExpression<?>) convertedKeys;
        assertArrayEquals(new Integer[]{1, 3}, convertedKeys.getArray(EVENT));
        assertArrayEquals(new String[]{"a", "c"}, provider.getArrayKeys(EVENT));
        assertArrayEquals(new Integer[]{1, 3}, convertedKeys.getAll(EVENT));
        assertArrayEquals(new String[]{"a", "c"}, provider.getAllKeys(EVENT));
    }

    @Test
    void convertedLiteralCardinalityDependsOnConvertedDataAndAndFlag() {
        var many = new ConvertedLiteral<>(new SimpleLiteral<>(1, false), new Integer[]{1, 2}, Integer.class);
        assertFalse(many.isSingle());
        assertThrows(SkriptAPIException.class, () -> many.getSingle(EVENT));
        checkBothOverloads(many, n -> n == 1, false);
        var source = new SimpleLiteral<>(new Integer[]{1, 2}, Integer.class, true);
        var one = new ConvertedLiteral<>(source, new Integer[]{2}, Integer.class);
        assertTrue(one.isSingle());
        assertEquals(2, one.getSingle(EVENT));
        var choice = new SimpleLiteral<>(new Integer[]{1, 2}, Integer.class, false);
        var either = new ConvertedLiteral<>(choice, new Integer[]{1, 2}, Integer.class);
        assertTrue(either.isSingle());
        assertTrue(List.of(1, 2).contains(either.getSingle(EVENT)));
    }

    @Test
    void keyedValuesCompactNullsAndMatchMapEntryEquality() {
        var source = KeyedValue.zip(new Integer[]{1, 2, 3}, new String[]{"a", "b", "c"});
        var mapped = KeyedValue.map(source, n -> n == 2 ? null : "v" + n);
        assertEquals(2, mapped.length);
        assertEquals(List.of("a", "c"), KeyedValue.unzip(mapped).keys());
        assertEquals(List.of("v1", "v3"), KeyedValue.unzip(mapped).values());
        source[1] = null;
        assertEquals(List.of(1, 3), KeyedValue.unzip(source).values());
        assertEquals(List.of("a", "c"), KeyedValue.unzip(Arrays.asList(source).iterator()).keys());
        assertEquals(2, KeyedValue.map(source, String::valueOf).length);
        var entry = Map.entry("a", 1);
        assertEquals(source[0], entry);
        assertEquals(entry, source[0]);
        assertEquals(entry.hashCode(), source[0].hashCode());
    }

    private record ChangeTarget(Class<?>[] accepted) implements Expression<Object> {
        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return accepted;
        }

        @Override
        public String toString(SkriptEvent event, boolean debug) {
            return "target";
        }
    }

    @Test
    void changersAcceptSubtypesOnlyAndKeepValuelessModesDistinctFromUnsupported() {
        var number = new ChangeTarget(new Class<?>[]{Number.class});
        var text = new ChangeTarget(new Class<?>[]{String.class});
        var none = new ChangeTarget(new Class<?>[0]);
        var unsupported = new ChangeTarget(null);
        assertTrue(ChangerUtils.acceptsChange(number, ChangeMode.SET, Integer.class));
        assertFalse(ChangerUtils.acceptsChange(number, ChangeMode.SET, Object.class));
        assertTrue(ChangerUtils.acceptsChangeTypes(number.accepted(), Integer.class));
        assertFalse(ChangerUtils.acceptsChangeTypes(number.accepted(), Object.class));
        assertFalse(ChangerUtils.acceptsChangeTypes(null, String.class));
        assertTrue(ChangerUtils.acceptsChangeTypes(none.accepted(), Object.class));
        assertTrue(ChangerUtils.acceptsChange(none, ChangeMode.DELETE, Object.class));
        assertTrue(ChangerUtils.acceptsChange(none, ChangeMode.RESET, Object.class));
        assertFalse(ChangerUtils.acceptsChange(none, ChangeMode.SET, Object.class));
        assertFalse(ChangerUtils.acceptsChange(unsupported, ChangeMode.DELETE, Object.class));
        assertNull(list(Object.class, true, number, text).acceptChange(ChangeMode.SET));
        assertArrayEquals(new Class<?>[]{Number.class},
                list(Object.class, true, number, new ChangeTarget(new Class<?>[]{Object.class})).acceptChange(ChangeMode.SET));
        assertArrayEquals(new Class<?>[0], list(Object.class, true, none, none).acceptChange(ChangeMode.DELETE));
        assertNull(list(Object.class, true, none, none, unsupported).acceptChange(ChangeMode.RESET));
    }

    @Test
    void syntheticDescriptorsAreExactAndRegisteredSuperclassFallbackStillWorks() {
        Classes.clearClassInfos();
        assertEquals(Object.class, Classes.getSuperClassInfo(Object.class).getC());
        assertEquals(Integer.class, Classes.getSuperClassInfo(Integer.class).getC());
        assertEquals(String.class, Classes.getSuperClassInfo(String.class).getC());
        var number = new ClassInfo<>(Number.class);
        Classes.registerClassInfo(number);
        assertSame(number, Classes.getSuperClassInfo(Long.class));
        var integer = new ClassInfo<>(Integer.class);
        Classes.registerClassInfo(integer);
        assertSame(integer, Classes.getSuperClassInfo(Integer.class));
    }

    private record Token(String text) {}

    private static void registerTokens(AtomicInteger attempts) {
        var info = new ClassInfo<>(Token.class);
        info.setParser(tokenParser(attempts));
        Classes.registerClassInfo(info);
    }

    private static ClassInfo.Parser<Token> tokenParser(AtomicInteger attempts) {
        return new ClassInfo.Parser<>() {
            @Override
            public boolean canParse(ParseContext context) {
                return true;
            }

            @Override
            public Token parse(String input, ParseContext context) {
                attempts.incrementAndGet();
                return input.startsWith("token-") ? new Token(input) : null;
            }
        };
    }

    @Test
    void parserAttachedToAnExactDescriptorRemainsDiscoverable() {
        var attempts = new AtomicInteger();
        Classes.getSuperClassInfo(Token.class).setParser(tokenParser(attempts));
        assertEquals(new Token("token-a"), Classes.parse("token-a", Token.class, ParseContext.DEFAULT));
        assertEquals(1, attempts.get());
    }

    @Test
    void failedExactParserRunsOnlyOnce() {
        var attempts = new AtomicInteger();
        registerTokens(attempts);
        assertNull(Classes.parse("invalid", Token.class, ParseContext.DEFAULT));
        assertEquals(1, attempts.get());
    }

    @Test
    void literalDefenseResolvesNestedListsWithoutMakingUnknownLiteralsSafe() {
        registerTokens(new AtomicInteger());
        var inner = new LiteralList<>(new Literal<?>[]{new UnparsedLiteral("token-a"), new UnparsedLiteral("17")},
                Object.class, false);
        var outer = list(Object.class, true, inner, LiteralString.of("end"));
        assertTrue(LiteralUtils.hasUnparsedLiteral(outer));
        assertFalse(LiteralUtils.canInitSafely(outer));
        var defended = LiteralUtils.defendExpression(outer);
        assertFalse(LiteralUtils.hasUnparsedLiteral(defended));
        assertTrue(LiteralUtils.canInitSafely(defended));
        assertTrue(defended.getAnd());
        var child = ((ExpressionList<?>) defended).getExpressions()[0];
        assertInstanceOf(LiteralList.class, child);
        assertFalse(child.getAnd());
        assertArrayEquals(new Object[]{new Token("token-a"), 17, "end"}, defended.getAll(EVENT));
        var unresolved = list(Object.class, true, outer, new UnparsedLiteral("not-a-token"));
        assertFalse(LiteralUtils.canInitSafely(LiteralUtils.defendExpression(unresolved)));
        assertFalse(LiteralUtils.canInitSafely(null));
        assertNull(LiteralUtils.defendExpression(null));
    }

    @Test
    void nullStringConversionDoesNotResetAValue() {
        var target = new AnyValued<String>() {
            private String value = "original";

            @Override
            public String value() {
                return value;
            }

            @Override
            public Class<String> valueType() {
                return String.class;
            }

            @Override
            public void changeValue(String value) {
                this.value = value;
            }
        };
        target.changeValueSafely(new Object() {
            @Override
            public String toString() {
                return null;
            }
        });
        assertEquals("original", target.value());
    }

    @Test
    void safeValueChangesIgnoreFailedParsingAndConversionButAllowExplicitNull() {
        registerTokens(new AtomicInteger());
        var target = new AnyValued<Token>() {
            private Token token;
            private int changes;

            @Override
            public Token value() {
                return token;
            }

            @Override
            public Class<Token> valueType() {
                return Token.class;
            }

            @Override
            public void changeValue(Token value) {
                changes++;
                token = value;
            }
        };
        target.changeValueSafely("token-good");
        target.changeValueSafely("invalid");
        target.changeValueSafely(42);
        assertEquals(new Token("token-good"), target.value());
        assertEquals(1, target.changes);
        target.changeValueSafely(null);
        assertNull(target.value());
        assertEquals(2, target.changes);
    }
}
