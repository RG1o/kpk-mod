package ua.kpk.anim;

/** Offset of the tablet from its rest place: x right, y down (tablet units), rotations in degrees. */
public record Pose(float x, float y, float pitch, float yaw, float roll) {
    public static final Pose REST = new Pose(0, 0, 0, 0, 0);
}
