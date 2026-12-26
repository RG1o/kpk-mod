package ua.kpk.net;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.UUID;

/** "This player has the tablet out (or put it away)". */
public record Held(UUID who, boolean out) implements CustomPacketPayload {
    public static final Type<Held> TYPE = new Type<>(Identifier.fromNamespaceAndPath("kpk", "held"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = CustomPacketPayload.codec(
            (value, buf) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, value.who);
                buf.writeBoolean(value.out);
            },
            buf -> new Held(UUIDUtil.STREAM_CODEC.decode(buf), buf.readBoolean()));

    @Override
    public Type<Held> type() {
        return TYPE;
    }
}
