package ch.njol.skript.lang;

import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

public abstract class Statement extends TriggerItem implements SyntaxElement {

    public static @Nullable Statement parse(String input, String defaultError) {
        return null;
    }

    @Override
    protected boolean run(SkriptEvent event) {
        return true;
    }
}
