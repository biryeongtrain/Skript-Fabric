package ch.njol.skript.lang;

import ch.njol.skript.ScriptLoader;
import ch.njol.skript.Skript;
import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.util.Kleenean;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

public abstract class Section extends TriggerSection implements SyntaxElement {

    static {
        ParserInstance.registerData(SectionContext.class, SectionContext::new);
    }

    private @Nullable Node node;

    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        node = getParser().getNode();
        SectionContext sectionContext = getParser().getData(SectionContext.class);
        return sectionContext.attemptClaim(
                this,
                parseResult.expr,
                (context, syntax) -> syntax.init(
                        expressions,
                        matchedPattern,
                        isDelayed,
                        parseResult,
                        context.sectionNode,
                        context.triggerItems
                )
        );
    }

    public abstract boolean init(
            Expression<?>[] expressions,
            int matchedPattern,
            Kleenean isDelayed,
            ParseResult parseResult,
            @Nullable SectionNode sectionNode,
            @Nullable List<TriggerItem> triggerItems
    );

    protected void loadCode(SectionNode sectionNode) {
        ParserInstance parser = getParser();
        List<TriggerSection> previousSections = parser.getCurrentSections();

        List<TriggerSection> sections = new ArrayList<>(previousSections);
        sections.add(this);
        try {
            parser.setCurrentSections(sections);
            setTriggerItems(ScriptLoader.loadItems(sectionNode));
        } finally {
            parser.setCurrentSections(previousSections);
        }
    }

    protected void loadOptionalCode(SectionNode sectionNode) {
        loadCode(sectionNode);
    }

    @SafeVarargs
    protected final Trigger loadCode(SectionNode sectionNode, String name, Class<?>... events) {
        return loadCode(sectionNode, name, null, null, events);
    }

    @SafeVarargs
    protected final Trigger loadCode(
            SectionNode sectionNode,
            String name,
            @Nullable Runnable beforeLoading,
            @Nullable Runnable afterLoading,
            Class<?>... events
    ) {
        List<TriggerItem> triggerItems = withEvent(name, events, () -> {
            if (beforeLoading != null) {
                beforeLoading.run();
            }
            List<TriggerItem> items = ScriptLoader.loadItems(sectionNode);
            if (afterLoading != null) {
                afterLoading.run();
            }
            return items;
        });
        return new Trigger(getParser().getCurrentScript(), name, new SectionSkriptEvent(name, this), triggerItems);
    }

    static <T> T withEvent(String name, Class<?>[] events, Supplier<T> load) {
        ParserInstance parser = ParserInstance.get();
        Node previousNode = parser.getNode();
        String previousEventName = parser.getCurrentEventName();
        Class<?>[] previousEventClasses = parser.getCurrentEventClasses();
        List<TriggerSection> previousSections = parser.getCurrentSections();
        try {
            parser.setCurrentEvent(name, events);
            parser.setCurrentSections(new ArrayList<>());
            return load.get();
        } finally {
            parser.setNode(previousNode);
            parser.setCurrentSections(previousSections);
            if (previousEventName == null) {
                parser.deleteCurrentEvent();
            } else {
                parser.setCurrentEvent(previousEventName, previousEventClasses);
            }
        }
    }

    public static @Nullable Section parse(
            String expr,
            @Nullable String defaultError,
            @Nullable SectionNode sectionNode,
            @Nullable List<TriggerItem> triggerItems
    ) {
        var sections = Skript.instance().syntaxRegistry().<SyntaxInfo<? extends Section>>syntaxes(SyntaxRegistry.SECTION);
        return EffectSection.withSectionNode(true, () ->
                SkriptParser.parseWithSection(expr, sections.iterator(), sectionNode, triggerItems, defaultError));
    }

    public @Nullable Node getNode() {
        return node;
    }

    @Override
    public @NotNull String getSyntaxTypeName() {
        return "section";
    }

    public static class SectionContext extends ParserInstance.Data {

        protected @Nullable SectionNode sectionNode;
        protected @Nullable List<TriggerItem> triggerItems;
        protected @Nullable Debuggable owner;
        protected @Nullable String ownerErrorRepresentation;

        public SectionContext(ParserInstance parserInstance) {
            super(parserInstance);
        }

        public <T> T modify(
                @Nullable SectionNode sectionNode,
                @Nullable List<TriggerItem> triggerItems,
                Supplier<T> supplier
        ) {
            SectionNode previousSectionNode = this.sectionNode;
            List<TriggerItem> previousTriggerItems = this.triggerItems;
            Debuggable previousOwner = this.owner;
            String previousOwnerErrorRepresentation = this.ownerErrorRepresentation;

            try {
                this.sectionNode = sectionNode;
                this.triggerItems = triggerItems;
                this.owner = null;
                this.ownerErrorRepresentation = null;
                return supplier.get();
            } finally {
                this.sectionNode = previousSectionNode;
                this.triggerItems = previousTriggerItems;
                this.owner = previousOwner;
                this.ownerErrorRepresentation = previousOwnerErrorRepresentation;
            }
        }

        public <Syntax extends SyntaxElement & Debuggable> boolean attemptClaim(
                Syntax syntax,
                String errorRepresentation,
                BiFunction<SectionContext, Syntax, Boolean> runIfClaimed
        ) {
            if (!claim(syntax, errorRepresentation)) {
                return false;
            }
            boolean success = runIfClaimed.apply(this, syntax);
            if (!success) {
                unclaim(syntax);
            }
            return success;
        }

        public <Syntax extends SyntaxElement & Debuggable> boolean claim(Syntax syntax, String errorRepresentation) {
            if (sectionNode == null) {
                return true;
            }
            if (claimed()) {
                if (owner == syntax) {
                    return true;
                }
                Skript.error(
                        "The syntax '" + errorRepresentation
                                + "' tried to claim the current section, but it was already claimed by '"
                                + ownerErrorRepresentation
                                + "'. You cannot have two section-starters in the same line."
                );
                return false;
            }
            owner = syntax;
            ownerErrorRepresentation = errorRepresentation;
            return true;
        }

        public <Syntax extends SyntaxElement & Debuggable> void unclaim(Syntax syntax) {
            if (sectionNode == null) {
                return;
            }
            if (!claimed() || owner != syntax) {
                throw new IllegalStateException("Tried to unclaim a section that is not owned by this syntax.");
            }
            owner = null;
            ownerErrorRepresentation = null;
        }

        public boolean claimed() {
            return owner != null;
        }
    }
}
