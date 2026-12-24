package dev.moddevtoolkit.game;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for the mod's screens: pauses single player, so the world waits while the tester writes. */
abstract class OwnScreen extends Screen {
    OwnScreen(Component title) {
        super(title);
    }

    Button button(int x, int y, int w, int h, Component label, boolean primary, BooleanSupplier selected, Runnable action) {
        return addRenderableWidget(new Ui.FlatButton(x, y, w, h, label, primary, selected, action));
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
