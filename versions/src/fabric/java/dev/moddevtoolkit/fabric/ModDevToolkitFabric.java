package dev.moddevtoolkit.fabric;

import dev.moddevtoolkit.game.ModDevToolkit;
import dev.moddevtoolkit.game.Platform;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

public final class ModDevToolkitFabric implements ClientModInitializer, Platform {
    @Override
    public void onInitializeClient() {
        ModDevToolkit.init(this);
        KeyMappingHelper.registerKeyMapping(ModDevToolkit.KEY);
        ClientTickEvents.END_CLIENT_TICK.register(ModDevToolkit::tick);
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) ->
            //#if MC >= 1.21.9
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> !ModDevToolkit.keyInScreen(mc, s, key)));
            //#else
            //$$ ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scan, modifiers) -> !ModDevToolkit.keyInScreen(mc, s, key, scan)));
            //#endif
    }

    @Override
    public String loaderName() {
        return "fabric";
    }

    @Override
    public String loaderVersion() {
        return FabricLoader.getInstance().getModContainer("fabricloader").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public Path gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public List<ModInfo> mods() {
        return FabricLoader.getInstance().getAllMods().stream().map(ModDevToolkitFabric::info).toList();
    }

    private static ModInfo info(ModContainer mod) {
        // Nested jars and built-in mods have no file of their own.
        boolean builtin = mod.getMetadata().getType().equals("builtin");
        Path file = !builtin && mod.getOrigin().getKind() == ModOrigin.Kind.PATH && !mod.getOrigin().getPaths().isEmpty() ? mod.getOrigin().getPaths().get(0) : null;
        return new ModInfo(mod.getMetadata().getId(), mod.getMetadata().getName(), mod.getMetadata().getVersion().getFriendlyString(),
            file, file != null && Files.isDirectory(file));
    }
}
