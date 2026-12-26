package bbc.job;

import bbc.core.PlayerData;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

/** 모든 직업의 공통 틀. 등급은 jd 의 "<prefix>rank" 에 저장한다. */
public interface JobType {
    String id();
    String name();
    /** 데이터 키 앞머리 (예: "tr.") */
    String prefix();
    Item icon();
    Formatting color();
    int maxRank();
    String rankName(int rank);
    /** 직업 선택 창 설명 */
    String[] summary();
    /** 직업 선택 창에서 바로 고를 수 있는가 (특수한 방법으로만 되는 직업은 false) */
    default boolean selectable() { return true; }
    /** 직업 평타 세트 (사슬 길이·선딜·피해·사거리·모션). null 이면 맨손 기본 */
    default bbc.combat.Weapon.M1Profile m1() { return null; }
    /** 지금 이 플레이어의 평타 세트 (예: 연금술사 무기 연성 중엔 창). 기본은 m1() */
    default bbc.combat.Weapon.M1Profile m1(ServerPlayerEntity p) { return m1(); }
    /** 직업 대기 자세 모션 (맨손일 때 전투 모드 아래층). null 이면 공통 'stance' */
    default String stance() { return null; }
    /** 지금 이 플레이어의 대기 자세 (예: 뱀파이어 → 기둥 속 사내). 기본은 stance() */
    default String stance(ServerPlayerEntity p) { return stance(); }
    /** 맨손 가드 자세 모션 (null = 공통 하이 가드) */
    default String guardMotion() { return null; }
    default String guardMotion(ServerPlayerEntity p) { return guardMotion(); }
    /** 평타 판정 순간 (모션 이름으로) — 직업별 연출 (예: 연금술사 4·5타 연성) */
    default void m1Fx(ServerPlayerEntity p, String motion) {}
    /** 이동기 (V 키, bbc.move.Travel). 없으면 null */
    default bbc.move.Travel.Kit travel() { return null; }
    /** 전투 기술 (없으면 null) */
    default JobSkills.Set skills() { return null; }
    default void onJoin(ServerPlayerEntity p, PlayerData.Entry e) {}
    default void onQuit(ServerPlayerEntity p, PlayerData.Entry e) {}
    /** 각성 시작 (강화형은 버프, 교체형은 스킬 묶음 바꾸기 등) */
    default void onAwaken(ServerPlayerEntity p, PlayerData.Entry e) {}
    /** 각성할 때 공통 연출 (토템 소리 · ゴゴゴ · 금빛 파동 · 번쩍임) 을 빼고 직업 컷신만 (자기 소리 · 이펙트가 섞이지 않게) */
    default boolean quietAwaken(ServerPlayerEntity p, PlayerData.Entry e) { return false; }
    /** 각성을 못 하는 이유 (게이지는 그대로 둠) — null 이면 각성 */
    default String noAwaken(ServerPlayerEntity p) { return null; }
    /** 각성 게이지가 차는 배율 (센 각성은 느리게) */
    default double awakenGain(ServerPlayerEntity p) { return 1; }
    default void onAwakenEnd(ServerPlayerEntity p, PlayerData.Entry e) {}
    /** 평타 모션을 튼 순간 (판정 전). 판정 순간은 m1Fx */
    default void m1Start(ServerPlayerEntity p, String motion) {}
    /** 평타 입력을 직업이 가로챔 (파생기 등). true 면 보통 평타는 안 나감. up = 스페이스를 누른 채 */
    default boolean m1Override(ServerPlayerEntity p, boolean up) { return false; }
    /** 기술 칸 키(0~4)를 직업이 가로챔 (ABA 식 선택지 고르기 등). true 면 보통 기술은 안 나감 */
    default boolean slotOverride(ServerPlayerEntity p, int slot) { return false; }
    /** 기술 카드 대신 잠깐 보여 줄 HUD (선택지 등). null 이면 보통 카드 */
    default bbc.net.SkillHudPayload hudOverride(ServerPlayerEntity p) { return null; }
    /** 직업 공격이 실제로 피해를 줬을 때 (흡혈 등) */
    default void onDealt(ServerPlayerEntity p, net.minecraft.entity.LivingEntity t, float dmg, boolean m1) {}
    /** 전투 동작 소식 (목소리 등): dash · evade · hurt · hurt_big · down · getup · guard_break */
    default void onAction(ServerPlayerEntity p, String kind) {}
    /** 각성기. 썼으면 true. false 를 돌려주면 공통 각성기 ‘난무’가 나간다 */
    default boolean ultimate(ServerPlayerEntity p, PlayerData.Entry e) { return false; }
    /** 이 각성에는 각성기가 없음 (G 를 눌러도 아무것도 안 나감 — 공통 '난무'도). null 이면 보통 */
    default String noUltimate(ServerPlayerEntity p) { return null; }
    /** 임플란트 키(H). 썼으면 true (연금술사: 오토메일 칼날) */
    default boolean implant(ServerPlayerEntity p, PlayerData.Entry e) { return false; }
    /** 직업 기술 피해의 기준 스탯 (null 이면 직업 숙련만). 예: 연금술사 = 지능 */
    default bbc.grow.Stat skillStat() { return null; }
    /** 주는 피해 상시 배수 (예: 뱀파이어 밤·피 포만 1.15, 갈증 0.85) */
    default float damageMul(ServerPlayerEntity p) { return 1f; }
    /** 전투 HUD 기술 카드 위 제목 (예: 뱀파이어는 피 게이지를 같이) */
    default String hudTitle(ServerPlayerEntity p, PlayerData.Entry e) { return name(); }
    /** 궁극기 이름 (HUD 기술 목록 맨 아래). 직업 궁극기가 없으면 공통 '난무' */
    default String ultimateName() { return "난무"; }
    default String ultimateName(PlayerData.Entry e) { return ultimateName(); }
}
