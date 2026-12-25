package dev.moddevtoolkit.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for the mod's screens: pauses single player, so the world waits while the tester writes, and explains what is under the mouse. */
abstract class OwnScreen extends Screen {
    private static final long TIP_DELAY = 350;

    private record Tip(int x, int y, int w, int h, Supplier<Component> text) {}

    private final List<Tip> tips = new ArrayList<>();
    private String waiting = "";
    private long since;

    OwnScreen(Component title) {
        super(title);
    }

    Button button(int x, int y, int w, int h, Component label, boolean primary, BooleanSupplier selected, Runnable action) {
        return addRenderableWidget(new Ui.FlatButton(x, y, w, h, label, primary, selected, action));
    }

    /** Call first in init(), because the places change with the window. */
    void clearTips() {
        tips.clear();
    }

    /** Not the game's own tooltips: those also open for the focused text box and would cover what the tester types. */
    void tip(int x, int y, int w, int h, Supplier<Component> text) {
        tips.add(new Tip(x, y, w, h, text));
    }

    void tip(int x, int y, int w, int h, String key) {
        Component text = Component.translatable("moddev_toolkit.tip." + key);
        tip(x, y, w, h, () -> text);
    }

    <T extends AbstractWidget> T tip(T widget, String key) {
        tip(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), key);
        return widget;
    }

    /** Explanation for this place, or null. */
    Component tipAt(double x, double y) {
        for (Tip tip : tips) {
            if (x >= tip.x && y >= tip.y && x < tip.x + tip.w && y < tip.y + tip.h) return tip.text.get();
        }
        return null;
    }

    /** Whatever a screen draws above its widgets. */
    void content(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        content(graphics, mouseX, mouseY);
        Component tip = tipAt(mouseX, mouseY);
        String text = tip == null ? "" : tip.getString();
        long now = System.currentTimeMillis();
        if (!text.equals(waiting)) {
            waiting = text;
            since = now;
        }
        if (!text.isEmpty() && now - since >= TIP_DELAY) drawTip(graphics, tip, mouseX, mouseY);
    }

    void drawTip(GuiGraphicsExtractor graphics, Component tip, int mouseX, int mouseY) {
        Ui.tip(graphics, tip, mouseX, mouseY, width, height);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
