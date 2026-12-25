package dev.moddevtoolkit.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Entry point. Client classes stay in ForgeClient, so a dedicated server never loads them. */
@Mod("moddev_toolkit")
public final class ModDevToolkitForge {
    //#if MC >= 26.1
    public ModDevToolkitForge(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.start(context);
    }
    //#else
    //$$ public ModDevToolkitForge() {
    //$$     if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.start(FMLJavaModLoadingContext.get());
    //$$ }
    //#endif
}
