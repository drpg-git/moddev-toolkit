package dev.moddevtoolkit.game;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
//#if MC >= 26.4
import net.minecraft.client.gui.GuiPipeline;
//#elseif MC >= 1.21.6
//$$ import net.minecraft.client.renderer.RenderPipelines;
//#elseif MC >= 1.21.2
//$$ import net.minecraft.client.renderer.RenderType;
//#else
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//#endif
//#if MC >= 26.4
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
//#else
//$$ import net.minecraft.client.renderer.texture.DynamicTexture;
//#endif
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The look shared by the mod's screens. It draws everything itself, so resource packs and other mods' button styles stay out of it. */
final class Ui {
    static final int PANEL = 0xF5181C24;
    static final int HEADER = 0xFF20252F;
    static final int LINE = 0xFF333B49;
    static final int FIELD = 0xFF0E1117;
    static final int TEXT = 0xFFEDF1F7;
    static final int MUTED = 0xFF9BA6B7;
    static final int ACCENT = 0xFF6CB8FF;
    static final int ON_ACCENT = 0xFF0B1622;
    static final int OPEN = 0xFFFF8F7A;
    static final int FIXED = 0xFFFFC65C;
    static final int VERIFIED = 0xFF7ECE68;
    /** Drawn size of one icon; the sheet holds one per kind, then the report list. */
    static final int ICON = 24;
    private static final int ICONS = Kind.values().length + 2;
    private static final Identifier SHEET = Identifier.fromNamespaceAndPath("moddev_toolkit", "textures/gui/icons.png");
    private static int textures;

    private Ui() {}

    /** A filled box with its corner pixels cut, the smallest rounding that fits the game's pixel size. */
    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    static void framed(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
        box(g, x, y, w, h, edge);
        box(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** Panel with a header strip of the given height. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int header) {
        framed(g, x, y, w, h, PANEL, LINE);
        g.fill(x + 1, y + 2, x + w - 1, y + header, HEADER);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, HEADER);
        g.fill(x + 1, y + header, x + w - 1, y + header + 1, LINE);
    }

    static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
        framed(g, x, y, w, h, FIELD, focused ? ACCENT : LINE);
    }

    static void text(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
        g.text(font(), text, x, y, color, false);
    }

    static void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        g.text(font(), text, x, y, color, false);
    }

    static void centered(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
        text(g, text, x - font().width(text) / 2, y, color);
    }

    /** Draws wrapped text and returns the y below it; what does not fit into maxLines is left out. */
    static int wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int maxLines, int color) {
        for (var line : font().split(text, w)) {
            if (maxLines-- <= 0) break;
            g.text(font(), line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    /** Cuts to the width and shows that something is missing. */
    static String fit(String text, int w) {
        return font().width(text) <= w ? text : font().plainSubstrByWidth(text, w - font().width("…")).stripTrailing() + "…";
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    static void icon(GuiGraphicsExtractor g, int index, int x, int y) {
        texture(g, SHEET, x, y, ICON, ICON, index * ICON, ICON, ICON, ICON * ICONS, ICON);
    }

    private static void texture(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int u, int uw, int vh, int textureW, int textureH) {
        //#if MC >= 26.4
        g.blit(GuiPipeline.TEXTURED, id, x, y, u, 0, w, h, uw, vh, textureW, textureH);
        //#elseif MC >= 1.21.6
        //$$ g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, 0, w, h, uw, vh, textureW, textureH);
        //#elseif MC >= 1.21.2
        //$$ g.blit(RenderType::guiTextured, id, x, y, u, 0, w, h, uw, vh, textureW, textureH);
        //#else
        //$$ RenderSystem.enableBlend();
        //$$ g.blit(id, x, y, w, h, u, 0, uw, vh, textureW, textureH);
        //$$ RenderSystem.disableBlend();
        //#endif
    }

    /** Explanation next to the mouse, kept inside the window. */
    static void tip(GuiGraphicsExtractor g, Component text, int mouseX, int mouseY, int screenW, int screenH) {
        int limit = Math.min(190, screenW - 20);
        int w = tipWidth(text, limit);
        int h = font().split(text, limit).size() * 10 + 8;
        int x = mouseX + 10 + w > screenW - 2 ? Math.max(2, mouseX - 6 - w) : mouseX + 10;
        int y = mouseY + 12 + h > screenH - 2 ? Math.max(2, mouseY - 6 - h) : mouseY + 12;
        tipBox(g, text, x, y, limit);
    }

    static int tipWidth(Component text, int limit) {
        int w = 0;
        for (var line : font().split(text, limit)) w = Math.max(w, font().width(line));
        return w + 11;
    }

    static void tipBox(GuiGraphicsExtractor g, Component text, int x, int y, int limit) {
        int lines = font().split(text, limit).size();
        //#if MC >= 1.21.6
        g.nextStratum();
        //#else
        //$$ g.pose().pushPose();
        //$$ g.pose().translate(0, 0, 300);
        //#endif
        framed(g, x, y, tipWidth(text, limit), lines * 10 + 8, 0xFF2A313D, 0xFF667389);
        wrapped(g, text, x + 6, y + 5, limit, lines, TEXT);
        //#if MC < 1.21.6
        //$$ g.pose().popPose();
        //#endif
    }

    static int status(String status) {
        return switch (status) {
            case "open" -> OPEN;
            case "fixed" -> FIXED;
            case "verified" -> VERIFIED;
            default -> MUTED;
        };
    }

    /** A picture owned by one screen; close it when the screen goes away. */
    static final class Picture implements AutoCloseable {
        final NativeImage image;
        //#if MC >= 26.4
        private final TextureResources texture;
        //#else
        //$$ private final DynamicTexture texture;
        //#endif
        private final Identifier id = Identifier.fromNamespaceAndPath("moddev_toolkit", "dynamic/" + textures++);

        Picture(NativeImage image) {
            this.image = image;
            //#if MC >= 26.4
            texture = TextureResources.from2dImage(id::toString, image);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
            //#elseif MC >= 1.21.5
            //$$ texture = new DynamicTexture(id::toString, image);
            //$$ Minecraft.getInstance().getTextureManager().register(id, texture);
            //#else
            //$$ texture = new DynamicTexture(image);
            //$$ Minecraft.getInstance().getTextureManager().register(id, texture);
            //#endif
        }

        void upload() {
            //#if MC >= 26.4
            image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
            //#else
            //$$ texture.upload();
            //#endif
        }

        void draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
            texture(g, id, x, y, w, h, 0, image.getWidth(), image.getHeight(), image.getWidth(), image.getHeight());
        }

        @Override
        public void close() {
            Minecraft.getInstance().getTextureManager().release(id);
            //#if MC >= 26.4
            texture.close();
            image.close();
            //#endif
        }

        /** Copy that covers the given size exactly, cropped around the middle. The source stays open. */
        static NativeImage cover(NativeImage source, int w, int h) {
            int cropW = Math.min(source.getWidth(), Math.max(1, source.getHeight() * w / h));
            int cropH = Math.min(source.getHeight(), Math.max(1, source.getWidth() * h / w));
            NativeImage copy = new NativeImage(source.format(), w, h, false);
            source.resizeSubRectTo((source.getWidth() - cropW) / 2, (source.getHeight() - cropH) / 2, cropW, cropH, copy);
            return copy;
        }

        static void setPixel(NativeImage image, int x, int y, int argb) {
            //#if MC >= 1.21.2
            image.setPixel(x, y, argb);
            //#else
            //$$ image.setPixelRGBA(x, y, argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF);
            //#endif
        }
    }

    static final class FlatButton extends Button {
        private final boolean primary;
        private final BooleanSupplier selected;

        FlatButton(int x, int y, int w, int h, Component label, boolean primary, BooleanSupplier selected, Runnable action) {
            super(x, y, w, h, label, b -> action.run(), DEFAULT_NARRATION);
            this.primary = primary;
            this.selected = selected;
        }

        @Override
        //#if MC >= 26.4
        protected void extractContents(GuiGraphicsExtractor g) {
        //#else
        //$$ protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        //#endif
            draw(g);
        }

        private void draw(GuiGraphicsExtractor g) {
            boolean on = selected.getAsBoolean();
            boolean hot = active && (isHovered() || isFocused());
            int fill = !active ? 0xFF1C2029 : primary ? hot ? 0xFF97CDFF : ACCENT : on ? 0xFF24435F : hot ? 0xFF3A4353 : 0xFF2A313D;
            int edge = !active ? 0xFF272D38 : primary ? fill : on ? ACCENT : hot ? 0xFF667389 : 0xFF3D4656;
            int color = !active ? 0xFF626D7E : primary ? ON_ACCENT : TEXT;
            framed(g, getX(), getY(), width, height, fill, edge);
            String label = fit(getMessage().getString(), width - 4);
            text(g, label, getX() + (width - font().width(label) + 1) / 2, getY() + (height - 7) / 2, color);
        }
    }

    /** Quiet on purpose: a small box with a grey label. */
    static final class Check extends Button {
        private final BooleanSupplier on;

        Check(int x, int y, Component label, BooleanSupplier on, Runnable toggle) {
            super(x, y, font().width(label) + 14, 11, label, b -> toggle.run(), DEFAULT_NARRATION);
            this.on = on;
        }

        @Override
        //#if MC >= 26.4
        protected void extractContents(GuiGraphicsExtractor g) {
        //#else
        //$$ protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        //#endif
            int color = (isHovered() || isFocused()) ? TEXT : MUTED;
            framed(g, getX(), getY() + 1, 9, 9, FIELD, (isHovered() || isFocused()) ? 0xFF667389 : LINE);
            if (on.getAsBoolean()) g.fill(getX() + 3, getY() + 4, getX() + 6, getY() + 7, color);
            text(g, getMessage(), getX() + 13, getY() + 2, color);
        }
    }
}
