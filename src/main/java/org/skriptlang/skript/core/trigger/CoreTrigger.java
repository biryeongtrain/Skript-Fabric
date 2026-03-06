package org.skriptlang.skript.core.trigger;

import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventResult;

@FunctionalInterface
public interface CoreTrigger {
    CoreEventResult execute(CoreEvent event);
}
