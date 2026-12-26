package ua.kpk;

import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import ua.kpk.net.Held;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.kpk.mixin.KeyMappingAccessor;

public class KpkClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("kpk");
    /** "Open world map" bindings of the known map mods, in order of preference. */
    private static final String[] MAP_KEYS = {
            "key.diorama.open_map", "key.confluxmap.open_map", "key.worldmap.open", "key.minimap.voxelmapMenu", "gui.xaero_open_map",
            "key.journeymap.map_toggle_alt",
            "key.journeymap.fullscreen.toggle",
            "key.voxelmap.worldmap",
            "key.voxelmap.voxelmapmenu",
    };

    public static KeyMapping openKey;
    private static TabletScreen session;
    private static KeyMapping pressed;
    private static int waiting;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("kpk", "main"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kpk.open", InputConstants.KEY_N, category));
        PictureInPictureRendererRegistry.register(context -> new TabletRenderer());
        PictureInPictureRendererRegistry.register(context -> new HandsRenderer());
        PictureInPictureRendererRegistry.register(context -> new BagRenderer());
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("kpk", "backpack"),
                (graphics, delta) -> BagScreen.hud(graphics));
        ClientTickEvents.END_CLIENT_TICK.register(KpkClient::tick);
        // Essential's column moves beside the menu while the menu is on the tablet; settings live in Mod Menu
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && VirtualMouse.sized)
                besideEssential(net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen), screen.width);
        });
        ClientPlayNetworking.registerGlobalReceiver(ua.kpk.net.Bag.TYPE, (bag, context) -> {
            if (bag.out()) HeldLayer.BAGS.add(bag.who()); else HeldLayer.BAGS.remove(bag.who());
        });
        ClientPlayNetworking.registerGlobalReceiver(Held.TYPE, (held, context) -> {
            if (held.out()) HeldLayer.OTHERS.add(held.who()); else HeldLayer.OTHERS.remove(held.who());
        });
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new HeldLayer(avatar));
        });
    }

    /**
     * With Essential the skin has the left of the display to itself: Essential's button column moves up against the menu
     * and the lot goes right. Essential draws its buttons wherever these stand-in widgets are.
     */
    private static void besideEssential(java.util.List<net.minecraft.client.gui.components.AbstractWidget> widgets, int width) {
        net.minecraft.client.gui.components.AbstractWidget top = null, underSkin = null; // underSkin goes with the preview
        for (var w : widgets) {
            String name = w.getMessage().getString();
            if (name.equals("<essential_invite_host>")) top = w;
            if (name.equals("<essential_wardrobe_2>")) underSkin = w;
        }
        if (top == null) return;
        // bring Essential's column next to the menu: it leaves the rest of the width to the skin
        int menuRight = 0;
        for (var w : widgets) if (!w.getMessage().getString().startsWith("<essential_")) menuRight = Math.max(menuRight, w.getX() + w.getWidth());
        int near = menuRight + 12 - top.getX();
        for (var w : widgets) {
            String name = w.getMessage().getString();
            if (name.startsWith("<essential_") && w != underSkin) w.setX(w.getX() + near);
        }
        int x = top.getX();

        // the left third of the display is the skin's, everything else is centred in the rest
        int left = Integer.MAX_VALUE, right = x + top.getWidth();
        for (var w : widgets) if (!w.getMessage().getString().startsWith("<essential_")) left = Math.min(left, w.getX());
        int shift = Math.max(0, Math.min(width * 2 / 3 - (left + right) / 2, width - 4 - right));
        for (var w : widgets) w.setX(w.getX() + shift);
    }

    private static boolean told, toldBag;

    private static void tick(Minecraft mc) {
        boolean out = mc.player != null && mc.gui.screen() instanceof TabletScreen;
        if (mc.player == null) {
            told = toldBag = false;
            HeldLayer.OTHERS.clear();
            HeldLayer.BAGS.clear();
        } else if (out != told && ClientPlayNetworking.canSend(Held.TYPE)) {
            ClientPlayNetworking.send(new Held(mc.player.getUUID(), out));
            told = out;
        }
        boolean bag = mc.player != null && HeldLayer.digging(mc.player);
        if (mc.player != null && bag != toldBag && ClientPlayNetworking.canSend(ua.kpk.net.Bag.TYPE)) {
            ClientPlayNetworking.send(new ua.kpk.net.Bag(mc.player.getUUID(), bag));
            toldBag = bag;
        }
        Signal.tick(mc);
        var screen = mc.gui.screen();
        if (!(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)) BagScreen.closed();
        if (mc.level != null) for (var player : mc.level.players()) HeldLayer.swing(player);
        EmfCompat.digging.removeIf(entity -> {
            if (mc.level != null && HeldLayer.swing(entity) > 0) return false;
            EmfCompat.release(entity);
            return true;
        });
        if (mc.level == null) {
            TabletScreen.booted = false;
            Minimap.left();
        }
        else if (mc.player != null) HeldLayer.holds(mc.player);
        while (openKey.consumeClick()) {
            if (mc.gui.screen() == null && mc.player != null && waiting == 0) open(mc);
        }
        if (waiting > 0 && --waiting == 0) {
            release();
            mc.gui.setScreen(new TabletScreen(null));
        }
    }

    /** Presses the map mod's own key and catches the screen it opens. */
    private static void open(Minecraft mc) {
        pressed = findMapKey(mc);
        if (pressed == null) {
            mc.gui.setScreen(new TabletScreen(null));
            return;
        }
        pressed.setDown(true);
        KeyMappingAccessor access = (KeyMappingAccessor) pressed;
        access.kpk$setClickCount(access.kpk$getClickCount() + 1);
        waiting = 10;
    }

    private static KeyMapping findMapKey(Minecraft mc) {
        for (String name : MAP_KEYS) {
            for (KeyMapping mapping : mc.options.keyMappings) {
                if (mapping.getName().equals(name)) return mapping;
            }
        }
        for (KeyMapping mapping : mc.options.keyMappings) {
            String name = mapping.getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("worldmap") || name.contains("world_map") || name.contains("fullscreen_map") || name.endsWith("map.open_map")) return mapping;
        }
        return null;
    }

    private static void release() {
        if (pressed == null) return;
        pressed.setDown(false);
        ((KeyMappingAccessor) pressed).kpk$setClickCount(0);
        pressed = null;
    }

    /** Screens that mean we are leaving the world; they must not end up on the tablet. */
    private static final java.util.Set<String> LEAVING = java.util.Set.of("TitleScreen", "GenericMessageScreen",
            "ProgressScreen", "JoinMultiplayerScreen", "SelectWorldScreen", "ConnectScreen", "DisconnectedScreen",
            "LevelLoadingScreen", "DeathScreen");

    private static final String[] MAP_SCREENS = {
            "xaero.map.gui.GuiMap",
            "dev.diorama.MapScreen",
            "cn.net.rms.confluxmap.mc.ui.screen.FullscreenMapScreen",
            "com.runterya.worldmap.gui.WorldMapScreen",
            "me.pajic.mapstitch.worldmap.WorldMapScreen",
            "journeymap.client.ui.fullscreen.Fullscreen",
            "com.mamiyaotaru.voxelmap.persistent.GuiPersistentMap",
    };

    static boolean isMap(Screen screen) {
        String name = screen.getClass().getName();
        for (String map : MAP_SCREENS) if (name.equals(map)) return true;
        return false;
    }

    public static Screen redirect(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        Screen current = mc.gui == null ? null : mc.gui.screen();
        if (waiting > 0 && screen != null && !screen.getClass().getName().startsWith("net.minecraft.")) {
            waiting = 0;
            release();
            LOG.info("Showing {} on the tablet", screen.getClass().getName());
            return new TabletScreen(screen);
        }
        if (session != null && current == session) {
            // Essential opens and closes its screens later, outside our calls: keep those on the tablet too
            if (Essential.owns(session.inner()) && (screen == null || screen == session)) {
                session.host(session.root());
                return session;
            }
            if (screen == session || screen instanceof TabletScreen) return screen;
            if (Essential.owns(screen)) {
                session.host(screen);
                return session;
            }
            if (!session.forwarding()) return screen;
            if (screen == null) {
                // a sub-screen closed to nothing: back to the map; the map or the menu closing: put the tablet away
                if (session.inner() != session.root() && !(session.inner() instanceof PauseScreen)) {
                    session.host(session.root());
                } else {
                    session.startClosing();
                }
                return session;
            }
            if (mc.level != null && !LEAVING.contains(screen.getClass().getSimpleName())) {
                session.host(screen);
                return session;
            }
            return screen;
        }
        // the map mod's own key (or button) opens its map: put it on the tablet
        if (current == null && screen != null && isMap(screen) && mc.player != null && Config.get().mapKeyOpensTablet) {
            return new TabletScreen(screen);
        }
        // the inventory comes out of the backpack
        if (current == null && (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)
                && mc.player != null && Config.get().backpack && mc.options.getCameraType().isFirstPerson()) {
            return new BagScreen(screen);
        }
        // Esc (or losing focus) in the world: the game menu appears on the tablet
        if (current == null && screen instanceof PauseScreen pause && mc.level != null && mc.player != null
                && pause.showsPauseMenu() && Config.get().menuOnTablet) {
            return new TabletScreen(screen);
        }
        return screen;
    }

    static void setSession(TabletScreen screen) {
        session = screen;
    }
}
