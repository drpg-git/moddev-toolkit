package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Hold the key, move to a sector and release; or tap the key and click. */
final class RadialScreen extends OwnScreen {
    private static final int INNER = 36;
    private static final int OUTER = 100;
    private static final int RIM = 3;
    private static final Kind[] IN_WORLD = {Kind.FULL, Kind.SCREENSHOT, Kind.AREA, Kind.MOB, Kind.INTERFACE, Kind.STATE};
    private static final Kind[] OVER_SCREEN = {Kind.INTERFACE, Kind.FULL, Kind.SCREENSHOT, Kind.AREA, Kind.MOB, Kind.STATE};
    private static final int SECTORS = IN_WORLD.length + 1;
    private static final int HUB = SECTORS;

    /** Sector and edge coverage of every screen pixel of the wheel; kept between openings, because only the size changes them. */
    private static int shapeScale;
    private static byte[] sectors;
    private static byte[] coverage;

    private final Capture capture;
    private final Kind[] kinds;
    private Ui.Picture wheel;
    private int drawn = -2;
    private boolean handedOver;

    RadialScreen(Capture capture) {
        super(Component.translatable("moddev_toolkit.menu"));
        this.capture = capture;
        this.kinds = capture.screen == null ? IN_WORLD : OVER_SCREEN;
    }

    @Override
    protected void init() {
        closeWheel();
        // One texture pixel per screen pixel keeps the edge smooth at every GUI scale.
        int scale = Math.max(1, Math.min(6, minecraft.getWindow().getGuiScale()));
        if (scale != shapeScale) shape(scale);
        wheel = new Ui.Picture(new NativeImage(OUTER * 2 * scale, OUTER * 2 * scale, true));
    }

    private static void shape(int scale) {
        int size = OUTER * 2 * scale;
        sectors = new byte[size * size];
        coverage = new byte[size * size];
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                double x = px + 0.5 - size / 2.0;
                double y = py + 0.5 - size / 2.0;
                double distance = Math.hypot(x, y);
                int sector;
                double inside;
                if (distance < (INNER - 1.5) * scale) {
                    sector = HUB;
                    inside = (INNER - 3) * scale - distance;
                } else {
                    double angle = angle(x, y);
                    sector = (int) angle % SECTORS;
                    // A gap of constant width between sectors reads better than a drawn line.
                    double toEdge = Math.abs(angle - Math.round(angle)) * (2 * Math.PI / SECTORS) * distance - scale;
                    inside = Math.min(toEdge, Math.min(distance - INNER * scale, OUTER * scale - distance));
                }
                sectors[py * size + px] = (byte) sector;
                coverage[py * size + px] = (byte) (int) (Math.max(0, Math.min(1, inside + 0.5)) * 127);
            }
        }
        shapeScale = scale;
    }

    private void paint(int hovered) {
        if (hovered == drawn) return;
        drawn = hovered;
        int size = wheel.image.getWidth();
        double middle = size / 2.0;
        double rim = (OUTER - RIM) * shapeScale;
        for (int y = 0, i = 0; y < size; y++) {
            for (int x = 0; x < size; x++, i++) {
                int cover = coverage[i];
                int color = 0;
                if (cover > 0) {
                    int sector = sectors[i];
                    if (sector == HUB) color = 0xF011151C;
                    else if (sector != hovered) color = 0xF21E242E;
                    else color = (x - middle) * (x - middle) + (y - middle) * (y - middle) > rim * rim ? Ui.ACCENT : 0xF52C5070;
                    color = (color >>> 24) * cover / 127 << 24 | color & 0xFFFFFF;
                }
                Ui.Picture.setPixel(wheel.image, x, y, color);
            }
        }
        wheel.upload();
    }

    /** Angle in sectors, clockwise, with sector 0 centered at the top. */
    private static double angle(double x, double y) {
        double turns = Math.atan2(x, -y) / (2 * Math.PI) + 0.5 / SECTORS;
        return (turns - Math.floor(turns)) * SECTORS;
    }

    private int centerY() {
        return Math.max(OUTER + 2, (height - 28) / 2);
    }

    private int sectorAt(double mouseX, double mouseY) {
        double x = mouseX - width / 2.0;
        double y = mouseY - centerY();
        return Math.hypot(x, y) < INNER ? -1 : (int) angle(x, y) % SECTORS;
    }

    /** No blur here: the tester still sees the scene the report is about. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x50000000);
    }

    @Override
    Component tipAt(double x, double y) {
        int sector = sectorAt(x, y);
        if (sector < 0) return Component.translatable("moddev_toolkit.tip.hub");
        // Far outside the wheel the mouse still picks a sector, but a tip there would only be in the way.
        if (Math.hypot(x - width / 2.0, y - centerY()) > OUTER) return null;
        return Component.translatable("moddev_toolkit.tip." + (sector < kinds.length ? "kind." + kinds[sector].id() : "reports"));
    }

    /** Beside the wheel, on the side the mouse is on, so it never covers another sector. */
    @Override
    void drawTip(GuiGraphicsExtractor graphics, Component tip, int mouseX, int mouseY) {
        int limit = Math.min(190, width / 2 - OUTER - 23);
        if (limit < 60) {
            super.drawTip(graphics, tip, mouseX, mouseY);
            return;
        }
        int x = mouseX < width / 2 ? width / 2 - OUTER - 6 - Ui.tipWidth(tip, limit) : width / 2 + OUTER + 6;
        int h = font.split(tip, limit).size() * 10 + 8;
        Ui.tipBox(graphics, tip, x, Math.max(2, Math.min(mouseY - h / 2, height - h - 2)), limit);
    }

    @Override
    void content(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int cx = width / 2;
        int cy = centerY();
        int hovered = sectorAt(mouseX, mouseY);
        paint(hovered);
        wheel.draw(graphics, cx - OUTER, cy - OUTER, OUTER * 2, OUTER * 2);
        for (int i = 0; i < SECTORS; i++) {
            double angle = 2 * Math.PI * i / SECTORS;
            int x = cx + (int) Math.round(Math.sin(angle) * (INNER + OUTER + 4) / 2);
            int y = cy - (int) Math.round(Math.cos(angle) * (INNER + OUTER + 4) / 2);
            Ui.icon(graphics, i < kinds.length ? kinds[i].ordinal() : Kind.values().length, x - Ui.ICON / 2, y - 18);
            Component label = Component.translatable("moddev_toolkit.short." + (i < kinds.length ? kinds[i].id() : "reports"));
            Ui.centered(graphics, label, x, y + 9, i == hovered ? 0xFFFFFFFF : 0xFFC9D1DD);
        }
        hub(graphics, cx, cy, hovered);
        String tag = ModDevToolkit.settings().lastTag;
        Component quick = Component.translatable("moddev_toolkit.menu.quick", tag.isEmpty() ? Component.translatable("moddev_toolkit.no_tag") : Component.literal(tag));
        Component about = hovered < 0 ? Component.translatable("moddev_toolkit.menu.pick")
            : hovered < kinds.length ? kinds[hovered].about() : Component.translatable("moddev_toolkit.reports.about");
        int w = Math.min(width - 4, Math.max(font.width(quick), font.width(about)) + 16);
        int top = cy + OUTER + 4;
        Ui.box(graphics, cx - w / 2, top, w, 25, 0xE811151C);
        Ui.centered(graphics, about, cx, top + 4, Ui.TEXT);
        Ui.centered(graphics, quick, cx, top + 14, Ui.MUTED);
    }

    /** What exactly would be saved right now: the mob, the box size or the tag. */
    private void hub(GuiGraphicsExtractor graphics, int cx, int cy, int hovered) {
        Component head;
        String value;
        Kind kind = hovered >= 0 && hovered < kinds.length ? kinds[hovered] : null;
        if (kind == Kind.MOB) {
            head = Component.translatable("moddev_toolkit.hub.aim");
            value = capture.lookEntity == null ? "–" : capture.lookEntity.getName().getString();
        } else if (kind != null && kind.area) {
            int side = ModDevToolkit.settings().radius * 2 + 1;
            head = Component.translatable("moddev_toolkit.form.size");
            value = side + "×" + side;
        } else {
            head = Component.translatable("moddev_toolkit.form.tag");
            value = ModDevToolkit.settings().lastTag.isEmpty() ? "–" : ModDevToolkit.settings().lastTag;
        }
        Ui.centered(graphics, head, cx, cy - 10, Ui.MUTED);
        Ui.centered(graphics, Component.literal(Ui.fit(value, INNER * 2 - 12)), cx, cy + 2, Ui.TEXT);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (ModDevToolkit.KEY.matches(event)) {
            double scale = minecraft.getWindow().getGuiScale();
            pick(sectorAt(minecraft.mouseHandler.xpos() / scale, minecraft.mouseHandler.ypos() / scale));
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        pick(sectorAt(event.x(), event.y()));
        return true;
    }

    void pick(int sector) {
        if (sector < 0 || handedOver) return;
        if (sector == kinds.length) {
            minecraft.gui.setScreen(new ReportListScreen());
            return;
        }
        if (kinds[sector] == Kind.INTERFACE && capture.screen == null) {
            minecraft.gui.setScreen(null);
            ModDevToolkit.waitForInterface(minecraft);
            return;
        }
        handedOver = true;
        if (minecraft.hasShiftDown()) {
            capture.save(minecraft, kinds[sector], ModDevToolkit.settings().lastTag, "");
            minecraft.gui.setScreen(capture.screen);
        } else {
            minecraft.gui.setScreen(new ReportFormScreen(capture, kinds[sector]));
        }
    }

    /** Back to the interface under the menu, which was only hidden and never closed. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(capture.screen);
    }

    private void closeWheel() {
        if (wheel != null) wheel.close();
        wheel = null;
        drawn = -2;
    }

    @Override
    public void removed() {
        closeWheel();
        if (!handedOver) capture.discard();
    }
}
