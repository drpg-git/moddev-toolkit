package dev.moddevtoolkit.game;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import dev.moddevtoolkit.core.LogBuffer;
import dev.moddevtoolkit.core.ReportStore;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared client logic. The mod adds no blocks, items, packets or mixins and reads the world without changing it,
 * so it can sit next to any mod under test. Every entry point swallows its own failures.
 */
public final class ModDevToolkit {
    public static final Logger LOG = LoggerFactory.getLogger("ModDev Toolkit");
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("moddev_toolkit", "main"));
    public static final KeyMapping KEY = new KeyMapping("key.moddev_toolkit.menu", InputConstants.KEY_F9, CATEGORY);

    private static Platform platform;
    private static Settings settings;
    private static LogBuffer log;
    private static ReportStore store;
    /** Set when the tester asked for an interface report and still has to open that interface. */
    private static boolean interfaceNext;

    private ModDevToolkit() {}

    public static void init(Platform loader) {
        platform = loader;
        settings = Settings.load(settingsFile());
        log = new LogBuffer(settings.logMinutes * 60_000L);
        store = new ReportStore(loader.gameDir().resolve(settings.folder));
        guarded("attach the log listener", () -> LogCapture.attach(log));
    }

    public static Platform platform() {
        return platform;
    }

    public static Settings settings() {
        return settings;
    }

    public static LogBuffer log() {
        return log;
    }

    public static ReportStore store() {
        return store;
    }

    private static Path settingsFile() {
        return platform.configDir().resolve("moddev_toolkit.json");
    }

    public static void saveSettings() {
        settings.save(settingsFile());
    }

    /** Call at the end of every client tick. */
    public static void tick(Minecraft mc) {
        boolean pressed = false;
        while (KEY.consumeClick()) pressed = true;
        if (pressed && mc.gui.screen() == null && mc.level != null && mc.player != null) {
            guarded("start a report", () -> Capture.begin(mc, capture -> mc.gui.setScreen(new RadialScreen(capture))));
        }
    }

    /** Call when a key is pressed while a screen is open. Returns true when the key was used. */
    public static boolean keyInScreen(Minecraft mc, Screen screen, KeyEvent key) {
        if (!KEY.matches(key) || screen instanceof OwnScreen || typing(screen, key) || mc.level == null || mc.player == null) return false;
        guarded("start a report", () -> Capture.begin(mc, capture ->
            mc.gui.setScreen(interfaceNext ? new ReportFormScreen(capture, Kind.INTERFACE) : new RadialScreen(capture))));
        interfaceNext = false;
        return true;
    }

    /** Function keys never type text, so only other bindings give way to a focused text field. */
    private static boolean typing(Screen screen, KeyEvent key) {
        GuiEventListener focused = screen.getFocused();
        boolean functionKey = key.key() >= InputConstants.KEY_F1 && key.key() <= InputConstants.KEY_F12;
        return !functionKey && (focused instanceof EditBox || focused instanceof MultiLineEditBox);
    }

    static void waitForInterface(Minecraft mc) {
        interfaceNext = true;
        if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("moddev_toolkit.open_interface", KEY.getTranslatedKeyMessage()));
    }

    static void saved(Minecraft mc, Path folder) {
        Component link = Component.literal(store.root.relativize(folder).toString().replace('\\', '/'))
            .withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.OpenFile(folder.toString())));
        Component copy = Component.translatable("moddev_toolkit.prompt.chat")
            .withStyle(s -> s.withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent.CopyToClipboard(prompt(oneReport(folder)))));
        tell(mc, Component.translatable("moddev_toolkit.saved", link).append(" ").append(copy));
    }

    /** What the tester pastes into an agent. English on purpose: every agent follows it, whatever the game language is. */
    static String prompt(String scope) {
        return "Use the mdtl skill from https://github.com/drpg-git/moddev-toolkit to process my in-game test reports. "
            + "If the skill is not installed, install it globally (for my user, so it works in all projects) from that repository first.\n\n"
            + "Reports folder: " + store.root.toAbsolutePath().normalize() + "\n"
            + "Scope: " + scope + "\n\n"
            + "Read AGENTS.md in that folder first. Then handle each report according to its description and tag, set its status and write what I should check in the game.";
    }

    static String oneReport(Path folder) {
        return "only the report " + store.root.relativize(folder).toString().replace('\\', '/');
    }

    static void failed(Minecraft mc, Throwable error) {
        LOG.error("Report was not saved", error);
        tell(mc, Component.translatable("moddev_toolkit.failed", String.valueOf(error.getMessage())).withStyle(ChatFormatting.RED));
    }

    private static void tell(Minecraft mc, Component text) {
        if (mc.player != null) mc.player.sendSystemMessage(text);
    }

    static void open(Path path) {
        Blaze3D.openPath(path);
    }

    static void guarded(String what, Runnable action) {
        try {
            action.run();
        } catch (Exception | LinkageError e) {
            LOG.error("Could not {}", what, e);
        }
    }
}
