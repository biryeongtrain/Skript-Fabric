package org.skriptlang.skript.core.script;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventResult;

public final class MinimalScriptParser {

    public List<ParsedScriptTrigger> parse(
            String scriptName,
            List<String> lines,
            Function<String, CoreEventKey> eventHeaderResolver
    ) {
        List<ParsedScriptTrigger> triggers = new ArrayList<>();

        CoreEventKey currentEventKey = null;
        CoreEventResult currentResult = CoreEventResult.PASS;
        List<String> currentMessages = new ArrayList<>();
        int currentHeaderLine = -1;

        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            String trimmed = line.trim();
            int lineNumber = index + 1;

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            if (!Character.isWhitespace(line.charAt(0))) {
                if (currentEventKey != null) {
                    triggers.add(new ParsedScriptTrigger(
                            currentEventKey,
                            currentResult,
                            List.copyOf(currentMessages),
                            scriptName,
                            currentHeaderLine
                    ));
                    currentEventKey = null;
                    currentResult = CoreEventResult.PASS;
                    currentMessages.clear();
                    currentHeaderLine = -1;
                }

                CoreEventKey eventKey = parseHeader(trimmed, eventHeaderResolver);
                if (eventKey != null) {
                    currentEventKey = eventKey;
                    currentHeaderLine = lineNumber;
                }
                continue;
            }

            if (currentEventKey == null) {
                continue;
            }

            CoreEventResult actionResult = parseAction(trimmed);
            if (actionResult != CoreEventResult.PASS) {
                currentResult = actionResult;
                continue;
            }

            String message = parseSendAction(trimmed);
            if (message != null) {
                currentMessages.add(message);
            }
        }

        if (currentEventKey != null) {
            triggers.add(new ParsedScriptTrigger(
                    currentEventKey,
                    currentResult,
                    List.copyOf(currentMessages),
                    scriptName,
                    currentHeaderLine
            ));
        }

        return triggers;
    }

    private CoreEventKey parseHeader(String trimmedLine, Function<String, CoreEventKey> eventHeaderResolver) {
        String lowered = trimmedLine.toLowerCase(Locale.ENGLISH);
        if (!lowered.startsWith("on ") || !lowered.endsWith(":")) {
            return null;
        }

        String eventName = lowered.substring(3, lowered.length() - 1).trim();
        return eventHeaderResolver.apply(eventName);
    }

    private CoreEventResult parseAction(String trimmedLine) {
        String lowered = trimmedLine.toLowerCase(Locale.ENGLISH);
        if ("cancel event".equals(lowered)) {
            return CoreEventResult.DENY;
        }
        if ("allow event".equals(lowered) || "uncancel event".equals(lowered)) {
            return CoreEventResult.ALLOW;
        }
        return CoreEventResult.PASS;
    }

    private String parseSendAction(String trimmedLine) {
        String lowered = trimmedLine.toLowerCase(Locale.ENGLISH);
        if (!lowered.startsWith("send ")) {
            return null;
        }

        String body = trimmedLine.substring(5).trim();
        if (body.length() >= 2) {
            char first = body.charAt(0);
            char last = body.charAt(body.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return body.substring(1, body.length() - 1);
            }
        }
        return body;
    }
}
