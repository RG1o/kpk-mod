package ua.kpk.anim;

/**
 * One arm. Coordinates are tablet units: x right, y down, negative z towards the viewer.
 * (x, y, z) is the pivot near the hand; the fingertips are 0.84 units from it towards local -y and the arm
 * continues towards local +y (down on screen at roll 0). Box width and depth are 1.68 units.
 * Positive roll turns clockwise on screen (the fingertips move right, the shoulder moves left).
 * Rotations are applied roll (Z), then pitch (X), then yaw (Y), in degrees.
 * cloth: a wiping cloth is held under the fingers. free: the arm is placed relative to the view
 * instead of following the tablet's Pose.
 */
public record Hand(float x, float y, float z, float roll, float pitch, float yaw,
                   boolean visible, boolean cloth, boolean free) {
    public static final Hand LEFT = new Hand(-5.8f, 0.35f, -0.7f, 9, -12, -20, true, false, false);
    public static final Hand RIGHT = new Hand(5.8f, 0.35f, -0.7f, -9, -12, 20, true, false, false);
    public static final Hand HIDDEN = new Hand(0, 0, 0, 0, 0, 0, false, false, false);

    public static Hand of(float x, float y, float z, float roll, float pitch, float yaw) {
        return new Hand(x, y, z, roll, pitch, yaw, true, false, false);
    }

    public Hand withCloth() {
        return new Hand(x, y, z, roll, pitch, yaw, visible, true, free);
    }

    public Hand asFree() {
        return new Hand(x, y, z, roll, pitch, yaw, visible, cloth, true);
    }

    /** Linear blend of position and rotation; flags come from {@code to} once t >= 0.5. */
    public static Hand lerp(Hand from, Hand to, float t) {
        Hand f = t < 0.5f ? from : to;
        return new Hand(mix(from.x, to.x, t), mix(from.y, to.y, t), mix(from.z, to.z, t), mix(from.roll, to.roll, t),
                mix(from.pitch, to.pitch, t), mix(from.yaw, to.yaw, t), f.visible, f.cloth, f.free);
    }

    /**
     * One flowing movement through the keys: the hand keeps its speed as it passes them (a Catmull-Rom curve), and
     * only starts and ends at rest.
     */
    public static Hand spline(float t, float[] times, Hand[] keys) {
        int last = keys.length - 1;
        if (t <= times[0]) return keys[0];
        if (t >= times[last]) return keys[last];
        int i = 0;
        while (t >= times[i + 1]) i++;
        float span = times[i + 1] - times[i], k = (t - times[i]) / span;
        float[] v = new float[6];
        for (int axis = 0; axis < 6; axis++) {
            float a = keys[i].get(axis), b = keys[i + 1].get(axis);
            float in = i == 0 ? 0 : (b - keys[i - 1].get(axis)) / (times[i + 1] - times[i - 1]) * span;
            float out = i + 1 == last ? 0 : (keys[i + 2].get(axis) - a) / (times[i + 2] - times[i]) * span;
            float k2 = k * k, k3 = k2 * k;
            v[axis] = (2 * k3 - 3 * k2 + 1) * a + (k3 - 2 * k2 + k) * in + (-2 * k3 + 3 * k2) * b + (k3 - k2) * out;
        }
        Hand f = k < 0.5f ? keys[i] : keys[i + 1];
        return new Hand(v[0], v[1], v[2], v[3], v[4], v[5], f.visible, f.cloth, f.free);
    }

    private float get(int axis) {
        return switch (axis) {
            case 0 -> x;
            case 1 -> y;
            case 2 -> z;
            case 3 -> roll;
            case 4 -> pitch;
            default -> yaw;
        };
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
