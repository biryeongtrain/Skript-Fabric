package org.skriptlang.skript.core.script;

import java.util.List;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

public record ParsedScriptTrigger(
        CoreEventType eventType,
        CoreEventResult result,
        List<String> messages,
        String scriptName,
        int lineNumber
) {
}
