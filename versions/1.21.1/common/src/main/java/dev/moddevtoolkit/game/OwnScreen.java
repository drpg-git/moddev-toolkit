package dev.moddevtoolkit.game;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for the mod's screens: pauses single player, so the world waits while the tester writes. */
abstract class OwnScreen extends Screen {
    OwnScreen(Component title) {
        super(title);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
