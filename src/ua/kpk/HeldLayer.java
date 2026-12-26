package ua.kpk;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** The tablet in another player's hands (and your own in third person). */
public class HeldLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public static final Set<UUID> OTHERS = new HashSet<>();
    /** Other players going through their backpacks. */
    public static final Set<UUID> BAGS = new HashSet<>();

    private static final java.util.Map<UUID, Long> SINCE = new java.util.HashMap<>();
    private static final long DRAW_MILLIS = 700;
    /** Players putting the tablet back: the draw runs backwards from this virtual start. */
    private static final java.util.Map<UUID, Long> AWAY = new java.util.HashMap<>();

    /** 0 = hand in the pocket, 1 = tablet held in front of the chest. */
    public static float raised(AvatarRenderState state) {
        float p = progress(state);
        return ua.kpk.anim.Anim.ramp(p, 0.5f, 1); // a beat with the hand in the pocket first
    }

    /** 0..1 over the whole draw, including reaching for the pocket. */
    public static float progress(AvatarRenderState state) {
        Entity entity = Minecraft.getInstance().level.getEntity(state.id);
        Long away = AWAY.get(entity.getUUID());
        if (away != null) return Math.max(0, 1 - (System.currentTimeMillis() - away) / (float) DRAW_MILLIS);
        long since = SINCE.computeIfAbsent(entity.getUUID(), id -> System.currentTimeMillis());
        return Math.min(1, (System.currentTimeMillis() - since) / (float) DRAW_MILLIS);
    }

    public HeldLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** Whether this player is going through the backpack. */
    public static boolean digging(AvatarRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Entity entity = mc.level.getEntity(state.id);
        return entity != null && digging(entity);
    }

    static boolean digging(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player) return Config.get().showOthers && BAGS.contains(entity.getUUID());
        if (!Config.get().backpack) return false;
        var screen = mc.gui.screen();
        return screen instanceof BagScreen || screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
    }

    private static final long SWING_MILLIS = 800;
    /** Per player: how far the backpack has come off the shoulder, and when that was last moved on. */
    private static final java.util.Map<UUID, float[]> SWING = new java.util.HashMap<>();
    private static final java.util.Map<UUID, Long> SWUNG = new java.util.HashMap<>();

    public static float swing(AvatarRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0;
        Entity entity = mc.level.getEntity(state.id);
        return entity == null ? 0 : swing(entity);
    }

    /**
     * 0 = the backpack is on the back (not drawn), 1 = held in front. It goes back the same way it came. Also asked
     * every tick, so that a player nobody is looking at does not keep an old position.
     */
    static float swing(Entity entity) {
        boolean out = digging(entity);
        UUID id = entity.getUUID();
        float[] value = SWING.get(id);
        if (value == null && !out) return 0;
        long now = System.currentTimeMillis();
        if (value == null) SWING.put(id, value = new float[1]);
        float step = (now - SWUNG.getOrDefault(id, now)) / (float) SWING_MILLIS;
        SWUNG.put(id, now);
        value[0] = Math.max(0, Math.min(1, value[0] + (out ? step : -step)));
        if (!out && (value[0] == 0 || !Config.get().putAwayAnimation)) {
            SWING.remove(id);
            SWUNG.remove(id);
            return 0;
        }
        return value[0];
    }

    /** How far into the backpack pose the player's own figure is, 0..1. */
    public static float posing(Entity entity) {
        if (entity != Minecraft.getInstance().player || !digging(entity)) return 0;
        return ua.kpk.anim.Anim.ramp(swing(entity), 0.15f, 0.8f);
    }

    public static boolean holds(AvatarRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Entity entity = mc.level.getEntity(state.id);
        return entity != null && holds(entity);
    }

    /**
     * Also asked every tick about the player: in first person they are not drawn, and putting the tablet away would
     * go unnoticed, so the next draw seen from outside would start with it already in the hands.
     */
    static boolean holds(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        boolean holding = entity == mc.player ? mc.gui.screen() instanceof TabletScreen
                : Config.get().showOthers && OTHERS.contains(entity.getUUID());
        UUID id = entity.getUUID();
        long now = System.currentTimeMillis();
        if (holding) {
            // taken out again halfway: carry on from where the hand is
            Long away = AWAY.remove(id);
            if (away != null) SINCE.put(id, now - Math.max(0, DRAW_MILLIS - (now - away)));
            SINCE.putIfAbsent(id, now);
            return true;
        }
        Long since = SINCE.get(id);
        if (since == null) return false;
        if (!Config.get().putAwayAnimation) {
            SINCE.remove(id);
            EmfCompat.release(entity);
            return false;
        }
        long away = AWAY.computeIfAbsent(id, key -> now - Math.max(0, DRAW_MILLIS - (now - since)));
        if (now - away < DRAW_MILLIS) return true;
        SINCE.remove(id);
        AWAY.remove(id);
        EmfCompat.release(entity);
        return false;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        if (state.isInvisible) return;
        if (!holds(state)) {
            float p = swing(state);
            // gone the moment it is over the shoulder, on the way back as well
            if (p > 0.16f) {
                float k = ua.kpk.anim.Anim.ramp(p, 0.15f, 0.8f), j = 1 - k;
                pose.pushPose();
                // off the back, round the left shoulder (+x), to the front
                // held out before the chest, turned sideways: the picture towards the right hand, the straps to the left
                pose.translate(j * j * 0.16f + 2 * k * j * 0.8f + k * k * 0.22f,
                        j * j * 0.35f + 2 * k * j * 0.25f + k * k * 0.66f,
                        j * j * 0.3f + 2 * k * j * 0.05f - k * k * 0.48f);
                pose.rotateDegrees(Axis.YP, 180 - 90 * k);
                pose.scale(0.074f, 0.074f, 0.074f);
                TabletRenderer.submitBackpack(pose, collector, light);
                pose.popPose();
            }
            return;
        }
        pose.pushPose();
        // model space: y down, the player looks towards -z
        // out of the pouch on the right hip (-x is the player's right), then level in front of the stomach
        float up = raised(state);
        if (progress(state) < 0.25f) {
            pose.popPose();
            return;
        }
        pose.translate(-0.36f * (1 - up), 0.74f - 0.08f * up, -0.02f - 0.43f * up);
        pose.rotateDegrees(Axis.YP, 90 * (1 - up));
        pose.rotateDegrees(Axis.ZP, 90 * (1 - up));
        pose.rotateDegrees(Axis.XP, 68 * up); // nearly level, the display looking up at the holder
        pose.rotateDegrees(Axis.YP, 180); // display towards the holder
        float unit = 0.067f;
        pose.scale(unit, unit, unit);
        TabletRenderer.submitModel(pose, collector, light);
        pose.popPose();
    }
}
