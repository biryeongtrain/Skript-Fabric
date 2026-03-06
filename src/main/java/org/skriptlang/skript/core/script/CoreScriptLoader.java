package org.skriptlang.skript.core.script;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.skriptlang.skript.core.event.CoreMessageSink;
import org.skriptlang.skript.core.runtime.SkriptCoreRuntime;
import org.slf4j.Logger;

public final class CoreScriptLoader {

    private final MinimalScriptParser parser = new MinimalScriptParser();

    public int load(Path scriptsDirectory, SkriptCoreRuntime coreRuntime, Logger logger) {
        try {
            Files.createDirectories(scriptsDirectory);
        } catch (IOException e) {
            logger.error("Failed to create scripts directory '{}'", scriptsDirectory, e);
            return 0;
        }

        int loadedTriggers = 0;
        try (Stream<Path> pathStream = Files.walk(scriptsDirectory)) {
            List<Path> scriptFiles = pathStream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".sk"))
                    .sorted(Comparator.naturalOrder())
                    .toList();

            for (Path scriptFile : scriptFiles) {
                loadedTriggers += loadFile(scriptFile, coreRuntime, logger);
            }
        } catch (IOException e) {
            logger.error("Failed to list scripts from '{}'", scriptsDirectory, e);
        }

        return loadedTriggers;
    }

    private int loadFile(Path scriptFile, SkriptCoreRuntime coreRuntime, Logger logger) {
        List<String> lines;
        try {
            lines = Files.readAllLines(scriptFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.error("Failed to read script '{}'", scriptFile, e);
            return 0;
        }

        List<ParsedScriptTrigger> triggers = parser.parse(
                scriptFile.getFileName().toString(),
                lines,
                coreRuntime::resolveEventAlias
        );
        for (ParsedScriptTrigger trigger : triggers) {
            coreRuntime.registerTrigger(trigger.eventKey(), event -> {
                if (event.payload() instanceof CoreMessageSink messageSink) {
                    for (String message : trigger.messages()) {
                        messageSink.sendMessage(message);
                    }
                }
                return trigger.result();
            });
        }

        if (!triggers.isEmpty()) {
            logger.info("Loaded {} trigger(s) from {}", triggers.size(), scriptFile.getFileName());
        }
        return triggers.size();
    }
}
