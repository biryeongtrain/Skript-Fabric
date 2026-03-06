package ch.njol.skript;

import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import java.util.ArrayList;
import java.util.List;

public final class ScriptLoader {

    private ScriptLoader() {
    }

    public static String replaceOptions(String text) {
        return text;
    }

    public static List<Object> loadItems(SectionNode node) {
        List<Object> items = new ArrayList<>();
        for (Node child : node) {
            items.add(child);
        }
        return items;
    }
}
