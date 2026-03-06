package ch.njol.skript.lang;

import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

public abstract class TriggerItem implements Debuggable {

    private @Nullable TriggerItem next;

    protected TriggerItem() {
    }

    protected @Nullable TriggerItem walk(SkriptEvent event) {
        return run(event) ? next : null;
    }

    protected abstract boolean run(SkriptEvent event);

    public static boolean walk(TriggerItem start, SkriptEvent event) {
        TriggerItem current = start;
        while (current != null) {
            current = current.walk(event);
        }
        return true;
    }

    public TriggerItem setNext(@Nullable TriggerItem next) {
        this.next = next;
        return this;
    }

    public @Nullable TriggerItem getNext() {
        return next;
    }

    @Override
    public final String toString() {
        return toString(null, false);
    }
}
