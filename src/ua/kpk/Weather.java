package ua.kpk;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import ua.kpk.anim.WeatherWipe;

import java.util.Random;

/** Rain drops and snow collecting on the tablet while the player stands under the open sky. */
final class Weather {
    private static final int COUNT = 110;
    private static final float FILL_TICKS = 100;
    /** Positions relative to the glass; a margin covers the bezel too. */
    private static final float[][] SPOTS = new float[COUNT][];

    static {
        Random random = new Random(11);
        for (int i = 0; i < COUNT; i++) {
            SPOTS[i] = new float[]{-0.12f + 1.27f * random.nextFloat(), -0.2f + 1.4f * random.nextFloat(), random.nextFloat()};
        }
    }

    float wet;
    private boolean snow;

    static boolean falling(Minecraft mc) {
        return kind(mc) != Biome.Precipitation.NONE;
    }

    static boolean snowing(Minecraft mc) {
        return kind(mc) == Biome.Precipitation.SNOW;
    }

    private static Biome.Precipitation kind(Minecraft mc) {
        if (mc.level == null || mc.player == null || !mc.level.isRaining()) return Biome.Precipitation.NONE;
        return mc.level.precipitationAt(BlockPos.containing(mc.player.getEyePosition()));
    }

    void tick(Minecraft mc) {
        Biome.Precipitation kind = kind(mc);
        if (kind == Biome.Precipitation.NONE) return;
        snow = kind == Biome.Precipitation.SNOW;
        wet = Math.min(1, wet + 1 / FILL_TICKS);
    }

    /** @param wipe the running wipe, or null; drops it already passed over are gone */
    void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, WeatherWipe wipe, float t) {
        int count = (int) (wet * COUNT);
        for (int i = 0; i < count; i++) {
            float[] s = SPOTS[i];
            if (wipe != null && t >= wipe.clearedAt(Math.clamp(s[0], 0, 1), Math.clamp(s[1], 0, 1))) continue;
            int px = x + (int) (s[0] * w), py = y + (int) (s[1] * h), r = 1 + (int) (s[2] * w / 110);
            if (snow) {
                g.fill(px - r, py - r / 2, px + r, py + r / 2 + 1, 0xE0FFFFFF);
                g.fill(px - r / 2, py - r, px + r / 2 + 1, py + r, 0xC0EAF6FF);
            } else {
                g.fill(px, py, px + r, py + r * 2, 0x80BFDFFF);
                g.fill(px, py, px + 1, py + 1, 0xE0FFFFFF);
            }
        }
    }
}
