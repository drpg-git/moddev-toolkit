package dev.moddevtoolkit.forge;

import dev.moddevtoolkit.game.Smoke;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
//#if MC >= 1.21.6
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
//#else
//$$ import net.minecraftforge.eventbus.api.SubscribeEvent;
//#endif
import net.minecraftforge.fml.common.Mod;

//#if MC < 26.4
//$$ @Mod.EventBusSubscriber(modid = "moddev_toolkit", value = Dist.CLIENT)
//#endif
public final class SmokeForge {
    //#if MC >= 26.4
    /** forge.gradle adds the call: this Forge version ignores the annotation above. */
    static void start() {
        TickEvent.ClientTickEvent.Post.BUS.addListener(SmokeForge::tick);
    }

    //#endif
    //#if MC < 26.4
    //$$ @SubscribeEvent
    //#endif
    //#if MC >= 1.21.6
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        Smoke.tick(Minecraft.getInstance());
    }
    //#else
    //$$ public static void tick(TickEvent.ClientTickEvent event) {
    //$$     if (event.phase == TickEvent.Phase.END) Smoke.tick(Minecraft.getInstance());
    //$$ }
    //#endif
}
