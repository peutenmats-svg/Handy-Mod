package de.lightness.handy;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class Net {
    // Client -> Server
    public static final int LIST = 0, MSG = 1, CALL = 2, ACCEPT = 3, HANGUP = 4;
    // Server -> Client
    public static final int CONTACTS = 10, INCOMING = 11, OUTGOING = 12, CONNECTED = 13, ENDED = 14, MESSAGE = 15, SENT = 16, INFO = 17;

    public static final int MAX_TEXT = 256;
    public static final int VOICE_BYTES = 320; // 40 ms

    public record Action(int kind, String name, String text) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(id("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::kind,
                ByteBufCodecs.STRING_UTF8, Action::name,
                ByteBufCodecs.STRING_UTF8, Action::text,
                Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }

    public record Event(int kind, String name, String text) implements CustomPacketPayload {
        public static final Type<Event> TYPE = new Type<>(id("event"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Event> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Event::kind,
                ByteBufCodecs.STRING_UTF8, Event::name,
                ByteBufCodecs.STRING_UTF8, Event::text,
                Event::new);
        @Override public Type<Event> type() { return TYPE; }
    }

    public record VoiceUp(byte[] data) implements CustomPacketPayload {
        public static final Type<VoiceUp> TYPE = new Type<>(id("voice_up"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VoiceUp> CODEC = StreamCodec.composite(
                ByteBufCodecs.byteArray(VOICE_BYTES), VoiceUp::data, VoiceUp::new);
        @Override public Type<VoiceUp> type() { return TYPE; }
    }

    public record VoiceDown(byte[] data) implements CustomPacketPayload {
        public static final Type<VoiceDown> TYPE = new Type<>(id("voice_down"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VoiceDown> CODEC = StreamCodec.composite(
                ByteBufCodecs.byteArray(VOICE_BYTES), VoiceDown::data, VoiceDown::new);
        @Override public Type<VoiceDown> type() { return TYPE; }
    }

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("handy", path); }
}
