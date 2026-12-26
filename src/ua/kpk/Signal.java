package ua.kpk;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerModelPart;
import ua.kpk.net.Bag;
import ua.kpk.net.Held;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tells other players with the mod that the tablet is out, through a server that does not have it: one of the skin
 * switches is flicked a few times, which every server passes on to everyone around. The count says what happened.
 * The cape's switch is used, flicked so fast that it is barely to be noticed.
 */
final class Signal {
    private static final int OUT = 8, AWAY = 12, STEP = 2, QUIET = 8;
    /**
     * The same for the backpack; it opens often, so it gets the shortest counts. Flicks get lost in pairs, and no
     * backpack count can turn into one of the tablet's that way.
     */
    private static final int BAG_OUT = 2, BAG_AWAY = 4;

    private static boolean told, toldBag;
    private static int left, wait;
    /** The cape's switch: unseen from the front, and nothing at all to see without a cape. */
    private static final PlayerModelPart channel = PlayerModelPart.CAPE;

    private static final class Seen {
        int parts;
        int flips, quiet;
        /** Where they stood when they last signalled. */
        net.minecraft.world.phys.Vec3 spot;
    }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static final Set<UUID> SIGNALLED = new HashSet<>();
    private static final Set<UUID> SIGNALLED_BAGS = new HashSet<>();

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            // gone in the middle of a signal: put the switch back as it was
            if (left % 2 == 1) flip(mc);
            told = toldBag = false;
            left = wait = 0;
            SEEN.clear();
            SIGNALLED.clear();
            SIGNALLED_BAGS.clear();
            return;
        }
        send(mc);
        receive(mc);
    }

    private static void send(Minecraft mc) {
        if (wait > 0) wait--;
        boolean out = mc.gui.screen() instanceof TabletScreen;
        // a server with the mod passes the real message on, and alone there is nobody to tell
        boolean wanted = Config.get().capeSignal && !mc.hasSingleplayerServer() && !ClientPlayNetworking.canSend(Held.TYPE);
        boolean bag = HeldLayer.digging(mc.player);
        boolean wantedBag = Config.get().capeSignal && !mc.hasSingleplayerServer()
                && !ClientPlayNetworking.canSend(Bag.TYPE);
        if (left == 0 && wait == 0) {
            boolean tablet = out != told && (wanted || told);
            if (tablet || bag != toldBag && (wantedBag || toldBag)) {
                // every switch shows on this skin: better to say nothing than to have it blink
                // what happened goes to the log, so that "nobody sees it" can be traced
                KpkClient.LOG.info("Signal: {} {}, switch {}", tablet ? "tablet" : "backpack",
                        (tablet ? out : bag) ? "out" : "away", channel);
                if (tablet) {
                    told = out;
                    left = out ? OUT : AWAY;
                } else {
                    toldBag = bag;
                    left = bag ? BAG_OUT : BAG_AWAY;
                }
            }
        }
        if (left > 0 && wait == 0) {
            flip(mc);
            // the last flick is followed by enough silence for the others to count them
            wait = --left > 0 ? STEP : QUIET + 4;
        }
    }

    private static void flip(Minecraft mc) {
        mc.options.setModelPart(channel, !mc.options.isModelPartEnabled(channel));
        mc.options.broadcastOptions();
    }

    private static void receive(Minecraft mc) {
        Set<UUID> here = new HashSet<>();
        for (var player : mc.level.players()) {
            if (player == mc.player) continue;
            UUID id = player.getUUID();
            here.add(id);
            int parts = 0;
            for (PlayerModelPart part : PlayerModelPart.values())
                if (player.isModelPartShown(part)) parts |= 1 << part.ordinal();
            Seen seen = SEEN.get(id);
            // a hand that strikes or builds, or a walk away, means nothing is held: a lost "put away" mends itself
            if (seen != null && seen.spot != null && (player.isSwinging() || player.position().distanceToSqr(seen.spot) > 6)) {
                if (SIGNALLED.remove(id)) HeldLayer.OTHERS.remove(id);
                if (SIGNALLED_BAGS.remove(id)) HeldLayer.BAGS.remove(id);
                seen.spot = null;
            }
            if (seen == null) {
                seen = new Seen();
                seen.parts = parts;
                SEEN.put(id, seen);
            } else if (parts != seen.parts) {
                // a signal flicks one switch at a time; several at once is somebody in the skin settings
                if (Integer.bitCount(parts ^ seen.parts) == 1) seen.flips++;
                seen.parts = parts;
                seen.quiet = 0;
            } else if (seen.flips > 0 && ++seen.quiet >= QUIET) {
                if (seen.flips == OUT && SIGNALLED.add(id)) HeldLayer.OTHERS.add(id);
                if (seen.flips == AWAY && SIGNALLED.remove(id)) HeldLayer.OTHERS.remove(id);
                if (seen.flips == BAG_OUT && SIGNALLED_BAGS.add(id)) HeldLayer.BAGS.add(id);
                if (seen.flips == BAG_AWAY && SIGNALLED_BAGS.remove(id)) HeldLayer.BAGS.remove(id);
                KpkClient.LOG.info("Signal: {} flicked {} times (with the mod: {})", player.getGameProfile().name(),
                        seen.flips, SIGNALLED.contains(id) || SIGNALLED_BAGS.contains(id));
                seen.flips = 0;
                seen.spot = player.position();
            }
        }
        SEEN.keySet().retainAll(here);
        SIGNALLED.removeIf(id -> {
            if (here.contains(id)) return false;
            HeldLayer.OTHERS.remove(id);
            return true;
        });
        SIGNALLED_BAGS.removeIf(id -> {
            if (here.contains(id)) return false;
            HeldLayer.BAGS.remove(id);
            return true;
        });
    }
}
