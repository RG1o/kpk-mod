package ua.kpk;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import ua.kpk.TabletRenderer.Quad;
import ua.kpk.anim.Hand;
import ua.kpk.anim.Pose;

import java.util.ArrayList;
import java.util.List;

/** The player's arms (and the cloth), a separate layer so they can pass over the display. */
public class HandsRenderer extends PictureInPictureRenderer<HandsRenderer.State> {
    public record State(int width, int height, float unit, Pose tablet, Hand left, Hand right,
                        float shiftX, float shiftY, Pose bag)
            implements PictureInPictureRenderState {
        public State(int width, int height, float unit, Pose tablet, Hand left, Hand right, float shiftX, float shiftY) {
            this(width, height, unit, tablet, left, right, shiftX, shiftY, null);
        }
        public int x0() { return 0; }
        public int y0() { return 0; }
        public int x1() { return width; }
        public int y1() { return height; }
        public float scale() { return 1; }
        public ScreenRectangle scissorArea() { return null; }
        public ScreenRectangle bounds() { return new ScreenRectangle(0, 0, width, height); }
    }

    private static final Identifier CLOTH =
            Identifier.fromNamespaceAndPath("minecraft", "textures/block/light_blue_wool.png");
    private static final float PX = 0.62f;

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "kpk hands";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2f;
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        arm(mc, pose, collector, state, state.left(), false);
        arm(mc, pose, collector, state, state.right(), true);
        // the backpack shares the arms' depth, so a hand pushed into it is hidden by its walls
        if (state.bag() != null) {
            pose.pushPose();
            pose.translate(state.shiftX(), state.shiftY(), 0);
            TabletRenderer.apply(pose, state.bag(), state.unit());
            pose.scale(state.unit(), state.unit(), state.unit());
            for (Quad quad : TabletRenderer.backpackBody()) TabletRenderer.submit(pose, collector, quad);
            pose.popPose();
        }
    }

    private void arm(Minecraft mc, PoseStack pose, SubmitNodeCollector collector, State state, Hand hand, boolean right) {
        if (!hand.visible()) return;
        var skin = mc.player.getSkin();
        Identifier texture = skin.body().texturePath();
        int w = skin.model() == PlayerModelType.SLIM ? 3 : 4;
        float unit = state.unit();
        pose.pushPose();
        pose.translate(state.shiftX(), state.shiftY(), 0);
        if (!hand.free()) TabletRenderer.apply(pose, state.tablet(), unit);
        pose.scale(unit, unit, unit);
        pose.translate(hand.x(), hand.y(), hand.z());
        pose.rotateDegrees(Axis.ZP, hand.roll());
        pose.rotateDegrees(Axis.XP, hand.pitch());
        // one fixed twist in every animation, so the arm shows the same thickness all the time
        pose.rotateDegrees(Axis.YP, right ? 20 : -20);
        if (hand.cloth()) {
            for (Quad quad : box(-1.4f, -1.9f, 0.55f, 1.4f, 0.3f, 1.0f)) TabletRenderer.submit(pose, collector, quad);
        }
        pose.scale(PX, PX, PX);
        // skin layout: right arm at (40,16), left arm at (32,48); sleeves are the second layer
        for (Quad quad : armBox(texture, w, right ? 40 : 32, right ? 16 : 48, 0, 12)) TabletRenderer.submit(pose, collector, quad);
        for (Quad quad : armBox(texture, w, right ? 40 : 48, right ? 32 : 48, 0.25f, 12)) TabletRenderer.submit(pose, collector, quad);
        // arms reaching across the whole view go on past the elbow, so that no end of them ever shows
        if (state.bag() != null) {
            for (Quad quad : sleeve(texture, w, right ? 40 : 32, right ? 16 : 48, 0, 12, 24)) TabletRenderer.submit(pose, collector, quad);
            for (Quad quad : sleeve(texture, w, right ? 40 : 48, right ? 32 : 48, 0.25f, 12, 24)) TabletRenderer.submit(pose, collector, quad);
        }
        pose.popPose();
    }

    /** The four sides of the arm continued from its shoulder end, textured with the top of the sleeve. */
    private static List<Quad> sleeve(Identifier texture, int w, int u, int v, float grow,
                                     float from, float to) {
        float x0 = -2 - grow, x1 = 2 + grow, y0 = from, y1 = to, z0 = -2 - grow, z1 = 2 + grow;
        return List.of(
                skinFace(texture, new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}},
                        u + 4, v + 8, u + 4 + w, v + 4, 0, 0, -1),
                skinFace(texture, new float[][]{{x1, y0, z1}, {x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}},
                        u + 8 + w, v + 8, u + 8 + 2 * w, v + 4, 0, 0, 1),
                skinFace(texture, new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}},
                        u, v + 8, u + 4, v + 4, -1, 0, 0),
                skinFace(texture, new float[][]{{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}},
                        u + 4 + w, v + 8, u + 8 + w, v + 4, 1, 0, 0));
    }

    private static List<Quad> box(float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        return List.of(
                new Quad(CLOTH, new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}}, uv, 0, 0, -1),
                new Quad(CLOTH, new float[][]{{x1, y0, z1}, {x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}}, uv, 0, 0, 1),
                new Quad(CLOTH, new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}}, uv, -1, 0, 0),
                new Quad(CLOTH, new float[][]{{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}}, uv, 1, 0, 0),
                new Quad(CLOTH, new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}, uv, 0, -1, 0));
    }

    /** A Steve-sized (4 x 13 x 4) arm box with the hand at the top (y = -2) and the shoulder far below. */
    private static List<Quad> armBox(Identifier texture, int w, int u, int v, float grow, float end) {
        float x0 = -2 - grow, x1 = 2 + grow, y0 = -1.35f - grow, y1 = end + grow, z0 = -2 - grow, z1 = 2 + grow;
        List<Quad> quads = new ArrayList<>();
        // a shortened arm shows only that much of the skin, from the hand up
        float far = v + 16 - 12 * (end + 1.35f) / 13.35f;
        // the skin's arm hangs shoulder-up, hand-down: flip V so the hand is at y0
        quads.add(skinFace(texture, new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}},
                u + 4, v + 16, u + 4 + w, far, 0, 0, -1));
        quads.add(skinFace(texture, new float[][]{{x1, y0, z1}, {x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}},
                u + 8 + w, v + 16, u + 8 + 2 * w, far, 0, 0, 1));
        quads.add(skinFace(texture, new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}},
                u, v + 16, u + 4, far, -1, 0, 0));
        quads.add(skinFace(texture, new float[][]{{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}},
                u + 4 + w, v + 16, u + 8 + w, far, 1, 0, 0));
        quads.add(skinFace(texture, new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}},
                u + 4 + w, v, u + 4 + 2 * w, v + 4, 0, -1, 0));
        return quads;
    }

    private static Quad skinFace(Identifier texture, float[][] pos, float u0, float v0, float u1, float v1,
                                 float nx, float ny, float nz) {
        float[][] uv = {{u0 / 64, v0 / 64}, {u1 / 64, v0 / 64}, {u1 / 64, v1 / 64}, {u0 / 64, v1 / 64}};
        return new Quad(texture, pos, uv, nx, ny, nz);
    }

}
