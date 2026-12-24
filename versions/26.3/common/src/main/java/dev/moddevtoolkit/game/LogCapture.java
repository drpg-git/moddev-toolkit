package dev.moddevtoolkit.game;

import dev.moddevtoolkit.core.LogBuffer;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Listens to the root logger next to the game's own appenders; it changes no levels and no output. */
final class LogCapture extends AbstractAppender {
    private final LogBuffer buffer;

    private LogCapture(LogBuffer buffer) {
        super("ModDevToolkitBuffer", null, null, true, Property.EMPTY_ARRAY);
        this.buffer = buffer;
    }

    static void attach(LogBuffer buffer) {
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        LogCapture appender = new LogCapture(buffer);
        appender.start();
        context.getConfiguration().getRootLogger().addAppender(appender, Level.INFO, null);
        context.updateLoggers();
    }

    @Override
    public void append(LogEvent event) {
        String trace = null;
        if (event.getThrown() != null) {
            StringWriter out = new StringWriter();
            event.getThrown().printStackTrace(new PrintWriter(out));
            trace = out.toString();
        }
        buffer.add(new LogBuffer.Line(event.getTimeMillis(), event.getLevel().name(), String.valueOf(event.getLoggerName()),
            event.getThreadName(), event.getMessage().getFormattedMessage(), trace));
    }
}
