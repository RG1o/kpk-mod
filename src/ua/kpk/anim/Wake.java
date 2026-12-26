package ua.kpk.anim;

/** The ordinary case: the display just fades on. */
public class Wake implements Anim {
    public float seconds() { return 0.25f; }

    public float screen(float t) { return t / seconds(); }
}
