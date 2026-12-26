package ua.kpk.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.kpk.TabletScreen;

/** Hidden while the tablet is out. */
@Mixin(net.minecraft.client.gui.Hud.class)
public class HudMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void kpk$hide(CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof TabletScreen) ci.cancel();
    }
}
