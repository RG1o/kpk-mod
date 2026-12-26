package ua.kpk.anim;

import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** The right hand pulls the tablet out of the trouser pocket, the left one comes up and grabs it. */
public class PocketDraw implements Anim {
    /** Left hand waiting below the view, placed relative to the view. */
    private static final Hand LEFT_AWAY = Hand.of(-7.5f, 8.5f, -0.7f, 15, -12, -20).asFree();
    /** Left hand just outside the tablet's edge, fingers open, about to grab. */
    private static final Hand LEFT_REACH = Hand.of(-6.4f, 1.2f, -1.3f, 45, -22, -30).asFree();

    public float seconds() { return 0.8f; }

    @Override
    public Pose tablet(float t) {
        if (t >= seconds()) return Pose.REST;
        // up out of the pocket first, then across to the centre
        float up = 1 - Anim.ramp(t, 0, 0.48f);
        float in = 1 - Anim.ramp(t, 0.1f, 0.56f);
        float turn = 1 - Anim.ramp(t, 0.14f, 0.6f);
        // small jolt as the left hand takes hold
        float k = Anim.ramp(t, 0.64f, 0.8f);
        float jolt = 4 * k * (1 - k);
        return new Pose(7 * in - 0.15f * jolt, 11.5f * up + 0.2f * jolt, 35 * turn, -25 * turn, -35 * turn - 1.5f * jolt);
    }

    @Override
    public Hand left(float t) {
        if (t >= seconds()) return Hand.LEFT;
        if (t < 0.6f) return Hand.lerp(LEFT_AWAY, LEFT_REACH, Anim.ramp(t, 0.32f, 0.6f));
        return Hand.lerp(LEFT_REACH, Hand.LEFT, Anim.ramp(t, 0.6f, 0.7f));
    }

    // the right hand stays on the tablet (Hand.RIGHT follows its pose)

    @Override
    public List<Cue> sounds() {
        return List.of(
                new Cue(0.02f, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.2f),
                new Cue(0.66f, SoundEvents.ARMOR_EQUIP_GENERIC.value(), 1.4f));
    }
}
