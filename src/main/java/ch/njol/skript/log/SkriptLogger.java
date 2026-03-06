package ch.njol.skript.log;

public final class SkriptLogger {

    private SkriptLogger() {
    }

    public static ParseLogHandler startParseLogHandler() {
        return new ParseLogHandler().start();
    }
}
