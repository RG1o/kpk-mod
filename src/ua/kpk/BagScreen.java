package ua.kpk;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import ua.kpk.anim.Anim;
import ua.kpk.anim.Hand;
import ua.kpk.anim.Pose;
import ua.kpk.mixin.GuiGraphicsAccessor;

/**
 * Before the inventory: the backpack is swung round, the left hand takes it by the top, the right one goes in, and
 * the inventory comes out. A click or the inventory key again skips to it.
 */
public class BagScreen extends Screen {
    private static final float SECONDS = 0.5f;
    /** The inventory that came out of the backpack, and when. */
    private static Screen open;
    private static long opened;
    private static long shut;
    private static final float SHUT = 0.3f;

    private final Screen inventory;
    private long since;
    private int cue;

    BagScreen(Screen inventory) {
        super(Component.empty());
        this.inventory = inventory;
    }

    private float seconds() {
        if (since == 0) since = System.nanoTime();
        return (System.nanoTime() - since) / 1.0e9f;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, (int) (200 * Anim.ramp(seconds(), 0, SECONDS)) << 24 | 0x101010);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        float t = seconds();
        play(t);
        draw(graphics, width, height, t, 0);
    }

    /**
     * As in STALKER 2: the bag stands turned as its model says, a fist holding it by the top. The other
     * hand is pushed into it and stays there as long as the inventory is open.
     * {@code t} is the time since the inventory key was pressed.
     */
    private static void draw(GuiGraphicsExtractor graphics, int width, int height, float t, float gone) {
        float unit = Math.min(width / 18f, height / 10.2f) * 0.95f;
        // one smooth glide up, easing in and out, with nothing bobbing afterwards
        float away = Math.max(1 - Anim.ramp(t, 0, 0.45f), gone);
        // the panel comes in the middle of the screen: the bag makes room for it
        float aside = Anim.ramp(t, 0.2f, SECONDS + 0.3f);
        float x = -5f - 2.6f * aside - 4 * away;
        float y = 2.6f + 9 * away;
        // the front, the side with the picture, towards the viewer
        Pose bag = new Pose(x, y, 8, 20 * away, -8 - 20 * away);
        // the left fist takes the top from behind; the arm goes up behind the bag, the fist and a little of the sleeve showing above it
        Hand holding = Hand.of(x - 0.4f, y - 4.7f, 2.6f, 22 + 20 * away, -8, -20).asFree();

        // the right one comes up from below and pushes in under the flap, which stays put and covers the hand
        float in = Anim.ramp(t, 0.24f, SECONDS) * (1 - Anim.ramp(gone, 0, 0.5f));
        float out = 1 - in;
        float enter = 1 - Anim.ramp(t, 0.04f, 0.45f);
        Hand reaching = Hand.of(x + 1 + 1.2f * out + 6 * enter, y - 1.45f + 2 * out + 5 * enter,
                -2.15f - out, -24, -35, 20).asFree();

        var state = ((GuiGraphicsAccessor) graphics).kpk$state();
        graphics.nextStratum();
        state.addPicturesInPictureState(new HandsRenderer.State(width, height, unit, Pose.REST, holding, reaching, 0, 0, bag));
        graphics.nextStratum();
        state.addPicturesInPictureState(new BagRenderer.State(width, height, unit, bag, 0));
        graphics.nextStratum();
    }

    /** Whether the backpack is on the player's view right now, in place of their own hands. */
    public static boolean showing() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var screen = mc.gui.screen();
        if (screen instanceof BagScreen) return true;
        if (!Config.get().backpack || !mc.options.getCameraType().isFirstPerson()) return false;
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen
                || shut != 0 && (System.nanoTime() - shut) / 1.0e9f < SHUT;
    }

    /** Called for every screen once its background is down. */
    public static void behind(Screen screen, GuiGraphicsExtractor graphics) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        boolean inventory = screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
        if (!inventory || mc.player == null || !Config.get().backpack || !mc.options.getCameraType().isFirstPerson()) return;
        // the creative inventory takes over from the survival one: the hand stays where it was
        if (open == null) opened = System.nanoTime();
        open = screen;
        draw(graphics, screen.width, screen.height, SECONDS + (System.nanoTime() - opened) / 1.0e9f, 0);
    }

    /** The inventory is gone: if the player is back in the world, the bag goes down again. */
    static void closed() {
        if (open == null) return;
        if (net.minecraft.client.Minecraft.getInstance().gui.screen() == null) shut = System.nanoTime();
        open = null;
    }

    /** The HUD's part: putting the bag away. */
    static void hud(GuiGraphicsExtractor graphics) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.gui.screen() != null) return;
        closed();
        if (shut == 0 || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        float gone = (System.nanoTime() - shut) / 1.0e9f / SHUT;
        if (gone >= 1) {
            shut = 0;
            return;
        }
        draw(graphics, graphics.guiWidth(), graphics.guiHeight(),
                SECONDS + (System.nanoTime() - opened) / 1.0e9f, Anim.ramp(gone, 0, 1));
    }

    private void play(float t) {
        if (!Config.get().sounds) return;
        if (cue == 0) sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f);
        else if (cue == 1 && t >= 0.32f) sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.3f);
        else return;
        cue++;
    }

    private void sound(SoundEvent sound, float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
    }

    private void finish() {
        seconds();
        opened = since + (long) (SECONDS * 1.0e9);
        // skipped early, the hands finish their movement behind the panel
        open = inventory;
        minecraft.gui.setScreen(inventory);
    }

    @Override
    public void tick() {
        if (seconds() >= SECONDS) finish();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (minecraft.options.keyInventory.matches(event)) {
            finish();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        finish();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
