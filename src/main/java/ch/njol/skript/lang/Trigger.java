package ch.njol.skript.lang;

import java.util.List;
import org.skriptlang.skript.lang.script.Script;

public class Trigger {

    private final Script script;
    private final String name;
    private final Object event;
    private final List<Object> items;
    private int lineNumber = -1;
    private String debugLabel = "unknown trigger";

    public Trigger(Script script, String name, Object event, List<Object> items) {
        this.script = script;
        this.name = name;
        this.event = event;
        this.items = items;
    }

    public Script getScript() {
        return script;
    }

    public String getName() {
        return name;
    }

    public Object getEvent() {
        return event;
    }

    public List<Object> getItems() {
        return items;
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public void setDebugLabel(String debugLabel) {
        this.debugLabel = debugLabel;
    }

    public String getDebugLabel() {
        return debugLabel;
    }
}
