package dev.moddevtoolkit.game;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum Kind {
    FULL(Items.SPYGLASS, true, true),
    SCREENSHOT(Items.PAINTING, true, false),
    AREA(Items.GRASS_BLOCK, false, true),
    MOB(Items.CREEPER_HEAD, true, true),
    STATE(Items.WRITABLE_BOOK, false, false),
    INTERFACE(Items.CRAFTING_TABLE, true, false);

    public final Item icon;
    public final boolean images;
    public final boolean area;

    Kind(Item icon, boolean images, boolean area) {
        this.icon = icon;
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
