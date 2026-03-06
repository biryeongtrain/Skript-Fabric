package ch.njol.skript.lang;

import org.skriptlang.skript.lang.event.SkriptEvent;

public abstract class Condition implements SyntaxElement {

    private boolean negated;

    public abstract boolean check(SkriptEvent event);

    public boolean isNegated() {
        return negated;
    }

    public void setNegated(boolean negated) {
        this.negated = negated;
    }

    @Override
    public String toString(org.skriptlang.skript.lang.event.SkriptEvent event, boolean debug) {
        return getClass().getSimpleName();
    }
}
