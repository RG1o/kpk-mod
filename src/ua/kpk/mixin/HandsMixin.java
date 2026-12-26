package ua.kpk.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.kpk.BagScreen;
import ua.kpk.TabletScreen;

/** Hidden while the tablet or the backpack is out. */
@Mixin(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer.class)
public class HandsMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void kpk$hide(CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof TabletScreen || BagScreen.showing()) ci.cancel();
    }
}
