package ua.kpk.net;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.UUID;

/** "This player is going through the backpack (or has stopped)". */
public record Bag(UUID who, boolean out) implements CustomPacketPayload {
    public static final Type<Bag> TYPE = new Type<>(Identifier.fromNamespaceAndPath("kpk", "bag"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Bag> CODEC = CustomPacketPayload.codec(
            (value, buf) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, value.who);
                buf.writeBoolean(value.out);
            },
            buf -> new Bag(UUIDUtil.STREAM_CODEC.decode(buf), buf.readBoolean()));

    @Override
    public Type<Bag> type() {
        return TYPE;
    }
}
