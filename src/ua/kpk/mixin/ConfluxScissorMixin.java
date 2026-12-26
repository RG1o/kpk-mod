package ua.kpk.mixin;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.kpk.VirtualMouse;

/** Conflux Map keeps its own scissor for its map meshes; on the tablet they must stay inside the display. */
@Pseudo
@Mixin(targets = "cn.net.rms.confluxmap.mc.render.RenderTargetState", remap = false)
public class ConfluxScissorMixin {
    @Inject(method = "guiScissor", at = @At("RETURN"), cancellable = true, require = 0)
    private static void kpk$clip(CallbackInfoReturnable<ScreenRectangle> cir) {
        if (VirtualMouse.active && VirtualMouse.clip != null) cir.setReturnValue(VirtualMouse.clip);
    }
}
