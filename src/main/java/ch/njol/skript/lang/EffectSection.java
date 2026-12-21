package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.util.Kleenean;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

public abstract class EffectSection extends Section {

    static {
        ParserInstance.registerData(EffectSectionContext.class, EffectSectionContext::new);
    }

    private boolean hasSection;

    public boolean hasSection() {
        return hasSection;
    }

    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        ParserInstance parser = getParser();
        SectionContext sectionContext = parser.getData(SectionContext.class);
        EffectSectionContext effectSectionContext = parser.getData(EffectSectionContext.class);
        SectionNode sectionNode = sectionContext.sectionNode;
        try {
            if (!effectSectionContext.isNodeForEffectSection) {
                sectionContext.sectionNode = null;
            }
            hasSection = sectionContext.sectionNode != null;
            return super.init(expressions, matchedPattern, isDelayed, parseResult);
        } finally {
            sectionContext.sectionNode = sectionNode;
        }
    }

    @Override
    public abstract boolean init(
            Expression<?>[] expressions,
            int matchedPattern,
            Kleenean isDelayed,
            ParseResult parseResult,
            @Nullable SectionNode sectionNode,
            @Nullable List<TriggerItem> triggerItems
    );

    public static @Nullable EffectSection parse(
            String input,
            @Nullable String defaultError,
            @Nullable SectionNode sectionNode,
            @Nullable List<TriggerItem> triggerItems
    ) {
        return parse(input, defaultError, sectionNode, true, triggerItems);
    }

    public static @Nullable EffectSection parse(
            String input,
            @Nullable String defaultError,
            @Nullable SectionNode sectionNode,
            boolean isNodeForEffectSection,
            @Nullable List<TriggerItem> triggerItems
    ) {
        List<SyntaxInfo<? extends EffectSection>> syntaxes = new ArrayList<>();
        for (SyntaxInfo<?> info : Skript.instance().syntaxRegistry().syntaxes(SyntaxRegistry.SECTION)) {
            if (EffectSection.class.isAssignableFrom(info.type())) {
                @SuppressWarnings("unchecked")
                var sectionInfo = (SyntaxInfo<? extends EffectSection>) info;
                syntaxes.add(sectionInfo);
            }
        }
        return withSectionNode(isNodeForEffectSection, () ->
                SkriptParser.parseWithSection(input, syntaxes.iterator(), sectionNode, triggerItems, defaultError));
    }

    static <T> T withSectionNode(boolean isNodeForEffectSection, Supplier<T> parse) {
        EffectSectionContext context = ParserInstance.get().getData(EffectSectionContext.class);
        boolean previous = context.isNodeForEffectSection;
        try {
            context.isNodeForEffectSection = isNodeForEffectSection;
            return parse.get();
        } finally {
            context.isNodeForEffectSection = previous;
        }
    }

    private static class EffectSectionContext extends ParserInstance.Data {

        private boolean isNodeForEffectSection = true;

        public EffectSectionContext(ParserInstance parserInstance) {
            super(parserInstance);
        }
    }
}
