package bbc.job.kotone;

import bbc.combat.Motion;
import bbc.job.JobSkills;
import bbc.job.Stamina;
import bbc.move.Travel;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;

/**
 * 코토네 이동기 '오선 대시' (참고: 사용자가 준 ABA 미쿠 각성 기술의 대시 부분 — 동작 · 이펙트의 원리만, 공격은 없음).
 * 두 팔을 뒤로 벌린 채 잰걸음으로 내달리고, 뒤로 좌우 세 줄씩 빛나는 오선이 휘어 따라오며 음표가 튀어나옴 (그림은 client/KotoneFx.Staff).
 * V 톡 = 1.2초 · 누르고 있으면 5초까지. 앞이 막히면 4칸까지 뛰어넘음. 다리는 모델 자체 달리기 애니메이션
 */
final class KotoneTravel implements Travel.Kit {
    static final KotoneTravel INSTANCE = new KotoneTravel();
    private KotoneTravel() {}

    private static final int MIN = 24, MAX = 100;
    private static final double SPEED = 0.9, JUMP = 4.3, START = 10, COST = 0.4;

    @Override
    public void start(ServerPlayerEntity p, boolean sneak) {
        if (!p.isOnGround()) return;
        if (!Stamina.spend(p, START)) { JobSkills.bar(p, "스태미나가 모자랍니다", Formatting.RED); return; }
        Travel.begin(p, this, "run");
        Travel.rest(p, MIN);
        Travel.run(p, SPEED, JUMP, 1);
        Motion.play(p, "ysm:kt_dash");
        KtFx.hearts(p.getServerWorld(), p.getPos().add(0, 0.6, 0), 4, 0.3);
        p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_ALLAY_ITEM_THROWN, SoundCategory.PLAYERS, 1f, 1.2f);
    }

    @Override
    public void key(ServerPlayerEntity p, Travel.State s, int key) { if (key == Travel.STOP) stop(p); }

    @Override
    public void tick(ServerPlayerEntity p, Travel.State s) {
        if (p.isTouchingWater() || s.age() >= MAX || s.age() >= MIN && !s.held || !Stamina.spend(p, COST)) stop(p);
    }

    private static void stop(ServerPlayerEntity p) {
        Travel.end(p);
        Travel.rest(p, 20);
        Motion.play(p, "ysm:kt_dash_end");
    }

    @Override
    public void cut(ServerPlayerEntity p, Travel.State s) {
        if ("ysm:kt_dash".equals(Motion.last(p))) Motion.play(p, "ysm:kt_dash_end");
        Travel.rest(p, 20);
    }
}
