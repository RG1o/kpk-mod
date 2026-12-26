package ua.kpk.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.kpk.HeldLayer;

/** Both arms forward while holding the tablet. */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart head;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void kpk$hold(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        if (!HeldLayer.holds(avatar)) {
            float swing = HeldLayer.swing(avatar);
            if (swing > 0) {
                // the left hand takes the strap at the shoulder and swings the bag round to the front,
                // then the right one goes into the side with the picture
                float grab = ua.kpk.anim.Anim.ramp(swing, 0, 0.2f), round = ua.kpk.anim.Anim.ramp(swing, 0.15f, 0.8f),
                        in = ua.kpk.anim.Anim.ramp(swing, 0.55f, 1);
                leftArm.xRot += (-2.6f + 0.95f * round - leftArm.xRot) * grab;
                leftArm.yRot += (0.1f * round - leftArm.yRot) * grab;
                leftArm.zRot += (-0.6f * (1 - round) - leftArm.zRot) * grab;
                rightArm.xRot += (-1.05f - rightArm.xRot) * in;
                rightArm.yRot += (-0.35f - rightArm.yRot) * in;
                rightArm.zRot *= 1 - in;
                head.xRot += 0.35f * round;
                avatar.rightHandItemState.clear();
                avatar.leftHandItemState.clear();
                var self = net.minecraft.client.Minecraft.getInstance().level.getEntity(avatar.id);
                ua.kpk.EmfCompat.hold(self, leftArm, rightArm);
                ua.kpk.EmfCompat.digging.add(self);
            }
            return;
        }
        var holder = net.minecraft.client.Minecraft.getInstance().level.getEntity(avatar.id);
        float p = HeldLayer.progress(avatar), up = HeldLayer.raised(avatar);
        float reach = Math.min(1, p / 0.35f);
        float dig = reach * (1 - up);
        // right hand: to the pouch on the hip, then forward with the tablet, held level at the stomach
        rightArm.xRot = 0.3f * dig - 0.65f * up;
        rightArm.zRot = 0.25f * dig;
        rightArm.yRot = -0.1f * up;
        float join = ua.kpk.anim.Anim.ramp(p, 0.55f, 0.95f);
        leftArm.xRot += (-0.65f - leftArm.xRot) * join;
        leftArm.yRot += (0.1f - leftArm.yRot) * join;
        leftArm.zRot *= 1 - join;
        // eyes down on the display, and now and then the right hand taps it
        head.xRot += 0.4f * ua.kpk.anim.Anim.ramp(p, 0.6f, 1);
        float beat = (System.currentTimeMillis() % 2600) / 700f;
        if (p >= 1 && beat < 1) {
            float lift = (float) Math.sin(beat * Math.PI);
            rightArm.xRot += lift * (-0.2f + 0.1f * (float) Math.sin(beat * 4 * Math.PI));
            rightArm.yRot -= 0.3f * lift;
        }
        // both hands are busy: whatever was in them is put aside for as long as the tablet is out
        avatar.rightHandItemState.clear();
        avatar.leftHandItemState.clear();
        ua.kpk.EmfCompat.hold(holder, leftArm, rightArm);
    }
}
