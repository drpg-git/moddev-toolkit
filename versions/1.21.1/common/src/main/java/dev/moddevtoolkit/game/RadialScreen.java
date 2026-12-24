package dev.moddevtoolkit.game;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Hold the key, move to a sector and release; or tap the key and click. */
final class RadialScreen extends OwnScreen {
    private static final int INNER = 38;
    private static final int OUTER = 96;
    private static final Kind[] IN_WORLD = {Kind.FULL, Kind.SCREENSHOT, Kind.AREA, Kind.MOB, Kind.INTERFACE, Kind.STATE};
    private static final Kind[] OVER_SCREEN = {Kind.INTERFACE, Kind.FULL, Kind.SCREENSHOT, Kind.AREA, Kind.MOB, Kind.STATE};
    private static final int SECTORS = IN_WORLD.length + 1;

    private final Capture capture;
    private final Kind[] kinds;
    /** Horizontal spans {x1, x2, y} of every sector relative to the center, computed once. */
    private final List<List<int[]>> spans = new ArrayList<>();
    private boolean handedOver;

    RadialScreen(Capture capture) {
        super(Component.translatable("moddev_toolkit.menu"));
        this.capture = capture;
        this.kinds = capture.screen == null ? IN_WORLD : OVER_SCREEN;
        for (int i = 0; i < SECTORS; i++) spans.add(new ArrayList<>());
        for (int y = -OUTER; y < OUTER; y++) {
            int start = -OUTER;
            int current = -1;
            for (int x = -OUTER; x <= OUTER; x++) {
                int sector = x == OUTER ? -1 : ringSector(x + 0.5, y + 0.5);
                if (sector == current) continue;
                if (current >= 0) spans.get(current).add(new int[] {start, x, y});
                start = x;
                current = sector;
            }
        }
    }

    private static int ringSector(double x, double y) {
        double distance = Math.hypot(x, y);
        if (distance < INNER || distance >= OUTER) return -1;
        // A gap of constant width between sectors reads better than a drawn line.
        double angle = angle(x, y);
        double toEdge = Math.abs(angle - Math.round(angle)) * (2 * Math.PI / SECTORS) * distance;
        return toEdge < 1.2 ? -1 : (int) angle;
    }

    /** Angle in sectors, clockwise, with sector 0 centered at the top. */
    private static double angle(double x, double y) {
        double turns = Math.atan2(x, -y) / (2 * Math.PI) + 0.5 / SECTORS;
        return (turns - Math.floor(turns)) * SECTORS;
    }

    private int sectorAt(double mouseX, double mouseY) {
        double x = mouseX - width / 2.0;
        double y = mouseY - height / 2.0;
        return Math.hypot(x, y) < INNER ? -1 : (int) angle(x, y) % SECTORS;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int cx = width / 2;
        int cy = height / 2;
        int hovered = sectorAt(mouseX, mouseY);
        for (int i = 0; i < SECTORS; i++) {
            int color = i == hovered ? 0xE0E8E2D0 : 0xB0181C22;
            for (int[] span : spans.get(i)) graphics.fill(cx + span[0], cy + span[2], cx + span[1], cy + span[2] + 1, color);
            double angle = 2 * Math.PI * i / SECTORS;
            int x = cx + (int) Math.round(Math.sin(angle) * (INNER + OUTER) / 2);
            int y = cy - (int) Math.round(Math.cos(angle) * (INNER + OUTER) / 2);
            graphics.renderItem(new ItemStack(i < kinds.length ? kinds[i].icon : Items.CHEST), x - 8, y - 8);
        }
        if (hovered >= 0) {
            Component title = hovered < kinds.length ? kinds[hovered].title() : Component.translatable("moddev_toolkit.reports");
            Component about = hovered < kinds.length ? kinds[hovered].about() : Component.translatable("moddev_toolkit.reports.about");
            var lines = font.split(title, INNER * 2 - 10);
            int y = cy - lines.size() * font.lineHeight / 2;
            for (var line : lines) {
                graphics.drawCenteredString(font, line, cx, y, 0xFFFFFFFF);
                y += font.lineHeight;
            }
            graphics.drawCenteredString(font, about, cx, cy + OUTER + 10, 0xFFFFFFFF);
        } else {
            graphics.drawCenteredString(font, Component.translatable("moddev_toolkit.menu.pick"), cx, cy - 4, 0xFFC8C8C8);
        }
        String tag = ModDevToolkit.settings().lastTag;
        graphics.drawCenteredString(font, Component.translatable("moddev_toolkit.menu.quick",
            tag.isEmpty() ? Component.translatable("moddev_toolkit.no_tag") : Component.literal(tag)), cx, cy + OUTER + 24, 0xFFA8A8A8);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (ModDevToolkit.KEY.matches(key, scan)) {
            double scale = minecraft.getWindow().getGuiScale();
            pick(sectorAt(minecraft.mouseHandler.xpos() / scale, minecraft.mouseHandler.ypos() / scale));
            return true;
        }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        pick(sectorAt(x, y));
        return true;
    }

    void pick(int sector) {
        if (sector < 0 || handedOver) return;
        if (sector == kinds.length) {
            minecraft.setScreen(new ReportListScreen());
            return;
        }
        if (kinds[sector] == Kind.INTERFACE && capture.screen == null) {
            minecraft.setScreen(null);
            ModDevToolkit.waitForInterface(minecraft);
            return;
        }
        handedOver = true;
        if (hasShiftDown()) {
            capture.save(minecraft, kinds[sector], ModDevToolkit.settings().lastTag, "");
            minecraft.setScreen(capture.screen);
        } else {
            minecraft.setScreen(new ReportFormScreen(capture, kinds[sector]));
        }
    }

    /** Back to the interface under the menu, which was only hidden and never closed. */
    @Override
    public void onClose() {
        minecraft.setScreen(capture.screen);
    }

    @Override
    public void removed() {
        if (!handedOver) capture.discard();
    }
}
