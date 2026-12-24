package dev.moddevtoolkit.game;

import java.nio.file.Path;
import java.util.List;

/** The only things the shared code needs from a mod loader. */
public interface Platform {
    record ModInfo(String id, String name, String version, Path file, boolean dev) {}

    String loaderName();

    String loaderVersion();

    Path gameDir();

    Path configDir();

    List<ModInfo> mods();
}
