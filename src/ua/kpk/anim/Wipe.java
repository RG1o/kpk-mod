package ua.kpk.anim;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;

import java.util.List;
import java.util.Random;

/** The right hand wipes with a sleeve the dusty glass in three strokes, then the display comes on. */
public class Wipe implements Anim {
    private static final float FETCH = 0.3f, START = 0.6f, STROKE = 0.8f, DONE = START + STROKE, END = DONE + 0.8f;
    private static final float ROLL = -25, PITCH = -12;
    private static final Hand BELOW = Hand.of(5.5f, 7, -1.3f, ROLL, PITCH, 0);
    /** Down for the sleeve, one arc across the glass, and back. The cloth centre goes right to left. */
    private static final float[] TIMES = {0, FETCH, START, START + STROKE / 2, DONE, DONE + 0.4f, END};
    private static final Hand[] KEYS = {Hand.RIGHT, BELOW, wiping(3.2f, -0.6f), wiping(-0.4f, -1.15f),
            wiping(-4.0f, -0.9f), BELOW, Hand.RIGHT};

    private static final int COLS = 40, ROWS = 24;
    private static final float[] DUST = new float[COLS * ROWS];
    /** Smudges and specks: x, y (0..1 of the glass), radius (tablet units), alpha, time wiped. */
    private static final float[][] DIRT = new float[60][];

    static {
        Random random = new Random(7);
        for (int i = 0; i < DUST.length; i++) {
            DUST[i] = wiped((i % COLS + 0.5f) / COLS, (i / COLS + 0.5f) / ROWS);
        }
        for (int i = 0; i < DIRT.length; i++) {
            boolean smudge = i < 9;
            float u = random.nextFloat(), v = random.nextFloat();
            float radius = smudge ? 0.3f + 0.4f * random.nextFloat() : 0.03f + 0.04f * random.nextFloat();
            DIRT[i] = new float[]{u, v, radius, smudge ? 26 : 120, wiped(u, v)};
        }
    }

    public float seconds() { return END; }

    public Hand right(float t) { return Hand.spline(t, TIMES, KEYS); }

    public float screen(float t) { return Anim.ramp(t, DONE, END); }

    public void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        for (int i = 0; i < DUST.length; i++) {
            int alpha = alpha(34 + (i * 37 % 11), DUST[i], t);
            if (alpha == 0) continue;
            int col = i % COLS, row = i / COLS;
            g.fill(x + col * w / COLS, y + row * h / ROWS, x + (col + 1) * w / COLS, y + (row + 1) * h / ROWS,
                    alpha << 24 | 0x8A8470);
        }
        for (float[] d : DIRT) {
            int alpha = alpha((int) d[3], d[4], t);
            if (alpha == 0) continue;
            int cx = x + Math.round(d[0] * w), cy = y + Math.round(d[1] * h);
            int r = Math.max(1, Math.round(d[2] * w / 8));
            // three stacked rectangles make a rounded blot
            for (int k = 1; k <= 3; k++) {
                int rx = Math.max(1, r * (4 - k) / 2), ry = Math.max(1, r * k / 3);
                g.fill(cx - rx, cy - ry, cx + rx, cy + ry, alpha << 24 | 0xA8A490);
            }
        }
    }

    public List<Cue> sounds() {
        return List.of(
                new Cue(FETCH, SoundEvents.WOOL_PLACE, 1.3f),
                new Cue(START, SoundEvents.BRUSH_GENERIC, 1.3f),
                new Cue(DONE + 0.4f, SoundEvents.WOOL_HIT, 0.9f));
    }

    private static int alpha(int full, float wipedAt, float t) {
        return Math.round(full * (1 - Anim.ramp(t, wipedAt, wipedAt + 0.06f)));
    }

    /** The hand that holds the cloth at (x, y): the pivot sits 0.62 units behind the cloth along the fingers. */
    private static Hand wiping(float x, float y) {
        double roll = Math.toRadians(ROLL);
        return Hand.of(x - 0.62f * (float) Math.sin(roll), y + 0.62f * (float) Math.cos(roll), -1.3f, ROLL, PITCH, 0);
    }

    /** Cloth centre under the hand at time t. */
    private static float[] cloth(float t) {
        Hand hand = Hand.spline(t, TIMES, KEYS);
        double roll = Math.toRadians(ROLL);
        return new float[]{hand.x() + 0.62f * (float) Math.sin(roll), hand.y() - 0.62f * (float) Math.cos(roll)};
    }

    /** When the cloth first covers the point (u, v) of the glass; corners it misses clear with the last stroke. */
    static float wiped(float u, float v) {
        float px = -4.25f + 8 * u, py = -2.25f + 4.5f * v;
        for (float t = START; t < DONE; t += 0.01f) {
            float[] c = cloth(t);
            // the open palm and the forearm below it: a slanted band from just above the hand to the bottom
            float dx = px - (c[0] + 0.47f * (py - c[1]));
            if (py > c[1] - 1.4f && Math.abs(dx) < 1.3f) return t;
        }
        return DONE;
    }
}
