package ua.kpk.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.kpk.Config;
import ua.kpk.Minimap;

/** Puts Xaero's minimap on a small tablet. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.module.MinimapRenderer", remap = false)
public class XaeroMinimapMixin {
    @Unique
    private static final String RENDER = "render(Lxaero/hud/minimap/module/MinimapSession;Lxaero/hud/render/module/ModuleRenderContext;Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V";

    /** Where Xaero wanted the map, while it is drawn somewhere else. */
    @Unique
    private int[] kpk$was;

    @Unique
    private static int kpk$get(Object context, String name) throws ReflectiveOperationException {
        return context.getClass().getField(name).getInt(context);
    }

    @Unique
    private static void kpk$set(Object context, String name, int value) throws ReflectiveOperationException {
        context.getClass().getField(name).setInt(context, value);
    }

    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void kpk$move(@Coerce Object session, @Coerce Object context, GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
        kpk$was = null;
        if (!Config.get().minimapTablet) return;
        try {
            // the enlarged map covers the screen: it needs no body
            Object processor = session.getClass().getMethod("getProcessor").invoke(session);
            if ((boolean) processor.getClass().getMethod("isEnlargedMap").invoke(processor)) return;
            int x = kpk$get(context, "x"), y = kpk$get(context, "y");
            int[] at = Minimap.place(new int[]{x, y, kpk$get(context, "w"), kpk$get(context, "h"),
                    kpk$get(context, "screenWidth"), kpk$get(context, "screenHeight")});
            kpk$was = new int[]{x, y};
            kpk$set(context, "x", at[0]);
            kpk$set(context, "y", at[1]);
        } catch (ReflectiveOperationException e) {
            kpk$was = null;
        }
    }

    /** Only once Xaero has decided to show the map, and before it does, so that it lies on top. */
    @Inject(method = RENDER, require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addPicturesInPictureState(Lnet/minecraft/client/renderer/state/gui/pip/PictureInPictureRenderState;)V"))
    private void kpk$body(@Coerce Object session, @Coerce Object context, GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
        if (kpk$was == null) return;
        try {
            Minimap.draw(graphics, kpk$get(context, "x"), kpk$get(context, "y"), kpk$get(context, "w"), kpk$get(context, "h"));
        } catch (ReflectiveOperationException ignored) {
        }
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void kpk$restore(@Coerce Object session, @Coerce Object context, GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
        if (kpk$was == null) return;
        try {
            kpk$set(context, "x", kpk$was[0]);
            kpk$set(context, "y", kpk$was[1]);
        } catch (ReflectiveOperationException ignored) {
        }
    }
}
