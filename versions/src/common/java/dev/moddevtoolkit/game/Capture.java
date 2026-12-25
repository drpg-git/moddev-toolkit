package dev.moddevtoolkit.game;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import dev.moddevtoolkit.core.LogBuffer;
import dev.moddevtoolkit.core.Report;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The moment the key was pressed. Pictures, aim and log are frozen here; the world is read when the tester saves. */
public final class Capture {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final double REACH = 160;
    private static boolean busy;

    public final long time = System.currentTimeMillis();
    public final Screen screen;
    final BlockPos playerPos;
    /** Block under the crosshair, however far, or null for sky. */
    final BlockPos lookPos;
    final Entity lookEntity;
    /** Pictures are read back from the graphics card a frame or two after they were taken. */
    private final CompletableFuture<NativeImage> withHud;
    private CompletableFuture<NativeImage> clean;
    private final Map<String, Object> facts;
    private final Map<String, Object> game;
    private final String playerNbt;
    private final String teleport;
    private final Map<String, Object> screenInfo;
    private final List<LogBuffer.Line> log;
    private boolean finished;

    private Capture(Minecraft mc) {
        screen = mc.gui.screen();
        playerPos = mc.player.blockPosition();
        lookEntity = aimedEntity(mc);
        lookPos = aimedBlock(mc);
        // The main target still holds the last finished frame, with every overlay other mods drew.
        withHud = picture(mc);
        teleport = GameState.teleport(mc);
        facts = GameState.facts(mc);
        game = GameState.describe(mc);
        playerNbt = GameState.playerNbt(mc);
        screenInfo = screen == null ? null : ScreenState.describe(mc, screen);
        log = ModDevToolkit.log().since(time - ModDevToolkit.settings().logMinutes * 60_000L);
    }

    /** Takes the picture, lets one frame render without HUD for the second picture, then calls back. */
    static void begin(Minecraft mc, Consumer<Capture> ready) {
        if (busy) return;
        Capture capture = new Capture(mc);
        if (mc.gui.screen() != null || hudHidden(mc)) {
            ready.accept(capture);
            return;
        }
        busy = true;
        setHudHidden(mc, true);
        // This queues past the next render, unlike execute() on the same thread.
        mc.schedule(() -> {
            busy = false;
            setHudHidden(mc, false);
            ModDevToolkit.guarded("take the clean picture", () -> capture.clean = picture(mc));
            if (mc.level != null && mc.player != null && mc.gui.screen() == null) ready.accept(capture);
            else capture.discard();
        });
    }

    private static BlockPos aimedBlock(Minecraft mc) {
        Entity camera = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        Vec3 from = camera.getEyePosition();
        BlockHitResult hit = mc.level.clip(new ClipContext(from, from.add(camera.getLookAngle().scale(REACH)),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, camera));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos();
    }

    private static Entity aimedEntity(Minecraft mc) {
        Entity camera = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        Vec3 from = camera.getEyePosition();
        Vec3 look = camera.getLookAngle();
        double reach = 64;
        BlockHitResult wall = mc.level.clip(new ClipContext(from, from.add(look.scale(reach)),
            ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
        if (wall.getType() != HitResult.Type.MISS) reach = wall.getLocation().distanceTo(from) + 1;
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(camera, from, from.add(look.scale(reach)),
            camera.getBoundingBox().expandTowards(look.scale(reach)).inflate(1), e -> !e.isSpectator(), reach * reach);
        return hit == null ? null : hit.getEntity();
    }

    /** The picture for the form, or null while it is not there yet. Stays owned by this capture. */
    NativeImage preview() {
        return finished ? null : withHud.getNow(null);
    }

    /** Frees the pictures when the tester cancels. */
    void discard() {
        if (finished) return;
        finished = true;
        close();
    }

    private void close() {
        withHud.thenAccept(NativeImage::close);
        if (clean != null) clean.thenAccept(NativeImage::close);
    }

    private static CompletableFuture<NativeImage> picture(Minecraft mc) {
        CompletableFuture<NativeImage> image = new CompletableFuture<>();
        //#if MC >= 1.21.5
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image::complete);
        //#else
        //$$ image.complete(Screenshot.takeScreenshot(mc.getMainRenderTarget()));
        //#endif
        return image;
    }

    /** Runs on the writing thread, so the game keeps rendering and can deliver the picture. */
    private static void write(CompletableFuture<NativeImage> image, Path file) throws IOException {
        try {
            image.get(10, TimeUnit.SECONDS).writeToFile(file);
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            throw new IOException("The picture was not delivered", e);
        }
    }

    //#if MC >= 26.2
    static boolean hudHidden(Minecraft mc) {
        return mc.gui.hud.isHidden();
    }

    private static void setHudHidden(Minecraft mc, boolean hidden) {
        if (hudHidden(mc) != hidden) mc.gui.hud.toggle();
    }
    //#else
    //$$ static boolean hudHidden(Minecraft mc) {
    //$$     return mc.options.hideGui;
    //$$ }

    //$$ private static void setHudHidden(Minecraft mc, boolean hidden) {
    //$$     mc.options.hideGui = hidden;
    //$$ }
    //#endif

    void save(Minecraft mc, Kind kind, String tag, String note) {
        if (finished) return;
        finished = true;
        Report report = new Report();
        report.time = time;
        report.kind = kind.id();
        report.tag = tag;
        report.note = note;
        report.facts.putAll(facts);

        IntegratedServer server = mc.getSingleplayerServer();
        report.facts.put("source", server == null ? "client" : "singleplayer");
        BlockPos center = kind == Kind.MOB && lookEntity != null ? lookEntity.blockPosition()
            : ModDevToolkit.settings().centerOnLook && lookPos != null ? lookPos : playerPos;
        if (kind.area) {
            report.facts.put("center", text(center));
            report.facts.put("center_on", kind == Kind.MOB && lookEntity != null ? "mob" : center == playerPos ? "player" : "look");
        }
        if (lookPos != null) report.facts.put("looking_at", text(lookPos));

        pictures(kind, report);
        int radius = kind == Kind.MOB ? Math.min(8, ModDevToolkit.settings().radius) : ModDevToolkit.settings().radius;
        UUID mob = lookEntity == null ? null : lookEntity.getUUID();

        Map<String, Object> world = new LinkedHashMap<>();
        CompletableFuture<Void> reading;
        if (server == null) {
            reading = CompletableFuture.completedFuture(null);
            // The client level belongs to this thread, so it is read right here.
            worldPart(report, () -> WorldState.read(report, world, mc.level, center, radius, kind.area, lookEntity, teleport));
            report.gaps.add("Multiplayer: seed, chunk NBT, mob AI and data packs live on the server and are not available to the client.");
        } else {
            var dimension = mc.level.dimension();
            reading = server.submit(() -> {
                ServerLevel level = server.getLevel(dimension);
                worldPart(report, () -> WorldState.read(report, world, level, center, radius, kind.area, mob == null ? null : level.getEntity(mob), teleport));
            });
        }
        reading.thenApplyAsync(ignored -> {
            game.put("world", world);
            common(report);
            try {
                return ModDevToolkit.store().save(report);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, Util.ioPool()).whenCompleteAsync((folder, error) -> {
            close();
            if (error == null) ModDevToolkit.saved(mc, folder);
            else ModDevToolkit.failed(mc, error.getCause() == null ? error : error.getCause());
        }, mc);
    }

    /** A modded block or mob may throw while it is being saved; the rest of the report must survive that. */
    private static void worldPart(Report report, Runnable part) {
        try {
            part.run();
        } catch (Exception | LinkageError e) {
            ModDevToolkit.LOG.error("Could not read the world", e);
            report.gaps.add("World data is incomplete: " + e);
        }
    }

    private void pictures(Kind kind, Report report) {
        if (!kind.savesImages()) {
            if (kind.images) report.gaps.add("Screenshot: the tester turned it off.");
            return;
        }
        StringBuilder md = new StringBuilder("![Screen](screen.png)\n");
        report.attach("screen.png", "What the player saw", file -> write(withHud, file));
        if (clean != null) {
            report.attach("view.png", "The same view without HUD and hand", file -> write(clean, file));
            md.append("\nWithout HUD: [view.png](view.png)\n");
        }
        report.sections.put("Picture", md.toString());
    }

    private void common(Report report) {
        if (screenInfo != null) {
            report.sections.put("Open screen", "`" + screenInfo.get("class") + "`, title \"" + screenInfo.get("title") + "\". Widgets and slots: [screen.json](screen.json)");
            report.attachText("screen.json", "Widgets, slots and menu of the open screen", GSON.toJson(screenInfo));
        }
        report.sections.put("Log", logSection());
        report.sections.put("Game", GameState.section(game));
        report.attachText("log.txt", "Log, last " + ModDevToolkit.settings().logMinutes + " min, INFO and above", LogBuffer.format(log));
        report.attachText("game.json", "Versions, settings, performance, player, world, data packs", GSON.toJson(game));
        report.attachText("mods.json", "All loaded mods", GSON.toJson(GameState.mods()));
        report.attachText("player.snbt", "Player NBT", playerNbt);
    }

    private String logSection() {
        long errors = log.stream().filter(LogBuffer::isError).count();
        StringBuilder md = new StringBuilder("[log.txt](log.txt): " + log.size() + " entries, " + errors + " errors.\n");
        Map<String, Integer> problems = ModDevToolkit.log().problemsSinceLaunch();
        if (!problems.isEmpty()) {
            md.append("\nDistinct errors since launch (count, text):\n\n```\n");
            problems.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(10)
                .forEach(e -> md.append(e.getValue()).append("x ").append(e.getKey().replace("```", "'''")).append('\n'));
            md.append("```\n");
            if (problems.size() > 10) md.append("\nAnd ").append(problems.size() - 10).append(" more; see `logs/latest.log`.\n");
        }
        return md.toString();
    }

    static String text(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    static String text(Vec3 pos) {
        return String.format(Locale.ROOT, "%.2f %.2f %.2f", pos.x, pos.y, pos.z);
    }
}
