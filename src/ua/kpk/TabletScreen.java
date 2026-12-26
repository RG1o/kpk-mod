package ua.kpk;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLMouse;
import ua.kpk.anim.*;
import ua.kpk.mixin.MouseHandlerAccessor;

import java.util.List;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.joml.Matrix3x2f;
import ua.kpk.mixin.GuiGraphicsAccessor;

/** The tablet in the player's hands; the map mod's screen is drawn and driven inside its display. */
public class TabletScreen extends Screen {
    private static final float CLOSE_SECONDS = 0.7f;

    /** Animation time source and drawn-frame counter; the capture harness replaces the clock. */
    public static java.util.function.LongSupplier clock = System::nanoTime;
    public static int frames;
    /** When set, plays these segments instead of the usual choice (capture harness). */
    public static List<Anim> forced;
    /** False until the tablet has been switched on once on the current server. */
    static boolean booted;

    private final Screen root;
    private Screen inner;
    private boolean swapping;
    private final List<Anim> sequence;
    private final Anim draw = new PocketDraw();
    private long openedAt, closingAt;
    private static final long OUTSIDE_DELAY = 500_000_000L;
    private float cuesPlayed = -1;
    private final Weather weather = new Weather();
    private final WeatherWipe weatherWipe = new WeatherWipe();
    private long wipeAt;
    private float wipeCues = -1;
    /** Shift from the screen centre: in third person the tablet steps aside so the player model is visible. */
    private float shiftX, shiftY;
    private boolean aside;
    private boolean forwarding;
    // tablet unit in GUI pixels and the placement of the embedded screen
    private float unit, mapScale, mapX, mapY;
    private int viewW, viewH;
    private int glassX, glassY, glassW, glassH;

    TabletScreen(Screen inner) {
        super(Component.literal("KPK"));
        this.inner = inner;
        this.root = inner;
        this.sequence = forced != null ? forced : choose();
    }

    private List<Anim> choose() {
        // wiping happens only in rain or snow under the open sky; otherwise the display just comes on
        Config config = Config.get();
        var list = new java.util.ArrayList<Anim>();
        if (config.drawAnimation) list.add(draw);
        Minecraft mc = Minecraft.getInstance();
        if (!booted && config.wipeAnimation && Weather.falling(mc)) list.add(new WipeBoot(Weather.snowing(mc)));
        else if (config.bootAnimation) list.add(booted ? new Wake() : new FirstBoot());
        booted = true;
        return list;
    }

    Screen root() {
        return root;
    }

    /** Shows another screen (waypoint editor, game menu, options) on the display. */
    void host(Screen next) {
        if (inner != null) inner.removed();
        inner = next;
        if (next != null) next.added();
        swapping = true; // Gui.setScreen is about to call removed()/added()/init() on us again
    }

    Screen inner() {
        return inner;
    }

    boolean forwarding() {
        return forwarding;
    }

    @Override
    protected void init() {
        keepOwnSize();
        layout();
        swapping = false;
        if (inner != null) forward(() -> initInner());
    }

    /** Lays out the hosted screen and puts its widgets in the middle of the display. */
    private void initInner() {
        contentW = contentH = 0;
        layout(); // canvas size depends on what is hosted
        sized(() -> inner.init(viewW, viewH));
        if (inner instanceof PauseScreen && measure()) {
            // other mods add rows and buttons of their own: lay the menu out again on a canvas that holds them all
            layout();
            sized(() -> inner.init(viewW, viewH));
        }
        if (KpkClient.isMap(inner)) return;
        int top = Integer.MAX_VALUE, bottom = Integer.MIN_VALUE;
        for (var child : inner.children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w) {
                int[] e = extent(w);
                top = Math.min(top, e[0]);
                bottom = Math.max(bottom, e[1]);
            }
        }
        // only menus whose widgets all fit: lists and the like already fill their canvas
        if (inner instanceof PauseScreen && bottom > top) {
            mapY += (viewH - top - bottom) / 2f * mapScale;
            centreColumn();
        }
    }

    /** Other mods push the game menu's buttons aside: put their column back in the middle of the display. */
    private void centreColumn() {
        net.minecraft.client.gui.components.AbstractWidget widest = null;
        for (var child : inner.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.visible && w.getX() > 0
                    && !w.getMessage().getString().startsWith("<") && (widest == null || w.getWidth() > widest.getWidth()))
                widest = w;
        if (widest != null) mapX += (viewW / 2f - widest.getX() - widest.getWidth() / 2f) * mapScale;
    }

    /**
     * Top and bottom of everything a widget puts on screen. Servers draw banners with their own font glyphs that hang
     * far outside the button carrying them; the menu has to move up to show them.
     */
    private int[] extent(net.minecraft.client.gui.components.AbstractWidget w) {
        int top = w.getY(), bottom = top + w.getHeight();
        var message = w.getMessage();
        var drawn = font.prepareText(message.getVisualOrderText(), w.getX() + (w.getWidth() - font.width(message)) / 2f,
                w.getY() + (w.getHeight() - 9) / 2 + 1, -1, false, false, 0).bounds();
        if (drawn != null && w.visible) {
            top = Math.min(top, drawn.top());
            bottom = Math.max(bottom, drawn.bottom());
        }
        return new int[]{top, bottom};
    }

    /** How far a canvas of at least {@code need} units can be enlarged: in half steps, which keep the pixel font even. */
    private static double fit(double pixels, int need) {
        double zoom = pixels / need;
        return zoom >= 1 ? Math.floor(zoom * 2) / 2 : zoom;
    }

    /** What the game menu's buttons need, when that is more than its canvas. */
    private int contentW, contentH;

    private boolean measure() {
        int top = viewH, bottom = 0, right = 0;
        for (var child : inner.children()) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget w) || !w.visible || w.getX() < 0) continue;
            int[] e = extent(w);
            top = Math.min(top, e[0]);
            bottom = Math.max(bottom, e[1]);
            right = Math.max(right, w.getX() + w.getWidth());
        }
        contentH = bottom - top + 16 > viewH ? bottom - top + 16 : 0;
        contentW = right + 4 > viewW ? right + 40 : 0;
        return contentW > 0 || contentH > 0;
    }

    private void layout() {
        aside = !minecraft.options.getCameraType().isFirstPerson();
        unit = Math.min(width / 18f, height / 10.2f) * 1.51f * (aside ? 0.55f : 1) * Config.get().size / 100f;
        shiftX = aside ? width * 0.27f : 0.25f * unit;
        shiftY = aside ? height * 0.14f : 0;
        glassW = Math.round(8 * unit);
        glassH = Math.round(4.5f * unit);
        glassX = Math.round(width / 2f + shiftX - 4.25f * unit);
        glassY = Math.round(height / 2f + shiftY - 2.25f * unit);
        viewW = width;
        viewH = height;
        // Essential's own screens draw from the real window size: like maps they keep it and are scaled onto the display
        if (inner != null && !KpkClient.isMap(inner) && !Essential.owns(inner)) {
            double guiScale = minecraft.getWindow().getGuiScale();
            // the canvas never gets smaller than what the screen on it needs: vanilla screens are made for 320 x 240,
            // the game menu gets by on less and so looks bigger, and Essential's skin preview wants it wide
            int needW = 320, needH = 240;
            // other mods' own screens (video settings and the like) are laid out for more room than vanilla ones
            if (!inner.getClass().getName().startsWith("net.minecraft.")) {
                needW = 480;
                needH = 270;
            }
            if (inner instanceof PauseScreen) {
                needH = 180;
                if (Essential.LOADED) needW = 370;
            }
            needW = Math.max(needW, contentW);
            needH = Math.max(needH, contentH);
            double zoom = Math.min(fit(glassW * guiScale, needW), fit(glassH * guiScale, needH));
            viewW = (int) Math.round(glassW * guiScale / zoom);
            viewH = (int) Math.round(glassH * guiScale / zoom);
        }
        if (Essential.owns(inner)) {
            // Essential picks its own, finer GUI scale for its screens; give them that room or their edges are cut off
            var window = minecraft.getWindow();
            viewW = (window.getWidth() + essentialScale() - 1) / essentialScale();
            viewH = (window.getHeight() + essentialScale() - 1) / essentialScale();
        }
        mapScale = Math.min(glassW / (float) viewW, glassH / (float) viewH);
        if (inner != null) {
            var w = minecraft.getWindow();
            KpkClient.LOG.info("[diag] layout {} window {}x{} gui {}x{} scale {} view {}x{} glass {},{} {}x{}",
                    inner.getClass().getName(), w.getScreenWidth(), w.getScreenHeight(), width, height, w.getGuiScale(),
                    viewW, viewH, glassX, glassY, glassW, glassH);
        }
        mapX = glassX + (glassW - viewW * mapScale) / 2;
        mapY = glassY + (glassH - viewH * mapScale) / 2;
    }

    @Override
    public void added() {
        super.added();
        if (swapping) return;
        KpkClient.setSession(this);
        if (openedAt == 0) {
            // seen from outside, the character gets the tablet out first: the large one waits for them
            boolean outside = !minecraft.options.getCameraType().isFirstPerson();
            openedAt = clock.getAsLong() + (outside && Config.get().drawAnimation ? OUTSIDE_DELAY : 0);
            weather.wet = 0; // drops land one by one once the tablet is out
        }
        if (inner != null) inner.added();
    }

    void startClosing() {
        if (closingAt != 0) return;
        closingAt = clock.getAsLong();
        if (!Config.get().putAwayAnimation) closingAt -= (long) (CLOSE_SECONDS * 1.0e9);
        play(new Anim.Cue(0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f));
    }

    private void play(Anim.Cue cue) {
        if (!Config.get().sounds) return;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(cue.sound(), cue.pitch()));
    }

    private static float seconds(long since) {
        return (clock.getAsLong() - since) / 1.0e9f;
    }

    private float length() {
        float total = 0;
        for (Anim anim : sequence) total += anim.seconds();
        return total;
    }

    private boolean ready() {
        return closingAt == 0 && seconds(openedAt) >= length();
    }

    /** The segment playing now and the time inside it. */
    private record Now(Anim anim, float t) {}

    private Now now() {
        float t = seconds(openedAt);
        for (Anim anim : sequence) {
            if (t < anim.seconds()) return new Now(anim, t);
            t -= anim.seconds();
        }
        return null;
    }

    private void playCues() {
        float t = seconds(openedAt), start = 0;
        for (Anim anim : sequence) {
            for (Anim.Cue cue : anim.sounds()) {
                float at = start + cue.at();
                if (at <= t && at > cuesPlayed) play(cue);
            }
            start += anim.seconds();
        }
        cuesPlayed = t;
    }

    /** Runs with the window reporting the hosted screen's size; only for drawing, layout and ticking. */
    /** Where the wardrobe button under the player was last drawn: left, top, size. */
    private int[] wardrobe;

    private boolean onWardrobe(double x, double y) {
        return ready() && inner instanceof PauseScreen && Essential.skinHidden && wardrobe != null
                && x >= wardrobe[0] && x < wardrobe[0] + wardrobe[2] && y >= wardrobe[1] && y < wardrobe[1] + wardrobe[2];
    }

    /** The player in the room left of the game menu, with the wardrobe button underneath, as Essential has it. */
    private void drawSkin(GuiGraphicsExtractor graphics, Screen menu, int mouseX, int mouseY) {
        // the menu's own column starts at its widest button; Essential's hidden stand-ins must not count
        net.minecraft.client.gui.components.AbstractWidget widest = null;
        for (var child : menu.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.visible && w.getX() > 0
                    && !w.getMessage().getString().startsWith("<") && (widest == null || w.getWidth() > widest.getWidth()))
                widest = w;
        if (widest == null) return;
        int left = widest.getX(), right = left + widest.getWidth(), top = viewH, bottom = 0;
        for (var child : menu.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.visible && w.getX() >= left
                    && w.getX() + w.getWidth() <= right && !w.getMessage().getString().startsWith("<")) {
                top = Math.min(top, w.getY());
                bottom = Math.max(bottom, w.getY() + w.getHeight());
            }
        wardrobe = null;
        if (minecraft.player == null || left < 40 || bottom <= top) return;
        int room = Math.min(left - 4, 110); // right next to the buttons, as in Essential
        int bx = left - 4 - room / 2 - 10, by = bottom - 20;
        // Essential's "new" flag follows its own stand-in widget: put that where the button is
        for (var child : menu.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w
                    && w.getMessage().getString().equals("<essential_wardrobe_2>")) {
                w.setX(bx);
                w.setY(by);
            }
        wardrobe = new int[]{Math.round(mapX + bx * mapScale), Math.round(mapY + by * mapScale), Math.round(20 * mapScale)};
        int x0 = Math.round(mapX + (left - 4 - room) * mapScale), x1 = Math.round(mapX + (left - 4) * mapScale);
        int y0 = Math.round(mapY + top * mapScale), y1 = Math.round(mapY + (by - 4) * mapScale);
        int size = Math.min(Math.round((y1 - y0) / 2.9f), Math.round((x1 - x0) * 0.6f));
        graphics.enableScissor(glassX, glassY, glassX + glassW, glassY + glassH);
        net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
                graphics, x0, y0, x1, y1, size, 0.0625f, mouseX, mouseY, minecraft.player);
        graphics.pose().pushMatrix();
        graphics.pose().mul(new Matrix3x2f().translate(mapX, mapY).scale(mapScale));
        drawSquare(graphics, "wardrobe", bx, by, 20, 20, onWardrobe(mouseX, mouseY));
        graphics.pose().popMatrix();
        graphics.disableScissor();
        if (onWardrobe(mouseX, mouseY))
            graphics.setTooltipForNextFrame(font, Component.translatable("kpk.essential.wardrobe"), mouseX, mouseY);
    }

    /** Essential's look: a flat dark square, lighter under the cursor, with its own picture in the middle. */
    private static void drawSquare(GuiGraphicsExtractor graphics, String name, int x, int y, int width, int height, boolean over) {
        graphics.fill(x, y, x + width, y + height, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, over ? 0xFF474747 : 0xFF323232);
        var icon = Essential.icon(name);
        if (icon != null) {
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, icon.id(),
                    x + (width - icon.width()) / 2, y + (height - icon.height()) / 2,
                    0, 0, icon.width(), icon.height(), icon.width(), icon.height());
        }
    }

    private void sized(Runnable action) {
        boolean before = VirtualMouse.sized;
        VirtualMouse.viewW = viewW;
        VirtualMouse.viewH = viewH;
        VirtualMouse.sized = true;
        var window = minecraft.getWindow();
        var scale = window.getGuiScale();
        // Essential reads the scale while drawing too: with the player's own, its layout spills over the display
        if (Essential.owns(inner)) window.setGuiScale(essentialScale());
        try {
            action.run();
        } finally {
            keepScale(scale);
            VirtualMouse.sized = before;
        }
    }

    /** Essential's screens set their own GUI scale until they close; on the tablet that would shrink the whole frame. */
    private void keepScale(int scale) {
        var window = minecraft.getWindow();
        if (window.getGuiScale() == scale) return;
        window.setGuiScale(scale);
    }

    private void forward(Runnable run) {
        Runnable action = Essential.owns(inner) ? () -> sized(run) : run;
        boolean before = forwarding, mouseBefore = VirtualMouse.active;
        forwarding = true;
        var window = minecraft.getWindow();
        double[] at = cursor();
        double mx = at[0], my = at[1];
        var fields = (MouseHandlerAccessor) minecraft.mouseHandler;
        double realX = minecraft.mouseHandler.xpos(), realY = minecraft.mouseHandler.ypos();
        if (!mouseBefore) {
            VirtualMouse.realX = realX;
            VirtualMouse.realY = realY;
            VirtualMouse.x = (mx - mapX) / mapScale;
            VirtualMouse.y = (my - mapY) / mapScale;
            VirtualMouse.active = true;
        }
        var scale = window.getGuiScale();
        try {
            action.run();
        } finally {
            keepScale(scale);
            // Essential saves the cursor it is told and writes it back, which would leave the tablet's coordinates there
            if (!mouseBefore) {
                fields.kpk$setX(realX);
                fields.kpk$setY(realY);
            }
            forwarding = before;
            VirtualMouse.active = mouseBefore;
        }
    }

    /**
     * Where the cursor really is, in GUI pixels. Essential hides hovering by putting a far-off position into the game's
     * cursor fields for a while; taken at face value that threw the cursor into a corner and broke dragging and clicks.
     */
    private double[] cursor() {
        var window = minecraft.getWindow();
        if (!faked()) return new double[]{minecraft.mouseHandler.getScaledXPos(window), minecraft.mouseHandler.getScaledYPos(window)};
        var x = org.lwjgl.BufferUtils.createFloatBuffer(1);
        var y = org.lwjgl.BufferUtils.createFloatBuffer(1);
        SDLMouse.SDL_GetMouseState(x, y);
        return new double[]{x.get(0) * (double) window.getGuiScaledWidth() / window.getScreenWidth(),
                y.get(0) * (double) window.getGuiScaledHeight() / window.getScreenHeight()};
    }

    private boolean faked() {
        return minecraft.mouseHandler.xpos() < -10_000 || minecraft.mouseHandler.ypos() < -10_000;
    }

    private boolean leftDown() {
        var x = org.lwjgl.BufferUtils.createFloatBuffer(1);
        var y = org.lwjgl.BufferUtils.createFloatBuffer(1);
        return (SDLMouse.SDL_GetMouseState(x, y) & SDLMouse.SDL_BUTTON_LMASK) != 0;
    }

    /** A click made while the position was faked carries the fake one. */
    private MouseButtonEvent real(MouseButtonEvent event) {
        if (event.x() > -1000 && event.y() > -1000) return event;
        double[] at = cursor();
        return new MouseButtonEvent(at[0], at[1], event.buttonInfo());
    }

    /** Keeps the cursor on the display. */
    private void confineCursor() {
        if (!minecraft.isWindowActive() || faked()) return;
        var window = minecraft.getWindow();
        double x = minecraft.mouseHandler.getScaledXPos(window), y = minecraft.mouseHandler.getScaledYPos(window);
        double cx = Math.clamp(x, glassX + 1, glassX + glassW - 2), cy = Math.clamp(y, glassY + 1, glassY + glassH - 2);
        if (cx == x && cy == y) return;
        double rawX = cx * window.getScreenWidth() / width, rawY = cy * window.getScreenHeight() / height;
        SDLMouse.SDL_WarpMouseInWindow(window.handle(), (float) rawX, (float) rawY);
        ((MouseHandlerAccessor) minecraft.mouseHandler).kpk$setX(rawX);
        ((MouseHandlerAccessor) minecraft.mouseHandler).kpk$setY(rawY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        float in = closingAt != 0 ? 1 - seconds(closingAt) / CLOSE_SECONDS : seconds(openedAt) / 0.4f;
        if (!aside) graphics.fill(0, 0, width, height, (int) (110 * Math.clamp(in, 0, 1)) << 24);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        frames++;
        if (closingAt != 0 && seconds(closingAt) >= CLOSE_SECONDS) {
            minecraft.gui.setScreen(null);
            return;
        }
        // not out yet (or closed again before it was): only the character moves
        if (seconds(openedAt) < (closingAt == 0 ? 0 : seconds(closingAt))) return;
        Now now = closingAt == 0 ? now() : null;
        Pose pose = Pose.REST;
        Hand left = Hand.LEFT, right = Hand.RIGHT;
        float screen = 1;
        if (closingAt != 0) { // put away: the draw segment played backwards
            float t = draw.seconds() * Math.clamp(1 - seconds(closingAt) / CLOSE_SECONDS, 0, 1);
            pose = draw.tablet(t);
            left = draw.left(t);
            right = draw.right(t);
            screen = 0;
        } else {
            playCues();
            if (now != null) {
                pose = now.anim().tablet(now.t());
                left = now.anim().left(now.t());
                right = now.anim().right(now.t());
                screen = Math.clamp(now.anim().screen(now.t()), 0, 1);
            }
        }
        WeatherWipe wiping = null;
        float wipeTime = 0;
        if (wipeAt != 0 && closingAt == 0) {
            wipeTime = seconds(wipeAt);
            if (wipeTime >= weatherWipe.seconds()) {
                wipeAt = 0;
                weather.wet = 0;
            } else {
                wiping = weatherWipe;
                left = weatherWipe.left(wipeTime);
                right = weatherWipe.right(wipeTime);
                for (Anim.Cue cue : weatherWipe.sounds()) {
                    if (cue.at() <= wipeTime && cue.at() > wipeCues) play(cue);
                }
                wipeCues = wipeTime;
            }
        }
        if (aside) left = right = Hand.HIDDEN;
        if (ready() && inner != null && KpkClient.isMap(inner)) confineCursor(); // menus leave the cursor free

        var state = ((GuiGraphicsAccessor) graphics).kpk$state();
        graphics.nextStratum();
        state.addPicturesInPictureState(new TabletRenderer.State(width, height, unit, pose, shiftX, shiftY));

        if (Math.abs(pose.x()) + Math.abs(pose.y()) + Math.abs(pose.pitch()) + Math.abs(pose.yaw()) + Math.abs(pose.roll()) < 0.01f) {
            graphics.nextStratum();
            graphics.enableScissor(glassX, glassY, glassX + glassW, glassY + glassH);
            graphics.fill(glassX, glassY, glassX + glassW, glassY + glassH, 0xFF0B0F0C);
            if (screen > 0) {
                if (inner == null || !KpkClient.isMap(inner)) Background.draw(graphics, glassX, glassY, glassW, glassH);
                if (inner != null) {
                    graphics.pose().pushMatrix();
                    graphics.pose().mul(new Matrix3x2f().translate(mapX, mapY).scale(mapScale));
                    int innerX = Math.round((mouseX - mapX) / mapScale);
                    int innerY = Math.round((mouseY - mapY) / mapScale);
                    Screen shown = inner;
                    VirtualMouse.clip = new net.minecraft.client.gui.navigation.ScreenRectangle(glassX, glassY, glassW, glassH);
                    forward(() -> sized(() -> {
                        shown.extractRenderState(graphics, innerX, innerY, delta);
                        if (shown instanceof PauseScreen && Essential.skinHidden) drawSideButtons(graphics, shown, innerX, innerY);
                        // tooltips too, or the game draws them later over the whole window at the wrong place
                        graphics.extractDeferredElements(innerX, innerY, delta);
                    }));
                    graphics.pose().popMatrix();
                    if (shown instanceof PauseScreen) {
                        Essential.hideSkin();
                        if (screen >= 1 && Essential.skinHidden) drawSkin(graphics, shown, mouseX, mouseY);
                    }
                } else {
                    graphics.centeredText(font, Component.translatable("kpk.nomap"), glassX + glassW / 2,
                            glassY + glassH / 2 - 4, 0xFF9FE0A0);
                }
                if (screen < 1) {
                    graphics.nextStratum();
                    graphics.fill(glassX, glassY, glassX + glassW, glassY + glassH,
                            (int) (255 * (1 - screen)) << 24 | 0x0B0F0C);
                }
            }
            if (now != null) {
                graphics.nextStratum();
                now.anim().glass(graphics, glassX, glassY, glassW, glassH, now.t());
            }
            graphics.disableScissor();
        }

        if (weather.wet > 0 && Config.get().weatherDrops) {
            // stuck to the tablet: move with it (the projection is flat, so its rotation is a 2D matrix)
            var turn = new org.joml.Matrix3f()
                    .rotateX((float) Math.toRadians(pose.pitch()))
                    .rotateY((float) Math.toRadians(pose.yaw()))
                    .rotateZ((float) Math.toRadians(pose.roll()));
            float cx = width / 2f + shiftX, cy = height / 2f + shiftY;
            graphics.nextStratum();
            graphics.pose().pushMatrix();
            graphics.pose().mul(new Matrix3x2f().translate(cx + pose.x() * unit, cy + pose.y() * unit)
                    .mul(new Matrix3x2f(turn.m00(), turn.m01(), turn.m10(), turn.m11(), 0, 0))
                    .translate(-cx, -cy));
            weather.draw(graphics, glassX, glassY, glassW, glassH, wiping, wipeTime);
            graphics.pose().popMatrix();
        }

        graphics.nextStratum();
        state.addPicturesInPictureState(new HandsRenderer.State(width, height, unit, pose, left, right, shiftX, shiftY));
    }

    private boolean scaleTouched;
    /** The player's own "GUI scale" option: Essential overwrites it while one of its screens is open. */
    private int homeScale;

    /** Essential resizes every screen to its own scale; the tablet itself stays at the player's. */
    private void keepOwnSize() {
        if (!Essential.owns(inner)) {
            homeScale = minecraft.options.guiScale().get();
            return;
        }
        var window = minecraft.getWindow();
        int own = window.calculateScale(homeScale, minecraft.isEnforceUnicode());
        window.setGuiScale(own);
        width = (window.getWidth() + own - 1) / own;
        height = (window.getHeight() + own - 1) / own;
    }

    /** The GUI scale Essential picks for its own screens: the most that leaves 650 x 360 units, from 1 to 4. */
    private int essentialScale() {
        var window = minecraft.getWindow();
        return Math.min(Math.clamp(window.getWidth() / 650, 1, 4), Math.clamp(window.getHeight() / 360, 1, 4));
    }
    private int drags;

    @Override
    public void tick() {
        // Essential's screens change the GUI scale and may leave it so after closing: put the player's own back, once.
        // Only after them: rebuilding the screen over and over would cut off any slider being dragged
        var window = minecraft.getWindow();
        if (Essential.owns(inner)) {
            scaleTouched = true;
        } else if (scaleTouched || width != window.getGuiScaledWidth()) {
            scaleTouched = false;
            minecraft.resizeGui();
        }
        if (inner != null && closingAt == 0) forward(() -> sized(inner::tick));
        if (ready() && wipeAt == 0) {
            if (Config.get().weatherDrops) weather.tick(minecraft);
            if (weather.wet >= 1 && Config.get().wipeAnimation && Weather.falling(minecraft)) {
                wipeAt = clock.getAsLong();
                wipeCues = -1;
            }
        }
    }

    private static final java.util.Set<String> SIDE = java.util.Set.of("invite_host", "social", "wardrobe", "pictures", "settings");

    /** Essential's side buttons sit on stand-in vanilla widgets: the one under the given point of the menu, or null. */
    private static String sideName(net.minecraft.client.gui.components.AbstractWidget widget) {
        String name = widget.getMessage().getString();
        if (!name.startsWith("<essential_") || !name.endsWith(">")) return null;
        name = name.substring("<essential_".length(), name.length() - 1);
        return SIDE.contains(name) ? name : null;
    }

    private static boolean over(net.minecraft.client.gui.components.AbstractWidget w, double x, double y) {
        return x >= w.getX() && x < w.getX() + w.getWidth() && y >= w.getY() && y < w.getY() + w.getHeight();
    }

    private void drawSideButtons(GuiGraphicsExtractor graphics, Screen menu, int x, int y) {
        for (var child : menu.children()) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget w)) continue;
            String name = sideName(w);
            if (name == null) continue;
            boolean over = over(w, x, y);
            drawSquare(graphics, name, w.getX(), w.getY(), w.getWidth(), w.getHeight(), over);
            if (over) graphics.setTooltipForNextFrame(font, Component.translatable("kpk.essential." + name), x, y);
        }
    }

    private String sideButtonAt(MouseButtonEvent event) {
        if (!Essential.skinHidden || event.button() != InputConstants.MOUSE_BUTTON_LEFT || !(inner instanceof PauseScreen)
                || !onGlass(event.x(), event.y())) return null;
        double x = (event.x() - mapX) / mapScale, y = (event.y() - mapY) / mapScale;
        for (var child : inner.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && sideName(w) != null && over(w, x, y))
                return sideName(w);
        return null;
    }

    private boolean onGlass(double x, double y) {
        return inner != null && ready() && x >= glassX && x < glassX + glassW && y >= glassY && y < glassY + glassH;
    }

    private MouseButtonEvent map(MouseButtonEvent event) {
        return new MouseButtonEvent((event.x() - mapX) / mapScale, (event.y() - mapY) / mapScale, event.buttonInfo());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent pressed, boolean doubleClick) {
        MouseButtonEvent event = real(pressed);
        if (onWardrobe(event.x(), event.y())) {
            play(new Anim.Cue(0, SoundEvents.UI_BUTTON_CLICK.value(), 1));
            forward(Essential::openWardrobe);
            return true;
        }
        String side = sideButtonAt(event);
        if (side != null) {
            play(new Anim.Cue(0, SoundEvents.UI_BUTTON_CLICK.value(), 1));
            forward(() -> Essential.press(side));
            return true;
        }
        if (onGlass(event.x(), event.y())) forward(() -> {
            var mapped = map(event);
            Screen before = inner;
            sized(() -> Essential.click(mapped.x(), mapped.y(), mapped.button(), true));
            // a screen Essential has just opened must not get the same click
            if (minecraft.gui.screen() == this && inner == before) {
                drags = 0;
                boolean taken = inner.mouseClicked(mapped, doubleClick);
                KpkClient.LOG.info("[diag] click {},{} button {} screen {} taken {} focused {}",
                        (int) mapped.x(), (int) mapped.y(), mapped.button(), inner.getClass().getName(), taken, inner.getFocused());
            }
        });
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent pressed) {
        MouseButtonEvent event = real(pressed);
        // some releases arrive with the button still down, which would end the drag of a slider
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && leftDown()) {
            KpkClient.LOG.info("[diag] ignored a release with the button held", new Throwable());
            return true;
        }
        KpkClient.LOG.info("[diag] release after {} drags", drags);
        if (inner != null && ready()) forward(() -> {
            sized(() -> Essential.click(0, 0, 0, false));
            inner.mouseReleased(map(event));
        });
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent pressed, double dx, double dy) {
        MouseButtonEvent event = real(pressed);
        if (inner != null && ready()) forward(() -> {
            if (drags++ % 10 == 0) KpkClient.LOG.info("[diag] drag {} at {} dragging {} focused {}", drags,
                    (int) map(event).x(), inner.isDragging(), inner.getFocused());
            inner.mouseDragged(map(event), dx / mapScale, dy / mapScale);
        });
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (onGlass(x, y)) forward(() -> inner.mouseMoved((x - mapX) / mapScale, (y - mapY) / mapScale));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (onGlass(x, y)) {
            forward(() -> inner.mouseScrolled((x - mapX) / mapScale, (y - mapY) / mapScale, horizontal, vertical));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean typing = inner != null && inner.getFocused() instanceof EditBox;
        // while the settings wait for a new key, every key is theirs
        if (ready() && inner instanceof SettingsScreen settings && settings.capturing()) {
            forward(() -> inner.keyPressed(event));
            return true;
        }
        if (!typing && KpkClient.openKey.matches(event)) {
            startClosing();
            return true;
        }
        if (!typing && minecraft.options.keyTogglePerspective.matches(event)) {
            minecraft.options.setCameraType(minecraft.options.getCameraType().cycle());
            layout();
            if (inner != null) forward(() -> initInner());
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            // Esc on the map (or the game menu) puts the tablet away; the menu needs a second press
            if (!ready() || inner == null || inner == root || inner instanceof PauseScreen) startClosing();
            else forward(() -> inner.keyPressed(event)); // back out of a sub-screen
            return true;
        }
        if (inner != null && ready()) forward(() -> inner.keyPressed(event));
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (inner != null && ready()) forward(() -> inner.keyReleased(event));
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (inner != null && ready()) forward(() -> inner.charTyped(event));
        return true;
    }

    @Override
    public void removed() {
        if (swapping) return;
        KpkClient.setSession(null);
        if (inner != null) inner.removed();
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        if (inner != null && ready()) {
            if (inner instanceof PauseScreen) Background.add(paths);
            else forward(() -> inner.onFilesDrop(paths));
        }
    }

    @Override
    public boolean isPauseScreen() {
        // a paused world holds its animations still: seen from outside, pause only once the tablet is out
        return inner != null && inner.isPauseScreen() && (!aside || ready());
    }
}
