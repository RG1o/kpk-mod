package ua.kpk.anim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** First opening after joining: the right thumb presses power, a retro boot runs, the display comes on. */
public class FirstBoot implements Anim {
    /** Thumb tip resting on the button at about (4.5, 0) on the right bezel. */
    private static final Hand OVER = Hand.of(5.3f, 0.3f, -0.95f, -70, -12, 20);
    private static final Hand DOWN = Hand.of(5.25f, 0.3f, -0.6f, -72, -8, 20);

    /** Virtual canvas of the glass, scaled to the real rectangle. */
    private static final int W = 192, H = 108;

    /** The boot log, translated: kpk.boot.1 to kpk.boot.5. */
    private static final int LINES = 5;
    private static final float FIRST_LINE = 0.65f, LINE_GAP = 0.22f;
    private static final float BAR_FROM = 1.35f, BAR_TO = 2.0f, FADE = 2.1f;

    public float seconds() { return 2.4f; }

    public Pose tablet(float t) {
        float push = Anim.ramp(t, 0.35f, 0.45f) - Anim.ramp(t, 0.5f, 0.65f);
        return new Pose(-0.12f * push, 0, 0, -2 * push, 0);
    }

    public Hand right(float t) {
        if (t < 0.35f) return Hand.lerp(Hand.RIGHT, OVER, Anim.ramp(t, 0, 0.35f));
        if (t < 0.45f) return Hand.lerp(OVER, DOWN, Anim.ramp(t, 0.35f, 0.45f));
        if (t < 0.6f) return Hand.lerp(DOWN, OVER, Anim.ramp(t, 0.48f, 0.6f));
        return Hand.lerp(OVER, Hand.RIGHT, Anim.ramp(t, 0.6f, 0.95f));
    }

    public float screen(float t) { return Anim.ramp(t, FADE, seconds()); }

    public void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        int alpha = Math.round(255 * (1 - screen(t)));
        if (t < 0.5f || alpha < 8) return;
        int bright = alpha << 24 | 0x8CFFB0;
        int dim = alpha << 24 | 0x3F8F5C;
        Font font = Minecraft.getInstance().font;
        float scale = Math.min((float) w / W, (float) h / H);

        g.pose().pushMatrix();
        g.pose().translate(x + (w - W * scale) / 2, y + (h - H * scale) / 2);
        g.pose().scale(scale, scale);

        if (t < FIRST_LINE) {
            // the tube warming up: a line that stretches across the glass
            int half = Math.round((W / 2 - 6) * Anim.ramp(t, 0.5f, FIRST_LINE));
            g.fill(W / 2 - half, H / 2 - 1, W / 2 + half, H / 2 + 1, bright);
        } else {
            for (int i = 0; i < LINES; i++) {
                float at = FIRST_LINE + i * LINE_GAP;
                if (t < at) break;
                // typed out letter by letter
                String line = I18n.get("kpk.boot." + (i + 1));
                int chars = Math.min(line.length(), (int) ((t - at) / 0.18f * line.length()));
                g.text(font, line.substring(0, chars), 8, 8 + i * 13, i == 0 ? bright : dim, false);
            }
        }

        if (t >= BAR_FROM) {
            float done = Anim.ramp(t, BAR_FROM, BAR_TO);
            g.fill(8, 80, W - 8, 90, dim);
            g.fill(9, 81, W - 9, 89, alpha << 24 | 0x04120A);
            int cells = Math.round(done * 29);
            for (int i = 0; i < cells; i++) g.fill(11 + i * 6, 83, 15 + i * 6, 87, bright);
            String label = done < 1 ? Math.round(done * 100) + "%" : I18n.get("kpk.boot.ready");
            g.text(font, label, (W - font.width(label)) / 2, 95, bright, false);
        }
        g.pose().popMatrix();
    }

    public List<Cue> sounds() {
        return List.of(
                new Cue(0.43f, SoundEvents.UI_BUTTON_CLICK.value(), 1.3f),
                new Cue(0.55f, SoundEvents.NOTE_BLOCK_BIT.value(), 0.6f),
                new Cue(FIRST_LINE + LINE_GAP, SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f),
                new Cue(FIRST_LINE + 2 * LINE_GAP, SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f),
                new Cue(FIRST_LINE + 3 * LINE_GAP, SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f),
                new Cue(BAR_TO, SoundEvents.NOTE_BLOCK_BIT.value(), 1.2f),
                new Cue(FADE, SoundEvents.NOTE_BLOCK_BIT.value(), 1.8f));
    }
}
