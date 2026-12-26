package bbc.combat;

import bbc.job.JobSkills;
import bbc.job.Jobs;
import bbc.job.Stamina;
import bbc.net.CombatStatePayload;
import bbc.net.KeyPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 전투 모드. 켜져 있는 동안 Z~B 키가 기술이 되고, 스태미나 보스바와 기술 액션바가 보인다.
 * 평타·가드·대시는 Combat(전투 엔진)으로 넘긴다. 각성·스위치는 2단계.
 */
public final class CombatMode {
    private CombatMode() {}

    private static final Set<UUID> ACTIVE = new HashSet<>();
    private static int clock = 0;

    public static boolean active(ServerPlayerEntity p) { return ACTIVE.contains(p.getUuid()); }

    // ── 기술 칸을 누르고 있는지 (꾹 누르는 직업 기술용) ──
    private static final java.util.Map<UUID, Integer> HELD = new java.util.HashMap<>();
    private static final java.util.Map<UUID, Integer> LAST = new java.util.HashMap<>();
    private static final java.util.Map<UUID, Long> FAKE = new java.util.HashMap<>();
    /** 그 칸을 아직 누르고 있나 (촬영용 가짜 누름 포함) */
    public static boolean held(ServerPlayerEntity p, int slot) {
        Long fk = FAKE.get(p.getUuid());
        if (fk != null && Combat.now() < fk) return true;
        return slot >= 0 && (HELD.getOrDefault(p.getUuid(), 0) & (1 << slot)) != 0;
    }
    /** 마지막으로 누른 기술 칸 (없으면 -1) */
    public static int lastSlot(ServerPlayerEntity p) { return LAST.getOrDefault(p.getUuid(), -1); }
    /** 촬영: ticks 동안 누르고 있는 것처럼 */
    public static void fakeHold(ServerPlayerEntity p, int ticks) { FAKE.put(p.getUuid(), Combat.now() + ticks); }

    public static void toggle(ServerPlayerEntity p) { set(p, !active(p)); }

    public static void set(ServerPlayerEntity p, boolean on) {
        if (on && !Jobs.hasCombat(Jobs.entry(p))) {
            JobSkills.bar(p, "전투 기술이 있는 직업이 아닙니다", Formatting.GRAY);
            on = false;
        }
        if (!on && active(p) && CombatTag.tagged(p) && Jobs.hasCombat(Jobs.entry(p))) {   // 전투 중엔 끌 수 없음
            JobSkills.bar(p, "⚠ 전투 중엔 전투 모드를 끌 수 없습니다 (" + (CombatTag.left(p) / 20 + 1) + "초)", Formatting.RED);
            on = true;
        }
        if (on == active(p)) { ServerPlayNetworking.send(p, new CombatStatePayload(on)); return; }
        if (on) {
            ACTIVE.add(p.getUuid());
            Stamina.showBar(p);
            p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE.value(), SoundCategory.PLAYERS, 0.8f, 1.2f);
            JobSkills.bar(p, "⚔ 전투 모드", Formatting.GOLD);
            bbc.job.JobType jt0 = bbc.job.Jobs.type(bbc.job.Jobs.entry(p));
            Motion.play(p, jt0 != null && jt0.stance(p) != null ? "#stance:" + jt0.stance(p) : "#stance");
        } else {
            ACTIVE.remove(p.getUuid());
            Combat.releaseInputs(p);
            Motion.play(p, "#stance_off");
            Stamina.hideBar(p);
            p.sendMessage(Text.empty(), true);
        }
        ServerPlayNetworking.send(p, new CombatStatePayload(on));
    }

    /** 클라이언트 키 입력 처리 (서버 스레드에서 호출) */
    public static void onKey(ServerPlayerEntity p, int action) {
        if (action >= KeyPayload.SKILL_UP_BASE && action < KeyPayload.SKILL_UP_BASE + JobSkills.SLOTS)
            HELD.merge(p.getUuid(), ~(1 << (action - KeyPayload.SKILL_UP_BASE)), (a, b) -> a & b);
        else if (action >= KeyPayload.SKILL_BASE && action < KeyPayload.SKILL_BASE + JobSkills.SLOTS) {
            HELD.merge(p.getUuid(), 1 << (action - KeyPayload.SKILL_BASE), (a, b) -> a | b);
            LAST.put(p.getUuid(), action - KeyPayload.SKILL_BASE);
        }
        if (action == KeyPayload.TOGGLE) { toggle(p); return; }
        if (action == KeyPayload.GROWTH) { bbc.grow.GrowthNet.open(p); return; }
        if (action == KeyPayload.PICK) { bbc.job.PickMenu.open(p); return; }
        if (action >= KeyPayload.MOVE_BASE && action < KeyPayload.MOVE_BASE + 5) { bbc.move.Travel.onKey(p, action - KeyPayload.MOVE_BASE); return; }
        if (!active(p)) return;
        if (bbc.move.Travel.active(p) && action != KeyPayload.GUARD_UP && !(action >= KeyPayload.SKILL_UP_BASE && action < KeyPayload.SKILL_UP_BASE + JobSkills.SLOTS)) bbc.move.Travel.cut(p);   // 이동 중 공격 · 기술 · 대시 = 이동을 끊고 그대로
        switch (action) {
            case KeyPayload.M1 -> { Combat.m1(p, false); return; }
            case KeyPayload.M1_UP -> { Combat.m1(p, true); return; }
            case KeyPayload.GUARD_DOWN -> { Combat.guard(p, true); return; }
            case KeyPayload.GUARD_UP -> { Combat.guard(p, false); return; }
            default -> {}
        }
        if (action >= KeyPayload.DASH_BASE && action < KeyPayload.DASH_BASE + 4) { Combat.dash(p, action - KeyPayload.DASH_BASE); return; }
        if (action >= KeyPayload.SKILL_UP_BASE && action < KeyPayload.SKILL_UP_BASE + JobSkills.SLOTS) { Channel.release(p, action - KeyPayload.SKILL_UP_BASE); return; }
        if (action >= KeyPayload.SKILL_BASE && action < KeyPayload.SKILL_BASE + JobSkills.SLOTS) {
            if (!Combat.canAct(p) || Combat.channeling(p)) return; // 경직·다운·꾹 누르는 기술 중엔 기술 못 씀
            int k = action - KeyPayload.SKILL_BASE;
            bbc.job.JobType jt0 = Jobs.type(Jobs.entry(p));
            if (jt0 != null && jt0.slotOverride(p, k)) { pushHud(p); return; }   // 선택지 고르기 등
            // 기술을 쓰는 동안(그 기술 모션이 끝날 때까지)은 다른 기술을 못 씀
            Fighter f = Combat.of(p);
            if (Combat.now() < f.skillBusyUntil && f.skillMotion != null && f.skillMotion.equals(Motion.startedSince(p, f.skillStart))) return;
            if (Combat.now() < f.sealedUntil) { JobSkills.bar(p, "⚡ 기술이 봉인됨 (" + ((f.sealedUntil - Combat.now()) / 20 + 1) + "초)", net.minecraft.util.Formatting.AQUA); return; }
            long t0 = Combat.now();
            boolean used = Weapon.current(p) != null ? Weapon.useSkill(p, k) : JobSkills.useSlot(p, k);   // 무기 칸: 1·2 = 무기 기술
            if (used) {
                Combat.afterSkill(p, 6);
                String m = Motion.startedSince(p, t0);
                // 모션 끝 3틱 전까지 잠금 (꼬리는 대기 자세로 돌아가는 부분). 모션이 없으면 짧게
                f.skillBusyUntil = m != null ? t0 + Math.max(6, Motion.length(m) - 3) : t0 + 6;
                f.skillStart = t0;
                f.skillMotion = m;
            }
            return;
        }
        if (action == KeyPayload.AWAKEN) { Awaken.press(p); return; }
        if (action == KeyPayload.SLOT_BASE) { Weapon.cycle(p); return; }
        if (action == KeyPayload.IMPLANT) {
            bbc.core.PlayerData.Entry en = bbc.job.Jobs.entry(p);
            bbc.job.JobType jt = bbc.job.Jobs.type(en);
            if ((jt == null || !jt.implant(p, en)) && !bbc.item.Implant.activate(p))
                JobSkills.bar(p, "액티브가 있는 임플란트가 없습니다 (부엉이 공방에서 시술)", net.minecraft.util.Formatting.GRAY);
            return;
        }
        if (action == KeyPayload.RELIC) { bbc.item.Relic.activate(p); return; }
        // 마안은 이후에 연결
    }

    /** 기술 카드 HUD 를 지금 보냄 (직업이 잠깐 선택지를 띄우면 그걸) */
    public static void pushHud(ServerPlayerEntity p) {
        if (!active(p) || !ServerPlayNetworking.canSend(p, bbc.net.SkillHudPayload.ID)) return;
        Weapon.Type w = Weapon.current(p);
        var job = Jobs.type(Jobs.entry(p));
        bbc.net.SkillHudPayload over = w == null && job != null ? job.hudOverride(p) : null;
        ServerPlayNetworking.send(p, over != null ? over : w != null ? Weapon.hudPayload(p, w) : JobSkills.hudPayload(p, Jobs.entry(p), job == null ? "" : job.hudTitle(p, Jobs.entry(p))));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(CombatMode::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ACTIVE.remove(handler.getPlayer().getUuid()));
    }

    private static void tick(MinecraftServer server) {
        ++clock;
        if (clock % 4 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!active(p)) continue;
            if (!Jobs.hasCombat(Jobs.entry(p))) { set(p, false); continue; } // 직업을 잃음
            if (clock % 40 == 0) {   // 싸움 자세를 2초마다 다시 알림 (되살아나 엔티티 번호가 바뀌거나, 나중에 시야에 들어온 사람도 직업 자세·달리기가 나오게)
                bbc.job.JobType jt0 = Jobs.type(Jobs.entry(p));
                Motion.play(p, jt0 != null && jt0.stance(p) != null ? "#stance:" + jt0.stance(p) : "#stance");
            }
            Weapon.Type w = Weapon.current(p);
            // 기술 칸은 화면 아래 카드로 (ABA), 액션바엔 가드·패링·회피 상태만
            if (ServerPlayNetworking.canSend(p, bbc.net.SkillHudPayload.ID)) pushHud(p);
            else if (clock % 12 == 0)
                p.sendMessage(Combat.hudPrefix(p).append(w != null ? Weapon.hud(p, w) : JobSkills.hud(p, Jobs.entry(p))), true);
        }
    }
}
