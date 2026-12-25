package dev.moddevtoolkit.core;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** In-memory tail of the game log, so a report can hold exactly the last few minutes. */
public final class LogBuffer {
    public static final class Line {
        public final long time;
        public final String level;
        public final String logger;
        public final String thread;
        public final String message;
        public final String trace;

        public Line(long time, String level, String logger, String thread, String message, String trace) {
            this.time = time;
            this.level = level;
            this.logger = logger;
            this.thread = thread;
            this.message = message;
            this.trace = trace;
        }

        int size() {
            return message.length() + (trace == null ? 0 : trace.length()) + 64;
        }
    }

    private static final int MAX_CHARS = 8_000_000;
    private static final int MAX_PROBLEMS = 200;

    private long keepMillis;
    private final ArrayDeque<Line> lines = new ArrayDeque<>();
    /** Distinct errors since launch, so a crash during loading is not lost when its lines age out. */
    private final Map<String, Integer> problems = new LinkedHashMap<>();
    private int chars;

    public LogBuffer(long keepMillis) {
        this.keepMillis = keepMillis;
    }

    /** Lines that have already aged out do not come back when the time grows. */
    public synchronized void keep(long millis) {
        keepMillis = millis;
    }

    public synchronized void add(Line line) {
        lines.addLast(line);
        chars += line.size();
        while (!lines.isEmpty() && (chars > MAX_CHARS || lines.peekFirst().time < line.time - keepMillis)) {
            chars -= lines.removeFirst().size();
        }
        if (isError(line)) {
            String key = summary(line);
            if (problems.containsKey(key) || problems.size() < MAX_PROBLEMS) problems.merge(key, 1, Integer::sum);
        }
    }

    public synchronized List<Line> since(long time) {
        List<Line> out = new ArrayList<>();
        for (Line line : lines) if (line.time >= time) out.add(line);
        return out;
    }

    public synchronized Map<String, Integer> problemsSinceLaunch() {
        return new LinkedHashMap<>(problems);
    }

    public static boolean isError(Line line) {
        return line.level.equals("ERROR") || line.level.equals("FATAL");
    }

    public static String summary(Line line) {
        String text = line.logger + ": " + firstLine(line.message);
        if (line.trace != null && !line.trace.isEmpty()) text += " | " + firstLine(line.trace);
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }

    private static String firstLine(String s) {
        int end = s.indexOf('\n');
        return (end < 0 ? s : s.substring(0, end)).trim();
    }

    public static String format(List<Line> lines) {
        SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (Line line : lines) {
            out.append('[').append(time.format(new Date(line.time))).append("] [").append(line.level).append("] [")
                .append(line.thread).append("] [").append(line.logger).append("] ").append(line.message).append('\n');
            if (line.trace != null && !line.trace.isEmpty()) out.append(line.trace.trim()).append('\n');
        }
        return out.toString();
    }
}
