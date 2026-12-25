package dev.moddevtoolkit.game;

//#if MC >= 1.21.5
import com.mojang.blaze3d.systems.RenderSystem;
//#else
//$$ import com.mojang.blaze3d.platform.GlUtil;
//#endif
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/** Reads versions, settings, performance and the player on the client thread. */
final class GameState {
    private GameState() {}

    /** Values for the report's frontmatter. */
    static Map<String, Object> facts(Minecraft mc) {
        Platform platform = ModDevToolkit.platform();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("minecraft", SharedConstants.getCurrentVersion().name());
        out.put("loader", platform.loaderName() + " " + platform.loaderVersion());
        out.put("dimension", mc.level.dimension().identifier().toString());
        out.put("position", Capture.text(mc.player.blockPosition()));
        return out;
    }


    static Map<String, Object> describe(Minecraft mc) {
        Platform platform = ModDevToolkit.platform();
        Map<String, Object> versions = new LinkedHashMap<>();
        versions.put("minecraft", SharedConstants.getCurrentVersion().name());
        versions.put("loader", platform.loaderName() + " " + platform.loaderVersion());
        versions.put("java", System.getProperty("java.version") + " " + System.getProperty("java.vendor"));
        versions.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        //#if MC >= 26.2
        var device = RenderSystem.getDevice().getDeviceInfo();
        versions.put("gpu", device.name());
        versions.put("graphics_backend", device.backendName() + ", " + device.driverInfo());
        //#elseif MC >= 1.21.5
        //$$ versions.put("graphics_backend", RenderSystem.getDevice().getBackendName() + ", " + RenderSystem.getDevice().getImplementationInformation());
        //#else
        //$$ versions.put("cpu", GlUtil.getCpuInfo());
        //$$ versions.put("gpu", GlUtil.getRenderer());
        //$$ versions.put("opengl", GlUtil.getOpenGLVersion());
        //#endif

        Runtime runtime = Runtime.getRuntime();
        Map<String, Object> performance = new LinkedHashMap<>();
        performance.put("fps", mc.getFps());
        IntegratedServer server = mc.getSingleplayerServer();
        //#if MC >= 1.20.3
        if (server != null) performance.put("server_ms_per_tick", round(server.getAverageTickTimeNanos() / 1e6));
        //#else
        //$$ if (server != null) performance.put("server_ms_per_tick", round(server.getAverageTickTime()));
        //#endif
        performance.put("memory_used_mb", (runtime.totalMemory() - runtime.freeMemory()) >> 20);
        performance.put("memory_max_mb", runtime.maxMemory() >> 20);
        //#if MC >= 26.4
        mc.levelExtractor.sectionStatistics((name, value) -> {
            var fact = new net.minecraft.client.gui.components.debug.DebugFact();
            value.accept(fact);
            performance.put(name.toLowerCase(Locale.ROOT).replace(' ', '_'), fact.result().getString());
        });
        performance.put("entities", mc.levelExtractor.getRenderedEntityCount() + "/" + mc.levelExtractor.getTotalEntityCount());
        //#elseif MC >= 26.2
        //$$ performance.put("chunks", mc.levelExtractor.sectionStatistics());
        //$$ performance.put("entities", mc.levelExtractor.entityStatistics());
        //#elseif MC >= 1.20.2
        //$$ performance.put("chunks", mc.levelRenderer.getSectionStatistics());
        //$$ performance.put("entities", mc.levelRenderer.getEntityStatistics());
        //#else
        //$$ performance.put("chunks", mc.levelRenderer.getChunkStatistics());
        //$$ performance.put("entities", mc.levelRenderer.getEntityStatistics());
        //#endif

        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        settings.put("gui_scale", mc.getWindow().getGuiScale());
        settings.put("language", mc.getLanguageManager().getSelected());
        settings.put("render_distance", mc.options.renderDistance().get());
        settings.put("simulation_distance", mc.options.simulationDistance().get());
        settings.put("graphics", mc.options.graphicsPreset().get().toString());
        settings.put("fov", mc.options.fov().get());
        settings.put("camera", mc.options.getCameraType().toString());
        settings.put("resource_packs", new ArrayList<>(mc.getResourcePackRepository().getSelectedIds()));

        Map<String, Object> player = new LinkedHashMap<>();
        player.put("position", Capture.text(mc.player.position()));
        player.put("yaw", round(mc.player.getYRot()));
        player.put("pitch", round(mc.player.getXRot()));
        player.put("dimension", mc.level.dimension().identifier().toString());
        if (mc.gameMode != null) player.put("game_mode", mc.gameMode.getPlayerMode().getName());
        player.put("health", mc.player.getHealth());
        player.put("food", mc.player.getFoodData().getFoodLevel());
        player.put("main_hand", item(mc.player.getMainHandItem()));
        player.put("off_hand", item(mc.player.getOffhandItem()));
        List<String> effects = new ArrayList<>();
        for (MobEffectInstance effect : mc.player.getActiveEffects()) effects.add(effect.toString());
        player.put("effects", effects);
        player.put("biome", WorldState.id(mc.level.getBiome(mc.player.blockPosition())));
        player.put("light", Map.of(
            "block", mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, mc.player.blockPosition()),
            "sky", mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, mc.player.blockPosition())));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("versions", versions);
        out.put("performance", performance);
        out.put("settings", settings);
        out.put("player", player);
        return out;
    }

    static String playerNbt(Minecraft mc) {
        try {
            return WorldState.save(mc.player).toString();
        } catch (Exception e) {
            return "// could not be read: " + e;
        }
    }

    static String item(ItemStack stack) {
        return stack.isEmpty() ? "empty" : stack.getCount() + " x " + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    static List<Map<String, Object>> mods() {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Platform.ModInfo> mods = new ArrayList<>(ModDevToolkit.platform().mods());
        mods.sort(Comparator.comparing(Platform.ModInfo::id));
        for (Platform.ModInfo mod : mods) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("id", mod.id());
            info.put("name", mod.name());
            info.put("version", mod.version());
            if (mod.dev()) info.put("dev", true);
            if (mod.file() != null) {
                info.put("file", mod.dev() ? mod.file().toString() : String.valueOf(mod.file().getFileName()));
                Instant modified = modified(mod.file());
                if (modified != null) info.put("modified", modified.truncatedTo(ChronoUnit.SECONDS).toString());
            }
            out.add(info);
        }
        return out;
    }

    private static Instant modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toInstant();
        } catch (Exception e) {
            return null;
        }
    }

    /** The few lines about the game that belong in report.md itself. */
    @SuppressWarnings("unchecked")
    static String section(Map<String, Object> game) {
        Map<String, Object> performance = (Map<String, Object>) game.get("performance");
        Map<String, Object> player = (Map<String, Object>) game.get("player");
        StringBuilder md = new StringBuilder();
        md.append("- Performance: ").append(performance.get("fps")).append(" FPS");
        if (performance.containsKey("server_ms_per_tick")) md.append(", ").append(performance.get("server_ms_per_tick")).append(" ms per server tick");
        md.append("\n- Player: ").append(player.get("game_mode")).append(", holding ").append(player.get("main_hand"))
            .append(", biome `").append(player.get("biome")).append("`\n");

        List<Platform.ModInfo> dev = ModDevToolkit.platform().mods().stream().filter(Platform.ModInfo::dev).toList();
        if (!dev.isEmpty()) {
            md.append("- Mods from a development build: ").append(String.join(", ", dev.stream().map(m -> "`" + m.id() + "` " + m.version()).toList())).append('\n');
        }
        // A jar that was just rebuilt is most likely the mod under test.
        Instant recent = Instant.now().minus(1, ChronoUnit.DAYS);
        List<String> fresh = ModDevToolkit.platform().mods().stream()
            .filter(m -> !m.dev() && m.file() != null && !m.id().equals("moddev_toolkit") && Files.isRegularFile(m.file()))
            .filter(m -> modified(m.file()) != null && modified(m.file()).isAfter(recent))
            .limit(10).map(m -> "`" + m.id() + "` " + m.version()).toList();
        if (!fresh.isEmpty()) md.append("- Mod files changed in the last 24 hours: ").append(String.join(", ", fresh)).append('\n');
        md.append("- Details: [game.json](game.json), [mods.json](mods.json) (").append(ModDevToolkit.platform().mods().size()).append(" mods)\n");
        return md.toString();
    }

    static String teleport(Minecraft mc) {
        return String.format(Locale.ROOT, "/execute in %s run tp @s %.2f %.2f %.2f %.1f %.1f", mc.level.dimension().identifier(),
            mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot());
    }
}
