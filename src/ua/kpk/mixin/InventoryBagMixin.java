package ua.kpk.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.kpk.BagScreen;

/** The backpack stays in view behind the inventory: over the dimmed world, under the panel. */
@Mixin(Screen.class)
public class InventoryBagMixin {
    @Inject(method = "extractBackground", at = @At("RETURN"))
    private void kpk$bag(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        BagScreen.behind((Screen) (Object) this, graphics);
    }
}
