package ua.kpk;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The player's own photo behind the menus: any picture in config/kpk-backgrounds. */
final class Background {
    private static final int MAX_SIDE = 1280;
    private static final long WAVE_NANOS = 700_000_000L;

    private record Picture(Identifier id, int width, int height) {}

    /** The file shown now; null = read the setting again because the player has just changed it. */
    private static String loaded = "";
    /** What is on the display and what a wave is washing away; null = the plain dark glass. */
    private static Picture current, previous;
    private static long changedAt;
    private static int slot;

    static Path folder() {
        Path folder = FabricLoader.getInstance().getConfigDir().resolve("kpk-backgrounds");
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            KpkClient.LOG.warn("Cannot create {}", folder, e);
        }
        return folder;
    }

    private static boolean picture(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    static List<String> names() {
        try (Stream<Path> files = Files.list(folder())) {
            return files.filter(Background::picture).map(f -> f.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            KpkClient.LOG.warn("Cannot list {}", folder(), e);
            return List.of();
        }
    }

    /** "" (none), then every picture in the folder. */
    static void next() {
        List<String> names = names();
        Config config = Config.get();
        int at = names.indexOf(config.background) + 1;
        config.background = at < names.size() ? names.get(at) : "";
        loaded = null; // read again: the file may have been replaced under the same name
        config.save();
    }

    /** A picture dragged onto the game window: kept in the folder and shown at once. */
    static boolean add(List<Path> files) {
        for (Path file : files) {
            if (!picture(file)) continue;
            try {
                Path copy = folder().resolve(file.getFileName().toString());
                if (!Files.exists(copy) || !Files.isSameFile(file, copy))
                    Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
                Config.get().background = copy.getFileName().toString();
                loaded = null;
                Config.get().save();
                return true;
            } catch (IOException e) {
                KpkClient.LOG.warn("Cannot take {}", file, e);
            }
        }
        return false;
    }

    private static Picture load(String name) {
        if (name.isEmpty()) return null;
        try {
            BufferedImage source = ImageIO.read(folder().resolve(name).toFile());
            if (source == null) throw new IOException("not a picture");
            double scale = Math.min(1, MAX_SIDE / (double) Math.max(source.getWidth(), source.getHeight()));
            int w = Math.max(1, (int) (source.getWidth() * scale)), h = Math.max(1, (int) (source.getHeight() * scale));
            BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            var draw = small.createGraphics();
            draw.drawImage(source.getScaledInstance(w, h, java.awt.Image.SCALE_SMOOTH), 0, 0, null);
            draw.dispose();
            NativeImage image = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) image.setPixel(x, y, small.getRGB(x, y));
            // two slots, so that the old picture is still there while the wave passes over it
            slot = 1 - slot;
            Identifier id = Identifier.fromNamespaceAndPath("kpk", "background" + slot);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "kpk background", image));
            return new Picture(id, w, h);
        } catch (IOException | RuntimeException e) {
            KpkClient.LOG.warn("Cannot show the background {}", name, e);
            return null;
        }
    }

    /** Fills the rectangle, cutting off what sticks out, and dims the photo so that text stays readable. */
    private static void paint(GuiGraphicsExtractor graphics, Picture picture, int x, int y, int w, int h) {
        if (picture == null) {
            graphics.fill(x, y, x + w, y + h, 0xFF0B0F0C);
            return;
        }
        float scale = Math.max(w / (float) picture.width(), h / (float) picture.height());
        int cutW = Math.min(picture.width(), Math.round(w / scale)), cutH = Math.min(picture.height(), Math.round(h / scale));
        graphics.blit(RenderPipelines.GUI_TEXTURED, picture.id(), x, y,
                (picture.width() - cutW) / 2f, (picture.height() - cutH) / 2f,
                w, h, cutW, cutH, picture.width(), picture.height());
        graphics.fill(x, y, x + w, y + h, 0x78000000);
    }

    static void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        String name = Config.get().background;
        if (name == null) name = "";
        if (!name.equals(loaded)) {
            boolean byPlayer = loaded == null;
            previous = current;
            current = load(name);
            loaded = name;
            changedAt = byPlayer && Config.get().waveAnimation ? System.nanoTime() : 0;
        }
        float t = changedAt == 0 ? 1 : (System.nanoTime() - changedAt) / (float) WAVE_NANOS;
        if (t >= 1) {
            if (current != null) paint(graphics, current, x, y, w, h);
            return;
        }
        // the new picture comes in from the left behind a wavy edge with a light crest
        paint(graphics, previous, x, y, w, h);
        float swell = w * 0.05f, front = t * (w + 2 * swell) - swell;
        for (int row = 0; row < h; row += 3) {
            int edge = Math.clamp(Math.round(front + swell * (float) Math.sin(row * 18.0 / h + t * 9)), 0, w);
            int bottom = y + Math.min(h, row + 3);
            if (edge > 0) {
                graphics.enableScissor(x, y + row, x + edge, bottom);
                paint(graphics, current, x, y, w, h);
                graphics.disableScissor();
            }
            if (edge > 0 && edge < w) graphics.fill(x + Math.max(0, edge - 4), y + row, x + edge, bottom, 0x70BFFFD8);
        }
    }
}
