package org.skriptlang.skript.core.script;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;

public final class MinimalScriptParser {

    private static final Map<String, CoreEventType> HEADER_TO_EVENT_TYPE = Map.ofEntries(
            Map.entry("block break", CoreEventType.BLOCK_BREAK),
            Map.entry("break", CoreEventType.BLOCK_BREAK),
            Map.entry("block place", CoreEventType.BLOCK_PLACE_BEFORE),
            Map.entry("place", CoreEventType.BLOCK_PLACE_BEFORE),
            Map.entry("block use", CoreEventType.BLOCK_USE),
            Map.entry("use", CoreEventType.BLOCK_USE),
            Map.entry("player command", CoreEventType.PLAYER_COMMAND),
            Map.entry("command", CoreEventType.PLAYER_COMMAND),
            Map.entry("player chat", CoreEventType.PLAYER_CHAT),
            Map.entry("chat", CoreEventType.PLAYER_CHAT),
            Map.entry("player damage", CoreEventType.PLAYER_DAMAGE),
            Map.entry("damage", CoreEventType.PLAYER_DAMAGE),
            Map.entry("player death", CoreEventType.PLAYER_DEATH),
            Map.entry("death", CoreEventType.PLAYER_DEATH)
    );

    public List<ParsedScriptTrigger> parse(String scriptName, List<String> lines) {
        List<ParsedScriptTrigger> triggers = new ArrayList<>();

        CoreEventType currentEventType = null;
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
                if (currentEventType != null) {
                    triggers.add(new ParsedScriptTrigger(
                            currentEventType,
                            currentResult,
                            List.copyOf(currentMessages),
                            scriptName,
                            currentHeaderLine
                    ));
                    currentEventType = null;
                    currentResult = CoreEventResult.PASS;
                    currentMessages.clear();
                    currentHeaderLine = -1;
                }

                CoreEventType eventType = parseHeader(trimmed);
                if (eventType != null) {
                    currentEventType = eventType;
                    currentHeaderLine = lineNumber;
                }
                continue;
            }

            if (currentEventType == null) {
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

        if (currentEventType != null) {
            triggers.add(new ParsedScriptTrigger(
                    currentEventType,
                    currentResult,
                    List.copyOf(currentMessages),
                    scriptName,
                    currentHeaderLine
            ));
        }

        return triggers;
    }

    private CoreEventType parseHeader(String trimmedLine) {
        String lowered = trimmedLine.toLowerCase(Locale.ENGLISH);
        if (!lowered.startsWith("on ") || !lowered.endsWith(":")) {
            return null;
        }

        String eventName = lowered.substring(3, lowered.length() - 1).trim();
        return HEADER_TO_EVENT_TYPE.get(eventName);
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
