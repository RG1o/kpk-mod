package ua.kpk;

/** What a screen hosted on the tablet is told about the cursor and the window. */
public final class VirtualMouse {
    public static boolean active;
    /** Cursor in the hosted screen's own GUI coordinates. */
    public static double x, y;
    /** The game's own cursor fields as they were when the hosted screen started running. */
    public static double realX, realY;
    /**
     * While set, the window reports the hosted screen's size. Mods that add their own panels to a menu
     * (Essential) lay them out from the window size, not from the screen size.
     */
    public static boolean sized;
    public static int viewW, viewH;
    /** The tablet display in window GUI coordinates. */
    public static net.minecraft.client.gui.navigation.ScreenRectangle clip;
}
