package org.skriptlang.skript.registration;

import ch.njol.skript.lang.SyntaxElement;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.entry.EntryValidator;

public class SyntaxInfo<E extends SyntaxElement> {

    private final Class<E> type;
    private final String[] patterns;
    private final String originClassPath;

    public SyntaxInfo(Class<E> type, String[] patterns, String originClassPath) {
        this.type = type;
        this.patterns = patterns;
        this.originClassPath = originClassPath;
    }

    public Class<E> type() {
        return type;
    }

    public String[] patterns() {
        return patterns;
    }

    public String originClassPath() {
        return originClassPath;
    }

    public static class Structure<E extends org.skriptlang.skript.lang.structure.Structure> extends SyntaxInfo<E> {

        public enum NodeType {
            SIMPLE(true, false),
            SECTION(false, true),
            BOTH(true, true);

            private final boolean simple;
            private final boolean section;

            NodeType(boolean simple, boolean section) {
                this.simple = simple;
                this.section = section;
            }

            public boolean canBeSimple() {
                return simple;
            }

            public boolean canBeSection() {
                return section;
            }
        }

        private final @Nullable EntryValidator entryValidator;
        private final NodeType nodeType;

        public Structure(Class<E> type, String[] patterns, String originClassPath, @Nullable EntryValidator entryValidator, NodeType nodeType) {
            super(type, patterns, originClassPath);
            this.entryValidator = entryValidator;
            this.nodeType = nodeType;
        }

        public @Nullable EntryValidator entryValidator() {
            return entryValidator;
        }

        public NodeType nodeType() {
            return nodeType;
        }

        public static <E extends org.skriptlang.skript.lang.structure.Structure> Builder<E> builder(Class<E> type) {
            return new Builder<>(type);
        }

        public static class Builder<E extends org.skriptlang.skript.lang.structure.Structure> {

            private final Class<E> type;
            private String[] patterns = new String[0];
            private String originClassPath = "";
            private @Nullable EntryValidator entryValidator;
            private NodeType nodeType = NodeType.SECTION;

            public Builder(Class<E> type) {
                this.type = type;
            }

            public Builder<E> patterns(String... patterns) {
                this.patterns = patterns;
                return this;
            }

            public Builder<E> originClassPath(String path) {
                this.originClassPath = path;
                return this;
            }

            public Builder<E> entryValidator(@Nullable EntryValidator validator) {
                this.entryValidator = validator;
                return this;
            }

            public Builder<E> nodeType(NodeType nodeType) {
                this.nodeType = nodeType;
                return this;
            }

            public Structure<E> build() {
                return new Structure<>(type, patterns, originClassPath, entryValidator, nodeType);
            }
        }
    }
}
