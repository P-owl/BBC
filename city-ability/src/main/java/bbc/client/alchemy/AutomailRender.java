package bbc.client.alchemy;

import bbc.job.alchemy.*;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 클라이언트: 진리의 통행료로 잃은 몸과 오토메일을 플레이어 모델에 그림.
 *   팔(오른팔): 잃으면 팔이 사라짐 → 오토메일 의수를 달면 강철 팔
 *   다리(왼다리): 잃으면 다리가 사라지고 나무 의족 → 오토메일 의족을 달면 강철 다리
 *   오토메일 연성 중에는 의수/의족 바깥쪽에 칼날이 솟음
 */
public class AutomailRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public record Body(String toll, String automail, int buff) {
        public boolean armGone() { return "arm".equals(toll); }
        public boolean legGone() { return "leg".equals(toll); }
        public boolean armMetal() { return armGone() && "arm".equals(automail); }
        public boolean legMetal() { return legGone() && "leg".equals(automail); }
        /** 오토메일 연성(의수 칼날) 또는 무기 연성(공중) 칼날 */
        public boolean armBlade() { return (buff & 7) == 1 || (buff & 8) != 0; }
        public boolean legBlade() { return (buff & 7) == 2 || (buff & 16) != 0; }
    }

    public static final Map<UUID, Body> BODIES = new HashMap<>();

    // ── 의체 집행자 의수 (대행자): 서버 신호 "#prosth:hold|blade|launch|off" — hold 가 2.5초 끊기면 내려놓음 ──
    private static final Map<Integer, long[]> PROSTH = new java.util.concurrent.ConcurrentHashMap<>();   // [마지막 신호 ms, 모드 0 금속 · 1 칼날 · 2 팔뚝 발사됨 · 3 장갑 낀 팔에 칼날만]
    private static final Identifier STEEL = Identifier.of("bbc", "textures/entity/prosthesis.png");
    public static boolean handleProsth(int id, String motion) {
        if (!motion.startsWith("#prosth:")) return false;
        String a = motion.substring(8);
        long now = System.currentTimeMillis();
        long[] cur = PROSTH.get(id);
        switch (a) {
            case "off" -> PROSTH.remove(id);
            case "hold" -> { if (cur == null || cur[1] == 0 || cur[1] == 3 || now - cur[0] > bbc.client.ShotRig.msPerTick() * 30) PROSTH.put(id, new long[]{now, 0}); }   // 칼날·발사 중엔 그대로
            case "blade" -> PROSTH.put(id, new long[]{now, cur != null && cur[1] != 3 ? 1 : 3});
            case "launch" -> PROSTH.put(id, new long[]{now, 2});
            case "saw" -> SAW.put(id, now);
            default -> { }
        }
        return true;
    }
    public static void clearProsth() { PROSTH.clear(); SAW.clear(); }
    /** 정강이 톱날 (5:53.5~5:54.5: 정강이 바깥쪽을 따라 톱니 체인) — 신호 뒤 1초 */
    private static final Map<Integer, Long> SAW = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Identifier SAW_TEX = Identifier.of("bbc", "textures/entity/leg_saw.png");

    public static Body body(UUID id) { return BODIES.get(id); }

    private static final Identifier METAL = Identifier.of("bbc", "textures/entity/automail_metal.png");
    private static final Identifier WOOD = Identifier.of("bbc", "textures/entity/wood_peg.png");
    private static final Identifier BLADE = Identifier.of("bbc", "textures/entity/automail_blade.png");

    // 텍스처 영역 (64x32): 금속 L=밝은 판(0,0) D=어두운 강철(32,0) P=광택(0,16) B=볼트·놋쇠(32,16)
    //                      칼날 S=칼몸(0,0) E=날 끝 하이라이트(32,0) M=손잡이·받침(0,16)
    //                      나무 W=나무(0,0) T=가죽끈(32,0) I=쇠(32,16)
    private static final int[] L = {0, 0}, D = {32, 0}, P = {0, 16}, B = {32, 16};

    // ── 오토메일 의수 (오른팔 좌표: x -3~1, y -2~10, z -2~2) ──
    // 팔꿈치(굽힘)를 따라가게 위팔(METAL_ARM)·아래팔(METAL_ARM_LO) 로 나눔. 굽힘 축 = 팔 피벗에서 4픽셀 아래
    static final ModelPart METAL_ARM = part(
            box(D, -2.6f, -1.5f, -1.6f, 3.2f, 5.5f, 3.2f),          // 위팔 뼈대
            box(L, -3.9f, -2.8f, -2.8f, 5.6f, 3.4f, 5.6f),          // 어깨 장갑
            box(P, -4.0f, 0.4f, -2.9f, 5.8f, 0.7f, 5.8f),           // 어깨 테두리
            box(L, -3.2f, 1.2f, -2.2f, 4.4f, 2.4f, 4.4f));          // 위팔 판
    static final ModelPart METAL_ARM_LO = part(
            box(D, -3.3f, 3.6f, -2.3f, 4.6f, 1.8f, 4.6f),           // 팔꿈치 관절
            box(B, -3.7f, 4.1f, -0.5f, 0.5f, 0.9f, 1.0f),           // 관절 볼트(바깥)
            box(B, 0.9f, 4.1f, -0.5f, 0.5f, 0.9f, 1.0f),            // 관절 볼트(안쪽)
            box(L, -3.15f, 5.3f, -2.15f, 4.3f, 3.6f, 4.3f),         // 아래팔 판
            box(P, -3.45f, 5.7f, -1.3f, 0.35f, 2.8f, 2.6f),         // 아래팔 홈(바깥)
            box(D, -2.7f, 8.9f, -1.7f, 3.4f, 0.7f, 3.4f),           // 손목
            box(L, -2.95f, 9.5f, -1.85f, 3.9f, 1.7f, 3.7f),         // 손바닥
            box(D, -2.7f, 11.1f, -1.75f, 3.4f, 1.3f, 0.75f),        // 손가락 1
            box(D, -2.7f, 11.1f, -0.85f, 3.4f, 1.5f, 0.75f),        // 손가락 2
            box(D, -2.7f, 11.1f, 0.05f, 3.4f, 1.4f, 0.75f),         // 손가락 3
            box(D, -2.7f, 11.1f, 0.95f, 3.4f, 1.1f, 0.75f),         // 손가락 4
            box(P, -0.4f, 9.7f, -2.3f, 1.0f, 1.9f, 0.7f));          // 엄지

    // ── 오토메일 의족 (왼다리 좌표: x -2~2, y 0~12, z -2~2) ──
    // 무릎 굽힘을 따라가게 허벅지(METAL_LEG)·정강이(METAL_LEG_LO). 굽힘 축 = 6픽셀 아래
    static final ModelPart METAL_LEG = part(
            box(D, -2.6f, 0, -2.6f, 5.2f, 1.0f, 5.2f),              // 허벅지 고정 링
            box(L, -2.35f, 1.0f, -2.35f, 4.7f, 3.5f, 4.7f));        // 허벅지 판
    static final ModelPart METAL_LEG_LO = part(
            box(D, -2.25f, 4.5f, -2.25f, 4.5f, 1.6f, 4.5f),         // 무릎 관절
            box(P, -1.6f, 4.1f, -2.9f, 3.2f, 2.4f, 0.8f),           // 무릎 덮개
            box(B, -2.6f, 4.9f, -0.5f, 0.4f, 0.8f, 1.0f),           // 무릎 볼트
            box(B, 2.2f, 4.9f, -0.5f, 0.4f, 0.8f, 1.0f),
            box(L, -2.1f, 6.1f, -2.1f, 4.2f, 4.4f, 4.2f),           // 정강이 판
            box(D, -1.4f, 6.4f, -2.6f, 2.8f, 3.6f, 0.6f),           // 정강이 보호대
            box(P, -0.5f, 6.3f, 2.0f, 1.0f, 4.0f, 0.6f),            // 뒤쪽 피스톤 막대
            box(D, -1.7f, 10.5f, -1.7f, 3.4f, 0.7f, 3.4f),          // 발목
            box(L, -2.3f, 11.2f, -3.4f, 4.6f, 0.8f, 5.6f),          // 발
            box(D, -2.2f, 11.1f, -3.7f, 4.4f, 0.9f, 1.1f));         // 발끝 덮개

    // ── 나무 의족 ──
    private static final int[] W = {0, 0}, T = {32, 0}, I = {32, 16};
    static final ModelPart PEG_LEG = part(
            box(W, -2.3f, 0, -2.3f, 4.6f, 3.6f, 4.6f),              // 허벅지 받침
            box(T, -2.45f, 0.6f, -2.45f, 4.9f, 0.7f, 4.9f),         // 가죽끈 1
            box(T, -2.45f, 2.3f, -2.45f, 4.9f, 0.7f, 4.9f),         // 가죽끈 2
            box(W, -1.3f, 3.6f, -1.3f, 2.6f, 2.0f, 2.6f));          // 이음목
    static final ModelPart PEG_LEG_LO = part(
            box(W, -0.95f, 5.6f, -0.95f, 1.9f, 3.4f, 1.9f),         // 막대 위
            box(W, -0.75f, 9.0f, -0.75f, 1.5f, 2.4f, 1.5f),         // 막대 아래 (가늘어짐)
            box(I, -1.0f, 11.3f, -1.0f, 2.0f, 0.7f, 2.0f));         // 쇠 마개

    // ── 칼날 (오토메일 연성) ──
    private static final int[] S = {0, 0}, E = {32, 0}, M = {0, 16};
    /** 오른팔 아래팔 바깥쪽에서 뻗어 주먹 너머로 길게 */
    static final ModelPart ARM_BLADE = bladePart(-3.6f, 5.6f, 0f, 0.12f, 0f, 13.5f, true);
    /** 왼다리 정강이 바깥쪽에서 아래·앞쪽으로 */
    // ── 의체 집행자 의수 (받은 영상 5:20~5:35 · 6:37~7:03 · 7:28~7:29): 소매 밖으로 나온 아래팔과 손만 — 상아빛 뼈 같은 판 두 장이 팔뚝을 감싸고
    //    판 사이와 마디는 검은 틈, 손가락은 마디마디 나뉜 길쭉한 판, 팔뚝 속은 검은 나선 스프링 · 팔꿈치 접속부는 주황빛 소켓 (팔뚝을 쏘면 드러남, 7:29).
    //    큰 상자 몇 개 + 텍스처 (판 · 틈 · 마디는 그림으로). 텍스처 prosthesis.png: L 팔뚝 판 · D 검은 틈/속 · P 손가락 마디 · B 소켓
    // 텍스처는 4배 해상도(256x128)로 상자마다 자리를 따로 둠 — 손가락 사이 틈 · 판 사이 틈까지 그림 (tools/gen_prosthesis.py)
    static final ModelPart PROS_LO = part(
            box(new int[]{0, 10}, -3.4f, 3.7f, -2.4f, 4.8f, 0.6f, 4.8f),            // 소매 끝에 물린 검은 이음
            box(new int[]{0, 0}, -3.25f, 4.2f, -2.25f, 4.5f, 4.1f, 4.5f),          // 팔뚝 (뼈 같은 판 두 장)
            box(new int[]{20, 12}, -2.6f, 8.2f, -1.6f, 3.2f, 0.6f, 3.2f),          // 손목 (가는 검은 마디)
            box(new int[]{20, 0}, -3.1f, 8.8f, -2.1f, 4.2f, 1.5f, 4.2f),           // 손등·손바닥
            box(new int[]{20, 6}, -3.0f, 10.3f, -2.05f, 4.0f, 1.7f, 2.9f),         // 손가락 넷
            box(new int[]{38, 0}, 0.55f, 8.9f, -1.9f, 0.9f, 1.9f, 1.3f));          // 엄지 (몸 쪽)
    static final ModelPart PROS_SOCKET = part(
            box(new int[]{0, 10}, -3.4f, 3.7f, -2.4f, 4.8f, 0.6f, 4.8f),
            box(new int[]{36, 12}, -2.7f, 4.3f, -1.7f, 3.4f, 0.5f, 3.4f));         // 팔뚝이 떠난 자리: 주황빛 소켓
    /** 5:20.5: 팔뚝 아래쪽(손바닥 쪽)에서 손목부터 팔꿈치 너머로 길게 뻗는 칼날 */
    static final ModelPart PROS_BLADE = bladeUp();
    private static ModelPart bladeUp() { ModelPart b = bladePart(-1.0f, 9.6f, -2.5f, 0f, (float) Math.PI, 12f, true); return b; }

    // ── 의체 집행자 정강이 톱날 (받은 영상 5:53.4~5:54.6): 정강이를 앞뒤로 꿰뚫은 회녹색 가이드 바 (무릎→발끝 아래, 둥근 코) ·
    //    그 둘레를 도는 베이지 체인 (리벳 링크) · 체인에서 비스듬히 솟은 원뿔 톱니. 큰 판 둘 + 텍스처 leg_saw.png (tools/gen_legsaw.py)
    //    바: 두께 0.7 · 앞뒤로 정강이 밖 1.9칸씩 · 톱니 판: 두께 0 (바 바깥 톱니만 그림). 체인이 도는 모양은 프레임 둘을 번갈아
    private static ModelPart legSaw(int barV, int teethV) {
        return part(box(new int[]{0, barV}, -0.35f, 6.0f, -3.9f, 0.7f, 6.6f, 7.8f),
                    box(new int[]{18, teethV}, 0f, 5.6f, -5.9f, 0f, 9.0f, 11.8f));
    }
    static final ModelPart SAW_A = legSaw(0, 0), SAW_B = legSaw(15, 9);
    static final ModelPart LEG_BLADE = bladePart(2.4f, 5.8f, -0.4f, -0.12f, -0.35f, 10f, false);

    /** 받침 + 칼몸(점점 가늘어짐) + 날 하이라이트 + 등줄 */
    private static ModelPart bladePart(float px, float py, float pz, float roll, float pitch, float len, boolean outerNegX) {
        float sx = outerNegX ? -0.5f : 0.1f; // 칼날 두께 방향 위치
        java.util.List<ModelPart.Cuboid> c = new java.util.ArrayList<>();
        c.add(boxAt(M, outerNegX ? -0.9f : 0.0f, -1.2f, -1.3f, 0.9f, 2.6f, 2.6f));   // 받침
        float[][] segs = {{0, 0.34f, 3.0f}, {0.34f, 0.62f, 2.5f}, {0.62f, 0.84f, 1.8f}, {0.84f, 0.95f, 1.0f}, {0.95f, 1.0f, 0.4f}};
        for (float[] sg : segs) {
            float y0 = sg[0] * len, y1 = sg[1] * len, wdt = sg[2];
            c.add(boxAt(S, sx, y0, -wdt / 2, 0.4f, y1 - y0 + 0.02f, wdt));                 // 칼몸
            c.add(boxAt(E, sx - 0.02f, y0, -wdt / 2 - 0.18f, 0.44f, y1 - y0 + 0.02f, 0.2f)); // 앞날 하이라이트
        }
        c.add(boxAt(M, sx - 0.05f, 0, 1.3f, 0.5f, len * 0.6f, 0.25f));                    // 등줄
        ModelPart blade = new ModelPart(c, Map.of());
        blade.setPivot(px, py, pz);
        blade.roll = roll;
        blade.pitch = pitch;
        return new ModelPart(List.of(), Map.of("blade", blade));
    }

    public AutomailRender(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (player.isInvisible()) return;
        long[] ps = PROSTH.get(player.getId());
        if (ps != null && System.currentTimeMillis() - ps[0] > (ps[1] == 0 ? bbc.client.ShotRig.holdMs() : bbc.client.ShotRig.msPerTick() * 120)) { PROSTH.remove(player.getId()); ps = null; }
        if (ps != null) {   // 의체 집행자: 오른팔 위에 금속 의수 (큰 판 몇 개 + 텍스처) · 칼날 · 발사 중엔 팔뚝이 없음
            PlayerEntityModel<AbstractClientPlayerEntity> m = getContextModel();
            float[] armBend = bbc.client.BbcClient.bend(player, "rightArm");
            int mode = (int) ps[1];
            if (mode != 3) drawLower(mode == 2 ? PROS_SOCKET : PROS_LO, m.rightArm, armBend, 4f, STEEL, matrices, vcp, light);   // 위팔은 소매 그대로
            if (mode == 1 || mode == 3) drawLower(PROS_BLADE, m.rightArm, armBend, 4f, BLADE, matrices, vcp, light);
        }
        Long sw = SAW.get(player.getId());
        if (sw != null) {
            if (System.currentTimeMillis() - sw > bbc.client.ShotRig.msPerTick() * 20) SAW.remove(player.getId());
            else {
                PlayerEntityModel<AbstractClientPlayerEntity> m = getContextModel();
                ModelPart saw = (player.age & 1) == 0 ? SAW_A : SAW_B;   // 체인이 돎
                drawLower(saw, m.rightLeg, bbc.client.BbcClient.bend(player, "rightLeg"), 6f, SAW_TEX, matrices, vcp, light);
                drawLower(saw, m.leftLeg, bbc.client.BbcClient.bend(player, "leftLeg"), 6f, SAW_TEX, matrices, vcp, light);
            }
        }
        Body b = body(player.getUuid());
        if (b == null) return;
        PlayerEntityModel<AbstractClientPlayerEntity> m = getContextModel();
        // 모션(playerAnimator)의 팔꿈치·무릎 굽힘: 진짜 팔다리는 bendy-lib 가 꺾는데 덧그린 강철 팔다리는 안 꺾여서 따로 맞춤
        float[] armBend = bbc.client.BbcClient.bend(player, "rightArm");
        float[] legBend = bbc.client.BbcClient.bend(player, "leftLeg");
        if (b.armMetal()) {
            draw(METAL_ARM, m.rightArm, METAL, matrices, vcp, light);
            drawLower(METAL_ARM_LO, m.rightArm, armBend, 4f, METAL, matrices, vcp, light);
        }
        if (b.armBlade()) drawLower(ARM_BLADE, m.rightArm, armBend, 4f, BLADE, matrices, vcp, light);   // 맨팔이면 장갑 낀 팔에
        if (b.legGone()) {
            Identifier tex = b.legMetal() ? METAL : WOOD;
            draw(b.legMetal() ? METAL_LEG : PEG_LEG, m.leftLeg, tex, matrices, vcp, light);
            drawLower(b.legMetal() ? METAL_LEG_LO : PEG_LEG_LO, m.leftLeg, legBend, 6f, tex, matrices, vcp, light);
            if (b.legMetal() && b.legBlade()) drawLower(LEG_BLADE, m.leftLeg, legBend, 6f, BLADE, matrices, vcp, light);
        }
    }

    /** 1인칭 팔 (PlayerRendererMixin 에서 호출) */
    public static void drawFirstPersonArm(Body b, ModelPart arm, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        draw(METAL_ARM, arm, METAL, matrices, vcp, light);
        drawLower(METAL_ARM_LO, arm, null, 4f, METAL, matrices, vcp, light);
        if (b.armBlade()) drawLower(ARM_BLADE, arm, null, 4f, BLADE, matrices, vcp, light);
    }

    private static void draw(ModelPart part, ModelPart follow, Identifier tex, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        part.copyTransform(follow);
        VertexConsumer vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(tex));
        part.render(matrices, vc, light, OverlayTexture.DEFAULT_UV);
    }

    /** 굽힘 아래쪽 절반: 팔다리 변환 → (피벗에서 mid 픽셀 아래를 축으로) 굽힘만큼 돌림 → 그림. playerAnimator 가 손에 든 아이템을 꺾는 방식과 같음 */
    private static void drawLower(ModelPart part, ModelPart follow, float[] bend, float mid, Identifier tex, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        matrices.push();
        follow.rotate(matrices);
        if (bend != null && bend[1] != 0f) {
            float off = mid / 16f;
            matrices.translate(0, off, 0);
            float ax = -bend[0];
            matrices.multiply(new org.joml.Quaternionf().rotateAxis(bend[1], (float) Math.cos(ax), 0, (float) Math.sin(ax)));
            matrices.translate(0, -off, 0);
        }
        part.setPivot(0, 0, 0);
        part.setAngles(0, 0, 0);
        VertexConsumer vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(tex));
        part.render(matrices, vc, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    private static ModelPart.Cuboid box(int[] uv, float x, float y, float z, float sx, float sy, float sz) {
        return new ModelPart.Cuboid(uv[0], uv[1], x, y, z, sx, sy, sz, 0, 0, 0, false, 64, 32, EnumSet.allOf(Direction.class));
    }

    private static ModelPart.Cuboid boxAt(int[] uv, float x, float y, float z, float sx, float sy, float sz) { return box(uv, x, y, z, sx, sy, sz); }

    private static ModelPart part(ModelPart.Cuboid... cuboids) {
        return new ModelPart(List.of(cuboids), Map.of());
    }
}
