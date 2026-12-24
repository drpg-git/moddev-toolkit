package dev.moddevtoolkit.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything a report holds before it is written. The game side fills it, {@link ReportStore} writes it. */
public final class Report {
    public interface Body {
        void write(Path target) throws IOException;
    }

    public static final class Attachment {
        public final String path;
        public final String about;
        public final Body body;

        Attachment(String path, String about, Body body) {
            this.path = path;
            this.about = about;
            this.body = body;
        }
    }

    public String tag = "";
    public String note = "";
    public String kind = "full";
    public long time = System.currentTimeMillis();
    /** Short values an agent filters by. They go to the frontmatter, in this order. */
    public final Map<String, Object> facts = new LinkedHashMap<>();
    /** Section title to ready Markdown. */
    public final Map<String, String> sections = new LinkedHashMap<>();
    public final List<Attachment> files = new ArrayList<>();
    /** What could not be captured, so that nobody mistakes a gap for evidence. */
    public final List<String> gaps = new ArrayList<>();

    public void attach(String path, String about, Body body) {
        files.add(new Attachment(path, about, body));
    }

    public void attachText(String path, String about, String text) {
        attach(path, about, target -> ReportStore.writeText(target, text));
    }
}
