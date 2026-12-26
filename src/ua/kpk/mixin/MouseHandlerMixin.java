package ua.kpk.mixin;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.kpk.VirtualMouse;

/** While the hosted screen runs, it must see the cursor in its own coordinates. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    @Inject(method = "xpos", at = @At("HEAD"), cancellable = true)
    private void kpk$x(CallbackInfoReturnable<Double> cir) {
        // a field someone has changed meanwhile is their own fake cursor (Essential hides hover that way): let it be
        if (!VirtualMouse.active || xpos != VirtualMouse.realX) return;
        Window window = Minecraft.getInstance().getWindow();
        cir.setReturnValue(VirtualMouse.x * window.getScreenWidth() / window.getGuiScaledWidth());
    }

    @Inject(method = "ypos", at = @At("HEAD"), cancellable = true)
    private void kpk$y(CallbackInfoReturnable<Double> cir) {
        // a field someone has changed meanwhile is their own fake cursor (Essential hides hover that way): let it be
        if (!VirtualMouse.active || ypos != VirtualMouse.realY) return;
        Window window = Minecraft.getInstance().getWindow();
        cir.setReturnValue(VirtualMouse.y * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    @Inject(method = "getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D", at = @At("HEAD"), cancellable = true)
    private void kpk$sx(Window window, CallbackInfoReturnable<Double> cir) {
        if (VirtualMouse.active) cir.setReturnValue(VirtualMouse.x);
    }

    @Inject(method = "getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D", at = @At("HEAD"), cancellable = true)
    private void kpk$sy(Window window, CallbackInfoReturnable<Double> cir) {
        if (VirtualMouse.active) cir.setReturnValue(VirtualMouse.y);
    }
}
