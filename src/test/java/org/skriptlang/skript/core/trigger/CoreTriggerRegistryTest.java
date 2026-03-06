package org.skriptlang.skript.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventResult;

class CoreTriggerRegistryTest {

    @Test
    void dispatchReturnsPassWhenNoTriggerIsRegistered() {
        CoreTriggerRegistry registry = new CoreTriggerRegistry();
        CoreEventKey eventKey = new CoreEventKey("test:block_break");

        CoreEventResult result = registry.dispatch(new CoreEvent(eventKey, null));

        assertEquals(CoreEventResult.PASS, result);
    }

    @Test
    void dispatchStopsAtFirstNonPassResult() {
        CoreTriggerRegistry registry = new CoreTriggerRegistry();
        CoreEventKey eventKey = new CoreEventKey("test:block_break");
        AtomicInteger calls = new AtomicInteger();

        registry.register(eventKey, event -> {
            calls.incrementAndGet();
            return CoreEventResult.PASS;
        });
        registry.register(eventKey, event -> {
            calls.incrementAndGet();
            return CoreEventResult.DENY;
        });
        registry.register(eventKey, event -> {
            calls.incrementAndGet();
            return CoreEventResult.ALLOW;
        });

        CoreEventResult result = registry.dispatch(new CoreEvent(eventKey, null));

        assertEquals(CoreEventResult.DENY, result);
        assertEquals(2, calls.get());
    }
}
