package ua.kpk;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class SettingsScreen extends Screen {
    private static final String[] TABS = {"anim", "tablet", "players", "background"};
    private static final int WIDTH = 260, ROW = 24, ROWS = 6;
    /** The tab last looked at. */
    private static int tab;

    private final Screen parent;
    private boolean capturing;
    private Button keyButton;
    private int count, top;

    SettingsScreen(Screen parent) {
        super(Component.translatable("kpk.settings"));
        this.parent = parent;
    }

    boolean capturing() {
        return capturing;
    }

    @Override
    protected void init() {
        Config c = Config.get();
        count = 0;
        capturing = false;
        // title, tabs, the rows of the longest tab and "Done"
        top = Math.max(16, height / 2 - (44 + ROWS * ROW + 24) / 2 + 12);
        int each = (WIDTH - 3 * (TABS.length - 1)) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            addRenderableWidget(Button.builder(Component.translatable("kpk.settings.tab." + TABS[i]), b -> {
                tab = index;
                rebuildWidgets();
            }).bounds(width / 2 - WIDTH / 2 + i * (each + 3), top, each, 20).build()).active = i != tab;
        }
        switch (TABS[tab]) {
            case "anim" -> {
                toggle("draw", () -> c.drawAnimation, v -> c.drawAnimation = v);
                toggle("boot", () -> c.bootAnimation, v -> c.bootAnimation = v);
                toggle("wipe", () -> c.wipeAnimation, v -> c.wipeAnimation = v);
                toggle("putaway", () -> c.putAwayAnimation, v -> c.putAwayAnimation = v);
                toggle("drops", () -> c.weatherDrops, v -> c.weatherDrops = v);
                toggle("sounds", () -> c.sounds, v -> c.sounds = v);
            }
            case "tablet" -> {
                add("size", new SizeSlider());
                keyButton = add("key", button(keyLabel(), b -> {
                    capturing = true;
                    b.setMessage(Component.translatable("kpk.settings.press"));
                }));
                toggle("menu", () -> c.menuOnTablet, v -> c.menuOnTablet = v);
                toggle("mapkey", () -> c.mapKeyOpensTablet, v -> c.mapKeyOpensTablet = v);
                toggle("minimap", () -> c.minimapTablet, v -> c.minimapTablet = v);
                toggle("backpack", () -> c.backpack, v -> c.backpack = v);
            }
            case "players" -> {
                toggle("others", () -> c.showOthers, v -> c.showOthers = v);
                toggle("signal", () -> c.capeSignal, v -> c.capeSignal = v);
            }
            default -> {
                var photos = Background.names();
                // a photo that has since been deleted is no background any more
                if (!c.background.isEmpty() && !photos.contains(c.background)) c.background = "";
                add("background", button(backgroundLabel(), b -> {
                    Background.next();
                    b.setMessage(backgroundLabel());
                })).active = !photos.isEmpty();
                toggle("wave", () -> c.waveAnimation, v -> c.waveAnimation = v);
                add("folder", button(Component.translatable("kpk.settings.folder"),
                        b -> com.mojang.blaze3d.Blaze3D.openPath(Background.folder())));
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 75, top + 28 + ROWS * ROW + 4, 150, 20).build());
    }

    private static Button button(Component label, Button.OnPress press) {
        return Button.builder(label, press).bounds(0, 0, WIDTH, 20).build();
    }

    /** One wide row under the tabs, explained when pointed at. */
    private <T extends net.minecraft.client.gui.components.AbstractWidget> T add(String key, T widget) {
        widget.setX(width / 2 - WIDTH / 2);
        widget.setY(top + 28 + count++ * ROW);
        widget.setTooltip(Tooltip.create(Component.translatable("kpk.settings." + key + ".tip")));
        return addRenderableWidget(widget);
    }

    private void toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
        String name = "kpk.settings." + key;
        add(key, button(onOff(name, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            Config.get().save();
            b.setMessage(onOff(name, get.getAsBoolean()));
        }));
    }

    /** 80 % to 120 % in steps of ten. */
    private static class SizeSlider extends AbstractSliderButton {
        SizeSlider() {
            super(0, 0, WIDTH, 20, sizeLabel(), (Math.clamp(Config.get().size, 80, 120) - 80) / 40.0);
        }

        @Override
        protected void updateMessage() {
            setMessage(sizeLabel());
        }

        @Override
        protected void applyValue() {
            Config.get().size = 80 + 10 * (int) Math.round(value * 4);
            Config.get().save();
        }
    }

    private static Component onOff(String key, boolean on) {
        return Component.translatable(key).append(": ").append(Component.translatable(on ? "options.on" : "options.off"));
    }

    private static Component sizeLabel() {
        return Component.translatable("kpk.settings.size").append(": " + Config.get().size + "%");
    }

    private static Component keyLabel() {
        return Component.translatable("kpk.settings.key").append(": ").append(KpkClient.openKey.getTranslatedKeyMessage());
    }

    private static Component backgroundLabel() {
        String name = Config.get().background;
        var value = name == null || name.isEmpty() ? Component.translatable("options.off")
                : Component.literal(name.length() > 16 ? name.substring(0, 15) + "…" : name);
        return Component.translatable("kpk.settings.background").append(": ").append(value);
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        if (Background.add(paths)) rebuildWidgets();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!capturing) return super.keyPressed(event);
        capturing = false;
        if (event.key() != InputConstants.KEY_ESCAPE) { // Esc cancels
            KpkClient.openKey.setKey(InputConstants.getKey(event));
            KeyMapping.resetMapping();
            minecraft.options.save();
        }
        keyButton.setMessage(keyLabel());
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int left = width / 2 - WIDTH / 2 - 10, bottom = top + 28 + ROWS * ROW + 30;
        graphics.fill(left, top - 20, left + WIDTH + 20, bottom, 0xC0101410);
        graphics.fill(left, top - 20, left + WIDTH + 20, top - 19, 0xFF7C8A62);
        graphics.fill(left + 10, top + 23, left + WIDTH + 10, top + 24, 0x80FFFFFF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, top - 13, 0xFFFFFFFF);
        if (TABS[tab].equals("background"))
            graphics.centeredText(font, Component.translatable("kpk.settings.drop"), width / 2, top + 28 + count * ROW + 6, 0xFFA0A0A0);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
