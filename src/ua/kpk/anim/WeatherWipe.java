package ua.kpk.anim;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The same sleeve strokes while the map stays on; TabletScreen removes the drops where the sleeve passed. */
public class WeatherWipe extends Wipe {
    @Override
    public float screen(float t) { return 1; }

    @Override
    public void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {}

    /** When the point (u, v) of the glass gets wiped. */
    public float clearedAt(float u, float v) { return wiped(u, v); }
}
