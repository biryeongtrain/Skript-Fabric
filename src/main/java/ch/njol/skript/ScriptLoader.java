package ch.njol.skript;

import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.Section;
import ch.njol.skript.lang.Statement;
import ch.njol.skript.lang.TriggerItem;
import ch.njol.skript.lang.parser.ParserInstance;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

public final class ScriptLoader {

    private ScriptLoader() {
    }

    public static String replaceOptions(String text) {
        return text;
    }

    public static List<TriggerItem> loadItems(SectionNode node) {
        List<TriggerItem> items = new ArrayList<>();
        ParserInstance parser = ParserInstance.get();
        Node previousNode = parser.getNode();
        TriggerItem previousItem = null;
        try {
            for (Node child : node) {
                parser.setNode(child);
                String key = child.getKey();
                if (key == null || key.isBlank()) {
                    continue;
                }
                TriggerItem item = parseItem(replaceOptions(key.trim()), child, items);
                if (item == null) {
                    Skript.error("Can't understand this line" + (child.getLine() > 0 ? " at line " + child.getLine() : "")
                            + ": " + key);
                    continue;
                }
                if (previousItem != null) {
                    previousItem.setNext(item);
                }
                items.add(item);
                previousItem = item;
            }
        } finally {
            parser.setNode(previousNode);
        }
        return items;
    }

    public static List<TriggerItem> loadTriggerItems(SectionNode node) {
        return loadItems(node);
    }

    private static @Nullable TriggerItem parseItem(String parsedInput, Node node, List<TriggerItem> triggerItems) {
        if (node instanceof SectionNode sectionNode) {
            Section section = Section.parse(parsedInput, null, sectionNode, triggerItems);
            if (section != null) {
                return section;
            }
            return Statement.parse(parsedInput, null, sectionNode, triggerItems);
        }
        return Statement.parse(parsedInput, triggerItems, null);
    }
}
