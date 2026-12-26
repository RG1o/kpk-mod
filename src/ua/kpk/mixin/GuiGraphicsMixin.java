package ua.kpk.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ua.kpk.VirtualMouse;

/**
 * Widgets ask whether the mouse is inside the scissor to decide on hover, but the scissor is kept in window
 * coordinates. A screen drawn scaled down on the tablet has to have its mouse point moved there first.
 */
@Mixin(GuiGraphicsExtractor.class)
public class GuiGraphicsMixin {
    @ModifyVariable(method = "containsPointInScissor", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int kpk$x(int x) {
        if (!VirtualMouse.active) return x;
        var pose = ((GuiGraphicsExtractor) (Object) this).pose();
        return (int) Math.floor(pose.m00() * x + pose.m20());
    }

    @ModifyVariable(method = "containsPointInScissor", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int kpk$y(int y) {
        if (!VirtualMouse.active) return y;
        var pose = ((GuiGraphicsExtractor) (Object) this).pose();
        return (int) Math.floor(pose.m11() * y + pose.m21());
    }
}
