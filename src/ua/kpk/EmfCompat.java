package ua.kpk;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.Set;

/**
 * Stops Entity Model Features animating a tablet holder, so resource pack animations don't undo our arms.
 * The whole model is paused: pausing single parts is accepted by the API but nothing reads it in EMF 3.3.8.
 */
public final class EmfCompat {
    private static Method pause;
    private static Set<?> paused;

    /** EMF Compat, when installed, takes just our arm poses and lets the resource pack animate everything else. */
    private static java.lang.reflect.Constructor<?> snapshot;
    private static Method save, clear;

    static {
        if (FabricLoader.getInstance().isModLoaded("emf_compat_core")) {
            try {
                Class<?> pose = Class.forName("strm.emfcompat.core.PoseSnapshot");
                Class<?> manager = Class.forName("strm.emfcompat.core.PoseManager");
                snapshot = pose.getConstructor(net.minecraft.client.model.geom.ModelPart.class, boolean.class);
                save = manager.getMethod("savePoses", java.util.UUID.class, String.class, pose, pose);
                clear = manager.getMethod("clearPoses", java.util.UUID.class, String.class);
                // the draw is animated here frame by frame: its smoothing would only lag behind
                Class.forName("strm.emfcompat.core.PoseInterpolator").getMethod("excludeSource", String.class).invoke(null, "kpk");
            } catch (ReflectiveOperationException e) {
                KpkClient.LOG.warn("EMF Compat is present but its API did not match", e);
                save = null;
            }
        }
        if (FabricLoader.getInstance().isModLoaded("entity_model_features")) {
            try {
                Class<?> entity = Class.forName("traben.entity_model_features.utils.EMFEntity");
                pause = Class.forName("traben.entity_model_features.EMFAnimationApi")
                        .getMethod("pauseAllCustomAnimationsForEntity", entity);
                paused = (Set<?>) Class.forName("traben.entity_model_features.utils.EMFAnimationPauseHandler")
                        .getField("entitiesPaused").get(null);
            } catch (ReflectiveOperationException e) {
                KpkClient.LOG.warn("Entity Model Features is present but its API did not match", e);
            }
        }
    }

    /** Players whose arms are posed for the backpack, until they are given back. */
    public static final java.util.Set<Entity> digging = new java.util.HashSet<>();

    /** Called once the arms are posed for the tablet. */
    public static void hold(Entity entity, net.minecraft.client.model.geom.ModelPart leftArm,
                            net.minecraft.client.model.geom.ModelPart rightArm) {
        if (save != null) {
            try {
                // rotation only: the pack's own shoulders stay where it puts them
                save.invoke(null, entity.getUUID(), "kpk", snapshot.newInstance(leftArm, true), snapshot.newInstance(rightArm, true));
                return;
            } catch (ReflectiveOperationException | IllegalArgumentException e) {
                KpkClient.LOG.warn("Cannot hand the arm poses to EMF Compat", e);
                save = null;
            }
        }
        if (pause == null) return;
        try {
            pause.invoke(null, entity);
        } catch (ReflectiveOperationException | IllegalArgumentException e) {
            KpkClient.LOG.warn("Cannot pause Entity Model Features animations", e);
            pause = null;
        }
    }

    static void release(Entity entity) {
        if (clear != null) {
            try {
                clear.invoke(null, entity.getUUID(), "kpk");
            } catch (ReflectiveOperationException e) {
                KpkClient.LOG.warn("Cannot take the arm poses back from EMF Compat", e);
                clear = null;
            }
        }
        if (paused != null) paused.remove(entity.getUUID());
    }
}
