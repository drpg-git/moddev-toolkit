package dev.moddevtoolkit.neoforge;

import dev.moddevtoolkit.game.Smoke;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
//#if MC >= 1.20.5
import net.neoforged.neoforge.client.event.ClientTickEvent;
//#else
//$$ import net.neoforged.neoforge.event.TickEvent;
//#endif
import net.neoforged.neoforge.common.NeoForge;

/** A second entry point of the same mod, because NeoForge forbids two mods to share a package. */
//#if MC >= 1.20.5
@Mod(value = "moddev_toolkit", dist = Dist.CLIENT)
//#else
//$$ @Mod.EventBusSubscriber(modid = "moddev_toolkit", value = Dist.CLIENT)
//#endif
public final class SmokeNeoForge {
    //#if MC >= 1.20.5
    public SmokeNeoForge() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> Smoke.tick(Minecraft.getInstance()));
    }
    //#else
    //$$ // Older NeoForge takes a single entry class per mod.
    //$$ @net.neoforged.bus.api.SubscribeEvent
    //$$ public static void tick(TickEvent.ClientTickEvent event) {
    //$$     if (event.phase == TickEvent.Phase.END) Smoke.tick(Minecraft.getInstance());
    //$$ }
    //#endif
}
