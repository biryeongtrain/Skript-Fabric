package org.skriptlang.skript.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventRegistry;
import org.skriptlang.skript.core.event.CoreEventResult;

class MinimalScriptParserTest {

    private final MinimalScriptParser parser = new MinimalScriptParser();
    private final CoreEventRegistry eventRegistry = new CoreEventRegistry();

    MinimalScriptParserTest() {
        eventRegistry.registerEvent("fabric:block_break", "block break", "break");
        eventRegistry.registerEvent("fabric:player_chat", "chat");
    }

    @Test
    void parsesKnownEventHeaderAndCancelAction() {
        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on block break:",
                        "\tcancel event"
                ),
                eventRegistry::resolveAlias
        );

        assertEquals(1, triggers.size());
        ParsedScriptTrigger trigger = triggers.getFirst();
        assertEquals(new CoreEventKey("fabric:block_break"), trigger.eventKey());
        assertEquals(CoreEventResult.DENY, trigger.result());
        assertTrue(trigger.messages().isEmpty());
        assertEquals(1, trigger.lineNumber());
    }

    @Test
    void ignoresUnknownHeaders() {
        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on some unknown event:",
                        "\tcancel event"
                ),
                eventRegistry::resolveAlias
        );

        assertTrue(triggers.isEmpty());
    }

    @Test
    void parsesDynamicallyRegisteredEventAlias() {
        eventRegistry.registerEvent("addon:my_custom_event", "my custom event");

        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on my custom event:",
                        "\tallow event"
                ),
                eventRegistry::resolveAlias
        );

        assertEquals(1, triggers.size());
        ParsedScriptTrigger trigger = triggers.getFirst();
        assertEquals(new CoreEventKey("addon:my_custom_event"), trigger.eventKey());
        assertEquals(CoreEventResult.ALLOW, trigger.result());
    }

    @Test
    void parsesSendActionText() {
        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on chat:",
                        "\tsend \"Hello world\""
                ),
                eventRegistry::resolveAlias
        );

        assertEquals(1, triggers.size());
        ParsedScriptTrigger trigger = triggers.getFirst();
        assertEquals(new CoreEventKey("fabric:player_chat"), trigger.eventKey());
        assertEquals(CoreEventResult.PASS, trigger.result());
        assertEquals(List.of("Hello world"), trigger.messages());
    }
}
