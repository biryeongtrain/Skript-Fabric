package ch.njol.skript.lang;

import static org.junit.jupiter.api.Assertions.*;

import ch.njol.skript.ScriptLoader;
import ch.njol.skript.Skript;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.config.SimpleNode;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.function.ExprFunctionCall;
import ch.njol.skript.lang.function.Functions;
import ch.njol.skript.lang.function.Signature;
import ch.njol.skript.lang.parser.ParseStackOverflowException;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.skript.log.ErrorQuality;
import ch.njol.skript.log.ParseLogHandler;
import ch.njol.skript.log.SkriptLogger;
import ch.njol.skript.registrations.Classes;
import ch.njol.util.Kleenean;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.lang.structure.Structure;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

@SuppressWarnings("removal")
class ParserExecutionAuditFixTest {

    private static final org.skriptlang.skript.lang.event.SkriptEvent EVENT =
            org.skriptlang.skript.lang.event.SkriptEvent.EMPTY;
    private final ParserInstance parser = ParserInstance.get();
    private final List<String> errors = new ArrayList<>();
    private final Logger logger = (Logger) LogManager.getLogger("skript-fabric");
    private final AbstractAppender appender = new AbstractAppender("audit", null, null, false, Property.EMPTY_ARRAY) {
        @Override
        public void append(LogEvent event) {
            if (event.getLevel() == Level.ERROR) {
                errors.add(event.getMessage().getFormattedMessage());
            }
        }
    };

    @BeforeEach
    void prepare() {
        reset();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void cleanup() {
        logger.removeAppender(appender);
        appender.stop();
        reset();
    }

    private void reset() {
        Skript.instance().syntaxRegistry().clearAll();
        Functions.clear();
        Classes.clearClassInfos();
        parser.setNode(null);
        parser.deleteCurrentEvent();
        parser.setCurrentSections(new ArrayList<>());
        parser.getData(Structure.StructureData.class).structureInfo = null;
        parser.getData(Structure.StructureData.class).node = null;
        Restricted.initializations = 0;
        IntExpression.initializations = 0;
    }

    private static class Probe extends Effect {
        ParseResult result;
        int executions;

        @Override
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            assertSame(args, result.exprs);
            this.result = result;
            return true;
        }

        @Override
        protected void execute(org.skriptlang.skript.lang.event.SkriptEvent event) {
            executions++;
        }

        @Override
        public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "probe";
        }
    }

    private static ParseResult parse(String pattern, String input) {
        return assertInstanceOf(Probe.class, tryParse(pattern, input, ParseContext.DEFAULT)).result;
    }

    private static Probe tryParse(String pattern, String input, ParseContext context) {
        var info = new SyntaxInfo<>(Probe.class, new String[]{pattern}, "audit");
        return SkriptParser.parseModern(input, List.of(info).iterator(), context, null);
    }

    @Test
    void alternativesAndUnionsKeepPlaceholderNumbersAndDeclaredOrder() {
        String pattern = "(put|place) %integer/string% in/on %strings%";
        Expression<?>[] first = parse(pattern, "place 7 on table").exprs;
        assertEquals(2, first.length);
        assertEquals(7, first[0].getSingle(EVENT));
        assertEquals("table", first[1].getSingle(EVENT));
        assertEquals("seven", parse(pattern, "put seven in box").exprs[0].getSingle(EVENT));
        Expression<?>[] second = parse("(%integer% apples|%text% pears) for %int%", "green pears for 2").exprs;
        assertEquals(3, second.length);
        assertNull(second[0]);
        assertEquals("green", second[1].getSingle(EVENT));
        assertEquals(2, second[2].getSingle(EVENT));
    }

    @Test
    void sameTextAlternativesTryTheNextTypeWithoutMovingSlots() {
        Expression<?>[] args = parse("pick (%integer%|%string%)", "pick blue").exprs;
        assertNull(args[0]);
        assertEquals("blue", args[1].getSingle(EVENT));
        assertEquals(3, parse("pick (%integer%|%string%)", "pick 3").exprs[0].getSingle(EVENT));
    }

    @Test
    void marksFollowOnlyTheMatchedPathAndDoNotCapture() {
        String pattern = "(1:doesn't|1:does not|do not) contain[2:s] (4¦red|8¦blue) %int%";
        ParseResult result = parse(pattern, "doesn't contains blue 6");
        assertEquals(11, result.mark);
        assertEquals(List.of(1, 2, 8), result.marks);
        assertEquals(6, result.exprs[0].getSingle(EVENT));
        assertEquals(5, parse(pattern, "does not contain red 6").mark);
        assertEquals(4, parse(pattern, "do not contain red 6").mark);
        assertEquals(0, parse("contain[1:s]", "contain").mark);
        assertNull(tryParse(pattern, "1:doesn't contain red 6", ParseContext.DEFAULT));
    }

    @Test
    void optionalWhitespaceWorksAtBothEdgesAndAtNestedWordBoundaries() {
        String pattern = "[the [very]] ping [right [now]]";
        for (String input : List.of("ping", "the ping", "the very ping right now", "ping right", "the ping right now")) {
            assertEquals(input, parse(pattern, input).expr);
        }
        assertNull(tryParse(pattern, "theping", ParseContext.DEFAULT));
        assertNull(tryParse(pattern, "pingright", ParseContext.DEFAULT));
        String possessive = "%objects%'[s] spawn egg entity [snapshot]";
        assertEquals("egg", parse(possessive, "egg's spawn egg entity").exprs[0].getSingle(EVENT));
        assertEquals("egg", parse(possessive, "\"egg\"'s spawn egg entity").exprs[0].getSingle(EVENT));
        assertEquals(2, parse(possessive, "2' spawn egg entity snapshot").exprs[0].getSingle(EVENT));
    }

    @Test
    void absentSlotsAreNullButInvalidPresentArgumentsFail() {
        String pattern = "[%-*classinfo%] value of %integer% [with %boolean%]";
        Expression<?>[] omitted = parse(pattern, "value of 42").exprs;
        assertEquals(3, omitted.length);
        assertNull(omitted[0]);
        assertEquals(42, omitted[1].getSingle(EVENT));
        assertNull(omitted[2]);
        Expression<?>[] present = parse(pattern, "string value of 42 with true").exprs;
        assertEquals(String.class, assertInstanceOf(ClassInfo.class, present[0].getSingle(EVENT)).getC());
        assertEquals(true, present[2].getSingle(EVENT));
        assertNull(tryParse(pattern, "value of 42 with invalid", ParseContext.DEFAULT));
        assertNull(tryParse(pattern, "value of", ParseContext.DEFAULT));
        assertNull(parse("maybe %-integer%", "maybe").exprs[0]);
        assertNull(tryParse("maybe %-integer%", "maybe invalid", ParseContext.DEFAULT));
    }

    @Test
    void quotedAndNestedSeparatorsNeverSplitOperandsOrCollapseTheirWhitespace() {
        String pattern = "send %string% to %text%";
        ParseResult result = parse(pattern, "  send\t\"a  to b\"  to\t\"c   d\"  ");
        assertEquals("send\t\"a  to b\"  to\t\"c   d\"", result.expr);
        assertEquals("a  to b", result.exprs[0].getSingle(EVENT));
        assertEquals("c   d", result.exprs[1].getSingle(EVENT));
        assertEquals("a  b", parse(pattern, "send a  b to c").exprs[0].getSingle(EVENT));
        assertEquals("wrap(x (a to b) to y)", parse(pattern, "send wrap(x (a to b) to y) to c").exprs[0].getSingle(EVENT));
        assertNull(tryParse(pattern, "send \"only to here\"", ParseContext.DEFAULT));
    }

    @Test
    void corePluralTypesAndUnknownTypeRejection() {
        var args = parse("set %longs% %numbers% %doubles% %bools%", "set 5000000000 1.25 2 false").exprs;
        assertEquals(5_000_000_000L, args[0].getSingle(EVENT));
        assertEquals(1.25, args[1].getSingle(EVENT));
        assertEquals(2.0, args[2].getSingle(EVENT));
        assertEquals(false, args[3].getSingle(EVENT));
        assertNull(tryParse("%notregistered%", "9", ParseContext.DEFAULT));
        assertNull(tryParse("%integer/unknown%", "9", ParseContext.DEFAULT));
        assertNull(tryParse("%any%", "9", ParseContext.DEFAULT));
        var types = parse("%classinfo% %classinfo% %classinfo%", "enchantments enchantmenttypes itemstacks").exprs;
        assertEquals(Enchantment.class, ((ClassInfo<?>) types[0].getSingle(EVENT)).getC());
        assertEquals(EnchantmentType.class, ((ClassInfo<?>) types[1].getSingle(EVENT)).getC());
        assertEquals(ItemStack.class, ((ClassInfo<?>) types[2].getSingle(EVENT)).getC());
    }

    private record Badge(String text) {}

    @Test
    void registeredTypeIsResolvedByNameAndUsesOnlyTheSuppliedContext() {
        ClassInfo<Badge> info = new ClassInfo<>(Badge.class);
        List<ParseContext> contexts = new ArrayList<>();
        info.setParser(new ClassInfo.Parser<>() {
            public boolean canParse(ParseContext context) {
                return true;
            }

            public Badge parse(String input, ParseContext context) {
                contexts.add(context);
                return context == ParseContext.EVENT ? null : new Badge(input);
            }
        });
        Classes.registerClassInfo(info);
        assertNull(tryParse("use %badge%", "use gold", ParseContext.EVENT));
        assertFalse(contexts.isEmpty());
        assertTrue(contexts.stream().allMatch(context -> context == ParseContext.EVENT));
        assertEquals(new Badge("gold"), parse("use %badges%", "use gold").exprs[0].getSingle(EVENT));
        assertEquals(new Badge("silver"), tryParse("use %badge%", "use silver", ParseContext.CONFIG)
                .result.exprs[0].getSingle(EVENT));
        assertNull(tryParse("use %typo%", "use gold", ParseContext.DEFAULT));
    }

    private static class IntExpression implements Expression<Integer> {
        static int initializations;

        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            initializations++;
            return true;
        }

        public Class<Integer> getReturnType() {
            return Integer.class;
        }

        public Integer getSingle(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return 41;
        }

        public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "answer";
        }
    }

    @Test
    void registeredExpressionsAreTypedAndModifiersIntersectWithCallerFlags() {
        Skript.registerExpression(IntExpression.class, Integer.class, ExpressionType.SIMPLE, "answer");
        assertNull(tryParse("use %*int%", "use answer", ParseContext.DEFAULT));
        assertNull(tryParse("use %~int%", "use 41", ParseContext.DEFAULT));
        assertNull(tryParse("use %~boolean%", "use answer", ParseContext.DEFAULT));
        assertEquals(0, IntExpression.initializations);
        assertInstanceOf(IntExpression.class, parse("use %~numbers%", "use answer").exprs[0]);
        assertInstanceOf(Literal.class, parse("use %*integer%", "use 41").exprs[0]);
        assertInstanceOf(IntExpression.class, parse("use %integer%", "use answer").exprs[0]);
        assertNull(legacy(Probe.class, "use %~integer%", "use answer"));
        assertEquals(2, IntExpression.initializations);
    }

    @Test
    void registeredExpressionRecursionIsBoundedAndAllowsSmallerNestedOperands() {
        Skript.registerExpression(IntExpression.class, Integer.class, ExpressionType.COMBINED,
                "%~integer%", "next %integer%", "answer");
        assertNull(tryParse("use %~integer%", "use missing", ParseContext.DEFAULT));
        assertInstanceOf(IntExpression.class, parse("use %integer%", "use next next answer").exprs[0]);
        assertTrue(parser.getParsingStack().isEmpty());
    }

    @Test
    void onlyExpressionCapableOperandsCanResolveCalls() {
        Functions.registerSignature(new Signature<>(null, "quantity", Map.of(), Integer.class, false));
        assertInstanceOf(ExprFunctionCall.class, parse("use %~integer%", "use quantity()").exprs[0]);
        assertNull(tryParse("use %*integer%", "use quantity()", ParseContext.DEFAULT));
        assertNull(legacy(Probe.class, "use %integer%", "use quantity()"));
    }

    @Test
    void literalOnlyTextCannotDisguiseAnExpressionOrFunctionAsBareText() {
        Skript.registerExpression(IntExpression.class, Integer.class, ExpressionType.SIMPLE, "answer", "slot %integer%");
        Functions.registerSignature(new Signature<>(null, "label", Map.of(), String.class, false));
        assertNull(tryParse("use %*string%", "use label()", ParseContext.DEFAULT));
        assertNull(tryParse("use %*object%", "use answer", ParseContext.DEFAULT));
        assertNull(tryParse("use %*string%", "use slot 2", ParseContext.DEFAULT));
        assertEquals("slot blue", parse("use %*string%", "use slot blue").exprs[0].getSingle(EVENT));
        assertEquals(0, IntExpression.initializations);
        assertEquals("label()", parse("use %*string%", "use \"label()\"").exprs[0].getSingle(EVENT));
        assertEquals("answer", parse("use %*object%", "use \"answer\"").exprs[0].getSingle(EVENT));
    }

    private static <T extends SyntaxElement> T legacy(Class<T> type, String pattern, String input) {
        var info = new SyntaxElementInfo<>(new String[]{pattern}, type, "audit");
        return SkriptParser.parseStatic(input, List.of(info).iterator(), ParseContext.DEFAULT, null);
    }

    private static class Restricted extends Probe implements EventRestrictedSyntax {
        static int initializations;

        @Override
        public Class<?>[] supportedEvents() {
            return new Class<?>[]{Number.class};
        }

        @Override
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            initializations++;
            return super.init(args, index, delayed, result);
        }
    }

    @Test
    void bothParsersEnforceEventRestrictionsBeforeInit() {
        Skript.registerEffect(Restricted.class, "restricted");
        assertNull(Effect.parse("restricted", null));
        parser.setCurrentEvent("wrong", String.class);
        assertNull(Effect.parse("restricted", null));
        assertNull(legacy(Restricted.class, "restricted", "restricted"));
        assertEquals(0, Restricted.initializations);
        parser.setCurrentEvent("allowed", Integer.class);
        assertInstanceOf(Restricted.class, Effect.parse("restricted", null));
        assertNotNull(legacy(Restricted.class, "restricted", "restricted"));
        assertEquals(2, Restricted.initializations);
    }

    private static class InitOverflow extends Probe {
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            assertTrue(getParser().getParsingStack().isEmpty());
            throw new StackOverflowError("overflow in init");
        }
    }

    @Test
    void bothInitOverflowSnapshotsIncludeThePoppedFrame() {
        Skript.registerEffect(InitOverflow.class, "miss", "boom");
        var modern = assertThrows(ParseStackOverflowException.class, () -> Statement.parse("boom", null));
        assertTrue(modern.getMessage().contains("InitOverflow @ 1"));
        assertTrue(parser.getParsingStack().isEmpty());
        var original = assertThrows(ParseStackOverflowException.class, () -> legacy(InitOverflow.class, "boom", "boom"));
        assertTrue(original.getMessage().contains("InitOverflow @ 0"));
        assertTrue(parser.getParsingStack().isEmpty());
    }

    private static class BrokenConstructor extends Probe {
        BrokenConstructor() {
            throw new IllegalStateException("broken constructor");
        }
    }

    private static class FatalConstructor extends Probe {
        FatalConstructor() {
            throw new AssertionError("fatal constructor");
        }
    }

    @Test
    void constructorFailureReportsTheCauseAndErrorsPropagate() {
        Skript.registerEffect(BrokenConstructor.class, "fail");
        assertNull(Effect.parse("fail", null));
        assertNull(legacy(BrokenConstructor.class, "fail", "fail"));
        assertEquals(2, errors.size());
        assertTrue(errors.stream().allMatch(line -> line.contains("IllegalStateException: broken constructor")));
        Skript.registerEffect(FatalConstructor.class, "fatal");
        assertThrows(AssertionError.class, () -> Effect.parse("fatal", null));
        assertThrows(AssertionError.class, () -> legacy(FatalConstructor.class, "fatal", "fatal"));
        assertTrue(parser.getParsingStack().isEmpty());
    }

    @Test
    void speculativeAttemptsDoNotEmitDefaultErrors() {
        Skript.registerEffect(Probe.class, "ok");
        Skript.registerStatement(Probe.class, "other");
        assertNotNull(Effect.parse("ok", "unexpected effect error"));
        assertNotNull(Statement.parse("other", "unexpected statement error"));
        assertTrue(errors.isEmpty());
        assertNull(Effect.parse("missing", "effect error"));
        assertNull(Statement.parse("missing", "statement error"));
        assertEquals(List.of("effect error", "statement error"), errors);
    }

    @Test
    void parseLogRemembersItsBestErrorWithoutReprintingIt() {
        try (ParseLogHandler log = SkriptLogger.startParseLogHandler()) {
            log.printError("specific", ErrorQuality.GENERIC);
            assertTrue(log.hasError());
            log.printError("specific", ErrorQuality.GENERIC);
            log.printError("fallback", ErrorQuality.NOT_AN_EXPRESSION);
            log.printError();
            log.printLog();
            assertEquals(List.of("specific"), errors);
            log.clear();
            assertFalse(log.hasError());
            log.printError("another", ErrorQuality.NOT_AN_EXPRESSION);
        }
        assertEquals(List.of("specific", "another"), errors);
    }

    private static class TestEvent extends SkriptEvent {
        Literal<?>[] arguments;

        public boolean init(Literal<?>[] args, int index, ParseResult result) {
            arguments = args;
            return true;
        }

        public boolean check(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return true;
        }

        public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "test event";
        }
    }

    @Test
    void plainEventRegistrationGetsStructureMetadataAndLiteralArgumentsOnly() {
        Functions.registerSignature(new Signature<>(null, "quantity", Map.of(), Integer.class, false));
        Skript.instance().syntaxRegistry().register(SyntaxRegistry.EVENT, TestEvent.class, "on %integer%");
        assertNull(SkriptEvent.parse("on quantity()", new SectionNode("on quantity()"), null));
        TestEvent event = assertInstanceOf(TestEvent.class, SkriptEvent.parse("on 2", new SectionNode("on 2"), null));
        assertEquals(2, event.arguments[0].getSingle(EVENT));
        var metadata = parser.getData(Structure.StructureData.class).getStructureInfo();
        assertNotNull(metadata);
        assertEquals(TestEvent.class, metadata.getElementClass());
        assertEquals(SyntaxInfo.Structure.NodeType.SECTION, metadata.nodeType);
    }

    @Test
    void legacyEventListeningBehaviorIsInheritedUnlessOverridden() {
        var info = new SkriptEventInfo<>("test", new String[]{"test"}, TestEvent.class, "audit", new Class<?>[]{String.class})
                .listeningBehavior(SkriptEvent.ListeningBehavior.CANCELLED);
        TestEvent event = assertInstanceOf(TestEvent.class, Structure.parse("test", new SectionNode("test"), null,
                List.of(info).iterator()));
        assertEquals(SkriptEvent.ListeningBehavior.CANCELLED, event.getListeningBehavior());
        event.listeningBehavior = SkriptEvent.ListeningBehavior.UNCANCELLED;
        assertEquals(SkriptEvent.ListeningBehavior.UNCANCELLED, event.getListeningBehavior());
    }

    private static class Block extends Section implements ReturnHandler<Integer> {
        SectionNode body;

        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result,
                            SectionNode node, List<TriggerItem> items) {
            body = node;
            loadCode(node);
            return true;
        }

        protected TriggerItem walk(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return walk(event, true);
        }

        public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "block";
        }

        public void returnValues(org.skriptlang.skript.lang.event.SkriptEvent event, Expression<? extends Integer> value) {}

        public boolean isSingleReturnValue() {
            return true;
        }

        public Class<Integer> returnValueType() {
            return Integer.class;
        }
    }

    private static class OptionalBlock extends EffectSection {
        SectionNode body;

        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result,
                            SectionNode node, List<TriggerItem> items) {
            body = node;
            if (node != null) {
                loadCode(node);
            }
            return true;
        }

        protected TriggerItem walk(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return walk(event, true);
        }

        public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "optional block";
        }
    }

    private static class PlainCondition extends Condition {
        public boolean check(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return true;
        }
    }

    private static class ClaimingEffect extends Probe {
        @Override
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            return getParser().getData(Section.SectionContext.class).claim(this, result.expr);
        }
    }

    private static class ClaimingCondition extends PlainCondition {
        @Override
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            return getParser().getData(Section.SectionContext.class).claim(this, result.expr);
        }
    }

    @Test
    void loaderPrefersSectionsAndLoadsNestedEffectSectionsWithTheirOwnBody() {
        Skript.registerSection(Block.class, "block");
        Skript.registerSection(OptionalBlock.class, "optional");
        Skript.registerEffect(ClaimingEffect.class, "block");
        Skript.registerEffect(Probe.class, "inside");
        SectionNode root = new SectionNode("root");
        SectionNode block = new SectionNode("block");
        SectionNode nested = new SectionNode("optional");
        nested.add(new SimpleNode("inside"));
        block.add(nested);
        root.add(block);
        root.add(new SimpleNode("optional"));
        List<TriggerItem> items = ScriptLoader.loadItems(root);
        assertEquals(2, items.size());
        Block section = assertInstanceOf(Block.class, items.getFirst());
        assertSame(block, section.body);
        OptionalBlock child = assertInstanceOf(OptionalBlock.class, section.first);
        assertSame(nested, child.body);
        assertTrue(child.hasSection());
        assertInstanceOf(EffectSectionEffect.class, items.getLast());
        assertInstanceOf(EffectSectionEffect.class, Statement.parse("optional", null, nested, List.of()));
        assertSame(items.getLast(), child.first.getNext());
        assertTrue(TriggerItem.walk(section, EVENT));
        assertEquals(1, ((Probe) child.first).executions);
        assertTrue(errors.isEmpty());
    }

    @Test
    void plainEffectsAndConditionsNeedTheirOwnSectionClaim() {
        SectionNode node = new SectionNode("example");
        Skript.registerEffect(Probe.class, "effect");
        Skript.registerCondition(PlainCondition.class, "condition");
        assertNull(Effect.parse("effect", null, node, List.of()));
        assertNull(Statement.parse("effect", null, node, List.of()));
        assertNull(Statement.parse("condition", null, node, List.of()));
        assertNotNull(Statement.parse("condition", null));
        Skript.registerEffect(ClaimingEffect.class, "effect");
        Skript.registerCondition(ClaimingCondition.class, "condition");
        assertInstanceOf(ClaimingEffect.class, Effect.parse("effect", null, node, List.of()));
        assertInstanceOf(ClaimingCondition.class, Statement.parse("condition", null, node, List.of()));
        assertFalse(parser.getData(Section.SectionContext.class).claimed());
        assertTrue(errors.isEmpty());
    }

    @Test
    void invalidNonblankNodesAreReportedOnceAndValidSiblingsRemainLinked() {
        Skript.registerEffect(Probe.class, "work");
        SectionNode root = new SectionNode("root");
        root.add(new SimpleNode("work"));
        root.add(new SimpleNode("  "));
        root.add(new SimpleNode("bad input"));
        root.add(new SectionNode("work"));
        root.add(new SimpleNode("work"));
        var items = ScriptLoader.loadItems(root);
        assertEquals(2, items.size());
        assertSame(items.getFirst().getNext(), items.getLast());
        assertEquals(2, errors.size());
        assertTrue(errors.getFirst().contains("bad input"));
        assertTrue(errors.getLast().contains("work"));
    }

    @Test
    void sectionContextRestoresAllFieldsWhenNestedClaimThrows() {
        var context = parser.getData(Section.SectionContext.class);
        var owner = new Block();
        var outer = new SectionNode("outer");
        List<TriggerItem> siblings = List.of(new Probe());
        context.modify(outer, siblings, () -> {
            assertTrue(context.claim(owner, "outer"));
            assertThrows(IllegalStateException.class, () -> context.modify(new SectionNode("nested"), List.of(), () -> {
                assertTrue(context.claim(new Block(), "inner"));
                throw new IllegalStateException("inside");
            }));
            assertSame(outer, context.sectionNode);
            assertSame(siblings, context.triggerItems);
            assertSame(owner, context.owner);
            assertEquals("outer", context.ownerErrorRepresentation);
            return null;
        });
        assertFalse(context.claimed());
    }

    @Test
    void sectionCallbacksRestoreParserStateOnBothFailurePaths() {
        Block block = new Block();
        var sentinel = new SimpleNode("sentinel");
        List<TriggerSection> sections = List.of(block);
        parser.setCurrentSections(sections);
        parser.setNode(sentinel);
        parser.setCurrentEvent("outer", String.class);
        Runnable fail = () -> {
            assertEquals("inner", parser.getCurrentEventName());
            assertTrue(parser.isCurrentEvent(Integer.class));
            assertTrue(parser.getCurrentSections().isEmpty());
            parser.setNode(new SimpleNode("changed"));
            throw new IllegalStateException("callback");
        };
        for (boolean before : List.of(true, false)) {
            assertThrows(IllegalStateException.class, () -> block.loadCode(new SectionNode("body"), "inner",
                    before ? fail : null, before ? null : fail, Integer.class));
            assertSame(sentinel, parser.getNode());
            assertSame(sections, parser.getCurrentSections());
            assertEquals("outer", parser.getCurrentEventName());
            assertArrayEquals(new Class<?>[]{String.class}, parser.getCurrentEventClasses());
        }
    }

    private static class InnerProbe extends Probe {
        public boolean init(Expression<?>[] args, int index, Kleenean delayed, ParseResult result) {
            ParserInstance parser = getParser();
            assertEquals("inner", parser.getCurrentEventName());
            assertArrayEquals(new Class<?>[]{Integer.class}, parser.getCurrentEventClasses());
            assertTrue(parser.getCurrentSections().isEmpty());
            assertInstanceOf(ReturnableTrigger.class, parser.getData(ReturnHandler.ReturnHandlerStack.class).getCurrentHandler());
            if (result.expr.equals("fail")) {
                throw new IllegalArgumentException("load");
            }
            return true;
        }
    }

    @Test
    void returnableCodeIsolatesEventsAndStacksEvenIfBodyLoadingThrows() {
        Skript.registerEffect(InnerProbe.class, "verify", "fail");
        Block block = new Block();
        List<TriggerSection> sections = List.of(block);
        parser.setCurrentSections(sections);
        parser.setCurrentEvent("outer", String.class);
        var stack = parser.getData(ReturnHandler.ReturnHandlerStack.class);
        stack.push(block);
        try {
            var node = new SectionNode("returnable");
            node.add(new SimpleNode("verify"));
            ReturnableTrigger<?> trigger = block.loadReturnableSectionCode(node, "inner", new Class<?>[]{Integer.class});
            assertInstanceOf(InnerProbe.class, trigger.first);
            assertSame(sections, parser.getCurrentSections());
            assertSame(block, stack.getCurrentHandler());
            node.add(new SimpleNode("fail"));
            assertThrows(IllegalArgumentException.class, () ->
                    block.loadReturnableSectionCode(node, "inner", new Class<?>[]{Integer.class}));
            assertSame(block, stack.getCurrentHandler());
            assertEquals("outer", parser.getCurrentEventName());
            assertArrayEquals(new Class<?>[]{String.class}, parser.getCurrentEventClasses());
            assertSame(sections, parser.getCurrentSections());
            assertNull(parser.getNode());
            assertFalse(parser.getData(Section.SectionContext.class).claimed());
        } finally {
            stack.pop();
        }
    }

    @Test
    void manuallyProvidedListsLinkEveryItemAndPreserveWrapperIdentity() {
        var first = new Probe();
        var last = new Probe();
        var continuation = new Probe();
        var section = new OptionalBlock();
        var wrapper = new EffectSectionEffect(section);
        var trigger = new Trigger(null, "audit", new TestEvent(), List.of(first, wrapper, last));
        trigger.setNext(continuation);
        assertSame(wrapper, first.getActualNext());
        assertSame(wrapper, wrapper.setParent(trigger));
        assertSame(trigger, wrapper.getParent());
        assertSame(trigger, section.getParent());
        assertSame(trigger, wrapper.getTrigger());
        assertSame(wrapper, wrapper.setNext(last));
        assertSame(last, wrapper.getNext());
        assertSame(last, wrapper.getActualNext());
        assertSame(last, section.getActualNext());
        assertSame(continuation, last.getNext());
        assertTrue(trigger.execute(EVENT));
        assertEquals(1, first.executions);
        assertEquals(1, last.executions);
        assertEquals(1, continuation.executions);
    }

    @Test
    void runtimeExceptionsStopWalkingButErrorsPropagate() {
        Probe after = new Probe();
        Probe failure = new Probe() {
            protected void execute(org.skriptlang.skript.lang.event.SkriptEvent event) {
                throw new IllegalStateException("step failed");
            }
        };
        failure.setNext(after);
        assertFalse(TriggerItem.walk(failure, EVENT));
        assertEquals(0, after.executions);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("step failed"));
        Probe fatal = new Probe() {
            protected void execute(org.skriptlang.skript.lang.event.SkriptEvent event) {
                throw new AssertionError("fatal");
            }
        };
        assertThrows(AssertionError.class, () -> TriggerItem.walk(fatal, EVENT));
    }
}
