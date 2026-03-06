package ch.njol.skript.lang;

import ch.njol.skript.util.StringMode;

public final class VariableString {

    private final String value;
    private final StringMode mode;

    private VariableString(String value, StringMode mode) {
        this.value = value;
        this.mode = mode;
    }

    public static String quote(String value) {
        return '"' + value + '"';
    }

    public static VariableString newInstance(String value, StringMode mode) {
        return new VariableString(value, mode);
    }

    public String value() {
        return value;
    }

    public StringMode mode() {
        return mode;
    }

    @Override
    public String toString() {
        return value;
    }
}
