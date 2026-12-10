package bbc.client.ysm;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 시험: 우리 모션(playerAnimator)의 그 프레임 자세를 YSM 뼈 슬롯에 씀 — YSM 모델이 우리 기술 모션을 그대로 따라 하게.
 * 슬롯 12칸 중 0~2 = 회전(라디안, ZYX 순으로 합성), 3~5 = 위치(픽셀, x 는 뒤집혀 읽힘) — EpicYSM (MIT) 이 YSM 바이트코드에서 읽은 배치.
 *
 * 좌표: 바닐라 모델 공간은 Y 아래 · 앞 -Z, YSM 은 Y 위 · 앞 -Z (Z 축 180° 돌린 관계) → 팔다리 회전은 (-x, -y, z).
 * 모션 값이 바닐라 값에 얼마나 섞였는지는 기준값 0 과 1 을 넣어 비교해서 앎 (페이드 중이면 그만큼 YSM 자기 값과 섞음,
 * 모션이 안 잡은 축이면 YSM 자기 애니메이션 그대로 둠).
 * 부호는 게임 안에서 /bbcysm sign · bodysign · bodypos · bend 로 맞춰 볼 수 있음.
 */
final class YsmBridge {
    private YsmBridge() {}

    static final float[] SIGN = {-1f, -1f, 1f};
    static final float[] BODY = {1f, 1f, 1f};
    static final float[] BODYPOS = {1f, 1f, 1f};
    static float ARM_BEND = 1f, LEG_BEND = 1f;
    /** playerAnimator 의 몸 회전 중심 (발에서 0.7칸 위) — 픽셀 */
    private static final float BODY_PIVOT = 0.7f * 16f;

    private static final String[][] LIMBS = {
            {"rightArm", "RightArm", "RightForeArm"},
            {"leftArm", "LeftArm", "LeftForeArm"},
            {"rightLeg", "RightLeg", "RightLowerLeg"},
            {"leftLeg", "LeftLeg", "LeftLowerLeg"},
            {"head", "Head", null},
    };
    /** 모션이 도는 동안 YSM 자체 흔들림을 빼서 쉬는 자세로 되돌리는 몸통 뼈 (팔·머리가 그 아래 매달려 있음) */
    private static final String[] TRUNK = {"AllBody", "UpBody", "UpperBody", "Arm", "DownBody", "AllHead", "AllaHead", "MHead"};

    /** 지난 프레임에 우리가 쓴 뼈 — 모션이 끝나면 한 번 쉬는 자세로 돌려놓음 */
    private static final Set<YsmProbe.Bone> TOUCHED = Collections.newSetFromMap(new IdentityHashMap<>());

    static void apply(AbstractClientPlayerEntity player, YsmProbe.Skel s) {
        if (!(player instanceof dev.kosmx.playerAnim.impl.IAnimatedPlayer ap)) return;
        var a = ap.playerAnimator_getAnimation();
        if (a == null || !a.isActive()) { release(s); return; }
        float td = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
        a.setTickDelta(td);
        Set<YsmProbe.Bone> now = Collections.newSetFromMap(new IdentityHashMap<>());
        float wMax = 0f;

        for (String[] l : LIMBS) {
            YsmProbe.Bone b = s.get(l[1]);
            if (b == null) continue;
            Vec3f r0 = a.get3DTransform(l[0], TransformType.ROTATION, new Vec3f(0f, 0f, 0f));
            Vec3f r1 = a.get3DTransform(l[0], TransformType.ROTATION, new Vec3f(1f, 1f, 1f));
            float[] v0 = {r0.getX(), r0.getY(), r0.getZ()}, v1 = {r1.getX(), r1.getY(), r1.getZ()};
            float[] rest = {b.rx, b.ry, b.rz};
            float w = 0f;
            for (int i = 0; i < 3; i++) {
                float wi = clamp(1f - (v1[i] - v0[i]));
                if (wi < 0.001f) continue;
                w = Math.max(w, wi);
                int k = b.at + i;
                b.m[k] = (1f - wi) * b.m[k] + SIGN[i] * v0[i] + wi * rest[i];
            }
            if (w < 0.001f) continue;
            now.add(b);
            wMax = Math.max(wMax, w);
            if (l[2] == null) continue;
            YsmProbe.Bone lower = s.get(l[2]);
            if (lower == null) continue;
            Vec3f bend = a.get3DTransform(l[0], TransformType.BEND, new Vec3f(0f, 0f, 0f));
            float sign = l[0].endsWith("Arm") ? ARM_BEND : LEG_BEND;
            float angle = sign * bend.getY() / w, axis = bend.getX();
            // 바닐라에서 굽힘 축 (cos a, 0, sin a) → YSM 공간 (-cos a, 0, sin a)
            Matrix3f r = new Matrix3f().rotation(angle, -(float) Math.cos(axis), 0f, (float) Math.sin(axis));
            r.mul(new Matrix3f().rotationZYX(lower.rz, lower.ry, lower.rx));
            Vector3f e = eulerZYX(r);
            blend(lower, 0, e.x, w); blend(lower, 1, e.y, w); blend(lower, 2, e.z, w);
            now.add(lower);
        }

        // 몸 전체 (playerAnimator 'body': 발에서 0.7칸 위를 중심으로 돌고 옮김) → Root
        YsmProbe.Bone root = s.get("Root") != null ? s.get("Root") : s.get("MRoot");
        if (root != null) {
            Vec3f r0 = a.get3DTransform("body", TransformType.ROTATION, new Vec3f(0f, 0f, 0f));
            Vec3f r1 = a.get3DTransform("body", TransformType.ROTATION, new Vec3f(1f, 1f, 1f));
            Vec3f p0 = a.get3DTransform("body", TransformType.POSITION, new Vec3f(0f, 0f, 0f));
            Vec3f p1 = a.get3DTransform("body", TransformType.POSITION, new Vec3f(1f, 1f, 1f));
            float[] rv0 = {r0.getX(), r0.getY(), r0.getZ()}, rv1 = {r1.getX(), r1.getY(), r1.getZ()};
            float[] pv0 = {p0.getX(), p0.getY(), p0.getZ()}, pv1 = {p1.getX(), p1.getY(), p1.getZ()};
            float w = 0f;
            float[] rot = new float[3], pos = new float[3];
            for (int i = 0; i < 3; i++) {
                float wr = clamp(1f - (rv1[i] - rv0[i])), wp = clamp(1f - (pv1[i] - pv0[i]));
                w = Math.max(w, Math.max(wr, wp));
                rot[i] = wr < 0.001f ? 0f : BODY[i] * rv0[i] / wr;
                pos[i] = wp < 0.001f ? 0f : BODYPOS[i] * pv0[i] / wp * 16f;
            }
            if (w >= 0.001f) {
                Matrix3f r = new Matrix3f().rotationZYX(rot[2], rot[1], rot[0]);
                Vector3f e = eulerZYX(new Matrix3f(r).mul(new Matrix3f().rotationZYX(root.rz, root.ry, root.rx)));
                // 중심 P 를 기준으로 돈 것 = 뼈 피벗 기준 회전 + 옮김 t = (P - 피벗) - R (P - 피벗) + 위치
                Vector3f d = new Vector3f(-root.px, BODY_PIVOT - root.py, -root.pz);
                Vector3f rd = r.transform(new Vector3f(d));
                float tx = d.x - rd.x + pos[0], ty = d.y - rd.y + pos[1], tz = d.z - rd.z + pos[2];
                blend(root, 0, e.x, w); blend(root, 1, e.y, w); blend(root, 2, e.z, w);
                blend(root, 3, -tx, w); blend(root, 4, ty, w); blend(root, 5, tz, w);
                now.add(root);
                wMax = Math.max(wMax, w);
            }
        }

        if (wMax > 0.001f) for (String n : TRUNK) {
            YsmProbe.Bone b = s.get(n);
            if (b == null || now.contains(b)) continue;
            blend(b, 0, b.rx, wMax); blend(b, 1, b.ry, wMax); blend(b, 2, b.rz, wMax);
            blend(b, 3, 0f, wMax); blend(b, 4, 0f, wMax); blend(b, 5, 0f, wMax);
            now.add(b);
        }

        for (YsmProbe.Bone b : TOUCHED) if (!now.contains(b)) rest(b);
        TOUCHED.clear();
        TOUCHED.addAll(now);
    }

    /** 다리를 끄거나 모션이 끝남 — 우리가 쓴 뼈를 쉬는 자세로 */
    static void release(YsmProbe.Skel s) {
        for (YsmProbe.Bone b : TOUCHED) rest(b);
        TOUCHED.clear();
    }

    private static void rest(YsmProbe.Bone b) {
        b.m[b.at] = b.rx; b.m[b.at + 1] = b.ry; b.m[b.at + 2] = b.rz;
        b.m[b.at + 3] = 0f; b.m[b.at + 4] = 0f; b.m[b.at + 5] = 0f;
    }

    private static void blend(YsmProbe.Bone b, int i, float target, float w) {
        int k = b.at + i;
        b.m[k] = (1f - w) * b.m[k] + w * target;
    }

    private static float clamp(float v) { return v < 0f ? 0f : v > 1f ? 1f : v; }

    /** R = Rz(z)·Ry(y)·Rx(x) 인 (x, y, z). JOML 은 mCR = C열 R행 */
    private static Vector3f eulerZYX(Matrix3f r) {
        float y = (float) Math.asin(Math.max(-1f, Math.min(1f, -r.m02)));
        float x = (float) Math.atan2(r.m12, r.m22);
        float z = (float) Math.atan2(r.m01, r.m00);
        return new Vector3f(x, y, z);
    }
}
