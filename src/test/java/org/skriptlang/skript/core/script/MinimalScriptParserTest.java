package org.skriptlang.skript.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

class MinimalScriptParserTest {

    private final MinimalScriptParser parser = new MinimalScriptParser();

    @Test
    void parsesKnownEventHeaderAndCancelAction() {
        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on block break:",
                        "\tcancel event"
                )
        );

        assertEquals(1, triggers.size());
        ParsedScriptTrigger trigger = triggers.getFirst();
        assertEquals(CoreEventType.BLOCK_BREAK, trigger.eventType());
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
                )
        );

        assertTrue(triggers.isEmpty());
    }

    @Test
    void parsesSendActionText() {
        List<ParsedScriptTrigger> triggers = parser.parse(
                "test.sk",
                List.of(
                        "on chat:",
                        "\tsend \"Hello world\""
                )
        );

        assertEquals(1, triggers.size());
        ParsedScriptTrigger trigger = triggers.getFirst();
        assertEquals(CoreEventType.PLAYER_CHAT, trigger.eventType());
        assertEquals(CoreEventResult.PASS, trigger.result());
        assertEquals(List.of("Hello world"), trigger.messages());
    }
}
