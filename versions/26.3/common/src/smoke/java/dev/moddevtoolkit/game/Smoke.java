package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.InputConstants;
import dev.moddevtoolkit.core.ReportStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Plays the tester in a real client: creates a world, presses the key, fills forms, checks the folders, quits. */
public final class Smoke {
    private record Step(String name, BooleanSupplier ready, Runnable action) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static Minecraft mc;
    private static BlockPos base;
    private static int wait;
    private static int ticks;
    private static int inWorld;

    private Smoke() {}

    public static void tick(Minecraft client) {
        if (mc == null) {
            mc = client;
            plan();
        }
        if (++ticks > 2400) finish("TIMEOUT at step " + (STEPS.isEmpty() ? "end" : STEPS.peek().name));
        if (wait-- > 0 || STEPS.isEmpty() || !STEPS.peek().ready.getAsBoolean()) return;
        Step step = STEPS.poll();
        ModDevToolkit.LOG.info("SMOKE step: {}", step.name);
        wait = 8;
        try {
            step.action.run();
        } catch (Throwable e) {
            ModDevToolkit.LOG.error("SMOKE failure", e);
            finish("FAILED at " + step.name + ": " + e);
        }
    }

    private static void plan() {
        step("create world", () -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null, () ->
            mc.createWorldOpenFlows().createFreshLevel("smoke", new LevelSettings("smoke", GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT), new WorldOptions(12345L, true, false), WorldPresets::createNormalWorldDimensions, mc.gui.screen()));
        step("build scene", () -> mc.player != null && mc.gui.screen() == null && ++inWorld > 100, () -> {
            base = mc.player.blockPosition().above(12);
            command("fill %s %s minecraft:stone", at(-6, -1, -6), at(6, -1, 6));
            command("setblock %s minecraft:water", at(-3, 3, 5));
            command("setblock %s minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:3}]}", at(3, 0, 5));
            command("summon minecraft:cow %s", at(0, 0, 4));
            command("tp @s %s 0 10", at(0, 0, 0));
            wait = 60;
        });
        step("press key", world(), () -> press());
        step("point at mob", () -> mc.gui.screen() instanceof RadialScreen, () -> { hover(30, 49); wait = 14; });
        step("menu", () -> true, () -> shot("menu"));
        step("pick full", () -> true, () -> ((RadialScreen) mc.gui.screen()).pick(0));
        step("fill form", () -> mc.gui.screen() instanceof ReportFormScreen, () -> ((ReportFormScreen) mc.gui.screen()).fill("Каскад: проверка", "Вода висит в воздухе\nи не падает"));
        step("form", () -> true, () -> { tips(); shot("form"); });
        step("save full", () -> true, () -> ((ReportFormScreen) mc.gui.screen()).save());
        step("aim at cow", saved(1), () -> press());
        step("pick mob", () -> mc.gui.screen() instanceof RadialScreen, () -> ((RadialScreen) mc.gui.screen()).pick(3));
        step("save mob", () -> mc.gui.screen() instanceof ReportFormScreen, () -> ((ReportFormScreen) mc.gui.screen()).save());
        step("ask for interface", saved(2), () -> press());
        step("pick interface", () -> mc.gui.screen() instanceof RadialScreen, () -> ((RadialScreen) mc.gui.screen()).pick(4));
        step("open chest", world(), () -> openChest());
        step("press key in chest", () -> mc.gui.screen() instanceof AbstractContainerScreen, () -> press());
        step("save interface", () -> mc.gui.screen() instanceof ReportFormScreen, () -> ((ReportFormScreen) mc.gui.screen()).save());
        step("chest is still open", () -> saved(3).getAsBoolean() && mc.gui.screen() instanceof AbstractContainerScreen, () -> press());
        step("menu over chest", () -> mc.gui.screen() instanceof RadialScreen, () -> shot("menu_over_chest"));
        step("back to chest", () -> true, () -> mc.gui.screen().onClose());
        step("close chest", () -> mc.gui.screen() instanceof AbstractContainerScreen, () -> mc.player.closeContainer());
        step("place the saved area", world(), () -> {
            try {
                Path target = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.GENERATED_DIR).resolve("moddev_toolkit/structure/check.nbt");
                Files.createDirectories(target.getParent());
                Files.copy(reports().get(2).folder.resolve("world/area.nbt"), target);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            command("place template moddev_toolkit:check %s", at(-16, 34, -16));
            wait = 20;
        });
        step("mark fixed and list", world(), () -> {
            check(mc.level.getBlockState(base.offset(3, 50, 5)).is(net.minecraft.world.level.block.Blocks.CHEST), "area.nbt was not restored by /place");
            try {
                ModDevToolkit.store().setStatus(reports().get(2).folder, "fixed");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            mc.gui.setScreen(new ReportListScreen());
        });
        step("copy prompts", () -> true, () -> {
            String before = mc.keyboardHandler.getClipboard();
            try {
                String all = copy("moddev_toolkit.list.prompt_all");
                check(all.contains(ModDevToolkit.store().root.toAbsolutePath().normalize().toString()) && all.contains("github.com/drpg-git/moddev-toolkit"), "wrong prompt for all reports: " + all);
                selectFirst();
                String one = copy("moddev_toolkit.list.prompt_one");
                check(reports().stream().anyMatch(r -> one.contains("Scope: " + ModDevToolkit.oneReport(r.folder) + "\n")), "wrong prompt for one report: " + one);
                String tag = copy("moddev_toolkit.list.prompt_tag");
                check(tag.contains("status: open and the tag kaskad_proverka\n"), "wrong prompt for one tag: " + tag);
                ModDevToolkit.LOG.info("SMOKE prompts:\n{}\n{}\n{}", all, one, tag);
            } finally {
                mc.keyboardHandler.setClipboard(before);
            }
        });
        step("list", () -> true, () -> { tips(); shot("list"); hoverButton("moddev_toolkit.list.prompt_all"); wait = 14; });
        step("list tip", () -> true, () -> { shot("list_tip"); mc.gui.screen().onClose(); });
        step("area", world(), () -> press());
        step("pick area", () -> mc.gui.screen() instanceof RadialScreen, () -> ((RadialScreen) mc.gui.screen()).pick(2));
        step("area form", () -> mc.gui.screen() instanceof ReportFormScreen, () -> { tips(); hoverButton("moddev_toolkit.form.shot"); wait = 14; });
        step("save area", () -> true, () -> { shot("form_area"); ((ReportFormScreen) mc.gui.screen()).save(); });
        step("area without screenshot", saved(4), () -> {
            check(Files.exists(newest().resolve("screen.png")), "the area report has no screenshot");
            press();
        });
        step("pick area again", () -> mc.gui.screen() instanceof RadialScreen, () -> ((RadialScreen) mc.gui.screen()).pick(2));
        step("turn the screenshot off", () -> mc.gui.screen() instanceof ReportFormScreen, () -> click("moddev_toolkit.form.shot"));
        step("save without it", () -> true, () -> { shot("form_area_off"); ((ReportFormScreen) mc.gui.screen()).save(); });
        step("nothing extra was saved", saved(5), () -> {
            check(!Files.exists(newest().resolve("screen.png")) && Files.exists(newest().resolve("world/blocks.txt")), "the screenshot was saved although it was off");
            ModDevToolkit.settings().areaScreenshot = true;
            ModDevToolkit.saveSettings();
        });
        step("done", () -> true, () -> {
            check(!mc.gui.hud.isHidden(), "HUD was left hidden");
            check(reports().stream().allMatch(r -> Files.exists(r.folder.resolve("report.md"))), "report.md missing");
            finish("OK");
        });
    }

    private static void step(String name, BooleanSupplier ready, Runnable action) {
        STEPS.add(new Step(name, ready, action));
    }

    private static BooleanSupplier world() {
        return () -> mc.gui.screen() == null;
    }

    private static BooleanSupplier saved(int count) {
        return () -> !(mc.gui.screen() instanceof OwnScreen) && reports().size() == count;
    }

    private static List<ReportStore.Entry> reports() {
        try {
            return ModDevToolkit.store().reports();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Goes through the game's own keyboard handler, so loader events are tested too. */
    private static void press() {
        mc.keyboardHandler.keyPress(mc.getWindow().handle(), InputConstants.PRESS, new KeyEvent(InputConstants.KEY_F9, 0, 0));
    }

    /** Another program may hold the Windows clipboard for a moment. */
    private static String copy(String key) {
        String text = "";
        for (int i = 0; i < 20 && !text.startsWith("Use the mdtl skill"); i++) {
            if (i > 0) java.util.concurrent.locks.LockSupport.parkNanos(100_000_000L);
            click(key);
            text = mc.keyboardHandler.getClipboard().replace("\r", "");
        }
        return text;
    }

    /** Points the game's cursor at a place relative to the window's middle, without moving the real mouse. */
    private static void hover(double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        try {
            for (var axis : java.util.Map.of("xpos", mc.getWindow().getGuiScaledWidth() / 2.0 + x, "ypos", mc.getWindow().getGuiScaledHeight() / 2.0 + y).entrySet()) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis.getKey());
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, axis.getValue() * scale);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path newest() {
        return reports().stream().map(r -> r.folder).max(java.util.Comparator.comparing(f -> f.getFileName().toString())).orElseThrow();
    }

    /** Everything that can be pressed or typed into must explain itself. */
    private static void tips() {
        OwnScreen screen = (OwnScreen) mc.gui.screen();
        for (var child : screen.children()) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget w) || w.isFocused() && !(w instanceof net.minecraft.client.gui.components.ObjectSelectionList<?>)) continue;
            var tip = w instanceof net.minecraft.client.gui.components.ObjectSelectionList<?> ? screen.tipAt(w.getX() + 30, w.getY() + 15) : screen.tipAt(w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2);
            check(tip != null && !tip.getString().contains("moddev_toolkit."), "no tip for " + w.getMessage().getString());
        }
    }

    private static void hoverButton(String key) {
        String label = net.minecraft.network.chat.Component.translatable(key).getString();
        for (var child : mc.gui.screen().children()) {
            if (child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().equals(label)) {
                hover(b.getX() + 6 - mc.gui.screen().width / 2.0, b.getY() + 5 - mc.gui.screen().height / 2.0);
                return;
            }
        }
        check(false, "no button " + key);
    }

    private static void click(String key) {
        String label = net.minecraft.network.chat.Component.translatable(key).getString();
        for (var child : mc.gui.screen().children()) {
            if (child instanceof net.minecraft.client.gui.components.Button button && button.getMessage().getString().equals(label)) {
                check(button.active, "inactive button " + key);
                button.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
                return;
            }
        }
        check(false, "no button " + key);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void selectFirst() {
        for (var child : mc.gui.screen().children()) {
            if (child instanceof net.minecraft.client.gui.components.ObjectSelectionList list) list.setSelected((net.minecraft.client.gui.components.ObjectSelectionList.Entry) list.children().get(0));
        }
    }

    private static void openChest() {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        BlockPos chest = base.offset(3, 0, 5);
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            player.openMenu((MenuProvider) player.level().getBlockEntity(chest));
        });
    }

    private static void command(String format, Object... args) {
        mc.player.connection.sendCommand(String.format(format, args));
    }

    private static String at(int x, int y, int z) {
        return Capture.text(base.offset(x, y, z));
    }

    private static void shot(String name) {
        Path file = mc.gameDirectory.toPath().resolve("smoke-" + name + ".png");
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void finish(String result) {
        STEPS.clear();
        ModDevToolkit.LOG.info("SMOKE RESULT: {}", result);
        mc.stop();
    }
}
