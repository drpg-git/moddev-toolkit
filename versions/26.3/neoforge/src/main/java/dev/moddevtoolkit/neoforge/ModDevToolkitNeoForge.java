package dev.moddevtoolkit.neoforge;

import dev.moddevtoolkit.game.ModDevToolkit;
import dev.moddevtoolkit.game.Platform;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "moddev_toolkit", dist = Dist.CLIENT)
public final class ModDevToolkitNeoForge implements Platform {
    public ModDevToolkitNeoForge(IEventBus modBus) {
        ModDevToolkit.init(this);
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.registerCategory(ModDevToolkit.CATEGORY);
            event.register(ModDevToolkit.KEY);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ModDevToolkit.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, event -> {
            if (ModDevToolkit.keyInScreen(Minecraft.getInstance(), event.getScreen(), event.getKeyEvent())) event.setCanceled(true);
        });
    }

    @Override
    public String loaderName() {
        return "neoforge";
    }

    @Override
    public String loaderVersion() {
        return FMLLoader.getCurrent().getVersionInfo().neoForgeVersion();
    }

    @Override
    public Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public List<ModInfo> mods() {
        return ModList.get().getMods().stream().map(mod -> {
            Path file = mod.getOwningFile().getFile().getFilePath();
            // Folders are exploded builds; "minecraft" itself also comes from one in a dev run.
            boolean dev = Files.isDirectory(file) && !mod.getModId().equals("minecraft") && !mod.getModId().equals("neoforge");
            return new ModInfo(mod.getModId(), mod.getDisplayName(), mod.getVersion().toString(), file, dev);
        }).toList();
    }
}
