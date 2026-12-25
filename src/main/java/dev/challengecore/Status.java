package dev.challengecore;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Server to client: every challenge that is on, as seen by the player who gets it. */
public record Status(List<Line> lines) implements CustomPacketPayload {
    public record Line(String id, String name, boolean paused, boolean everyone, boolean you, List<String> others) {
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Line::id, ByteBufCodecs.STRING_UTF8, Line::name,
                ByteBufCodecs.BOOL, Line::paused, ByteBufCodecs.BOOL, Line::everyone, ByteBufCodecs.BOOL, Line::you,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).cast(), Line::others, Line::new);
    }

    public static final Type<Status> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ChallengeCore.ID, "status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC =
            Line.CODEC.apply(ByteBufCodecs.<RegistryFriendlyByteBuf, Line>list()).map(Status::new, Status::lines);

    @Override
    public Type<Status> type() {
        return TYPE;
    }
}