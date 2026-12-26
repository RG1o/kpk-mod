package ua.kpk;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import ua.kpk.anim.Pose;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the Blockbench model and the player's hands in real 3D. Local space: x right, y down,
 * negative z towards the viewer; one tablet model unit = {@code unit} GUI pixels.
 */
public class TabletRenderer extends PictureInPictureRenderer<TabletRenderer.State> {
    public record State(int width, int height, float unit, Pose tablet, float shiftX, float shiftY) implements PictureInPictureRenderState {
        public int x0() { return 0; }
        public int y0() { return 0; }
        public int x1() { return width; }
        public int y1() { return height; }
        public float scale() { return 1; }
        public ScreenRectangle scissorArea() { return null; }
        public ScreenRectangle bounds() { return new ScreenRectangle(0, 0, width, height); }
    }

    /** A textured quad: four corners (x, y, z), four UVs in 0..1 and the normal. */
    record Quad(Identifier texture, float[][] pos, float[][] uv, float nx, float ny, float nz) {}

    private static List<Quad> model, bag;

    private static int flapFrom, flapTo;
    private static final java.util.Set<Integer> hidden = new java.util.HashSet<>();

    /** The flap over the top of the bag, drawn apart so that it covers the hand going in under it. */
    static List<Quad> backpackFlap() {
        List<Quad> flap = new java.util.ArrayList<>();
        List<Quad> all = backpack();
        for (int i = flapFrom; i < flapTo; i++) if (!hidden.contains(i)) flap.add(all.get(i));
        return flap;
    }

    static List<Quad> backpackBody() {
        List<Quad> body = new java.util.ArrayList<>(backpack());
        body.subList(flapFrom, flapTo).clear();
        return body;
    }

    /** The backpack, upright with its front towards the viewer and its middle at the origin. */
    static List<Quad> backpack() {
        if (bag == null) bag = load(Minecraft.getInstance(), "models/rukzak.json", true);
        return bag;
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "kpk tablet";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2f;
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        if (model == null) model = load(mc, "models/kpk.json", false);

        pose.pushPose();
        pose.translate(state.shiftX(), state.shiftY(), 0);
        apply(pose, state.tablet(), state.unit());
        pose.scale(state.unit(), state.unit(), state.unit());
        for (Quad quad : model) submit(pose, collector, quad);
        pose.popPose();
    }

    /** The bare model for the in-world layer; pose scale is one tablet unit. */
    static void submitModel(PoseStack pose, SubmitNodeCollector collector, int light) {
        if (model == null) model = load(Minecraft.getInstance(), "models/kpk.json", false);
        for (Quad quad : model) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(quad.texture()), (matrix, buffer) -> {
                for (int i = 0; i < 4; i++) vertex(buffer, matrix, quad, i, light);
            });
        }
    }

    static void submitBackpack(PoseStack pose, SubmitNodeCollector collector, int light) {
        for (Quad quad : backpack()) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(quad.texture()), (matrix, buffer) -> {
                for (int i = 0; i < 4; i++) vertex(buffer, matrix, quad, i, light);
            });
        }
    }

    static void apply(PoseStack pose, Pose tablet, float unit) {
        pose.translate(tablet.x() * unit, tablet.y() * unit, 0);
        pose.rotateDegrees(Axis.XP, tablet.pitch());
        pose.rotateDegrees(Axis.YP, tablet.yaw());
        pose.rotateDegrees(Axis.ZP, tablet.roll());
    }

    static void submit(PoseStack pose, SubmitNodeCollector collector, Quad quad) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(quad.texture()), (matrix, buffer) -> {
            for (int i = 0; i < 4; i++) vertex(buffer, matrix, quad, i, 0xF000F0);
        });
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose matrix, Quad quad, int i, int light) {
        float[] p = quad.pos()[i];
        buffer.addVertex(matrix, p[0], p[1], p[2])
                .setColor(-1)
                .setUv(quad.uv()[i][0], quad.uv()[i][1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(matrix, -quad.nx(), -quad.ny(), -quad.nz());
    }

    private static List<Quad> load(Minecraft mc, String file, boolean upright) {
        List<Quad> quads = new ArrayList<>();
        Identifier path = Identifier.fromNamespaceAndPath("kpk", file);
        try (var in = mc.getResourceManager().open(path)) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject textures = json.getAsJsonObject("textures");
            int index = 0;
            for (var element : json.getAsJsonArray("elements")) {
                int from = quads.size();
                JsonObject box = element.getAsJsonObject();
                float[] a = floats(box.getAsJsonArray("from")), b = floats(box.getAsJsonArray("to"));
                for (var face : box.getAsJsonObject("faces").entrySet()) {
                    JsonObject data = face.getValue().getAsJsonObject();
                    String name = textures.get(data.get("texture").getAsString().substring(1)).getAsString();
                    Identifier texture = Identifier.fromNamespaceAndPath("kpk",
                            "textures/" + name.substring(name.indexOf(':') + 1) + ".png");
                    int rotation = data.has("rotation") ? data.get("rotation").getAsInt() / 90 : 0;
                    quads.add(face(texture, face.getKey(), a, b, floats(data.getAsJsonArray("uv")), rotation,
                            box.getAsJsonObject("rotation"), upright));
                }
                // the backpack's third element is the flap over its top
                if (upright && index++ == 2) {
                    flapFrom = from;
                    flapTo = quads.size();
                    // its underside and back are left out of what is drawn: they show as a dark stripe under the front
                    int number = from;
                    for (String side : box.getAsJsonObject("faces").keySet()) {
                        if (side.equals("down") || side.equals("south")) hidden.add(number);
                        number++;
                    }
                }
            }
        } catch (Exception e) {
            KpkClient.LOG.error("Cannot load the tablet model", e);
        }
        return quads;
    }

    /** One face of a block-model element, corners ordered top-left, top-right, bottom-right, bottom-left of its texture. */
    private static Quad face(Identifier texture, String side, float[] a, float[] b, float[] uv, int rotation,
                             JsonObject turn, boolean upright) {
        float x0 = a[0], y0 = a[1], z0 = a[2], x1 = b[0], y1 = b[1], z1 = b[2];
        float[][] c = switch (side) {
            case "up" -> new float[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
            case "down" -> new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}};
            case "north" -> new float[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}};
            case "south" -> new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}};
            case "west" -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}};
            default -> new float[][]{{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}};
        };
        float[] n = switch (side) {
            case "up" -> new float[]{0, 1, 0};
            case "down" -> new float[]{0, -1, 0};
            case "north" -> new float[]{0, 0, -1};
            case "south" -> new float[]{0, 0, 1};
            case "west" -> new float[]{-1, 0, 0};
            default -> new float[]{1, 0, 0};
        };
        float[][] pos = new float[4][];
        for (int i = 0; i < 4; i++) {
            float[] p = turned(c[i], turn, true);
            pos[i] = upright ? new float[]{8 - p[0], 4 - p[1], p[2] - 8} : local(p[0], p[1], p[2]);
        }
        n = turned(n, turn, false);
        float[][] corners = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[2], uv[3]}, {uv[0], uv[3]}};
        float[][] mapped = new float[4][];
        for (int i = 0; i < 4; i++) {
            float[] corner = corners[(i + rotation) % 4];
            mapped[i] = new float[]{corner[0] / 16, corner[1] / 16};
        }
        return upright ? new Quad(texture, pos, mapped, -n[0], -n[1], n[2])
                : new Quad(texture, pos, mapped, n[2], -n[0], -n[1]);
    }

    /** An element's own tilt: {angle, axis, origin} or {x, y, z, origin}. A direction turns about no origin. */
    private static float[] turned(float[] p, JsonObject turn, boolean point) {
        if (turn == null) return p;
        float[] o = point ? floats(turn.getAsJsonArray("origin")) : new float[3];
        float[] r = {p[0] - o[0], p[1] - o[1], p[2] - o[2]};
        for (int axis = 0; axis < 3; axis++) {
            String name = String.valueOf("xyz".charAt(axis));
            float degrees = turn.has("axis") ? turn.get("axis").getAsString().equals(name) ? turn.get("angle").getAsFloat() : 0
                    : turn.has(name) ? turn.get(name).getAsFloat() : 0;
            if (degrees == 0) continue;
            double a = Math.toRadians(degrees);
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a), pu = r[u], pv = r[v];
            r[u] = pu * cos - pv * sin;
            r[v] = pu * sin + pv * cos;
        }
        return new float[]{r[0] + o[0], r[1] + o[1], r[2] + o[2]};
    }

    /** Model space to screen: the long side (z) goes right, x goes up, the display (+y) faces the player. */
    private static float[] local(float x, float y, float z) {
        return new float[]{z - 8, 8 - x, -y};
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsFloat();
        return out;
    }
}
