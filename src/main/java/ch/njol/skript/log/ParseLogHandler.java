package ch.njol.skript.log;

public class ParseLogHandler implements AutoCloseable {

    public ParseLogHandler start() {
        return this;
    }

    public void printError() {
    }

    public void printError(String message, ErrorQuality quality) {
    }

    public void printLog() {
    }

    @Override
    public void close() {
    }
}
