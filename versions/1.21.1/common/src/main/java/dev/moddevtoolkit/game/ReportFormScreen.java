package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.NativeImage;
import dev.moddevtoolkit.core.ReportStore;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Tag, note and area size of one report, next to the picture that goes into it. */
final class ReportFormScreen extends OwnScreen {
    private static final int HEADER = 30;
    private static final int PAD = 8;
    private static final int NOTE_LIMIT = 4000;

    private final Capture capture;
    private final Kind kind;
    private List<ReportStore.Tag> tags = List.of();
    private String tagText = ModDevToolkit.settings().lastTag;
    private String noteText = "";
    private EditBox tag;
    private MultiLineEditBox note;
    private Ui.Picture picture;
    private int x, y, w, h, side, form, formW, noteTop, noteHeight, sizeTop, centerTop;

    ReportFormScreen(Capture capture, Kind kind) {
        super(kind.title());
        this.capture = capture;
        this.kind = kind;
        try {
            tags = ModDevToolkit.store().tags();
        } catch (Exception e) {
            ModDevToolkit.LOG.warn("Cannot list tags", e);
        }
    }

    @Override
    protected void init() {
        closePicture();
        clearTips();
        w = Math.min(width - 12, kind.images ? 440 : 300);
        h = Math.min(height - 12, 250);
        x = (width - w) / 2;
        y = (height - h) / 2;
        side = kind.images ? w * 2 / 5 - PAD : 0;
        form = x + PAD + (side == 0 ? 0 : side + PAD);
        formW = x + w - PAD - form;

        int row = y + HEADER + 18;
        tag = new EditBox(font, form + 5, row + 4, formW - 10, 9, Component.translatable("moddev_toolkit.form.tag"));
        tag.setBordered(false);
        tag.setMaxLength(80);
        tag.setValue(tagText);
        tag.setResponder(text -> tagText = text);
        addRenderableWidget(tag);
        row += 19;

        int chip = form;
        for (ReportStore.Tag known : tags) {
            if (known.slug.equals("inbox")) continue;
            String label = Ui.fit(known.title, 110);
            int chipW = font.width(label) + 10;
            if (chip + chipW > form + formW) break;
            tip(chip, row, chipW, 14, () -> Component.translatable("moddev_toolkit.tip.known", known.title));
            button(chip, row, chipW, 14, Component.literal(label), false, () -> tagText.trim().equals(known.title), () -> tag.setValue(known.title));
            chip += chipW + 3;
        }
        if (chip > form) row += 17;

        int bottom = y + h - PAD - 20;
        int half = (formW - 4) / 2;
        tip(button(form, bottom, half, 20, CommonComponents.GUI_CANCEL, false, () -> false, this::onClose), "cancel");
        tip(button(form + half + 4, bottom, formW - half - 4, 20, Component.translatable("moddev_toolkit.form.save"), true, () -> false, this::save), "save");

        bottom -= 5;
        if (kind.area && kind != Kind.MOB) {
            centerTop = bottom - 14;
            sizeTop = centerTop - 17;
            areaChoices();
            bottom = sizeTop - 2;
        }
        noteTop = row + 13;
        noteHeight = Math.max(24, bottom - noteTop);
        note = new MultiLineEditBox(font, form, noteTop, formW, noteHeight,
            Component.translatable("moddev_toolkit.form.note.hint"), Component.translatable("moddev_toolkit.form.note")) {
            @Override
            protected void renderBackground(GuiGraphics graphics) {}

            @Override
            protected void renderDecorations(GuiGraphics graphics) {
                if (!scrollbarVisible()) return;
                int bar = Math.max(8, height * height / (getInnerHeight() + 8));
                int top = getY() + (int) (scrollAmount() * (height - bar) / Math.max(1, getMaxScrollAmount()));
                graphics.fill(getX() + width - 3, top, getX() + width - 1, top + bar, Ui.MUTED);
            }
        };
        note.setCharacterLimit(NOTE_LIMIT);
        note.setValue(noteText);
        note.setValueListener(text -> noteText = text);
        addRenderableWidget(note);
        tip(x, y, w, HEADER, "kind." + kind.id());
        tip(form, y + HEADER + PAD, formW, 26, "tag");
        tip(form, noteTop - 11, formW, noteHeight + 11, "note");
        if (side > 0) sideWidgets();
        setInitialFocus(tagText.isEmpty() ? tag : note);
    }

    /** No tip over the box the tester types in; its label still has one. */
    @Override
    Component tipAt(double mouseX, double mouseY) {
        boolean inForm = mouseX >= form && mouseX < form + formW;
        int tagTop = y + HEADER + PAD + 10;
        if (inForm && note.isFocused() && mouseY >= noteTop && mouseY < noteTop + noteHeight) return null;
        if (inForm && tag.isFocused() && mouseY >= tagTop && mouseY < tagTop + 16) return null;
        return super.tipAt(mouseX, mouseY);
    }

    private void sideWidgets() {
        int left = x + PAD;
        int top = y + HEADER + PAD;
        int pictureH = side * 9 / 16;
        tip(left, top, side, pictureH, () -> Component.translatable(kind.savesImages() ? "moddev_toolkit.tip.picture" : "moddev_toolkit.tip.picture.off"));
        if (kind == Kind.AREA) {
            Settings settings = ModDevToolkit.settings();
            tip(addRenderableWidget(new Ui.Check(left, y + h - PAD - 11, Component.translatable("moddev_toolkit.form.shot"), () -> settings.areaScreenshot, () -> {
                settings.areaScreenshot = !settings.areaScreenshot;
                ModDevToolkit.saveSettings();
            })), "shot");
        }
        tip(left, top + pictureH + 4, side, y + h - PAD - 14 - top - pictureH, "facts");
    }

    private void areaChoices() {
        Settings settings = ModDevToolkit.settings();
        List<Integer> sizes = new ArrayList<>(List.of(8, 16, 24, 32, 48));
        if (!sizes.contains(settings.radius)) sizes.set(0, settings.radius);
        int left = form + labelWidth();
        int cell = (form + formW - left + 2) / sizes.size();
        for (int i = 0; i < sizes.size(); i++) {
            int radius = sizes.get(i);
            button(left + i * cell, sizeTop, cell - 2, 14, Component.literal(String.valueOf(radius * 2 + 1)), false, () -> settings.radius == radius, () -> settings.radius = radius);
        }
        tip(form, sizeTop, formW, 14, "size");
        int half = (form + formW - left - 2) / 2;
        tip(button(left, centerTop, half, 14, Component.translatable("moddev_toolkit.form.center.player"), false,
            () -> !settings.centerOnLook || capture.lookPos == null, () -> settings.centerOnLook = false), "center.player");
        tip(button(left + half + 2, centerTop, half, 14, Component.translatable("moddev_toolkit.form.center.look"), false,
            () -> settings.centerOnLook && capture.lookPos != null, () -> settings.centerOnLook = true), capture.lookPos == null ? "center.none" : "center.look").active = capture.lookPos != null;
    }

    private int labelWidth() {
        return Math.max(font.width(Component.translatable("moddev_toolkit.form.size")), font.width(Component.translatable("moddev_toolkit.form.center"))) + 8;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        Ui.panel(graphics, x, y, w, h, HEADER);
        Ui.icon(graphics, kind.ordinal(), x + 6, y + 3);
        Ui.text(graphics, title, x + 36, y + 6, Ui.TEXT);
        Ui.wrapped(graphics, kind.about(), x + 36, y + 17, w - 42, 1, Ui.MUTED);

        if (side > 0) side(graphics);

        int top = y + HEADER + PAD;
        Ui.text(graphics, Component.translatable("moddev_toolkit.form.tag"), form, top, Ui.MUTED);
        Ui.field(graphics, form, top + 10, formW, 16, tag.isFocused());
        Ui.text(graphics, Component.translatable("moddev_toolkit.form.note"), form, noteTop - 10, Ui.MUTED);
        String count = noteText.length() + "/" + NOTE_LIMIT;
        if (!noteText.isEmpty()) Ui.text(graphics, count, form + formW - font.width(count), noteTop - 10, Ui.MUTED);
        Ui.field(graphics, form, noteTop, formW, noteHeight, note.isFocused());
        if (sizeTop > 0) {
            Ui.text(graphics, Component.translatable("moddev_toolkit.form.size"), form, sizeTop + 3, Ui.MUTED);
            Ui.text(graphics, Component.translatable("moddev_toolkit.form.center"), form, centerTop + 3, Ui.MUTED);
        }
    }

    /** The saved picture and what the crosshair was on, so the tester sees what the agent will get. */
    private void side(GuiGraphics graphics) {
        int left = x + PAD;
        int top = y + HEADER + PAD;
        int pictureH = side * 9 / 16;
        Ui.framed(graphics, left, top, side, pictureH, Ui.FIELD, Ui.LINE);
        if (picture == null) {
            NativeImage shot = capture.preview();
            int scale = (int) minecraft.getWindow().getGuiScale();
            if (shot != null) picture = new Ui.Picture(Ui.Picture.cover(shot, (side - 2) * scale, (pictureH - 2) * scale));
        }
        if (picture != null) picture.draw(graphics, left + 1, top + 1, side - 2, pictureH - 2);
        if (!kind.savesImages()) graphics.fill(left + 1, top + 1, left + side - 1, top + pictureH - 1, 0xC00E1117);
        int line = top + pictureH + 6;
        if (capture.screen != null) line = fact(graphics, "screen", capture.screen.getTitle().getString(), left, line);
        line = fact(graphics, "position", text(capture.playerPos), left, line);
        if (capture.lookPos != null) line = fact(graphics, "look", text(capture.lookPos), left, line);
        if (capture.lookEntity != null) fact(graphics, "mob", capture.lookEntity.getName().getString(), left, line);
        else if (kind == Kind.MOB) Ui.wrapped(graphics, Component.translatable("moddev_toolkit.form.no_mob"), left, line, side, 2, Ui.OPEN);
    }

    private int fact(GuiGraphics graphics, String name, String value, int left, int top) {
        if (top + 9 > y + h - 4 || value.isEmpty()) return top;
        Component label = Component.translatable("moddev_toolkit.fact." + name);
        Ui.text(graphics, label, left, top, Ui.MUTED);
        int offset = font.width(label) + 5;
        Ui.text(graphics, Ui.fit(value, side - offset), left + offset, top, Ui.TEXT);
        return top + 12;
    }

    private static String text(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        return focusTag(mouseX, mouseY);
    }

    /** The text box itself is only as high as its text; the drawn field around it should react too. */
    private boolean focusTag(double mouseX, double mouseY) {
        int top = y + HEADER + PAD + 10;
        if (mouseX < form || mouseX >= form + formW || mouseY < top || mouseY >= top + 16) return false;
        setFocused(tag);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER && hasControlDown()) {
            save();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    void fill(String tagTitle, String note) {
        tagText = tagTitle;
        noteText = note;
        rebuildWidgets();
    }

    void save() {
        ModDevToolkit.settings().lastTag = tagText.trim();
        ModDevToolkit.saveSettings();
        ModDevToolkit.guarded("save the report", () -> capture.save(minecraft, kind, tagText, noteText));
        minecraft.setScreen(capture.screen);
    }

    @Override
    public void onClose() {
        capture.discard();
        minecraft.setScreen(capture.screen);
    }

    private void closePicture() {
        if (picture != null) picture.close();
        picture = null;
    }

    @Override
    public void removed() {
        closePicture();
    }
}
