package org.skriptlang.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.config.Config;
import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.config.SimpleNode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.Literal;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.SyntaxElement;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.registrations.Classes;
import ch.njol.util.Kleenean;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.common.properties.conditions.PropCondContains;
import org.skriptlang.skript.common.properties.expressions.PropExprValueOf;
import org.skriptlang.skript.lang.arithmetic.Arithmetics;
import org.skriptlang.skript.lang.arithmetic.Operator;
import org.skriptlang.skript.lang.comparator.Comparator;
import org.skriptlang.skript.lang.comparator.Comparators;
import org.skriptlang.skript.lang.comparator.Relation;
import org.skriptlang.skript.lang.condition.Conditional;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.entry.ContainerEntryData;
import org.skriptlang.skript.lang.entry.EntryContainer;
import org.skriptlang.skript.lang.entry.EntryData;
import org.skriptlang.skript.lang.entry.EntryValidator;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.lang.experiment.Experiment;
import org.skriptlang.skript.lang.experiment.Experimented;
import org.skriptlang.skript.lang.experiment.LifeCycle;
import org.skriptlang.skript.lang.properties.Property;
import org.skriptlang.skript.lang.properties.Property.PropertyInfo;
import org.skriptlang.skript.lang.properties.PropertyBaseExpression;
import org.skriptlang.skript.lang.properties.PropertyBaseSyntax;
import org.skriptlang.skript.lang.properties.PropertyMap;
import org.skriptlang.skript.lang.properties.PropertyRegistry;
import org.skriptlang.skript.lang.properties.handlers.ContainsHandler;
import org.skriptlang.skript.lang.properties.handlers.TypedValueHandler;
import org.skriptlang.skript.lang.properties.handlers.base.ExpressionPropertyHandler;
import org.skriptlang.skript.lang.script.Script;
import org.skriptlang.skript.lang.script.ScriptData;
import org.skriptlang.skript.lang.structure.Structure;
import org.skriptlang.skript.lang.structure.StructureInfo;
import org.skriptlang.skript.lang.util.SkriptQueue;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;
import org.skriptlang.skript.registration.SyntaxRegistryService;
import org.skriptlang.skript.util.Priority;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class ModernSkriptLangAuditFixTest {

    private static final SkriptEvent EVENT = new SkriptEvent("current event", null, null, null);

    @Test
    void dynamicConversionStopsAtPlainObjectAndStillDispatchesConcreteValues() {
        record Target() {}
        record Source() {}
        var dynamic = Converters.getConverter(Object.class, Target.class);
        assertNull(dynamic.convert(new Object()));
        assertNull(Converters.convert(new Object(), Target.class));
        Converters.registerConverter(Source.class, Target.class, source -> new Target());
        assertEquals(new Target(), dynamic.convert(new Source()));
        assertSame(EVENT, Converters.convert(EVENT, Object.class));
    }

    @Test
    void multipleTargetsSkipNullResultsAndStopAtTheFirstSuccess() {
        record Source() {}
        record Rejected() {}
        record Accepted() {}
        record Unused() {}
        Converters.registerConverter(Source.class, Rejected.class, value -> null);
        Converters.registerConverter(Source.class, Accepted.class, value -> new Accepted());
        Converters.registerConverter(Source.class, Unused.class, value -> fail("Already converted"));
        Class<?>[] targets = {Rejected.class, Accepted.class, Unused.class};
        assertEquals(new Accepted(), Converters.convert(new Source(), targets));
    }

    @Test
    void registeringConverterRefreshesCachedConversionComparisonAndArithmetic() {
        record Source(int n) {}
        record Target(int n) {}
        Operator operator = new Operator("audit-late", Priority.base(), "late");
        Arithmetics.registerOperation(operator, Target.class, (a, b) -> new Target(a.n() + b.n()));
        assertNull(Converters.getConverter(Source.class, Target.class));
        assertNull(Comparators.getComparator(Source.class, Target.class));
        assertNull(Arithmetics.lookupOperationInfo(operator, Source.class, Target.class));

        Converters.registerConverter(Source.class, Target.class, source -> new Target(source.n()));
        assertEquals(new Target(3), Converters.convert(new Source(3), Target.class));
        assertEquals(Relation.EQUAL, Comparators.compare(new Source(3), new Target(3)));
        assertTrue(Arithmetics.operationExists(operator, Source.class, Target.class));
        assertNull(Arithmetics.getOperationInfo(operator, Source.class, Target.class));
        var operation = Arithmetics.lookupOperationInfo(operator, Source.class, Target.class);
        assertEquals(new Target(5), operation.operation().calculate(new Source(2), new Target(3)));
    }

    @Test
    void newChainsInvalidateMissesInAllDependentCaches() {
        record Start() {}
        record Middle() {}
        record End() {}
        Converters.registerConverter(Start.class, Middle.class, value -> new Middle());
        Converters.registerConverter(Middle.class, End.class, value -> new End());
        Operator operator = new Operator("audit-chain", Priority.base(), "chain");
        Arithmetics.registerOperation(operator, End.class, (a, b) -> b);
        assertNull(Converters.convert(new Start(), End.class));
        assertNull(Comparators.getComparator(Start.class, End.class));
        assertFalse(Arithmetics.operationExists(operator, Start.class, End.class));
        Converters.createChainedConverters();
        assertEquals(new End(), Converters.convert(new Start(), End.class));
        assertEquals(Relation.EQUAL, Comparators.compare(new Start(), new End()));
        assertTrue(Arithmetics.operationExists(operator, Start.class, End.class));
    }

    @Test
    void identicalClassesPreferEqualityUntilAnExplicitComparatorIsRegistered() {
        record Item(int value) {}
        record Other() {}
        assertFalse(Comparators.comparatorExists(Object.class, Object.class));
        assertEquals(Relation.NOT_EQUAL, Comparators.compare(new Object(), new Object()));
        Converters.registerConverter(Item.class, Other.class, item -> new Other());
        Comparators.registerComparator(Other.class, Other.class, (a, b) -> Relation.GREATER);
        assertEquals(Relation.EQUAL, Comparators.compare(new Item(1), new Item(1)));
        assertEquals(Relation.NOT_EQUAL, Comparators.compare(new Item(1), new Item(2)));
        Comparators.registerComparator(Item.class, Item.class, (a, b) -> Relation.SMALLER);
        assertEquals(Relation.SMALLER, Comparators.compare(new Item(1), new Item(2)));
    }

    @Test
    void readOnlyQueriesLeaveOperatorSetAloneAndRegistrationRefreshesBothCaches() {
        record Left() {}
        record Right() {}
        Converters.registerConverter(Left.class, Right.class, ignored -> new Right());
        Operator operator = new Operator("audit-new", Priority.base(), "new");
        assertTrue(Arithmetics.getOperations(operator).isEmpty());
        assertTrue(Arithmetics.getAllReturnTypes(operator).isEmpty());
        assertFalse(Arithmetics.operationExists(operator, Right.class, Right.class));
        assertFalse(Arithmetics.operationExists(operator, Left.class, Right.class));
        assertFalse(Arithmetics.getAllOperators().contains(operator));
        Arithmetics.registerOperation(operator, Right.class, (a, b) -> a);
        assertTrue(Arithmetics.getAllOperators().contains(operator));
        assertNotNull(Arithmetics.getOperationInfo(operator, Right.class, Right.class));
        assertTrue(Arithmetics.operationExists(operator, Left.class, Right.class));
    }

    @Test
    void differencesValidateBothOperandsAgainstTheRegisteredType() {
        class Parent {}
        class Child extends Parent {}
        assertNull(Arithmetics.getDifferenceInfo(Child.class));
        Arithmetics.registerDifference(Parent.class, String.class, (left, right) -> "ok");
        assertEquals("ok", Arithmetics.difference(new Child(), new Parent(), String.class));
        assertEquals("ok", Arithmetics.<Parent, String>differenceUnsafe(new Child(), new Parent()));
        assertNull(Arithmetics.difference(new Child(), "bad", String.class));
        assertNull(Arithmetics.differenceUnsafe(new Child(), "bad"));
        assertNull(Arithmetics.difference(null, new Parent(), String.class));
        assertNull(Arithmetics.differenceUnsafe(new Parent(), null));
        assertNull(Arithmetics.difference(new Parent(), new Parent(), Integer.class));
    }

    @Test
    void defaultValuesAreCheckedOnEachCallAndExactRegistrationsReplaceFallbacks() {
        class Parent {}
        class Child extends Parent {}
        assertNull(Arithmetics.getDefaultValue(Child.class));
        Child valid = new Child();
        var supplied = List.of(new Parent(), valid, new Parent()).iterator();
        Arithmetics.registerDefaultValue(Parent.class, supplied::next);
        assertNull(Arithmetics.getDefaultValue(Child.class));
        assertSame(valid, Arithmetics.getDefaultValue(Child.class));
        assertNull(Arithmetics.getDefaultValue(Child.class));
        Child exact = new Child();
        Arithmetics.registerDefaultValue(Child.class, () -> exact);
        assertSame(exact, Arithmetics.getDefaultValue(Child.class));
    }

    private static boolean init(SyntaxElement syntax, int pattern, Expression<?>... args) {
        return syntax.init(args, pattern, Kleenean.FALSE, new ParseResult());
    }

    private static class TestStructure extends Structure {
        Literal<?>[] received;

        @Override
        public boolean init(Literal<?>[] args, int pattern, ParseResult result, EntryContainer entries) {
            received = args;
            return true;
        }

        @Override public boolean load() { return true; }
        @Override public String toString(SkriptEvent event, boolean debug) { return "audit"; }
    }

    @Test
    @SuppressWarnings("removal")
    void structureChecksAllArgumentsBeforeCopyingAndAcceptsOmittedLiterals() {
        TestStructure structure = new TestStructure();
        var literal = new SimpleLiteral<>("x", false);
        var data = ParserInstance.get().getData(Structure.StructureData.class);
        var previousInfo = data.structureInfo;
        Node previousNode = data.node;
        try {
            data.node = new SimpleNode("audit");
            data.structureInfo = new StructureInfo<>(new String[]{"audit"}, TestStructure.class, "test", true);
            assertFalse(init(structure, 0, literal, null, new Values("dynamic")));
            assertNull(structure.received);
            assertTrue(init(structure, 0, literal, null));
            assertArrayEquals(new Literal<?>[]{literal, null}, structure.received);
        } finally {
            data.node = previousNode;
            data.structureInfo = previousInfo;
        }
    }

    private static SectionNode section(String name, Node... children) {
        SectionNode section = new SectionNode(name);
        for (Node child : children)
            section.add(child);
        return section;
    }

    @Test
    void nestedSectionsRemainDistinctAcrossRepeatedEntriesAndValidations() {
        var nested = new ContainerEntryData("child", false, true,
                EntryValidator.builder().addEntry("id", null, false));
        var validator = EntryValidator.builder().addEntryData(nested).build();
        SectionNode first = section("child", new SimpleNode("id: first"));
        SectionNode second = section("child", new SimpleNode("id: second"));
        EntryContainer parent = validator.validate(section("root", first, second));
        assertNotNull(parent);
        assertNotNull(validator.validate(section("other", section("child", new SimpleNode("id: other")))));
        List<EntryContainer> children = parent.getAll("child", EntryContainer.class, false);
        assertEquals(2, children.size());
        assertSame(first, children.get(0).getSource());
        assertSame(second, children.get(1).getSource());
        assertEquals("first", children.get(0).get("id", false));
        assertEquals("second", children.get(1).get("id", false));
        assertSame(children.get(0), parent.get("child", false));
    }

    @Test
    void invalidNestedSectionsFailEvenWhenUnknownNodesAreAllowed() {
        var nested = new ContainerEntryData("child", true, EntryValidator.builder().addEntry("id", null, false));
        SectionNode invalid = section("child");
        assertFalse(nested.canCreateWith(invalid));
        assertNull(nested.getValue(invalid));
        var validator = EntryValidator.builder().addEntryData(nested).unexpectedNodeTester(node -> false).build();
        assertNull(validator.validate(section("root", invalid)));
    }

    @Test
    void eachEntryRetainsTheSeparatorInEffectWhenAdded() {
        var validator = EntryValidator.builder().addEntry("a", null, false)
                .entrySeparator("=").addEntry("b", null, false).entrySeparator(" -> ").build();
        var entries = validator.validate(section("root", new SimpleNode("a: one"), new SimpleNode("b=two")));
        assertNotNull(entries);
        assertEquals("one", entries.get("a", false));
        assertEquals("two", entries.get("b", false));
    }

    @Test
    void entryFailureRestoresThePreviousParserNode() {
        ParserInstance parser = ParserInstance.get();
        Node previous = parser.getNode();
        Node outer = new SimpleNode("outer");
        Node child = new SimpleNode("inner");
        var entry = new EntryData<String>("inner", null, false) {
            @Override public boolean canCreateWith(Node node) { return node == child; }

            @Override
            public String getValue(Node node) {
                assertSame(child, parser.getNode());
                throw new IllegalStateException("invalid value");
            }
        };
        var parent = EntryValidator.builder().addEntryData(entry).build().validate(section("root", child));
        assertNotNull(parent);
        try {
            parser.setNode(outer);
            assertThrows(IllegalStateException.class, () -> parent.getAll("inner", false));
            assertSame(outer, parser.getNode());
        } finally {
            parser.setNode(previous);
        }
    }

    private record Bit(int mask) implements Conditional<Integer> {
        @Override public Kleenean evaluate(Integer value) { return Kleenean.get((value & mask) != 0); }
        @Override public String toString(SkriptEvent event, boolean debug) { return "bit " + mask; }
    }

    @Test
    void andPreservesNegationAndStillDistributesAcrossOr() {
        var a = new Bit(1);
        var b = new Bit(2);
        var c = new Bit(4);
        var negated = Conditional.builderDNF(Conditional.negate(a)).and(b).build();
        var distributed = Conditional.builderDNF(a).or(b).and(c).build();
        for (int mask = 0; mask < 8; mask++) {
            assertEquals(Kleenean.get((mask & 3) == 2), negated.evaluate(mask));
            assertEquals(Kleenean.get((mask & 3) != 0 && (mask & 4) != 0), distributed.evaluate(mask));
        }
    }

    @Test
    void queueClampsReversedPartialAndDisjointIntervals() {
        SkriptQueue queue = new SkriptQueue();
        queue.addAll(List.of(1, 2, 3, 4, 5));
        assertArrayEquals(new Object[0], queue.removeRangeSafely(-5, -1));
        assertArrayEquals(new Object[0], queue.removeRangeSafely(99, 50));
        assertArrayEquals(new Object[]{1, 2}, queue.removeRangeSafely(2, Integer.MIN_VALUE));
        assertArrayEquals(new Object[]{5}, queue.removeRangeSafely(2, Integer.MAX_VALUE));
        assertEquals(List.of(3, 4), queue);
        assertArrayEquals(new Object[]{3, 4}, queue.removeRangeSafely(Integer.MAX_VALUE, Integer.MIN_VALUE));
        assertTrue(queue.isEmpty());
        assertArrayEquals(new Object[0], queue.removeRangeSafely(-1, 1));
    }

    @Test
    void consumingIteratorThrowsWhenExhausted() {
        SkriptQueue queue = new SkriptQueue();
        queue.add("value");
        var iterator = queue.containerIterator();
        assertEquals("value", iterator.next());
        assertTrue(queue.isEmpty());
        assertFalse(iterator.hasNext());
        assertThrows(NoSuchElementException.class, iterator::next);
    }

    @Test
    void syntaxPatternsCannotBeChangedThroughConstructorOrAccessorArrays() {
        String[] input = {"initial"};
        var info = new SyntaxInfo<>(TestStructure.class, input, "audit");
        input[0] = "mutated";
        assertArrayEquals(new String[]{"initial"}, info.patterns());
        info.patterns()[0] = "mutated";
        assertArrayEquals(new String[]{"initial"}, info.patterns());
    }

    @Test
    void registryPublishesStablePriorityOrderedSnapshotsDuringRegistration() throws Exception {
        var registry = new SyntaxRegistryService();
        var late = new SyntaxInfo<>(TestStructure.class, new String[]{"late"}, "audit", SyntaxInfo.PATTERN_MATCHES_EVERYTHING);
        var first = new SyntaxInfo<>(TestStructure.class, new String[]{"first"}, "audit", SyntaxInfo.SIMPLE);
        var second = new SyntaxInfo<>(TestStructure.class, new String[]{"second"}, "audit", SyntaxInfo.SIMPLE);
        var middle = new SyntaxInfo<>(TestStructure.class, new String[]{"middle"}, "audit");
        registry.register("custom", late);
        registry.register("custom", first);
        registry.register("other", middle);
        var snapshot = registry.syntaxes("custom");
        var iterator = snapshot.iterator();
        try (var executor = Executors.newSingleThreadExecutor()) {
            executor.submit(() -> {
                registry.register("custom", second);
                registry.register("custom", middle);
            }).get();
        }
        assertSame(first, iterator.next());
        assertThrows(UnsupportedOperationException.class, iterator::remove);
        assertSame(late, iterator.next());
        assertFalse(iterator.hasNext());
        assertIterableEquals(List.of(first, late), snapshot);
        assertIterableEquals(List.of(first, second, middle, late), registry.syntaxes("custom"));
        assertIterableEquals(List.of(middle), registry.syntaxes("other"));
    }

    @Test
    void registryRejectsIncompatibleMetadataBeforePublishing() {
        var registry = new SyntaxRegistryService();
        var plain = new SyntaxInfo<>(TestStructure.class, new String[]{"wrong"}, "test");
        assertThrows(IllegalArgumentException.class, () -> registry.register(SyntaxRegistry.STRUCTURE, plain));
        assertThrows(IllegalArgumentException.class, () -> registry.register(SyntaxRegistry.EVENT, plain));
        assertThrows(IllegalArgumentException.class, () -> registry.register(SyntaxRegistry.EXPRESSION, Values.class, "bad"));
        var structure = SyntaxInfo.Structure.builder(TestStructure.class).patterns("ok").build();
        var expression = SyntaxInfo.Expression.builder(Values.class, Object.class).patterns("ok").build();
        assertThrows(IllegalArgumentException.class, () -> registry.register(SyntaxRegistry.EVENT, structure));
        assertThrows(IllegalArgumentException.class, () -> registry.register(SyntaxRegistry.STRUCTURE, expression));
        registry.register(SyntaxRegistry.STRUCTURE, structure);
        registry.register(SyntaxRegistry.EXPRESSION, expression);
        assertIterableEquals(List.of(structure), registry.syntaxes(SyntaxRegistry.STRUCTURE));
        assertIterableEquals(List.of(expression), registry.syntaxes(SyntaxRegistry.EXPRESSION));
        assertFalse(registry.syntaxes(SyntaxRegistry.EVENT).iterator().hasNext());
    }

    @Test
    void experimentsRecognizeEveryAliasAndStillRequireLocalMembership() {
        Experiment experiment = Experiment.constant("audit-code", LifeCycle.EXPERIMENTAL, "first alias", "second alias");
        assertTrue(experiment.matches("AUDIT-CODE"));
        assertTrue(experiment.matches("First Alias"));
        assertTrue(experiment.matches("SECOND ALIAS"));
        assertFalse(experiment.matches("first alias|second alias"));
        assertTrue(Experiment.constant("audit", LifeCycle.STABLE, "one").matches("ONE"));
        Skript.experiments().register(Skript.instance(), experiment);
        try {
            Experimented enabled = candidate -> candidate == experiment;
            Experimented disabled = candidate -> false;
            Experimented unknown = candidate -> fail("An unknown experiment must not be delegated");
            assertTrue(enabled.hasExperiment("second alias"));
            assertFalse(disabled.hasExperiment("audit-code"));
            assertFalse(unknown.hasExperiment("unregistered-audit-feature"));
        } finally {
            Skript.experiments().unregister(Skript.instance(), experiment);
        }
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void scriptRejectsWrongSupplierTypesBeforeCachingAndReusesValidData() {
        record Wanted() implements ScriptData {}
        record Other() implements ScriptData {}
        Script script = new Script(new Config("audit", "audit.sk", null), List.of());
        Supplier wrong = Other::new; // Simulate a caller using the erased API.
        assertThrows(ClassCastException.class, () -> script.getData(Wanted.class, wrong));
        assertNull(script.getData(Wanted.class));
        Wanted value = script.getData(Wanted.class, Wanted::new);
        assertSame(value, script.getData(Wanted.class));
        assertSame(value, script.getData(Wanted.class, () -> fail("Already present")));
    }

    private static class Values extends SimpleExpression<Object> {
        private Object[] values;
        private int writes;

        Values(Object... values) {
            this.values = values;
        }

        @Override protected Object[] get(SkriptEvent event) { return values; }
        @Override public boolean isSingle() { return values.length == 1; }
        @Override public Class<?> getReturnType() { return values[0].getClass(); }

        @Override
        public Class<?>[] possibleReturnTypes() {
            return Arrays.stream(values).map(Object::getClass).distinct().toArray(Class<?>[]::new);
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Object.class} : null;
        }

        @Override
        public void change(SkriptEvent event, Object[] delta, ChangeMode mode) {
            assertEquals(ChangeMode.SET, mode);
            values = delta;
            writes++;
        }
    }

    private static class Names extends PropertyBaseExpression<ExpressionPropertyHandler<?, ?>> {
        @Override public Property<ExpressionPropertyHandler<?, ?>> getProperty() { return Property.NAME; }
    }

    private static <T> void registerName(Class<T> type, ExpressionPropertyHandler<T, ?> handler) {
        var info = new ClassInfo<>(type);
        info.setPropertyInfo(Property.NAME, handler);
        Classes.registerClassInfo(info);
    }

    @Test
    void propertyResolutionMissesAndInheritedHitsNeverBecomeRegistrations() {
        var properties = new PropertyMap<ExpressionPropertyHandler<?, ?>>();
        var base = new PropertyInfo<>(Property.NAME, ExpressionPropertyHandler.of(Object::toString, String.class));
        var number = new PropertyInfo<>(Property.NAME, ExpressionPropertyHandler.of(Number::intValue, Integer.class));
        assertNull(properties.getHandler(Integer.class));
        assertTrue(properties.isEmpty());
        properties.put(Object.class, base);
        assertSame(base, properties.get(Integer.class));
        assertEquals(1, properties.size());
        properties.putAll(Map.of(Number.class, number));
        assertSame(number, properties.get(Integer.class));
        assertFalse(properties.containsKey(Integer.class));
        properties.remove(Number.class);
        assertSame(base, properties.get(Integer.class));
        properties.computeIfAbsent(Number.class, ignored -> number);
        assertSame(number, properties.get(Integer.class));
        properties.keySet().remove(Number.class);
        assertSame(base, properties.get(Integer.class));
        properties.clear();
        assertNull(properties.getHandler(Integer.class));
    }

    @Test
    void propertyRegistryNormalizesLookupAsWellAsRemoval() {
        var registry = new PropertyRegistry(Skript.instance());
        assertTrue(registry.register(Property.DISPLAY_NAME));
        assertSame(Property.DISPLAY_NAME, registry.get("DiSpLaY NAME"));
        assertTrue(registry.isRegistered("DISPLAY NAME"));
        assertTrue(registry.unregister("DISPLAY NAME"));
        assertNull(registry.get("display name"));
    }

    @Test
    void failedPropertyHandlersAreExcludedFromPossibleProperties() {
        record Invalid() {}
        registerName(Invalid.class, new ExpressionPropertyHandler<Invalid, String>() {
            @Override public boolean init(Expression<?> expression, ParserInstance parser) { return false; }
            @Override public String convert(Invalid value) { return fail("Invalid handler was used"); }
            @Override public Class<String> returnType() { return String.class; }
        });
        var input = new Values(new Invalid());
        assertTrue(PropertyBaseSyntax.getPossiblePropertyInfos(Property.NAME, input).isEmpty());
        assertFalse(init(new Names(), 0, input));
    }

    @Test
    void objectResultsAreRetainedAlongsideSpecificReturnTypes() {
        record Dynamic() {}
        record Fixed() {}
        registerName(Dynamic.class, ExpressionPropertyHandler.of(value -> 17, Object.class));
        registerName(Fixed.class, ExpressionPropertyHandler.of(value -> "text", String.class));
        Names mixed = new Names();
        assertTrue(init(mixed, 0, new Values(new Fixed(), new Dynamic())));
        assertEquals(Object.class, mixed.getReturnType());
        assertArrayEquals(new Object[]{"text", 17}, mixed.getArray(EVENT));
        Names dynamic = new Names();
        assertTrue(init(dynamic, 0, new Values(new Dynamic())));
        assertArrayEquals(new Class<?>[]{Object.class}, dynamic.possibleReturnTypes());
    }

    @Test
    void singleHoldersCanReturnMultiplePrimitiveOrReferenceValues() {
        record Counts() {}
        record Labels() {}
        registerName(Counts.class, ExpressionPropertyHandler.of(value -> new int[]{1, 2}, int[].class));
        registerName(Labels.class, ExpressionPropertyHandler.of(value -> new String[]{"a", "b"}, String[].class));
        Names counts = new Names();
        assertTrue(init(counts, 0, new Values(new Counts())));
        assertFalse(counts.isSingle());
        assertEquals(Integer.class, counts.getReturnType());
        assertArrayEquals(new Integer[]{1, 2}, counts.getArray(EVENT));
        Names labels = new Names();
        assertTrue(init(labels, 0, new Values(new Labels())));
        assertFalse(labels.isSingle());
        assertEquals(String.class, labels.getReturnType());
        assertArrayEquals(new String[]{"a", "b"}, labels.getArray(EVENT));
    }

    private static class Writable<T> implements TypedValueHandler<T, String> {
        private final List<ChangeMode> changes = new ArrayList<>();

        @Override public String convert(T value) { return "no event"; }
        @Override public String convert(SkriptEvent event, T value) { return (String) event.handle(); }
        @Override public Class<String> returnType() { return String.class; }
        @Override public boolean requiresSourceExprChange() { return true; }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return switch (mode) {
                case SET -> new Class<?>[]{String.class};
                case RESET, DELETE -> new Class<?>[0];
                default -> null;
            };
        }

        @Override
        public void change(T value, Object[] delta, ChangeMode mode) {
            changes.add(mode);
        }
    }

    @Test
    void inPlaceChangesRetainUnrelatedReadOnlyAndUnconvertibleHolders() {
        record WritableHolder() {}
        record ReadOnly() {}
        record Unsupported() {}
        var handler = new Writable<WritableHolder>();
        registerName(WritableHolder.class, handler);
        registerName(ReadOnly.class, ExpressionPropertyHandler.of(value -> "fixed", String.class));
        Object[] original = {new WritableHolder(), new Unsupported(), new ReadOnly()};
        Values source = new Values(original);
        Names names = new Names();
        assertTrue(init(names, 0, source));
        names.change(EVENT, new Object[]{"not accepted yet"}, ChangeMode.SET);
        assertArrayEquals(original, source.getArray(EVENT));
        assertTrue(handler.changes.isEmpty());
        assertArrayEquals(new Class<?>[]{String.class}, names.acceptChange(ChangeMode.SET));
        names.change(EVENT, new Object[]{new Object()}, ChangeMode.SET);
        assertArrayEquals(original, source.getArray(EVENT));
        assertTrue(handler.changes.isEmpty());
        names.change(EVENT, new Object[]{"ok"}, ChangeMode.SET);
        assertArrayEquals(original, source.getArray(EVENT));
        assertEquals(List.of(ChangeMode.SET), handler.changes);
        assertEquals(2, source.writes);
    }

    @Test
    void unsupportedSourceReassignmentSkipsTheHandler() {
        record Allowed() {}
        record Blocked() {}
        var allowed = new Writable<Allowed>();
        registerName(Allowed.class, allowed);
        registerName(Blocked.class, new Writable<>() {
            @Override public Class<?>[] acceptChange(ChangeMode mode) { return fail("Cannot reassign this holder"); }
        });
        Values source = new Values(new Allowed(), new Blocked()) {
            @Override public Class<?>[] acceptChange(ChangeMode mode) { return new Class<?>[]{Allowed.class}; }
        };
        Names names = new Names();
        assertTrue(init(names, 0, source));
        assertArrayEquals(new Class<?>[]{String.class}, names.acceptChange(ChangeMode.SET));
        names.change(EVENT, new Object[]{"ok"}, ChangeMode.SET);
        assertEquals(List.of(ChangeMode.SET), allowed.changes);
    }

    @Test
    void deleteAndResetPopulateChangeDetailsForEveryHandler() {
        record First() {}
        record Second() {}
        var first = new Writable<First>();
        var second = new Writable<Second>();
        registerName(First.class, first);
        registerName(Second.class, second);
        Values source = new Values(new First(), new Second());
        Names names = new Names();
        assertTrue(init(names, 0, source));
        var modes = List.of(ChangeMode.DELETE, ChangeMode.RESET);
        for (ChangeMode mode : modes) {
            assertArrayEquals(new Class<?>[0], names.acceptChange(mode));
            names.change(EVENT, null, mode);
        }
        assertEquals(modes, first.changes);
        assertEquals(modes, second.changes);
        assertEquals(2, source.getArray(EVENT).length);
    }

    @Test
    void valueOfRejectsNonLiteralOrNonClassTypeArguments() {
        var source = new Values(1);
        assertFalse(init(new PropExprValueOf(), 0, new Values(new ClassInfo<>(String.class)), source));
        assertFalse(init(new PropExprValueOf(), 1, source, new SimpleLiteral<>("not a type", false)));
        assertFalse(init(new PropExprValueOf(), 0, new SimpleLiteral<>(new Object[0], Object.class, true), source));
    }

    @Test
    void typedAndUntypedValuesUseTheCurrentEventAndReassignTheSource() {
        record Holder() {}
        var info = new ClassInfo<>(Holder.class);
        var handler = new Writable<Holder>();
        info.setPropertyInfo(Property.TYPED_VALUE, handler);
        Classes.registerClassInfo(info);
        var type = new SimpleLiteral<>(new ClassInfo<>(String.class), false);
        Values source = new Values(new Holder());
        PropExprValueOf typed = new PropExprValueOf();
        assertTrue(init(typed, 1, source, type));
        assertTrue(typed.isSingle());
        assertEquals("current event", typed.getSingle(EVENT));
        assertEquals("other", typed.getSingle(new SkriptEvent("other", null, null, null)));
        assertArrayEquals(new Class<?>[]{String.class}, typed.acceptChange(ChangeMode.SET));
        typed.change(EVENT, new Object[]{"test"}, ChangeMode.SET);
        assertEquals(List.of(ChangeMode.SET), handler.changes);
        assertEquals(1, source.writes);

        PropExprValueOf untyped = new PropExprValueOf();
        assertTrue(init(untyped, 0, null, source));
        assertEquals("current event", untyped.getSingle(EVENT));
        assertNull(untyped.acceptChange(ChangeMode.ADD));
        assertFalse(init(new PropExprValueOf(), 0, null, null));
    }

    @Test
    void typedValueOfConvertsTheEventResultToTheRequestedType() {
        record Holder() {}
        record Raw(String text) {}
        record Requested(String text) {}
        Converters.registerConverter(Raw.class, Requested.class, raw -> new Requested(raw.text()));
        var info = new ClassInfo<>(Holder.class);
        info.setPropertyInfo(Property.TYPED_VALUE, new TypedValueHandler<Holder, Raw>() {
            @Override public Raw convert(Holder holder) { return fail("The event is required"); }
            @Override public Raw convert(SkriptEvent event, Holder holder) { return new Raw((String) event.handle()); }
            @Override public Class<Raw> returnType() { return Raw.class; }
        });
        Classes.registerClassInfo(info);
        var expression = new PropExprValueOf();
        var type = new SimpleLiteral<>(new ClassInfo<>(Requested.class), false);
        assertTrue(init(expression, 0, type, new Values(new Holder())));
        assertEquals(Requested.class, expression.getReturnType());
        assertEquals(new Requested("current event"), expression.getSingle(EVENT));
    }

    @Test
    void typedValueOfFlattensPrimitiveArrays() {
        record Holder() {}
        var info = new ClassInfo<>(Holder.class);
        info.setPropertyInfo(Property.TYPED_VALUE, new TypedValueHandler<Holder, long[]>() {
            @Override public long[] convert(Holder holder) { return new long[]{4, 7}; }
            @Override public Class<long[]> returnType() { return long[].class; }
        });
        Classes.registerClassInfo(info);
        var expression = new PropExprValueOf();
        var type = new SimpleLiteral<>(new ClassInfo<>(long[].class), false);
        assertTrue(init(expression, 0, type, new Values(new Holder())));
        assertFalse(expression.isSingle());
        assertEquals(Long.class, expression.getReturnType());
        assertArrayEquals(new Long[]{4L, 7L}, expression.getArray(EVENT));
    }

    private record Box(String content) {}

    private static void registerBoxes() {
        var info = new ClassInfo<>(Box.class);
        info.setPropertyInfo(Property.CONTAINS, new ContainsHandler<Box, Object>() {
            @Override public boolean contains(Box box, Object value) { return box.content().equals(value); }
            @Override public Class<?>[] elementTypes() { return new Class<?>[]{String.class}; }
        });
        Classes.registerClassInfo(info);
    }

    @Test
    void contentsOfRejectsMissingFailedOrIncompatibleHandlersInsteadOfComparing() {
        record Unsupported() {}
        var plain = new SimpleLiteral<>(new Unsupported(), false);
        assertFalse(init(new PropCondContains(), 2, plain, plain));
        assertFalse(init(new PropCondContains(), 3, plain, plain));
        assertTrue(init(new PropCondContains(), 0, plain, plain));

        record Rejected() {}
        var info = new ClassInfo<>(Rejected.class);
        info.setPropertyInfo(Property.CONTAINS, new ContainsHandler<Rejected, Object>() {
            @Override public boolean init(Expression<?> expr, ParserInstance parser) { return false; }
            @Override public boolean contains(Rejected box, Object value) { return true; }
            @Override public Class<?>[] elementTypes() { return new Class<?>[]{Object.class}; }
        });
        Classes.registerClassInfo(info);
        var rejected = new SimpleLiteral<>(new Rejected(), false);
        assertFalse(init(new PropCondContains(), 2, rejected, rejected));
        registerBoxes();
        var box = new SimpleLiteral<>(new Box("x"), false);
        assertFalse(init(new PropCondContains(), 2, box, box));
    }

    @Test
    void directContainmentUsesHaystackFirstForNonInvertibleComparators() {
        record Haystack() {}
        record Needle() {}
        Comparators.registerComparator(Haystack.class, Needle.class, new Comparator<>() {
            @Override public Relation compare(Haystack first, Needle second) { return Relation.EQUAL; }
            @Override public boolean supportsInversion() { return false; }
        });
        var condition = new PropCondContains();
        assertTrue(init(condition, 0, new Values(new Haystack(), new Haystack()), new Values(new Needle())));
        assertTrue(condition.check(EVENT));
    }

    @Test
    void containmentHandlesNullHaystacksAndNeedlesWithoutCallingTheHandler() {
        registerBoxes();
        var box = new SimpleLiteral<>(new Box("found"), false);
        var needle = new SimpleLiteral<>("found", false);
        var condition = new PropCondContains();
        assertTrue(init(condition, 2, box, needle));
        assertTrue(condition.check(EVENT));
        var nullBox = new SimpleLiteral<>(new Box[]{null}, Box.class, true);
        assertTrue(init(condition, 2, nullBox, needle));
        assertFalse(condition.check(EVENT));
        var nullNeedle = new SimpleLiteral<>(new String[]{null}, String.class, true);
        assertTrue(init(condition, 2, box, nullNeedle));
        assertFalse(condition.check(EVENT));
        assertTrue(init(condition, 3, box, nullNeedle));
        assertTrue(condition.check(EVENT));
    }
}
