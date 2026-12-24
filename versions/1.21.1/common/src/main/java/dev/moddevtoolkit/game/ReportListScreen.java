package dev.moddevtoolkit.game;

import dev.moddevtoolkit.core.ReportStore;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Closes the loop: the tester returns to a report's place and confirms or reopens what an agent fixed. */
final class ReportListScreen extends OwnScreen {
    private Rows rows;
    private Button go, verify, reopen, open;

    ReportListScreen() {
        super(Component.translatable("moddev_toolkit.reports"));
    }

    @Override
    protected void init() {
        rows = addRenderableWidget(new Rows());
        reload(null);
        int w = Math.min(100, (width - 28) / 5);
        int x = (width - w * 5 - 16) / 2;
        int y = height - 28;
        go = addRenderableWidget(Button.builder(Component.translatable("moddev_toolkit.list.go"), b -> go()).bounds(x, y, w, 20).build());
        verify = addRenderableWidget(Button.builder(Component.translatable("moddev_toolkit.list.verify"), b -> status("verified")).bounds(x + (w + 4), y, w, 20).build());
        reopen = addRenderableWidget(Button.builder(Component.translatable("moddev_toolkit.list.reopen"), b -> status("open")).bounds(x + (w + 4) * 2, y, w, 20).build());
        open = addRenderableWidget(Button.builder(Component.translatable("moddev_toolkit.list.open"), b -> ModDevToolkit.open(rows.getSelected() == null ? ModDevToolkit.store().root : rows.getSelected().entry.folder)).bounds(x + (w + 4) * 3, y, w, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x + (w + 4) * 4, y, w, 20).build());
        update();
    }

    private void reload(String keep) {
        rows.children().clear();
        try {
            ModDevToolkit.store().prepare();
            List<ReportStore.Entry> entries = ModDevToolkit.store().reports();
            // Fixed ones wait for the tester, so they come first.
            for (ReportStore.Entry entry : entries) if (entry.get("status").equals("fixed")) rows.add(entry, keep);
            for (ReportStore.Entry entry : entries) if (!entry.get("status").equals("fixed")) rows.add(entry, keep);
        } catch (Exception e) {
            ModDevToolkit.LOG.error("Cannot list reports", e);
        }
    }

    private void update() {
        if (go == null) return;
        ReportStore.Entry entry = rows.getSelected() == null ? null : rows.getSelected().entry;
        go.active = entry != null && !entry.get("position").isEmpty();
        verify.active = entry != null && !entry.get("status").equals("verified");
        reopen.active = entry != null && !entry.get("status").equals("open");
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
        update();
    }

    private void go() {
        ReportStore.Entry entry = rows.getSelected().entry;
        String dimension = entry.get("dimension");
        String position = entry.get("position");
        // Report files can be edited by anyone, so only a plain dimension and three numbers may reach the command.
        if (!dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !position.matches("-?\\d+ -?\\d+ -?\\d+")) return;
        minecraft.setScreen(null);
        minecraft.player.connection.sendCommand("execute in " + dimension + " run tp @s " + position);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
        if (rows.children().isEmpty()) graphics.drawCenteredString(font, Component.translatable("moddev_toolkit.list.empty"), width / 2, height / 2, 0xFFB8B8B8);
    }

    private final class Rows extends ObjectSelectionList<Row> {
        Rows() {
            super(ReportListScreen.this.minecraft, ReportListScreen.this.width, ReportListScreen.this.height - 64, 28, 28);
        }

        void add(ReportStore.Entry entry, String keep) {
            Row row = new Row(entry);
            addEntry(row);
            if (entry.get("id").equals(keep)) setSelected(row);
        }

        @Override
        public int getRowWidth() {
            return Math.min(420, ReportListScreen.this.width - 40);
        }

        @Override
        protected int getScrollbarPosition() {
            return (ReportListScreen.this.width + getRowWidth()) / 2 + 6;
        }

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            update();
        }
    }

    private final class Row extends ObjectSelectionList.Entry<Row> {
        final ReportStore.Entry entry;

        Row(ReportStore.Entry entry) {
            this.entry = entry;
        }

        @Override
        public Component getNarration() {
            return Component.literal(entry.tagSlug() + " " + entry.get("status") + " " + entry.note);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
            String status = entry.get("status");
            int color = switch (status) {
                case "fixed" -> 0xFFFFD27A;
                case "verified" -> 0xFF8FD694;
                case "closed" -> 0xFF9A9A9A;
                default -> 0xFFFF9A8A;
            };
            Component label = ReportStore.STATUSES.contains(status) ? Component.translatable("moddev_toolkit.status." + status) : Component.literal(status);
            int right = left + width - 6 - font.width(label);
            graphics.drawString(font, label, right, top + 2, color);
            graphics.drawString(font, font.plainSubstrByWidth(entry.tagSlug() + "  " + entry.folder.getFileName(), right - left - 10), left + 4, top + 2, 0xFFFFFFFF);
            String note = entry.note.isEmpty() ? entry.get("kind") + ", " + entry.get("position") : entry.note.replace('\n', ' ');
            graphics.drawString(font, font.plainSubstrByWidth(note, width - 12), left + 4, top + 13, 0xFFB8B8B8);
        }
    }
}
