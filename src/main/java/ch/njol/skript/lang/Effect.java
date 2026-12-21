package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.registration.SyntaxRegistry;

public abstract class Effect extends Statement {

    protected abstract void execute(SkriptEvent event);

    @Override
    protected final boolean run(SkriptEvent event) {
        execute(event);
        return true;
    }

    public static @Nullable Effect parse(String input, @Nullable String defaultError) {
        return parse(input, defaultError, null, null);
    }

    public static @Nullable Effect parse(
            String input,
            @Nullable String defaultError,
            @Nullable SectionNode sectionNode,
            @Nullable List<TriggerItem> triggerItems
    ) {
        if (input != null && !input.isBlank()) {
            String expression = input.trim();
            EffectSection section = EffectSection.parse(expression, null, sectionNode, true, triggerItems);
            if (section != null) {
                return new EffectSectionEffect(section);
            }
            Effect effect = parseRegistered(SyntaxRegistry.EFFECT, expression, sectionNode, triggerItems);
            if (effect != null) {
                return effect;
            }
        }
        if (defaultError != null && !defaultError.isBlank()) {
            Skript.error(defaultError);
        }
        return null;
    }
}
