package ua.kpk.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.kpk.VirtualMouse;

@Mixin(Window.class)
public class WindowMixin {
    @Inject(method = "getGuiScaledWidth", at = @At("HEAD"), cancellable = true)
    private void kpk$width(CallbackInfoReturnable<Integer> cir) {
        if (VirtualMouse.sized) cir.setReturnValue(VirtualMouse.viewW);
    }

    @Inject(method = "getGuiScaledHeight", at = @At("HEAD"), cancellable = true)
    private void kpk$height(CallbackInfoReturnable<Integer> cir) {
        if (VirtualMouse.sized) cir.setReturnValue(VirtualMouse.viewH);
    }
}
