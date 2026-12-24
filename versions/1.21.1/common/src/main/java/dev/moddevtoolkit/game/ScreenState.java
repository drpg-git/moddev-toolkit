package dev.moddevtoolkit.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** Describes any screen, vanilla or modded, through the public widget and menu classes. */
final class ScreenState {
    private ScreenState() {}

    static Map<String, Object> describe(Minecraft mc, Screen screen) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("class", screen.getClass().getName());
        out.put("title", screen.getTitle().getString());
        out.put("size", screen.width + "x" + screen.height + " GUI units, scale " + mc.getWindow().getGuiScale());
        out.put("mouse", Math.round(mc.mouseHandler.xpos() / mc.getWindow().getGuiScale()) + " " + Math.round(mc.mouseHandler.ypos() / mc.getWindow().getGuiScale()));
        try {
            List<Object> widgets = new ArrayList<>();
            for (GuiEventListener child : screen.children()) widgets.add(widget(child, screen.getFocused() == child, 0));
            out.put("widgets", widgets);
            if (screen instanceof MenuAccess<?> access) out.put("menu", menu(access.getMenu()));
        } catch (Exception e) {
            out.put("error", e.toString());
        }
        return out;
    }

    private static Map<String, Object> widget(GuiEventListener listener, boolean focused, int depth) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("class", listener.getClass().getName());
        if (listener instanceof AbstractWidget widget) {
            out.put("bounds", widget.getX() + " " + widget.getY() + " " + widget.getWidth() + "x" + widget.getHeight());
            out.put("text", widget instanceof EditBox box ? box.getValue() : widget.getMessage().getString());
            if (!widget.active) out.put("active", false);
            if (!widget.visible) out.put("visible", false);
        }
        if (focused) out.put("focused", true);
        if (listener instanceof ContainerEventHandler container && depth < 4) {
            List<Object> children = new ArrayList<>();
            for (GuiEventListener child : container.children()) children.add(widget(child, container.getFocused() == child, depth + 1));
            if (!children.isEmpty()) out.put("children", children);
        }
        return out;
    }

    private static Map<String, Object> menu(AbstractContainerMenu menu) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("class", menu.getClass().getName());
        try {
            out.put("type", String.valueOf(BuiltInRegistries.MENU.getKey(menu.getType())));
        } catch (UnsupportedOperationException e) {
            out.put("type", "none");
        }
        out.put("carried", GameState.item(menu.getCarried()));
        out.put("slot_positions", "relative to the container panel");
        List<Object> slots = new ArrayList<>();
        for (Slot slot : menu.slots) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("index", slot.index);
            info.put("at", slot.x + " " + slot.y);
            info.put("container", slot.container.getClass().getSimpleName() + "#" + slot.getContainerSlot());
            info.put("item", GameState.item(slot.getItem()));
            if (!slot.isActive()) info.put("active", false);
            slots.add(info);
        }
        out.put("slots", slots);
        return out;
    }
}
