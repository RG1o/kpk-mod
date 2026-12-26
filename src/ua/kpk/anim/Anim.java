package ua.kpk.anim;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvent;

import java.util.List;

/**
 * One segment of the tablet choreography. {@code t} is seconds from the segment start, 0..seconds().
 * Implementations are stateless: every method is a pure function of t, so frames can be skipped or replayed.
 * Every segment ends with the tablet at Pose.REST and the hands at Hand.LEFT / Hand.RIGHT.
 *
 * View: tablet body is x -5.25..5.25, y -3.25..3.25; its glass is x -4.25..3.75, y -2.25..2.25;
 * the visible view is about x -8..8, y -4.5..4.5 (16:9).
 */
public interface Anim {
    float seconds();

    default Pose tablet(float t) { return Pose.REST; }

    default Hand left(float t) { return Hand.LEFT; }

    default Hand right(float t) { return Hand.RIGHT; }

    /** Opacity of the live display (map / menu), 0 = black glass. */
    default float screen(float t) { return 0; }

    /**
     * Draws on the glass rectangle (GUI pixels), above the display content and below the hands.
     * The glass is already filled/dimmed according to screen(t) and drawing is scissored to it.
     * Only meaningful while the tablet is at rest, because the rectangle does not follow the Pose.
     */
    default void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {}

    default List<Cue> sounds() { return List.of(); }

    record Cue(float at, SoundEvent sound, float pitch) {}

    /** Smooth 0..1 ramp of t between a and b. */
    static float ramp(float t, float a, float b) {
        float k = Math.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }
}
