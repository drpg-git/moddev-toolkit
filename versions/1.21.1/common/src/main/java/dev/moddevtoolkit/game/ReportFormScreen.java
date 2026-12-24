package dev.moddevtoolkit.game;

import dev.moddevtoolkit.core.ReportStore;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Tag, note and area size of one report. */
final class ReportFormScreen extends OwnScreen {
    private static final int WIDTH = 300;

    private final Capture capture;
    private final Kind kind;
    private List<ReportStore.Tag> tags = List.of();
    private String tagText = ModDevToolkit.settings().lastTag;
    private String noteText = "";
    private EditBox tag;
    private int top;
    private int noteTop;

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
        int left = (width - WIDTH) / 2;
        top = Math.max(8, height / 2 - 112);
        int y = top + 26;

        tag = new EditBox(font, left, y, WIDTH, 18, Component.translatable("moddev_toolkit.form.tag"));
        tag.setMaxLength(80);
        tag.setValue(tagText);
        tag.setResponder(text -> tagText = text);
        addRenderableWidget(tag);
        y += 22;

        int x = left;
        for (ReportStore.Tag known : tags) {
            if (known.slug.equals("inbox")) continue;
            String label = font.plainSubstrByWidth(known.title, 120);
            int w = font.width(label) + 10;
            if (x + w > left + WIDTH) break;
            addRenderableWidget(Button.builder(Component.literal(label), b -> tag.setValue(known.title)).bounds(x, y, w, 16).build());
            x += w + 4;
        }
        y += 32;
        noteTop = y;

        int noteHeight = Math.max(36, Math.min(80, height - y - 72));
        MultiLineEditBox note = new MultiLineEditBox(font, left, y, WIDTH, noteHeight,
            Component.translatable("moddev_toolkit.form.note.hint"), Component.translatable("moddev_toolkit.form.note"));
        note.setCharacterLimit(4000);
        note.setValue(noteText);
        note.setValueListener(text -> noteText = text);
        addRenderableWidget(note);
        // The text box draws its character counter just below itself.
        y += noteHeight + 16;

        Settings settings = ModDevToolkit.settings();
        if (kind.area && kind != Kind.MOB) {
            List<Integer> sizes = new java.util.ArrayList<>(List.of(8, 16, 24, 32, 48));
            if (!sizes.contains(settings.radius)) sizes.add(0, settings.radius);
            addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("moddev_toolkit.form.blocks", r * 2 + 1))
                .withValues(sizes).withInitialValue(settings.radius)
                .create(left, y, WIDTH / 2 - 2, 20, Component.translatable("moddev_toolkit.form.size"), (b, r) -> settings.radius = r));
            CycleButton<Boolean> center = CycleButton.<Boolean>builder(look -> Component.translatable(look ? "moddev_toolkit.form.center.look" : "moddev_toolkit.form.center.player"))
                .withValues(true, false).withInitialValue(settings.centerOnLook && capture.lookPos != null)
                .create(left + WIDTH / 2 + 2, y, WIDTH / 2 - 2, 20, Component.translatable("moddev_toolkit.form.center"), (b, look) -> settings.centerOnLook = look);
            center.active = capture.lookPos != null;
            addRenderableWidget(center);
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("moddev_toolkit.form.save"), b -> save()).bounds(left, y, WIDTH / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(left + WIDTH / 2 + 2, y, WIDTH / 2 - 2, 20).build());
        setInitialFocus(tagText.isEmpty() ? tag : note);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = (width - WIDTH) / 2;
        graphics.drawString(font, title, left, top, 0xFFFFFFFF);
        if (kind == Kind.MOB) {
            Component mob = capture.lookEntity == null ? Component.translatable("moddev_toolkit.form.no_mob") : capture.lookEntity.getName();
            graphics.drawString(font, mob, left + WIDTH - font.width(mob), top, 0xFFFFD27A);
        }
        graphics.drawString(font, Component.translatable("moddev_toolkit.form.tag"), left, top + 14, 0xFFB8B8B8);
        graphics.drawString(font, Component.translatable("moddev_toolkit.form.note"), left, noteTop - 11, 0xFFB8B8B8);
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
}
