package org.skriptlang.skript.core.event;

import java.util.Locale;

public record CoreEventKey(String id) {

    public CoreEventKey {
        id = normalize(id);
    }

    public static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ENGLISH);
    }
}
