package ua.kpk.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ua.kpk.HeldLayer;

/** With the backpack out, the inventory's figure stands at the angle that shows it, not after the cursor. */
@Mixin(InventoryScreen.class)
public class DollMixin {
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static float kpk$x(float mouseX, GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int size,
                               float offsetY, float sameX, float mouseY, LivingEntity entity) {
        // this far right of the figure turns it some 25 degrees
        return mouseX + ((x0 + x1) / 2f + 120 - mouseX) * HeldLayer.posing(entity);
    }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static float kpk$y(float mouseY, GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int size,
                               float offsetY, float mouseX, float sameY, LivingEntity entity) {
        return mouseY + ((y0 + y1) / 2f - mouseY) * HeldLayer.posing(entity);
    }
}
