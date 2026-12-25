package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.NativeImage;
import dev.moddevtoolkit.core.ReportStore;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;

/** Closes the loop: the tester returns to a report's place and confirms or reopens what an agent fixed. */
final class ReportListScreen extends OwnScreen {
    private static final int HEADER = 22;
    private static final int FOOTER = 26;
    private static final int PAD = 8;

    private Rows rows;
    private Button go, verify, reopen, promptOne, promptTag, promptAll;
    /** Null until a prompt button was pressed; false when another program held the clipboard. */
    private Boolean copied;
    private int x, y, w, h, detail, detailW, pictureH, actions, footerLabel;
    private int open, fixed;
    /** Picture of the selected report; read in the background, because the files are full-size screenshots. */
    private CompletableFuture<NativeImage> loading;
    private Ui.Picture picture;

    ReportListScreen() {
        super(Component.translatable("moddev_toolkit.reports"));
    }

    @Override
    protected void init() {
        String keep = rows == null || rows.getSelected() == null ? null : rows.getSelected().entry.get("id");
        clearTips();
        w = Math.min(width - 12, 520);
        h = Math.min(height - 12, 330);
        x = (width - w) / 2;
        y = (height - h) / 2;
        int listW = w / 2;
        detail = x + listW + PAD;
        detailW = x + w - PAD - detail;
        actions = y + h - FOOTER - PAD - 34;
        pictureH = Math.max(24, Math.min(detailW * 9 / 16, (actions - y - HEADER - PAD) * 9 / 20));

        rows = addRenderableWidget(new Rows(listW - 2, h - HEADER - FOOTER - 2, y + HEADER + 1));
        //#if MC >= 1.20.3
        rows.setX(x + 1);
        //#else
        //$$ rows.setLeftPos(x + 1);
        //#endif

        int half = (detailW - 4) / 2;
        verify = tip(button(detail, actions, half, 16, Component.translatable("moddev_toolkit.list.verify"), false, () -> false, () -> status("verified")), "verify");
        reopen = tip(button(detail + half + 4, actions, half, 16, Component.translatable("moddev_toolkit.list.reopen"), false, () -> false, () -> status("open")), "reopen");
        go = tip(button(detail, actions + 19, half, 16, Component.translatable("moddev_toolkit.list.go"), false, () -> false, this::go), "go");
        tip(button(detail + half + 4, actions + 19, half, 16, Component.translatable("moddev_toolkit.list.open"), false, () -> false,
            () -> ModDevToolkit.open(rows.getSelected() == null ? ModDevToolkit.store().root : rows.getSelected().entry.folder)), "folder");

        int row = y + h - FOOTER + 5;
        Component done = Component.translatable("moddev_toolkit.list.close");
        int doneW = font.width(done) + 14;
        tip(button(x + w - PAD - doneW, row, doneW, 16, done, false, () -> false, this::onClose), "close");
        int[] next = {x + PAD};
        int chips = 0;
        for (String name : List.of("one", "tag", "all")) chips += font.width(Component.translatable("moddev_toolkit.list.prompt_" + name)) + 13;
        footerLabel = Math.max(font.width(Component.translatable("moddev_toolkit.list.prompt")), font.width(Component.translatable("moddev_toolkit.list.copied"))) + 6;
        if (PAD * 2 + footerLabel + chips + doneW > w) footerLabel = 0;
        next[0] += footerLabel;
        promptOne = prompt("one", next, row, () -> ModDevToolkit.prompt(ModDevToolkit.oneReport(rows.getSelected().entry.folder)));
        promptTag = prompt("tag", next, row, () -> ModDevToolkit.prompt("all reports with status: open and the tag " + rows.getSelected().entry.tagSlug()));
        promptAll = prompt("all", next, row, ModDevToolkit::promptForAll);
        if (footerLabel > 0) tip(x + PAD, row, footerLabel - 6, 16, "prompt");
        tip(x, y, w, HEADER, "counts");
        tip(detail, y + HEADER + PAD, detailW, pictureH, "preview");
        tip(detail, y + HEADER + PAD + pictureH + 3, detailW, actions - y - HEADER - PAD - pictureH - 6, "details");
        reload(keep);
    }

    @Override
    Component tipAt(double x, double y) {
        Row row = rows.at(x, y);
        if (row != null) return row.tip();
        if (rows.getSelected() == null && x >= detail && y < actions && y > this.y + HEADER) return null;
        return super.tipAt(x, y);
    }

    private Button prompt(String name, int[] next, int top, Supplier<String> prompt) {
        Component label = Component.translatable("moddev_toolkit.list.prompt_" + name);
        int buttonW = font.width(label) + 10;
        Button button = button(next[0], top, buttonW, 16, label, false, () -> false, () -> {
            String text = prompt.get();
            minecraft.keyboardHandler.setClipboard(text);
            copied = minecraft.keyboardHandler.getClipboard().replace("\r", "").equals(text);
        });
        next[0] += buttonW + 3;
        return tip(button, "prompt_" + name);
    }

    private boolean anyOpen(String tag) {
        return rows.children().stream().anyMatch(row -> row.entry.get("status").equals("open") && (tag == null || row.entry.tagSlug().equals(tag)));
    }

    private void reload(String keep) {
        rows.clear();
        open = fixed = 0;
        try {
            ModDevToolkit.store().prepare();
            List<ReportStore.Entry> entries = ModDevToolkit.store().reports();
            // Fixed ones wait for the tester, so they come first.
            for (ReportStore.Entry entry : entries) if (entry.get("status").equals("fixed")) rows.add(entry, keep);
            for (ReportStore.Entry entry : entries) if (!entry.get("status").equals("fixed")) rows.add(entry, keep);
            for (ReportStore.Entry entry : entries) {
                if (entry.get("status").equals("open")) open++;
                if (entry.get("status").equals("fixed")) fixed++;
            }
        } catch (Exception e) {
            ModDevToolkit.LOG.error("Cannot list reports", e);
        }
        if (rows.getSelected() == null && !rows.children().isEmpty()) rows.setSelected(rows.children().get(0));
        refresh();
    }

    private void refresh() {
        if (promptAll == null) return;
        ReportStore.Entry entry = rows.getSelected() == null ? null : rows.getSelected().entry;
        copied = null;
        promptOne.active = entry != null;
        promptTag.active = entry != null && anyOpen(entry.tagSlug());
        promptAll.active = anyOpen(null);
        go.active = entry != null && !entry.get("position").isEmpty();
        verify.active = entry != null && !entry.get("status").equals("verified");
        reopen.active = entry != null && !entry.get("status").equals("open");
        closePicture();
        if (entry == null) return;
        Path file = entry.folder.resolve("screen.png");
        int scale = (int) minecraft.getWindow().getGuiScale();
        int pixelW = (detailW - 2) * scale;
        int pixelH = (pictureH - 2) * scale;
        loading = CompletableFuture.supplyAsync(() -> {
            if (!Files.isRegularFile(file)) return null;
            try (InputStream in = Files.newInputStream(file); NativeImage full = NativeImage.read(in)) {
                return Ui.Picture.cover(full, pixelW, pixelH);
            } catch (Exception e) {
                ModDevToolkit.LOG.warn("Cannot show {}", file, e);
                return null;
            }
        }, Util.ioPool());
    }

    private void closePicture() {
        if (picture != null) picture.close();
        picture = null;
        if (loading != null) loading.thenAccept(image -> {
            if (image != null) image.close();
        });
        loading = null;
    }

    private void status(String status) {
        ReportStore.Entry entry = rows.getSelected().entry;
        ModDevToolkit.guarded("change the status", () -> {
            try {
                ModDevToolkit.store().setStatus(entry.folder, status);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        reload(entry.get("id"));
    }

    private void go() {
        ReportStore.Entry entry = rows.getSelected().entry;
        String dimension = entry.get("dimension");
        String position = entry.get("position");
        // Report files can be edited by anyone, so only a plain dimension and three numbers may reach the command.
        if (!dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !position.matches("-?\\d+ -?\\d+ -?\\d+")) return;
        minecraft.gui.setScreen(null);
        minecraft.player.connection.sendCommand("execute in " + dimension + " run tp @s " + position);
    }

    @Override
    void below(GuiGraphicsExtractor graphics) {
        Ui.panel(graphics, x, y, w, h, HEADER);
        Ui.text(graphics, title, x + PAD, y + 8, Ui.TEXT);
        int right = x + w - PAD;
        right = counter(graphics, "fixed", fixed, right);
        counter(graphics, "open", open, right);
        graphics.fill(x + w / 2, y + HEADER + 1, x + w / 2 + 1, y + h - FOOTER, Ui.LINE);
        graphics.fill(x + 1, y + h - FOOTER, x + w - 1, y + h - FOOTER + 1, Ui.LINE);
        if (footerLabel > 0) {
            String key = copied == null ? "prompt" : copied ? "copied" : "copy_failed";
            Ui.text(graphics, Component.translatable("moddev_toolkit.list." + key), x + PAD, y + h - FOOTER + 9, copied == null ? Ui.MUTED : copied ? Ui.VERIFIED : Ui.OPEN);
        }
        if (rows.children().isEmpty()) Ui.centered(graphics, Component.translatable("moddev_toolkit.list.empty"), x + w / 4, y + h / 2, Ui.MUTED);
        else if (rows.getSelected() != null) detail(graphics, rows.getSelected().entry);
    }

    private int counter(GuiGraphicsExtractor graphics, String status, int count, int right) {
        if (count == 0) return right;
        Component text = Component.translatable("moddev_toolkit.count." + status, count);
        Ui.text(graphics, text, right - font.width(text), y + 8, Ui.status(status));
        return right - font.width(text) - 12;
    }

    private void detail(GuiGraphicsExtractor graphics, ReportStore.Entry entry) {
        int top = y + HEADER + PAD;
        Ui.framed(graphics, detail, top, detailW, pictureH, Ui.FIELD, Ui.LINE);
        if (loading != null && loading.isDone()) {
            NativeImage image = loading.join();
            loading = null;
            if (image != null) picture = new Ui.Picture(image);
        }
        if (picture != null) picture.draw(graphics, detail + 1, top + 1, detailW - 2, pictureH - 2);
        else if (loading == null) Ui.icon(graphics, icon(entry), detail + detailW / 2 - 12, top + pictureH / 2 - 12);
        top += pictureH + 5;
        Component status = label(entry.get("status"));
        Ui.text(graphics, status, detail + detailW - font.width(status), top, Ui.status(entry.get("status")));
        Ui.text(graphics, Ui.fit(kindTitle(entry).getString(), detailW - font.width(status) - 6), detail, top, Ui.TEXT);
        top += 11;
        String when = entry.folder.getFileName().toString().replaceFirst("^(\\d{4}-\\d\\d-\\d\\d)_(\\d\\d)-(\\d\\d).*$", "$1 $2:$3");
        Ui.text(graphics, Ui.fit(when + "  " + entry.get("position"), detailW), detail, top, Ui.MUTED);
        top += 13;
        Component note = entry.note.isEmpty() ? Component.translatable("moddev_toolkit.list.no_note") : Component.literal(entry.note);
        Ui.wrapped(graphics, note, detail, top, detailW, Math.max(0, (actions - 3 - top) / 10), entry.note.isEmpty() ? Ui.MUTED : Ui.TEXT);
    }

    private static Kind kind(ReportStore.Entry entry) {
        for (Kind kind : Kind.values()) if (kind.id().equals(entry.get("kind"))) return kind;
        return null;
    }

    private static int icon(ReportStore.Entry entry) {
        Kind kind = kind(entry);
        return kind == null ? Kind.values().length : kind.ordinal();
    }

    private static Component kindTitle(ReportStore.Entry entry) {
        Kind kind = kind(entry);
        return kind == null ? Component.literal(entry.get("kind")) : kind.title();
    }

    private static Component label(String status) {
        return ReportStore.STATUSES.contains(status) ? Component.translatable("moddev_toolkit.status." + status.toLowerCase(Locale.ROOT)) : Component.literal(status);
    }

    @Override
    public void removed() {
        closePicture();
    }

    private final class Rows extends ObjectSelectionList<Row> {
        Rows(int width, int height, int top) {
            //#if MC >= 1.20.3
            super(ReportListScreen.this.minecraft, width, height, top, 32);
            //#else
            //$$ super(ReportListScreen.this.minecraft, width, height, top, top + height, 32);
            //#endif
            //#if MC < 1.20.5
            //$$ setRenderBackground(false);
            //#endif
            //#if MC < 1.20.2
            //$$ setRenderTopAndBottom(false);
            //#endif
        }

        void clear() {
            setSelected(null);
            clearEntries();
        }

        Row at(double x, double y) {
            return isMouseOver(x, y) ? getEntryAtPosition(x, y) : null;
        }

        void add(ReportStore.Entry entry, String keep) {
            Row row = new Row(entry);
            addEntry(row);
            if (entry.get("id").equals(keep)) setSelected(row);
        }

        @Override
        public int getRowWidth() {
            return width - 14;
        }

        @Override
        protected int scrollBarX() {
            //#if MC >= 1.20.3
            return getX() + width - 6;
            //#else
            //$$ return x0 + width - 6;
            //#endif
        }

        //#if MC >= 1.20.5
        @Override
        protected void extractListBackground(GuiGraphicsExtractor graphics) {}

        @Override
        protected void extractListSeparators(GuiGraphicsExtractor graphics) {}
        //#endif

        @Override
        //#if MC >= 1.21.9
        protected void extractSelection(GuiGraphicsExtractor graphics, Row entry, int outlineColor) {}
        //#else
        //$$ protected void renderSelection(GuiGraphics graphics, int top, int width, int height, int outer, int inner) {}
        //#endif

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            if (row != null) refresh();
        }
    }

    private final class Row extends ObjectSelectionList.Entry<Row> {
        final ReportStore.Entry entry;

        Row(ReportStore.Entry entry) {
            this.entry = entry;
        }

        /** The row cuts long notes, so the tip shows all of it. */
        Component tip() {
            String status = entry.get("status");
            var text = Component.empty().append(ReportStore.STATUSES.contains(status) ? Component.translatable("moddev_toolkit.tip.status." + status) : Component.literal(status));
            return entry.note.isEmpty() ? text : text.append("\n\n" + (entry.note.length() > 400 ? entry.note.substring(0, 400) + "…" : entry.note));
        }

        @Override
        public Component getNarration() {
            return Component.literal(entry.tagSlug() + " " + entry.get("status") + " " + entry.note);
        }

        @Override
        //#if MC >= 26.4
        public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
            draw(graphics, getContentX(), getContentY(), getContentWidth() + 4, hovered);
        //#elseif MC >= 1.21.9
        //$$ public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
        //$$     draw(graphics, getContentX(), getContentY(), getContentWidth() + 4, hovered);
        //#else
        //$$ public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
        //$$     draw(graphics, left, top, width, hovered);
        //#endif
        }

        private void draw(GuiGraphicsExtractor graphics, int left, int top, int width, boolean hovered) {
            boolean selected = rows.getSelected() == this;
            int color = Ui.status(entry.get("status"));
            if (selected) Ui.framed(graphics, left - 2, top - 1, width, 30, 0xFF24435F, Ui.ACCENT);
            else if (hovered) Ui.box(graphics, left - 2, top - 1, width, 30, 0xFF2A313D);
            Ui.icon(graphics, icon(entry), left + 2, top + 2);
            int textX = left + 31;
            int textW = width - 38;
            graphics.fill(textX, top + 6, textX + 4, top + 10, color);
            Ui.text(graphics, Ui.fit(entry.tagSlug(), textW - 8), textX + 8, top + 4, Ui.TEXT);
            String note = entry.note.isEmpty() ? kindTitle(entry).getString() : entry.note.replace('\n', ' ');
            Ui.text(graphics, Ui.fit(note, textW), textX, top + 16, selected ? 0xFFC6D4E3 : Ui.MUTED);
        }
    }
}
