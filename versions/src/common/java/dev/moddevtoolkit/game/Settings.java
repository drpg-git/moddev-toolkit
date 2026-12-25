package dev.moddevtoolkit.game;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/moddev_toolkit.json. A broken file falls back to defaults and never stops the game. */
public final class Settings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String folder = "moddev_reports";
    public int logMinutes = 5;
    public int radius = 16;
    public boolean areaScreenshot = true;
    public boolean centerOnLook = true;
    public boolean chunkNbt = true;
    /** Asks agents to give every tag its own chat; shared with them through settings.json of the reports folder. */
    public boolean splitChatsByTag = false;
    /** The tester's own instructions for every task; part of every copied prompt and of settings.json for agents. */
    public String masterPrompt = "";
    public String lastTag = "";

    public static Settings load(Path file) {
        try {
            if (Files.exists(file)) {
                Settings settings = GSON.fromJson(Files.readString(file), Settings.class);
                if (settings != null) return settings.sanitized();
            }
        } catch (Exception e) {
            ModDevToolkit.LOG.warn("Cannot read {}, using defaults", file, e);
        }
        return new Settings();
    }

    private Settings sanitized() {
        if (folder == null || folder.isBlank()) folder = "moddev_reports";
        if (lastTag == null) lastTag = "";
        if (masterPrompt == null) masterPrompt = "";
        logMinutes = Math.max(1, Math.min(60, logMinutes));
        radius = Math.max(4, Math.min(48, radius));
        return this;
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this));
        } catch (Exception e) {
            ModDevToolkit.LOG.warn("Cannot write {}", file, e);
        }
    }
}
