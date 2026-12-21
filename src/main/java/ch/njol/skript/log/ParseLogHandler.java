package ch.njol.skript.log;

public class ParseLogHandler implements AutoCloseable {

    private boolean hasError;
    private LogEntry error;
    private ErrorQuality quality;

    public ParseLogHandler start() {
        return this;
    }

    public void printError() {
        hasError = true;
    }

    public void printError(String message, ErrorQuality quality) {
        hasError = true;
        if (message == null || message.isBlank()) {
            return;
        }
        ErrorQuality requested = quality == null ? ErrorQuality.GENERIC : quality;
        if (error != null && this.quality.compareTo(requested) >= 0) {
            return;
        }
        this.quality = requested;
        if (error == null || !error.getMessage().equals(message)) {
            error = LogEntry.severe(message);
            SkriptLogger.log(error);
        }
    }

    public void printLog() {
    }

    public void clear() {
        hasError = false;
        error = null;
        quality = null;
    }

    public boolean hasError() {
        return hasError;
    }

    public void stop() {
    }

    @Override
    public void close() {
    }
}
