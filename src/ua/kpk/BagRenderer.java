package ua.kpk;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import ua.kpk.anim.Pose;

/** The backpack's flap, lifted, over the hands. Same units as the tablet. */
public class BagRenderer extends PictureInPictureRenderer<BagRenderer.State> {
    public record State(int width, int height, float unit, Pose bag, float lift)
            implements PictureInPictureRenderState {
        public int x0() { return 0; }
        public int y0() { return 0; }
        public int x1() { return width; }
        public int y1() { return height; }
        public float scale() { return 1; }
        public ScreenRectangle scissorArea() { return null; }
        public ScreenRectangle bounds() { return new ScreenRectangle(0, 0, width, height); }
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "kpk backpack";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2f;
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.pushPose();
        TabletRenderer.apply(pose, state.bag(), state.unit());
        pose.scale(state.unit(), state.unit(), state.unit());
        // hinged along its back edge
        pose.translate(0, -3.3f, 1.2f);
        pose.rotateDegrees(Axis.XP, -state.lift());
        pose.translate(0, 3.3f, -1.2f);
        for (var quad : TabletRenderer.backpackFlap()) TabletRenderer.submit(pose, collector, quad);
        pose.popPose();
    }
}
