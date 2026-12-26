package ua.kpk.net;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Runs wherever the world is hosted (Fabric server, LAN host): passes the state on to the other players. */
public class KpkServer implements ModInitializer {
    private static final Set<UUID> OUT = new HashSet<>();
    private static final Set<UUID> BAGS = new HashSet<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Held.TYPE, Held.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Held.TYPE, Held.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Held.TYPE, (payload, context) -> {
            UUID id = context.player().getUUID(); // never trust the id sent by a client
            if (payload.out()) OUT.add(id); else OUT.remove(id);
            broadcast(context.server(), new Held(id, payload.out()));
        });
        PayloadTypeRegistry.serverboundPlay().register(Bag.TYPE, Bag.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Bag.TYPE, Bag.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Bag.TYPE, (payload, context) -> {
            UUID id = context.player().getUUID();
            if (payload.out()) BAGS.add(id); else BAGS.remove(id);
            broadcast(context.server(), new Bag(id, payload.out()));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            for (UUID id : OUT) {
                if (ServerPlayNetworking.canSend(handler, Held.TYPE)) sender.sendPacket(new Held(id, true));
            }
            for (UUID id : BAGS) {
                if (ServerPlayNetworking.canSend(handler, Bag.TYPE)) sender.sendPacket(new Bag(id, true));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            if (OUT.remove(id)) broadcast(server, new Held(id, false));
            if (BAGS.remove(id)) broadcast(server, new Bag(id, false));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            OUT.clear();
            BAGS.clear();
        });
    }

    private static void broadcast(MinecraftServer server, CustomPacketPayload payload) {
        for (var player : PlayerLookup.all(server)) {
            if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
        }
    }
}
