package org.skriptlang.skript.core.script;

import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

public record ParsedScriptTrigger(
        CoreEventType eventType,
        CoreEventResult result,
        String scriptName,
        int lineNumber
) {
}
