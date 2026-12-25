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
//#if MC >= 1.20.5
import net.neoforged.neoforge.client.event.ClientTickEvent;
//#else
//$$ import net.neoforged.neoforge.event.TickEvent;
//#endif
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

//#if MC >= 1.20.5
@Mod(value = "moddev_toolkit", dist = Dist.CLIENT)
//#else
//$$ @Mod("moddev_toolkit")
//#endif
public final class ModDevToolkitNeoForge implements Platform {
    public ModDevToolkitNeoForge(IEventBus modBus) {
        //#if MC < 1.20.5
        //$$ if (net.neoforged.fml.loading.FMLEnvironment.dist != Dist.CLIENT) return;
        //#endif
        ModDevToolkit.init(this);
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            //#if MC >= 1.21.9
            event.registerCategory(ModDevToolkit.CATEGORY);
            //#endif
            event.register(ModDevToolkit.KEY);
        });
        //#if MC >= 1.20.5
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ModDevToolkit.tick(Minecraft.getInstance()));
        //#else
        //$$ NeoForge.EVENT_BUS.addListener(TickEvent.ClientTickEvent.class, event -> {
        //$$     if (event.phase == TickEvent.Phase.END) ModDevToolkit.tick(Minecraft.getInstance());
        //$$ });
        //#endif
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, event -> {
            //#if MC >= 1.21.9
            if (ModDevToolkit.keyInScreen(Minecraft.getInstance(), event.getScreen(), event.getKeyEvent())) event.setCanceled(true);
            //#else
            //$$ if (ModDevToolkit.keyInScreen(Minecraft.getInstance(), event.getScreen(), event.getKeyCode(), event.getScanCode())) event.setCanceled(true);
            //#endif
        });
    }

    @Override
    public String loaderName() {
        return "neoforge";
    }

    @Override
    public String loaderVersion() {
        //#if MC >= 1.21.9
        return FMLLoader.getCurrent().getVersionInfo().neoForgeVersion();
        //#else
        //$$ return FMLLoader.versionInfo().neoForgeVersion();
        //#endif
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
