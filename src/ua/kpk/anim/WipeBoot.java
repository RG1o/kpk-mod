package ua.kpk.anim;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** Tilt to the light, breathe on the muddy glass, wipe it, slap the side, boot. */
public class WipeBoot implements Anim {
    private static final float SECONDS = 3.0f, WIPE_FROM = 0.95f, WIPE_TO = 1.75f, SLAP = 2.35f;

    private static final float CELL = 0.25f;
    private static final int COLS = 32, ROWS = 18; // glass is 8 x 4.5 units from (-4.25, -2.25)

    private static final Hand WINDUP = Hand.of(7.3f, 0.2f, -1.6f, -60, -12, 25).asFree();
    /** Up to the glass, one arc across it and out for the slap, without a stop in between. */
    private static final float[] TIMES = {0.5f, WIPE_FROM, (WIPE_FROM + WIPE_TO) / 2, WIPE_TO, 2.25f};
    private static final Hand[] KEYS = {Hand.RIGHT, wiping(3.2f, -0.6f), wiping(-0.4f, -1.15f), wiping(-4.0f, -0.9f),
            WINDUP};

    /** When the cloth first reaches each cell. */
    private static final float[] CLEANED = new float[COLS * ROWS];

    static {
        for (int i = 0; i < CLEANED.length; i++) {
            float cx = -4.25f + (i % COLS + 0.5f) * CELL, cy = -2.25f + (i / COLS + 0.5f) * CELL;
            float at = WIPE_FROM;
            // palm and forearm: a slanted band from just above the fingers down
            while (at < WIPE_TO && (cy < tipY(at) - 0.5f || Math.abs(cx - tipX(at) - 0.47f * (cy - tipY(at))) > 1.3f)) at += 0.005f;
            CLEANED[i] = at;
        }
    }

    private final boolean snow;

    public WipeBoot() { this(false); }

    /** @param snow the glass is under a layer of snow instead of mud */
    public WipeBoot(boolean snow) { this.snow = snow; }

    public float seconds() { return SECONDS; }

    @Override
    public Pose tablet(float t) {
        if (t < 0.5f) {
            float k = Anim.ramp(t, 0, 0.22f) - Anim.ramp(t, 0.28f, 0.5f);
            return k == 0 ? Pose.REST : new Pose(0, -0.15f * k, -9 * k, 10 * k, -5 * k);
        }
        if (t > SLAP && t < 2.6f) { // jolt
            float u = (t - SLAP) / (2.6f - SLAP);
            float k = (float) (Math.cos(u * Math.PI * 3) * (1 - u) * (1 - u));
            return new Pose(-0.45f * k, 0.12f * k, 0, -5 * k, -4 * k);
        }
        return Pose.REST;
    }

    @Override
    public Hand right(float t) {
        if (t >= SECONDS) return Hand.RIGHT;
        Hand hit = Hand.of(5.7f, 0.5f, -0.7f, -48, -12, 20).asFree();
        if (t < 2.25f) return Hand.spline(t, TIMES, KEYS);
        if (t < SLAP) return Hand.lerp(WINDUP, hit, Anim.ramp(t, 2.25f, SLAP));
        return Hand.lerp(hit, Hand.RIGHT, Anim.ramp(t, 2.45f, 2.9f));
    }

    @Override
    public float screen(float t) {
        if (t >= 2.62f && t < 2.67f) return 0.7f;
        if (t >= 2.73f && t < 2.77f) return 0.4f;
        return Anim.ramp(t, 2.83f, 2.97f);
    }

    @Override
    public void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        if (t >= WIPE_TO) return;
        float shown = Anim.ramp(t, 0.5f, 0.7f); // the dirt catches the light as the tablet levels out
        float fog = Anim.ramp(t, 0.65f, 0.9f);
        for (int i = 0; i < CLEANED.length; i++) {
            if (t >= CLEANED[i]) continue;
            int col = i % COLS, row = i / COLS;
            int x0 = x + col * w / COLS, x1 = x + (col + 1) * w / COLS;
            int y0 = y + row * h / ROWS, y1 = y + (row + 1) * h / ROWS;
            // coarse blotches plus fine grain
            int blot = noise(col / 4, row / 4), grain = noise(col, row);
            int alpha = (int) (shown * Math.min(245, 90 + blot / 2 + grain / 5));
            if (alpha > 3) g.fill(x0, y0, x1, y1, alpha << 24 | (snow ? grain > 170 ? 0xFFFFFF : 0xD8E8F4 : grain > 170 ? 0x6B5334 : 0x4A3822));
            float dx = (col - 15.5f) / 12, dy = (row - 8.5f) / 7;
            int mist = (int) (110 * fog * Math.max(0, 1 - dx * dx - dy * dy));
            if (mist > 3) g.fill(x0, y0, x1, y1, mist << 24 | 0xDDE6E8);
        }
    }

    @Override
    public List<Cue> sounds() {
        return List.of(
                new Cue(0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.2f),
                new Cue(0.65f, SoundEvents.PLAYER_BREATH, 1.1f),
                new Cue(WIPE_FROM, SoundEvents.BRUSH_GENERIC, 1.3f),
                new Cue(SLAP, SoundEvents.PLAYER_ATTACK_WEAK, 0.8f),
                new Cue(2.62f, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7f),
                new Cue(2.85f, SoundEvents.NOTE_BLOCK_BIT.value(), 1.4f));
    }

    /** Right arm (the sleeve does the wiping), fingertips at (x, y) on the glass. */
    private static Hand wiping(float x, float y) {
        double roll = Math.toRadians(-25);
        return Hand.of(x - 0.84f * (float) Math.sin(roll), y + 0.84f * (float) Math.cos(roll), -1.3f, -25, -12, 15)
                .asFree();
    }

    private static float tipX(float t) {
        return Hand.spline(t, TIMES, KEYS).x() + 0.84f * (float) Math.sin(Math.toRadians(-25));
    }

    private static float tipY(float t) {
        return Hand.spline(t, TIMES, KEYS).y() - 0.84f * (float) Math.cos(Math.toRadians(-25));
    }

    private static int noise(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        return ((n ^ n >>> 13) * 1274126177 >>> 24);
    }
}
