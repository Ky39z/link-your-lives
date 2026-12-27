package ru.syncmod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

public final class Payloads {
    public record OwnDrop(java.util.UUID id, boolean tracked) implements CustomPacketPayload {
        public static final Type<OwnDrop> TYPE = Payloads.type("own_drop");
        public static final StreamCodec<RegistryFriendlyByteBuf, OwnDrop> CODEC = StreamCodec.composite(
                net.minecraft.core.UUIDUtil.STREAM_CODEC, OwnDrop::id,
                ByteBufCodecs.BOOL, OwnDrop::tracked, OwnDrop::new);
        @Override public Type<OwnDrop> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("syncmod", name));
    }

    /** Что игрок реально нажимает. */
    public record Keys(boolean jump, boolean sneak) implements CustomPacketPayload {
        public static final Type<Keys> TYPE = Payloads.type("keys");
        public static final StreamCodec<RegistryFriendlyByteBuf, Keys> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Keys::jump, ByteBufCodecs.BOOL, Keys::sneak, Keys::new);
        @Override public Type<Keys> type() { return TYPE; }
    }

    /** Что клиент должен "нажать" из-за других игроков. */
    public record Force(boolean jump, boolean sneak, int dim) implements CustomPacketPayload {
        public static final Type<Force> TYPE = Payloads.type("force");
        public static final StreamCodec<RegistryFriendlyByteBuf, Force> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Force::jump, ByteBufCodecs.BOOL, Force::sneak,
                ByteBufCodecs.VAR_INT, Force::dim, Force::new);
        @Override public Type<Force> type() { return TYPE; }
    }

    /** Действие в меню: -1 открыть, 0..10 переключить, 100+ изменить период на delta секунд. */
    public record Action(int code, int delta) implements CustomPacketPayload {
        public static final Type<Action> TYPE = Payloads.type("action");
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::code, ByteBufCodecs.VAR_INT, Action::delta, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }

    /** Все настройки: 11 переключателей, затем по три числа на каждый период. */
    public record State(List<Integer> values) implements CustomPacketPayload {
        public static final Type<State> TYPE = Payloads.type("state");
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), State::values, State::new);
        @Override public Type<State> type() { return TYPE; }
    }
}
