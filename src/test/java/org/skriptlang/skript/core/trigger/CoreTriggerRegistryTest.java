package org.skriptlang.skript.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

class CoreTriggerRegistryTest {

    @Test
    void dispatchReturnsPassWhenNoTriggerIsRegistered() {
        CoreTriggerRegistry registry = new CoreTriggerRegistry();

        CoreEventResult result = registry.dispatch(new CoreEvent(CoreEventType.BLOCK_BREAK, null));

        assertEquals(CoreEventResult.PASS, result);
    }

    @Test
    void dispatchStopsAtFirstNonPassResult() {
        CoreTriggerRegistry registry = new CoreTriggerRegistry();
        AtomicInteger calls = new AtomicInteger();

        registry.register(CoreEventType.BLOCK_BREAK, event -> {
            calls.incrementAndGet();
            return CoreEventResult.PASS;
        });
        registry.register(CoreEventType.BLOCK_BREAK, event -> {
            calls.incrementAndGet();
            return CoreEventResult.DENY;
        });
        registry.register(CoreEventType.BLOCK_BREAK, event -> {
            calls.incrementAndGet();
            return CoreEventResult.ALLOW;
        });

        CoreEventResult result = registry.dispatch(new CoreEvent(CoreEventType.BLOCK_BREAK, null));

        assertEquals(CoreEventResult.DENY, result);
        assertEquals(2, calls.get());
    }
}
