package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.InputConstants;
import dev.moddevtoolkit.core.LogBuffer;
import dev.moddevtoolkit.core.ReportStore;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
//#if MC >= 1.21.9
import net.minecraft.client.input.KeyEvent;
//#endif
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
    //#if MC >= 1.21.9
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("moddev_toolkit", "main"));
    public static final KeyMapping KEY = new KeyMapping("key.moddev_toolkit.menu", InputConstants.KEY_F9, CATEGORY);
    //#else
    //$$ public static final KeyMapping KEY = new KeyMapping("key.moddev_toolkit.menu", InputConstants.KEY_F9, "key.category.moddev_toolkit.main");
    //#endif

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
        guarded("share the settings with agents", ModDevToolkit::shareSettings);
    }

    /** Agents see only the reports folder, so what concerns them is written there too. */
    private static void shareSettings() {
        try {
            Path file = store.root.resolve("settings.json");
            var shared = new java.util.LinkedHashMap<String, Object>();
            shared.put("split_chats_by_tag", settings.splitChatsByTag);
            shared.put("master_prompt", settings.masterPrompt.trim());
            String text = new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(shared) + "\n";
            if (Files.exists(file) && Files.readString(file).equals(text)) return;
            store.prepare();
            Files.writeString(file, text);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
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
    //#if MC >= 1.21.9
    public static boolean keyInScreen(Minecraft mc, Screen screen, KeyEvent event) {
        int key = event.key();
        boolean menuKey = KEY.matches(event);
    //#else
    //$$ public static boolean keyInScreen(Minecraft mc, Screen screen, int key, int scan) {
    //$$     boolean menuKey = KEY.matches(key, scan);
    //#endif
        if (!menuKey || screen instanceof OwnScreen || typing(screen, key) || mc.level == null || mc.player == null) return false;
        guarded("start a report", () -> Capture.begin(mc, capture ->
            mc.gui.setScreen(interfaceNext ? new ReportFormScreen(capture, Kind.INTERFACE) : new RadialScreen(capture))));
        interfaceNext = false;
        return true;
    }

    /** Function keys never type text, so only other bindings give way to a focused text field. */
    private static boolean typing(Screen screen, int key) {
        GuiEventListener focused = screen.getFocused();
        boolean functionKey = key >= InputConstants.KEY_F1 && key <= InputConstants.KEY_F12;
        return !functionKey && (focused instanceof EditBox || focused instanceof MultiLineEditBox);
    }

    static void waitForInterface(Minecraft mc) {
        interfaceNext = true;
        //#if MC >= 26.1
        if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("moddev_toolkit.open_interface", KEY.getTranslatedKeyMessage()));
        //#else
        //$$ if (mc.player != null) mc.player.displayClientMessage(Component.translatable("moddev_toolkit.open_interface", KEY.getTranslatedKeyMessage()), true);
        //#endif
    }

    static void saved(Minecraft mc, Path folder) {
        Component link = Component.literal(store.root.relativize(folder).toString().replace('\\', '/'))
            .withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                //#if MC >= 1.21.5
                .withClickEvent(new ClickEvent.OpenFile(folder.toString())));
                //#else
                //$$ .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, folder.toString())));
                //#endif
        Component copy = Component.translatable("moddev_toolkit.prompt.chat")
            .withStyle(s -> s.withColor(ChatFormatting.YELLOW)
                //#if MC >= 1.21.5
                .withClickEvent(new ClickEvent.CopyToClipboard(prompt(oneReport(folder)))));
                //#else
                //$$ .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, prompt(oneReport(folder)))));
                //#endif
        tell(mc, Component.translatable("moddev_toolkit.saved", link).append(" ").append(copy));
    }

    /** What the tester pastes into an agent. English on purpose: every agent follows it, whatever the game language is. */
    static String prompt(String scope) {
        return "Use the mdtl skill from https://github.com/drpg-git/moddev-toolkit to process my in-game test reports. "
            + "If the skill is not installed, install it globally (for my user, so it works in all projects) from that repository first.\n\n"
            + "Reports folder: " + store.root.toAbsolutePath().normalize() + "\n"
            + "Scope: " + scope + "\n\n"
            + "Read AGENTS.md in that folder first. Then handle each report according to its description and tag, set its status and write what I should check in the game."
            + (settings.masterPrompt.isBlank() ? "" : "\n\nMy instructions for all tasks:\n" + settings.masterPrompt.trim());
    }

    /** For a scope that can hold several tags: one chat per tag, when the tester chose that in the settings. */
    static String promptForAll() {
        String text = prompt("all reports with status: open");
        if (!settings.splitChatsByTag) return text;
        return text + "\n\nSplit the work by tag. This chat is only the coordinator: start a separate chat for every tag that has open reports, "
            + "give it this prompt with the scope narrowed to its tag, and change no code here. "
            + "If you cannot start chats, follow \"Separate chats\" in AGENTS.md. At the end, collect the results of all chats here.";
    }

    static String oneReport(Path folder) {
        return "only the report " + store.root.relativize(folder).toString().replace('\\', '/');
    }

    static void failed(Minecraft mc, Throwable error) {
        LOG.error("Report was not saved", error);
        tell(mc, Component.translatable("moddev_toolkit.failed", String.valueOf(error.getMessage())).withStyle(ChatFormatting.RED));
    }

    private static void tell(Minecraft mc, Component text) {
        //#if MC >= 26.1
        if (mc.player != null) mc.player.sendSystemMessage(text);
        //#else
        //$$ if (mc.player != null) mc.player.displayClientMessage(text, false);
        //#endif
    }

    static void open(Path path) {
        //#if MC >= 26.3
        com.mojang.blaze3d.Blaze3D.openPath(path);
        //#elseif MC >= 1.21
        //$$ net.minecraft.util.Util.getPlatform().openPath(path);
        //#else
        //$$ net.minecraft.util.Util.getPlatform().openFile(path.toFile());
        //#endif
    }

    static void guarded(String what, Runnable action) {
        try {
            action.run();
        } catch (Exception | LinkageError e) {
            LOG.error("Could not {}", what, e);
        }
    }
}
