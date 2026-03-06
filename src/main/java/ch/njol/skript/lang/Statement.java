package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxRegistry;

public abstract class Statement extends TriggerItem implements SyntaxElement {

    public static @Nullable Statement parse(String input, String defaultError) {
        return parse(input, defaultError, null, null);
    }

    public static @Nullable Statement parse(String input, @Nullable List<TriggerItem> items, String defaultError) {
        return parse(input, defaultError, null, items);
    }

    public static @Nullable Statement parse(
            String input,
            @Nullable String defaultError,
            @Nullable SectionNode node,
            @Nullable List<TriggerItem> items
    ) {
        if (input == null || input.isBlank()) {
            return null;
        }

        String expression = input.trim();

        Effect effect = Effect.parse(expression, defaultError, node, items);
        if (effect != null) {
            return effect;
        }

        Condition condition = Condition.parse(expression, defaultError);
        if (condition != null) {
            return condition;
        }

        var iterator = Skript.instance().syntaxRegistry().syntaxes(SyntaxRegistry.STATEMENT).iterator();
        @SuppressWarnings({"rawtypes", "unchecked"})
        Statement statement = (Statement) SkriptParser.parseModern(
                expression,
                (Iterator) iterator,
                ParseContext.DEFAULT,
                defaultError
        );
        return statement;
    }
}
