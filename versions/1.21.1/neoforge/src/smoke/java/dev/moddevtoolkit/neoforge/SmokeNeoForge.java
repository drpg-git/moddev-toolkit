package dev.moddevtoolkit.neoforge;

import dev.moddevtoolkit.game.Smoke;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** A second entry point of the same mod, because NeoForge forbids two mods to share a package. */
@Mod(value = "moddev_toolkit", dist = Dist.CLIENT)
public final class SmokeNeoForge {
    public SmokeNeoForge() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> Smoke.tick(Minecraft.getInstance()));
    }
}
