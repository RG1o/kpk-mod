package ua.kpk;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;


/** The bits needed to live alongside the Essential mod, without depending on it. */
final class Essential {
    static final boolean LOADED = FabricLoader.getInstance().isModLoaded("essential-container")
            || FabricLoader.getInstance().isModLoaded("essential-loader");

    /** Set while Essential's own preview is off the game menu. */
    static boolean skinHidden;
    private static Object sideBar, rightBar;
    private static final String BAR = "gg.essential.gui.menu.RightSideBarNew";

    /** What a click on Essential's own preview does: opens the wardrobe. */
    static void openWardrobe() {
        if (sideBar == null) return;
        try {
            for (var method : sideBar.getClass().getDeclaredMethods()) {
                if (!method.getName().equals("openWardrobe$default")) continue;
                method.setAccessible(true);
                method.invoke(null, sideBar, null, 1, null);
            }
        } catch (ReflectiveOperationException e) {
            KpkClient.LOG.warn("Cannot open Essential's wardrobe", e);
        }
    }

    /**
     * Takes Essential's skin preview off the game menu. Its classes join the game too late for a mixin, so the panel is
     * looked up among the windows Essential has open.
     */
    static void hideSkin() {
        if (!LOADED) return;
        try {
            var layers = Class.forName("gg.essential.gui.overlay.OverlayManagerImpl").getDeclaredField("layers");
            layers.setAccessible(true);
            for (Object layer : (java.util.List<?>) layers.get(null)) {
                var window = layer.getClass().getMethod("getWindow");
                window.setAccessible(true);
                hideSkin(window.invoke(layer));
            }
        } catch (ReflectiveOperationException e) {
            KpkClient.LOG.warn("Cannot hide Essential's skin preview", e);
        }
    }

    /**
     * Essential takes clicks in window coordinates, which miss what is drawn on the tablet, so its windows are told
     * about each click again in the display's coordinates.
     */
    static void click(double x, double y, int button, boolean down) {
        // the game numbers mouse buttons SDL's way (left is 1), Essential's windows GLFW's (left is 0)
        button = button == InputConstants.MOUSE_BUTTON_LEFT ? 0 : button == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : 2;
        if (!LOADED) return;
        try {
            var layers = Class.forName("gg.essential.gui.overlay.OverlayManagerImpl").getDeclaredField("layers");
            layers.setAccessible(true);
            for (Object layer : java.util.List.copyOf((java.util.List<?>) layers.get(null))) {
                var get = layer.getClass().getMethod("getWindow");
                get.setAccessible(true);
                Object window = get.invoke(layer);
                if (down) window.getClass().getMethod("mouseClick", double.class, double.class, int.class).invoke(window, x, y, button);
                else window.getClass().getMethod("mouseRelease").invoke(window);
            }
        } catch (ReflectiveOperationException e) {
            KpkClient.LOG.warn("Cannot pass a click to Essential", e);
        }
    }

    /** The picture Essential draws on its side button, or null if it cannot be read. */
    record Icon(Identifier id, int width, int height) {}

    private static final java.util.Map<String, Icon> ICONS = new java.util.HashMap<>();

    static Icon icon(String button) {
        if (!ICONS.containsKey(button)) ICONS.put(button, read(button));
        return ICONS.get(button);
    }

    private static Icon read(String button) {
        String file = switch (button) {
            case "settings" -> "menu/settings_9x8";
            case "wardrobe" -> "menu/cosmetics";
            case "invite_host" -> "host_5x";
            default -> "menu/" + button;
        };
        try (var in = Class.forName("gg.essential.gui.EssentialPalette")
                .getResourceAsStream("/assets/essential/textures/" + file + ".png")) {
            if (in == null) return null;
            var image = com.mojang.blaze3d.platform.NativeImage.read(in);
            var id = Identifier.fromNamespaceAndPath("kpk", "essential_" + button);
            net.minecraft.client.Minecraft.getInstance().getTextureManager()
                    .register(id, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "kpk " + button, image));
            return new Icon(id, image.getWidth(), image.getHeight());
        } catch (Exception e) {
            KpkClient.LOG.warn("Cannot read Essential's {} icon", button, e);
            return null;
        }
    }

    /**
     * Does what one of Essential's side buttons does ("settings", "social" and so on), with Essential's own checks.
     * The tablet draws these buttons itself, as Essential's do not take clicks reliably once scaled down.
     */
    static void press(String button) {
        try {
            var bar = Class.forName(BAR);
            Object target = null;
            String action = switch (button) {
                case "settings", "pictures", "wardrobe" -> button + "Button$lambda$0$0";
                case "invite_host" -> "hostButton$lambda$0";
                default -> {
                    target = rightBar;
                    yield "socialButtonPressed";
                }
            };
            if (button.equals("social") && target == null) return;
            var method = bar.getDeclaredMethod(action);
            method.setAccessible(true);
            method.invoke(target);
        } catch (ReflectiveOperationException e) {
            KpkClient.LOG.warn("Cannot press Essential's {} button", button, e);
        }
    }

    private static void hideSkin(Object component) throws ReflectiveOperationException {
        if (component.getClass().getName().equals(BAR)) {
            component.getClass().getMethod("hide", boolean.class).invoke(component, true);
            rightBar = component;
            return;
        }
        if (component.getClass().getName().equals("gg.essential.gui.menu.LeftSideBar")) {
            component.getClass().getMethod("hide", boolean.class).invoke(component, true);
            skinHidden = true;
            sideBar = component;
            return;
        }
        for (Object child : (java.util.List<?>) component.getClass().getMethod("getChildren").invoke(component))
            hideSkin(child);
    }

    static boolean owns(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith("gg.essential.");
    }
}
