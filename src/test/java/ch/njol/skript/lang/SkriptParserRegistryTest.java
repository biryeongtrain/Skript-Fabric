package ch.njol.skript.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.config.SimpleNode;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.lang.entry.EntryContainer;
import org.skriptlang.skript.registration.SyntaxInfo;

class SkriptParserRegistryTest {

    @BeforeEach
    void resetRegistry() {
        Skript.instance().syntaxRegistry().clearAll();
        TestEffect.initCalls = 0;
        TestStructure.initCalls = 0;
        TestEvent.initCalls = 0;
    }

    @Test
    void effectPatternParsesAndInitializes() {
        Skript.registerEffect(TestEffect.class, "[the] ping");

        Statement first = Statement.parse("ping", "failed");
        Statement second = Statement.parse("the ping", "failed");

        assertInstanceOf(TestEffect.class, first);
        assertInstanceOf(TestEffect.class, second);
        assertEquals(2, TestEffect.initCalls);
    }

    @Test
    void nonMatchingEffectReturnsNull() {
        Skript.registerEffect(TestEffect.class, "ping");
        assertNull(Statement.parse("pong", null));
    }

    @Test
    void structureParseUsesModernStructureInfo() {
        Skript.registerStructure(TestStructure.class, SyntaxInfo.Structure.NodeType.SIMPLE, "dummy structure");

        org.skriptlang.skript.lang.structure.Structure parsed = org.skriptlang.skript.lang.structure.Structure.parse(
                "dummy structure",
                new SimpleNode("dummy structure"),
                "failed"
        );

        assertNotNull(parsed);
        assertInstanceOf(TestStructure.class, parsed);
        assertEquals(1, TestStructure.initCalls);
    }

    @Test
    void eventParseDoesNotRequireLegacyEventInfoCast() {
        Skript.registerEvent(TestEvent.class, "dummy event");

        ch.njol.skript.lang.SkriptEvent parsed = ch.njol.skript.lang.SkriptEvent.parse(
                "dummy event",
                new SectionNode("dummy event"),
                "failed"
        );

        assertNotNull(parsed);
        assertInstanceOf(TestEvent.class, parsed);
        assertEquals(1, TestEvent.initCalls);
    }

    public static class TestEffect extends Effect {

        static int initCalls;

        @Override
        public boolean init(Expression<?>[] expressions, int matchedPattern, ch.njol.util.Kleenean isDelayed, ParseResult parseResult) {
            initCalls++;
            return true;
        }

        @Override
        protected void execute(org.skriptlang.skript.lang.event.SkriptEvent event) {
        }

        @Override
        public String toString(@Nullable org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "test effect";
        }
    }

    public static class TestStructure extends org.skriptlang.skript.lang.structure.Structure {

        static int initCalls;

        @Override
        public boolean init(
                Literal<?>[] args,
                int matchedPattern,
                ParseResult parseResult,
                @Nullable EntryContainer entryContainer
        ) {
            initCalls++;
            return true;
        }

        @Override
        public boolean load() {
            return true;
        }

        @Override
        public String toString(@Nullable org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "test structure";
        }
    }

    public static class TestEvent extends ch.njol.skript.lang.SkriptEvent {

        static int initCalls;

        @Override
        public boolean init(Literal<?>[] args, int matchedPattern, ParseResult parseResult) {
            initCalls++;
            return true;
        }

        @Override
        public boolean check(org.skriptlang.skript.lang.event.SkriptEvent event) {
            return true;
        }

        @Override
        public String toString(@Nullable org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
            return "test event";
        }
    }
}
