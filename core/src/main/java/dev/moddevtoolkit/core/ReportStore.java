package dev.moddevtoolkit.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The on-disk layout: {@code <root>/<tag>/<date_time>/report.md}. Status lives only in report.md;
 * INDEX.md is derived from the reports and can be rebuilt at any moment.
 */
public final class ReportStore {
    public static final int FORMAT = 1;
    public static final List<String> STATUSES = Collections.unmodifiableList(Arrays.asList("open", "fixed", "verified", "closed"));
    private static final String CHUNKS = "world/chunks/";
    private static final String BEGIN = "<!-- moddev_toolkit:begin -->";
    private static final String END = "<!-- moddev_toolkit:end -->";

    public static final class Tag {
        public final String slug;
        public final String title;

        Tag(String slug, String title) {
            this.slug = slug;
            this.title = title;
        }
    }

    public static final class Entry {
        public final Path folder;
        public final Map<String, String> head;
        public final String note;

        Entry(Path folder, Map<String, String> head, String note) {
            this.folder = folder;
            this.head = head;
            this.note = note;
        }

        public String get(String key) {
            String value = head.get(key);
            return value == null ? "" : value;
        }

        public String tagSlug() {
            return folder.getParent().getFileName().toString();
        }
    }

    public final Path root;

    public ReportStore(Path root) {
        this.root = root;
    }

    public synchronized Path save(Report report) throws IOException {
        prepare();
        String slug = Slug.of(report.tag);
        Path tagFolder = root.resolve(slug);
        Files.createDirectories(tagFolder);
        Path tagFile = tagFolder.resolve("TAG.md");
        if (!Files.exists(tagFile)) {
            String title = report.tag.trim().isEmpty() ? "Inbox" : report.tag.trim();
            writeText(tagFile, "# " + title + "\n\n" + (slug.equals(Slug.INBOX)
                ? "Reports saved without a tag.\n"
                : "Describe the feature, the mod sources and the expected behaviour here. The mod never rewrites this file.\n"));
        }

        String base = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date(report.time));
        String name = base;
        for (int i = 2; Files.exists(tagFolder.resolve(name)); i++) name = base + "_" + i;

        // Written aside and renamed, so an agent watching the folder never reads half a report.
        Path draft = tagFolder.resolve(".writing_" + name);
        List<Report.Attachment> written = new ArrayList<>();
        List<String> gaps = new ArrayList<>(report.gaps);
        for (Report.Attachment file : report.files) {
            Path target = draft.resolve(file.path);
            try {
                Files.createDirectories(target.getParent());
                file.body.write(target);
                written.add(file);
            } catch (IOException | RuntimeException e) {
                Files.deleteIfExists(target);
                gaps.add("`" + file.path + "` was not written: " + e);
            }
        }
        Files.createDirectories(draft);
        writeText(draft.resolve("report.md"), render(report, slug + "/" + name, slug, draft, written, gaps));

        Path folder = tagFolder.resolve(name);
        move(draft, folder);
        rebuildIndex();
        return folder;
    }

    private static void move(Path from, Path to) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                Files.move(from, to);
                return;
            } catch (IOException e) {
                // Windows virus scanners hold fresh files for a moment.
                if (attempt == 10) throw e;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private static String render(Report report, String id, String slug, Path draft, List<Report.Attachment> files, List<String> gaps) throws IOException {
        StringBuilder out = new StringBuilder("---\n");
        head(out, "format", FORMAT);
        head(out, "id", id);
        head(out, "status", "open");
        head(out, "tag", slug);
        head(out, "kind", report.kind);
        head(out, "created", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).format(new Date(report.time)));
        for (Map.Entry<String, Object> fact : report.facts.entrySet()) head(out, fact.getKey(), fact.getValue());
        out.append("---\n\n# ").append(report.tag.trim().isEmpty() ? "Untagged" : report.tag.trim()).append(" (").append(report.kind).append(")\n\n");

        out.append("## Tester's note\n\n");
        out.append(report.note.trim().isEmpty() ? "_The tester left no note._" : quote(report.note.trim())).append("\n\n");
        for (Map.Entry<String, String> section : report.sections.entrySet()) {
            out.append("## ").append(section.getKey()).append("\n\n").append(section.getValue().trim()).append("\n\n");
        }
        if (!gaps.isEmpty()) {
            out.append("## Not captured\n\n");
            for (String gap : gaps) out.append("- ").append(gap).append('\n');
            out.append('\n');
        }
        out.append("## Files\n\n| File | Size | Contents |\n| --- | --- | --- |\n");
        int chunks = 0;
        long chunkBytes = 0;
        for (Report.Attachment file : files) {
            long size = Files.size(draft.resolve(file.path));
            if (file.path.startsWith(CHUNKS)) {
                chunks++;
                chunkBytes += size;
                continue;
            }
            long kb = Math.max(1, size / 1024);
            out.append("| [").append(file.path).append("](").append(file.path).append(") | ").append(kb).append(" KB | ").append(file.about).append(" |\n");
        }
        if (chunks > 0) {
            out.append("| [").append(CHUNKS).append("](").append(CHUNKS).append(") | ").append(Math.max(1, chunkBytes / 1024)).append(" KB | Exact NBT of ")
                .append(chunks).append(" chunks, files named `<chunk x>_<chunk z>.nbt` |\n");
        }
        return out.append("\n## Agent notes\n\n").toString();
    }

    private static String quote(String text) {
        return "> " + text.replace("\r", "").replace("\n", "\n> ");
    }

    private static void head(StringBuilder out, String key, Object value) {
        out.append(key).append(": ");
        if (value instanceof Number || value instanceof Boolean) {
            out.append(value);
        } else {
            String text = String.valueOf(value);
            // Plain words stay bare so that `grep "^status: open"` works; the rest is a quoted YAML string.
            if (text.matches("[A-Za-z][A-Za-z0-9_./-]*")) out.append(text);
            else out.append('"').append(text.replace("\\", "\\\\").replace("\"", "\\\"").replaceAll("[\\r\\n]+", " ")).append('"');
        }
        out.append('\n');
    }

    /** Creates the root folder and refreshes the guide for agents, keeping text people added around it. */
    public synchronized void prepare() throws IOException {
        Files.createDirectories(root);
        String guide = BEGIN + "\n" + resource("/moddev_toolkit/AGENTS.md").trim() + "\n" + END + "\n";
        Path file = root.resolve("AGENTS.md");
        String old = Files.exists(file) ? readText(file) : "";
        int begin = old.indexOf(BEGIN);
        int end = old.indexOf(END);
        String fresh;
        if (begin >= 0 && end > begin) fresh = old.substring(0, begin) + guide.trim() + old.substring(end + END.length());
        else fresh = old.trim().isEmpty() ? guide : guide + "\n" + old;
        if (!fresh.equals(old)) writeText(file, fresh);
        Path claude = root.resolve("CLAUDE.md");
        if (!Files.exists(claude)) writeText(claude, "@AGENTS.md\n");
    }

    public synchronized List<Tag> tags() throws IOException {
        List<Tag> out = new ArrayList<>();
        for (Path folder : folders(root)) {
            Path file = folder.resolve("TAG.md");
            String title = folder.getFileName().toString();
            if (Files.exists(file)) {
                String first = readText(file).trim().split("\n", 2)[0].trim();
                if (first.startsWith("# ")) title = first.substring(2).trim();
            }
            out.add(new Tag(folder.getFileName().toString(), title));
        }
        return out;
    }

    /** All readable reports, newest first. */
    public synchronized List<Entry> reports() throws IOException {
        List<Entry> out = new ArrayList<>();
        for (Path tag : folders(root)) {
            for (Path folder : folders(tag)) {
                Path file = folder.resolve("report.md");
                if (Files.exists(file)) out.add(parse(folder, readText(file)));
            }
        }
        out.sort(Comparator.comparing((Entry e) -> e.folder.getFileName().toString()).reversed());
        return out;
    }

    static Entry parse(Path folder, String text) {
        Map<String, String> head = new LinkedHashMap<>();
        StringBuilder note = new StringBuilder();
        boolean inHead = false;
        boolean inNote = false;
        int fences = 0;
        for (String line : text.replace("\r", "").split("\n")) {
            if (fences < 2 && line.equals("---")) {
                fences++;
                inHead = fences == 1;
            } else if (inHead) {
                int colon = line.indexOf(": ");
                if (colon > 0) head.put(line.substring(0, colon), unquote(line.substring(colon + 2).trim()));
            } else if (line.startsWith("## ")) {
                if (inNote) break;
                inNote = line.equals("## Tester's note");
            } else if (inNote && line.startsWith(">")) {
                if (note.length() > 0) note.append('\n');
                note.append(line.substring(1).trim());
            }
        }
        return new Entry(folder, head, note.toString());
    }

    private static String unquote(String value) {
        if (value.length() < 2 || !value.startsWith("\"") || !value.endsWith("\"")) return value;
        return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /** Changes only the status line, because an agent may have edited the rest of the file meanwhile. */
    public synchronized void setStatus(Path folder, String status) throws IOException {
        if (!STATUSES.contains(status)) throw new IllegalArgumentException("Unknown status " + status);
        Path file = folder.resolve("report.md");
        writeText(file, readText(file).replaceFirst("(?m)^status: .*$", "status: " + status));
        rebuildIndex();
    }

    public synchronized void rebuildIndex() throws IOException {
        StringBuilder out = new StringBuilder("# Reports, newest first\n\n")
            .append("Generated by the mod after each report. Status here may lag behind; `report.md` is the source of truth.\n\n")
            .append("| Status | Report | Kind | Where | Note |\n| --- | --- | --- | --- | --- |\n");
        for (Entry entry : reports()) {
            String path = entry.tagSlug() + "/" + entry.folder.getFileName();
            String note = entry.note.replace("\n", " ").replace("|", "\\|");
            if (note.length() > 120) note = note.substring(0, 120) + "...";
            out.append("| ").append(entry.get("status")).append(" | [").append(path).append("](").append(path).append("/report.md) | ")
                .append(entry.get("kind")).append(" | ").append(entry.get("dimension")).append(' ').append(entry.get("position"))
                .append(" | ").append(note).append(" |\n");
        }
        writeText(root.resolve("INDEX.md"), out.toString());
    }

    private static List<Path> folders(Path parent) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(parent)) return out;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(parent)) {
            for (Path path : stream) {
                if (Files.isDirectory(path) && !path.getFileName().toString().startsWith(".")) out.add(path);
            }
        }
        Collections.sort(out);
        return out;
    }

    static String readText(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    static void writeText(Path file, String text) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, text.getBytes(StandardCharsets.UTF_8));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = ReportStore.class.getResourceAsStream(name)) {
            if (in == null) throw new IOException("Missing resource " + name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) > 0; ) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r", "");
        }
    }
}
