package ua.kpk;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** A small tablet around the minimap; on entering a world it is pulled out from beyond the edge of the screen. */
public final class Minimap {
    /** Body around the map; the grips stick out further at the sides, the coordinates stay on the body below. */
    private static final int SIDE = 9, GRIP = 4, TOP = 9, BOTTOM = 22;
    private static final long WAIT = 1_200_000_000L, SLIDE = 900_000_000L;

    /** When this world's map was first on screen; 0 before that. */
    private static long since;
    private static boolean sounded;

    static void left() {
        since = 0;
    }

    /**
     * @param box x, y, width, height of the map, then the screen's width and height
     * @return where the map has to be drawn: x, y
     */
    public static int[] place(int[] box) {
        int w = box[2], h = box[3], edge = SIDE + GRIP + 2;
        // room for the body, on whichever side the map sits
        int x = Math.max(edge, Math.min(box[0], box[4] - w - edge));
        int y = Math.max(TOP + 2, Math.min(box[1], box[5] - h - BOTTOM - 2));
        if (Config.get().drawAnimation) {
            long now = System.nanoTime();
            if (since == 0) {
                since = now;
                sounded = false;
            }
            float k = Math.clamp((now - since - WAIT) / (float) SLIDE, 0, 1);
            if (k > 0 && !sounded) {
                sounded = true;
                if (Config.get().sounds) Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.1f));
            }
            // out fast, then settling into place
            float out = 1 - (1 - k) * (1 - k) * (1 - k);
            boolean leftHalf = x + w / 2 < box[4] / 2;
            int hidden = leftHalf ? -(x + w + edge) : box[4] - x + edge;
            x += Math.round(hidden * (1 - out));
        }
        return new int[]{x, y};
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int x0 = x - SIDE, y0 = y - TOP, x1 = x + w + SIDE, y1 = y + h + BOTTOM;
        // rubber grips
        round(g, x0 - GRIP, y0 + h / 4, x0 + 3, y1 - h / 4, 0xFF15181A);
        round(g, x1 - 3, y0 + h / 4, x1 + GRIP, y1 - h / 4, 0xFF15181A);
        for (int i = y0 + h / 4 + 4; i < y1 - h / 4 - 3; i += 4) {
            g.fill(x0 - GRIP + 1, i, x0, i + 1, 0xFF2C3133);
            g.fill(x1, i, x1 + GRIP - 1, i + 1, 0xFF2C3133);
        }
        // body: dark edge, olive shell, lighter from above
        round(g, x0, y0, x1, y1, 0xFF121412);
        round(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF4B5140);
        g.fill(x0 + 3, y0 + 1, x1 - 3, y0 + 2, 0xFF6D755E);
        g.fill(x0 + 3, y1 - 2, x1 - 3, y1 - 1, 0xFF2F3328);
        // sunken display, dark under the coordinates
        g.fill(x - 3, y - 3, x + w + 3, y + h + 15, 0xFF15181A);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 14, 0xFF0B100E);
        // screws
        for (int sx : new int[]{x0 + 3, x1 - 5})
            for (int sy : new int[]{y0 + 3, y1 - 5}) g.fill(sx, sy, sx + 2, sy + 2, 0xFFA3A894);
        // lamp and speaker slits
        g.fill(x1 - 14, y1 - 5, x1 - 10, y1 - 3, System.currentTimeMillis() % 2000 < 1600 ? 0xFF7CF08A : 0xFF2E5A34);
        for (int i = 0; i < 5; i++) g.fill(x0 + 11 + i * 4, y1 - 5, x0 + 13 + i * 4, y1 - 3, 0xFF1D211B);
    }

    private static void round(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int colour) {
        g.fill(x0 + 2, y0, x1 - 2, y1, colour);
        g.fill(x0, y0 + 2, x1, y1 - 2, colour);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, colour);
    }
}
