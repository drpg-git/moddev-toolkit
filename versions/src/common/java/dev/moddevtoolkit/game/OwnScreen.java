package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
//#if MC >= 1.21.9
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//#endif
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

    /** Several lines of text without the game's own frame; the hint is the key with ".hint" at the end. */
    MultiLineEditBox textBox(int x, int y, int w, int h, String key) {
        Component label = Component.translatable(key);
        Component hint = Component.translatable(key + ".hint");
        //#if MC >= 1.21.6
        return MultiLineEditBox.builder().setX(x).setY(y).setPlaceholder(hint).setShowBackground(false).setShowDecorations(false).build(font, w, h, label);
        //#else
        //$$ return new MultiLineEditBox(font, x, y, w, h, hint, label) {
        //$$     @Override
        //$$     protected void renderBackground(GuiGraphics graphics) {}

        //$$     @Override
        //$$     protected void renderDecorations(GuiGraphics graphics) {
        //$$         if (!scrollbarVisible()) return;
        //$$         int bar = Math.max(8, height * height / (getInnerHeight() + 8));
        //$$         int top = getY() + (int) (scrollAmount() * (height - bar) / Math.max(1, maxScrollAmount()));
        //$$         graphics.fill(getX() + width - 3, top, getX() + width - 1, top + bar, Ui.MUTED);
        //$$     }
        //$$ };
        //#endif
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

    /** Whatever a screen draws under its widgets. */
    void below(GuiGraphicsExtractor graphics) {}

    /** Whether the game's own dimmed or blurred background belongs under this screen. */
    boolean dimmed() {
        return true;
    }

    //#if MC >= 26.4
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (dimmed()) super.extractBackground(graphics);
        below(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        above(graphics, graphics.mouseX(), graphics.mouseY());
    }
    //#elseif MC >= 1.20.2
    //$$ @Override
    //$$ public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    //$$     if (dimmed()) super.extractBackground(graphics, mouseX, mouseY, partialTick);
    //$$     below(graphics);
    //$$ }
    //$$
    //$$ @Override
    //$$ public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    //$$     super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    //$$     above(graphics, mouseX, mouseY);
    //$$ }
    //#else
    //$$ @Override
    //$$ public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    //$$     if (dimmed()) renderBackground(graphics);
    //$$     below(graphics);
    //$$     super.render(graphics, mouseX, mouseY, partialTick);
    //$$     above(graphics, mouseX, mouseY);
    //$$ }
    //#endif

    private void above(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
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

    /** A left click that no widget used. */
    boolean clicked(double x, double y) {
        return false;
    }

    /** Ctrl+Enter. */
    void confirm() {}

    void menuKeyReleased() {}

    //#if MC >= 1.21.9
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick) || event.button() == 0 && clicked(event.x(), event.y());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN && event.hasControlDown()) {
            confirm();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (ModDevToolkit.KEY.matches(event)) menuKeyReleased();
        return super.keyReleased(event);
    }

    static boolean shiftDown() {
        return Minecraft.getInstance().hasShiftDown();
    }
    //#else
    //$$ @Override
    //$$ public boolean mouseClicked(double x, double y, int button) {
    //$$     return super.mouseClicked(x, y, button) || button == 0 && clicked(x, y);
    //$$ }

    //$$ @Override
    //$$ public boolean keyPressed(int key, int scan, int modifiers) {
    //$$     if (key == InputConstants.KEY_RETURN && hasControlDown()) {
    //$$         confirm();
    //$$         return true;
    //$$     }
    //$$     return super.keyPressed(key, scan, modifiers);
    //$$ }

    //$$ @Override
    //$$ public boolean keyReleased(int key, int scan, int modifiers) {
    //$$     if (ModDevToolkit.KEY.matches(key, scan)) menuKeyReleased();
    //$$     return super.keyReleased(key, scan, modifiers);
    //$$ }

    //$$ static boolean shiftDown() {
    //$$     return hasShiftDown();
    //$$ }
    //#endif

    /** Mouse position in GUI units, also when the game does not pass it. */
    static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 26.4
        return mc.mouseHandler.getScaledXPos(mc.getWindow());
        //#else
        //$$ return mc.mouseHandler.xpos() / mc.getWindow().getGuiScale();
        //#endif
    }

    static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 26.4
        return mc.mouseHandler.getScaledYPos(mc.getWindow());
        //#else
        //$$ return mc.mouseHandler.ypos() / mc.getWindow().getGuiScale();
        //#endif
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
