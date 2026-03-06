package org.skriptlang.skript.core.trigger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

public final class CoreTriggerRegistry {

    private final Map<CoreEventType, CopyOnWriteArrayList<CoreTrigger>> triggersByType = new ConcurrentHashMap<>();

    public void register(CoreEventType eventType, CoreTrigger trigger) {
        triggersByType.computeIfAbsent(eventType, key -> new CopyOnWriteArrayList<>()).add(trigger);
    }

    public boolean unregister(CoreEventType eventType, CoreTrigger trigger) {
        CopyOnWriteArrayList<CoreTrigger> triggers = triggersByType.get(eventType);
        return triggers != null && triggers.remove(trigger);
    }

    public void clear() {
        triggersByType.clear();
    }

    public CoreEventResult dispatch(CoreEvent event) {
        CopyOnWriteArrayList<CoreTrigger> triggers = triggersByType.get(event.type());
        if (triggers == null || triggers.isEmpty()) {
            return CoreEventResult.PASS;
        }

        for (CoreTrigger trigger : triggers) {
            CoreEventResult result = trigger.execute(event);
            if (result != CoreEventResult.PASS) {
                return result;
            }
        }
        return CoreEventResult.PASS;
    }
}
