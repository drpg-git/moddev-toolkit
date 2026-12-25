package dev.moddevtoolkit.game;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

/** The mod's options on the left and the master prompt on the right. Choices are saved at once, the text when the screen closes. */
final class SettingsScreen extends OwnScreen {
    private static final int HEADER = 24;
    private static final int PAD = 10;
    private static final int[] MINUTES = {2, 5, 10, 30};

    private static final int LEFT = 176;
    static final int MASTER_LIMIT = 4000;

    private MultiLineEditBox master;
    private int x, y, w, h, minutesTop, right, rightW, masterTop, masterH;

    SettingsScreen() {
        super(Component.translatable("moddev_toolkit.settings"));
    }

    @Override
    protected void init() {
        clearTips();
        Settings settings = ModDevToolkit.settings();
        w = Math.min(width - 12, 440);
        h = HEADER + 156;
        x = (width - w) / 2;
        y = Math.max(2, (height - h) / 2);
        int row = y + HEADER + PAD + 13;
        check(row, "split_chats", () -> settings.splitChatsByTag, () -> settings.splitChatsByTag = !settings.splitChatsByTag);
        row += 33;
        check(row, "shot", () -> settings.areaScreenshot, () -> settings.areaScreenshot = !settings.areaScreenshot);
        row += 16;
        check(row, "chunks", () -> settings.chunkNbt, () -> settings.chunkNbt = !settings.chunkNbt);
        row += 17;
        minutesTop = row;
        int left = x + PAD + font.width(Component.translatable("moddev_toolkit.settings.log")) + 8;
        int cell = (x + PAD + LEFT - left + 2) / MINUTES.length;
        for (int i = 0; i < MINUTES.length; i++) {
            int minutes = MINUTES[i];
            button(left + i * cell, row, cell - 2, 14, Component.literal(String.valueOf(minutes)), false, () -> settings.logMinutes == minutes, () -> {
                settings.logMinutes = minutes;
                ModDevToolkit.log().keep(minutes * 60_000L);
                ModDevToolkit.saveSettings();
            });
        }
        tip(x + PAD, row, LEFT, 14, "settings.log");
        right = x + PAD * 2 + LEFT;
        rightW = x + w - PAD - right;
        masterTop = y + HEADER + PAD + 13;
        masterH = y + h - PAD - 22 - masterTop;
        master = textBox(right, masterTop, rightW, masterH, "moddev_toolkit.settings.master");
        master.setCharacterLimit(MASTER_LIMIT);
        master.setValue(settings.masterPrompt);
        master.setValueListener(text -> settings.masterPrompt = text);
        addRenderableWidget(master);
        tip(right, y + HEADER + PAD - 2, rightW, masterH + 15, "settings.master");
        Component done = Component.translatable("moddev_toolkit.list.close");
        int doneW = font.width(done) + 20;
        tip(button(x + w - PAD - doneW, y + h - PAD - 16, doneW, 16, done, false, () -> false, this::onClose), "close");
    }

    private void check(int top, String key, BooleanSupplier on, Runnable toggle) {
        tip(addRenderableWidget(new Ui.Check(x + PAD, top, Component.translatable("moddev_toolkit.settings." + key), on, () -> {
            toggle.run();
            ModDevToolkit.saveSettings();
        })), "settings." + key);
    }

    /** No tip over the box while the tester types in it; its label still has one. */
    @Override
    Component tipAt(double mouseX, double mouseY) {
        if (master.isFocused() && mouseX >= right && mouseX < right + rightW && mouseY >= masterTop && mouseY < masterTop + masterH) return null;
        return super.tipAt(mouseX, mouseY);
    }

    void write(String text) {
        master.setValue(text);
    }

    @Override
    void confirm() {
        onClose();
    }

    @Override
    public void removed() {
        ModDevToolkit.saveSettings();
    }

    @Override
    void below(GuiGraphicsExtractor graphics) {
        Ui.panel(graphics, x, y, w, h, HEADER);
        Ui.text(graphics, title, x + PAD, y + 8, Ui.TEXT);
        Ui.text(graphics, Component.translatable("moddev_toolkit.settings.agent"), x + PAD, y + HEADER + PAD, Ui.TEXT);
        Ui.text(graphics, Component.translatable("moddev_toolkit.settings.reports"), x + PAD, y + HEADER + PAD + 33, Ui.TEXT);
        Ui.text(graphics, Component.translatable("moddev_toolkit.settings.log"), x + PAD, minutesTop + 3, Ui.MUTED);
        Ui.text(graphics, Component.translatable("moddev_toolkit.settings.master"), right, y + HEADER + PAD, Ui.TEXT);
        String count = ModDevToolkit.settings().masterPrompt.length() + "/" + MASTER_LIMIT;
        if (!ModDevToolkit.settings().masterPrompt.isEmpty()) Ui.text(graphics, count, right + rightW - font.width(count), y + HEADER + PAD, Ui.MUTED);
        Ui.field(graphics, right, masterTop, rightW, masterH, master.isFocused());
    }
}
