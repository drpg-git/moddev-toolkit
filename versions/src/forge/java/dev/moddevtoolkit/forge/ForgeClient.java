package dev.moddevtoolkit.forge;

import dev.moddevtoolkit.game.ModDevToolkit;
import dev.moddevtoolkit.game.Platform;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
//#if MC < 1.21.6
//$$ import net.minecraftforge.common.MinecraftForge;
//#endif

final class ForgeClient implements Platform {
    static void start(FMLJavaModLoadingContext context) {
        ModDevToolkit.init(new ForgeClient());
        //#if MC >= 1.21.9
        RegisterKeyMappingsEvent.BUS.addListener(ForgeClient::register);
        //#elseif MC >= 1.21.6
        //$$ RegisterKeyMappingsEvent.getBus(context.getModBusGroup()).addListener(ForgeClient::register);
        //#endif
        //#if MC >= 1.21.6
        TickEvent.ClientTickEvent.Post.BUS.addListener(event -> ModDevToolkit.tick(Minecraft.getInstance()));
        ScreenEvent.KeyPressed.Pre.BUS.addListener(ForgeClient::pressed);
        //#else
        //$$ context.getModEventBus().addListener(ForgeClient::register);
        //$$ MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
        //$$     if (event.phase == TickEvent.Phase.END) ModDevToolkit.tick(Minecraft.getInstance());
        //$$ });
        //$$ MinecraftForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre event) -> {
        //$$     if (pressed(event)) event.setCanceled(true);
        //$$ });
        //#endif
    }

    private static void register(RegisterKeyMappingsEvent event) {
        event.register(ModDevToolkit.KEY);
    }

    /** Returns true to cancel the event. */
    private static boolean pressed(ScreenEvent.KeyPressed.Pre event) {
        //#if MC >= 1.21.9
        return ModDevToolkit.keyInScreen(Minecraft.getInstance(), event.getScreen(), event.getInfo());
        //#else
        //$$ return ModDevToolkit.keyInScreen(Minecraft.getInstance(), event.getScreen(), event.getKeyCode(), event.getScanCode());
        //#endif
    }

    @Override
    public String loaderName() {
        return "forge";
    }

    @Override
    public String loaderVersion() {
        return FMLLoader.versionInfo().forgeVersion();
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
        //#if MC >= 26.1
        List<net.minecraftforge.forgespi.language.IModInfo> mods = ModList.getMods();
        //#else
        //$$ List<net.minecraftforge.forgespi.language.IModInfo> mods = ModList.get().getMods();
        //#endif
        return mods.stream().map(mod -> {
            Path file = mod.getOwningFile().getFile().getFilePath();
            // Folders are exploded builds; "minecraft" itself also comes from one in a dev run.
            boolean dev = Files.isDirectory(file) && !mod.getModId().equals("minecraft") && !mod.getModId().equals("forge");
            return new ModInfo(mod.getModId(), mod.getDisplayName(), mod.getVersion().toString(), file, dev);
        }).toList();
    }
}
