package bbc.job.priest;

import bbc.combat.CombatTag;
import bbc.combat.Motion;
import bbc.job.JobSkills;
import bbc.job.Stamina;
import bbc.move.Travel;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;

/** 신부 이동기 (방식 셋 공통): V = 빠르게 달리기 (전력질주의 두 배 남짓). 앞이 벽이면 알아서 뛰어넘음 (12칸까지). 다시 V / Shift = 멈춤 · Space 뜀 · S 감속 */
final class PriestTravel implements Travel.Kit {
    static final PriestTravel INSTANCE = new PriestTravel();
    private PriestTravel() {}

    private static final double SPEED = 0.64, JUMP = 12.3, COST = 0.45;

    @Override
    public void start(ServerPlayerEntity p, boolean sneak) {
        if (!p.isOnGround()) return;
        if (CombatTag.tagged(p)) { JobSkills.bar(p, "전투 중엔 쓸 수 없습니다", Formatting.GRAY); return; }
        if (Stamina.get(p) < 10) { JobSkills.bar(p, "스태미나가 모자랍니다", Formatting.RED); return; }
        Travel.begin(p, this, "run");
        Travel.run(p, SPEED, JUMP, 0);
        Motion.play(p, "mv_pr_run");
        p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.6f, 0.8f);
        JobSkills.bar(p, "질주 — 벽은 뛰어넘음 · V / Shift 멈추기 · Space 뜀 · S 감속", Formatting.GOLD);
    }

    @Override
    public void key(ServerPlayerEntity p, Travel.State s, int key) {
        if (key == Travel.PRESS || key == Travel.STOP) stop(p);
    }

    @Override
    public void tick(ServerPlayerEntity p, Travel.State s) {
        if (CombatTag.tagged(p) || p.isTouchingWater() || !Stamina.spend(p, COST)) { stop(p); return; }
        boolean air = !p.isOnGround();
        s.x = air ? s.x + 1 : 0;   // 떠 있던 틱
        if (s.x == 2 && s.mode.equals("run") && p.getY() > s.y) { s.mode = "jump"; Motion.play(p, "mv_pr_jump"); }
        else if (s.x == 6 && s.mode.equals("run")) { s.mode = "fall"; Motion.play(p, "mv_pr_fall"); }   // 높은 데서 그냥 떨어짐 (낮은 턱은 달리기 그대로)
        else if (air && s.mode.equals("jump") && s.x > 5 && p.getY() < s.y - 0.05) { s.mode = "fall"; Motion.play(p, "mv_pr_fall"); }
        else if (!air && (s.mode.equals("jump") || s.mode.equals("fall"))) {
            s.mode = "run";
            Motion.play(p, "mv_pr_run");
            p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_SMALL_FALL, SoundCategory.PLAYERS, 0.8f, 0.8f);
        }
        s.y = p.getY();
    }

    private static void stop(ServerPlayerEntity p) {
        Travel.end(p);
        Travel.cooldown(p, 10);
        Motion.play(p, "stop");
    }

    @Override
    public void cut(ServerPlayerEntity p, Travel.State s) {
        String m = Motion.last(p);
        if (m != null && m.startsWith("mv_")) Motion.play(p, "stop");
    }
}
