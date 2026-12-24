package dev.moddevtoolkit.game;

import net.minecraft.network.chat.Component;

/** In the order of textures/gui/icons.png. */
public enum Kind {
    FULL(true, true),
    SCREENSHOT(true, false),
    AREA(false, true),
    MOB(true, true),
    STATE(false, false),
    INTERFACE(true, false);

    public final boolean images;
    public final boolean area;

    Kind(boolean images, boolean area) {
        this.images = images;
        this.area = area;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("moddev_toolkit.kind." + id());
    }

    public Component about() {
        return Component.translatable("moddev_toolkit.kind." + id() + ".about");
    }
}
