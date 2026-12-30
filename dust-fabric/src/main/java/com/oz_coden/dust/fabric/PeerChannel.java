package com.oz_coden.dust.fabric;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Fabric advertises the receiver for the current connection. V1 carries no application data. */
public record PeerChannel() implements CustomPacketPayload {
    public static final Type<PeerChannel> TYPE = new Type<>(Identifier.fromNamespaceAndPath("oz_coden_dust", "peer_v1"));

    @Override
    public Type<PeerChannel> type() { return TYPE; }

    public static void registerType() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, StreamCodec.unit(new PeerChannel()));
    }

    static void advertiseServer() {
        registerType();
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {});
    }
}
