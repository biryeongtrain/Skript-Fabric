package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.function.EffFunctionCall;
import ch.njol.skript.lang.parser.ParserInstance;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

public abstract class Statement extends TriggerItem implements SyntaxElement {

    public static @Nullable Statement parse(String input, @Nullable String defaultError) {
        return parse(input, defaultError, null, null);
    }

    public static @Nullable Statement parse(String input, @Nullable List<TriggerItem> items, @Nullable String defaultError) {
        return parse(input, defaultError, null, items);
    }

    public static @Nullable Statement parse(
            String input,
            @Nullable String defaultError,
            @Nullable SectionNode node,
            @Nullable List<TriggerItem> items
    ) {
        if (input != null && !input.isBlank()) {
            String expression = input.trim();
            Section.SectionContext context = ParserInstance.get().getData(Section.SectionContext.class);
            Statement result = context.modify(node, items, () -> {
                EffFunctionCall call = EffFunctionCall.parse(expression);
                return node == null || context.claimed() ? call : null;
            });
            if (result == null) {
                result = Effect.parse(expression, null, node, items);
            }
            if (result == null) {
                result = parseRegistered(SyntaxRegistry.CONDITION, expression, node, items);
            }
            if (result == null) {
                result = parseRegistered(SyntaxRegistry.STATEMENT, expression, node, items);
            }
            if (result != null) {
                return result;
            }
        }
        if (defaultError != null && !defaultError.isBlank()) {
            Skript.error(defaultError);
        }
        return null;
    }

    static <E extends Statement> @Nullable E parseRegistered(
            String registry, String input, @Nullable SectionNode node, @Nullable List<TriggerItem> items
    ) {
        var syntaxes = Skript.instance().syntaxRegistry().<SyntaxInfo<? extends E>>syntaxes(registry);
        return SkriptParser.parseWithSection(input, syntaxes.iterator(), node, items, null);
    }
}
