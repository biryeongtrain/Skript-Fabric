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
}
