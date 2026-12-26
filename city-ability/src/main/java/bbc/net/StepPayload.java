package bbc.net;

import bbc.Bbc;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** 클라이언트 → 서버: 이동기의 다음 한 걸음 (디딜 자리 · 그 아래 땅 높이 · 벽을 오르는 중인가) — 서버가 주변 사람에게 전함 */
public record StepPayload(double x, double top, double z, double base, boolean wall) implements CustomPayload {
    public static final CustomPayload.Id<StepPayload> ID = new CustomPayload.Id<>(Identifier.of(Bbc.MOD_ID, "step"));
    public static final PacketCodec<RegistryByteBuf, StepPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.DOUBLE, StepPayload::x, PacketCodecs.DOUBLE, StepPayload::top, PacketCodecs.DOUBLE, StepPayload::z, PacketCodecs.DOUBLE, StepPayload::base, PacketCodecs.BOOL, StepPayload::wall, StepPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() { return ID; }
}
