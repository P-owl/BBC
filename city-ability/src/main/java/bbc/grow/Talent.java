package bbc.grow;

import bbc.core.PlayerData;
import bbc.item.Bonus.Key;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Formatting;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 재능 카드 (Deepwoken 탤런트). 파워가 오를 때 조건을 만족하는 카드 중 3장(인간 4장)이 나오고 1장을 고른다. 전부 패시브.
 * 등급별 확률 일반 70 · 희귀 25 · 전설 5. 보스 카드는 그 보스를 쓰러뜨려야만 나옴 (Growth.bossCard).
 * 유니크(4) 직업 카드는 뽑기에 안 나옴 — 그 직업·갈래를 가진 동안 저절로 붙고 바꾸면 사라짐 (Growth.jobCards).
 * 효과: 뒤에 붙은 (Key, 값) 쌍은 bbc.item.Bonus 로 더해짐. 처음 14장은 각 시스템이 Growth.has 로 직접 확인.
 * ※ 이 파일은 tools/gen_talents.py 가 tools/talent_data.py 에서 만든 것 — 카드를 고칠 땐 talent_data.py 를 고치고 다시 실행.
 */
public enum Talent {
    HUNTER("hunter", "사냥꾼의 허기", "전투", 0, "적을 쓰러뜨리면 체력 5% 회복", "힘 5 · 내구 5", e -> Growth.stat(e, Stat.STR) >= 5 && Growth.stat(e, Stat.END) >= 5),
    RHYTHM("rhythm", "연계의 리듬", "전투", 0, "콤보 5타마다 스태미나 5 회복", "민첩 10", e -> Growth.stat(e, Stat.AGI) >= 10),
    HEAVY_FINISH("heavy_finish", "무거운 마무리", "전투", 0, "날려보내는 공격 거리 +25%", "힘 15", e -> Growth.stat(e, Stat.STR) >= 15),
    SHARP_SWITCH("sharp_switch", "날카로운 스위치", "전투", 1, "스위치 캔슬 콤보당 3번", "무기 숙련 아무거나 20", e -> (Growth.stat(e, Stat.LIGHT) >= 20) || (Growth.stat(e, Stat.MEDIUM) >= 20) || (Growth.stat(e, Stat.HEAVY) >= 20)),
    PROVOKER("provoker", "도발자", "전투", 1, "가드 중인 상대에게 주는 가드 게이지 피해 +30%", "힘 20", e -> Growth.stat(e, Stat.STR) >= 20),
    BREATH("breath", "숨 고르기", "생존", 0, "3초 가만히 있으면 초당 체력 0.5 회복", "내구 5", e -> Growth.stat(e, Stat.END) >= 5),
    THICK_SKIN("thick_skin", "두꺼운 피부", "생존", 0, "최대 체력 +8%", "내구 10", e -> Growth.stat(e, Stat.END) >= 10),
    LEFTOVER("leftover", "남은 힘", "생존", 1, "회피기 재사용 30 → 22초", "민첩 15", e -> Growth.stat(e, Stat.AGI) >= 15),
    TUMBLER("tumbler", "오뚝이", "생존", 1, "다운 후 기상 무적 +6틱", "내구 20", e -> Growth.stat(e, Stat.END) >= 20),
    SHADOW_STEP("shadow_step", "그림자 발놀림", "생존", 1, "대시 중 0.3초 투명", "민첩 20", e -> Growth.stat(e, Stat.AGI) >= 20),
    ONCE_MORE("once_more", "한 번 더", "생존", 2, "체력이 0이 될 때 1로 버티고 1초 무적 (10분에 1번)", "내구 30", e -> Growth.stat(e, Stat.END) >= 30),
    LUMBERJACK("lumberjack", "나무꾼", "생활", 0, "나무·광석 채집 시 힘 경험치 2배", "없음", e -> true),
    SELF_TAUGHT("self_taught", "독학", "생활", 1, "독서로 얻는 지능 경험치 +50%", "지능 15", e -> Growth.stat(e, Stat.INT) >= 15),
    I_AM_AHEAD("i_am_ahead", "내가 우위다", "전투", 2, "콤보 15타 이상에서 피해 보정이 없어짐", "민첩 30", e -> Growth.stat(e, Stat.AGI) >= 30),
    IRON_FIST("iron_fist", "무쇠 주먹", "전투", 0, "맨손 평타 피해 +8%", "힘 10", e -> Growth.stat(e, Stat.STR) >= 10, Key.FIST_DMG, 0.08d),
    BLADE_DANCER("blade_dancer", "칼춤", "전투", 0, "평타 피해 +6%", "가벼운 무기 10", e -> Growth.stat(e, Stat.LIGHT) >= 10, Key.M1_DMG, 0.06d),
    SPEAR_SENSE("spear_sense", "창끝의 감각", "전투", 0, "기술 피해 +5%", "중간 무기 10", e -> Growth.stat(e, Stat.MEDIUM) >= 10, Key.SKILL_DMG, 0.05d),
    HEAVY_HANDS("heavy_hands", "묵직한 손", "전투", 0, "경직 중인 적에게 피해 +8%", "무거운 무기 10", e -> Growth.stat(e, Stat.HEAVY) >= 10, Key.STUN_DMG, 0.08d),
    FIRST_STRIKE("first_strike", "선수필승", "전투", 0, "체력이 가득한 적에게 피해 +15%", "민첩 10", e -> Growth.stat(e, Stat.AGI) >= 10, Key.FIRST_HIT, 0.15d),
    BACKSTAB("backstab", "등 뒤의 칼", "전투", 1, "등 뒤에서 때리면 피해 +20%", "민첩 20", e -> Growth.stat(e, Stat.AGI) >= 20, Key.BACK_DMG, 0.2d),
    NIGHT_HUNTER("night_hunter", "밤사냥", "전투", 0, "밤에 주는 피해 +8%", "없음", e -> true, Key.NIGHT_DMG, 0.08d),
    SKY_STRIKE("sky_strike", "하늘에서 내리치기", "전투", 0, "공중에서 주는 피해 +10%", "민첩 8", e -> Growth.stat(e, Stat.AGI) >= 8, Key.AIR_DMG, 0.1d),
    COMBO_MASTER("combo_master", "연계의 달인", "전투", 1, "콤보 10타 이상일 때 피해 +12%", "민첩 18", e -> Growth.stat(e, Stat.AGI) >= 18, Key.COMBO_DMG, 0.12d),
    DESPERATE("desperate", "배수진", "전투", 1, "체력 30% 이하일 때 피해 +18%", "내구 15", e -> Growth.stat(e, Stat.END) >= 15, Key.LOW_HP_DMG, 0.18d),
    CALM_MIND("calm_mind", "평정심", "전투", 0, "내 체력이 가득할 때 피해 +8%", "지능 8", e -> Growth.stat(e, Stat.INT) >= 8, Key.FULL_HP_DMG, 0.08d),
    GIANT_SLAYER("giant_slayer", "거인 사냥꾼", "전투", 1, "보스에게 주는 피해 +15%", "힘 20", e -> Growth.stat(e, Stat.STR) >= 20, Key.BOSS_DMG, 0.15d),
    DUELIST("duelist", "결투가", "전투", 0, "플레이어에게 주는 피해 +6%", "파워 5", e -> Growth.power(e) >= 5, Key.PLAYER_DMG, 0.06d),
    EXORCIST("exorcist", "퇴마의 손", "전투", 0, "언데드 · 뱀파이어에게 피해 +12%", "없음", e -> true, Key.UNDEAD_DMG, 0.12d),
    BLOODTHIRST("bloodthirst", "피의 갈증", "전투", 1, "준 피해의 4%만큼 체력 회복", "힘 18", e -> Growth.stat(e, Stat.STR) >= 18, Key.LIFESTEAL, 0.04d),
    CRIMSON_EDGE("crimson_edge", "붉은 칼날", "전투", 2, "준 피해의 8% 회복 · 주는 피해 +5%", "힘 30 · 내구 20", e -> Growth.stat(e, Stat.STR) >= 30 && Growth.stat(e, Stat.END) >= 20, Key.LIFESTEAL, 0.08d, Key.DMG, 0.05d),
    EXECUTIONER("executioner", "처형인", "전투", 2, "체력 30% 이하일 때 피해 +25% · 경직 중인 적 +10%", "힘 35", e -> Growth.stat(e, Stat.STR) >= 35, Key.LOW_HP_DMG, 0.25d, Key.STUN_DMG, 0.1d),
    WHIRL_EDGE("whirl_edge", "회오리 칼끝", "전투", 1, "평타 피해 +8% · 대시 재사용 −10%", "가벼운 무기 20", e -> Growth.stat(e, Stat.LIGHT) >= 20, Key.M1_DMG, 0.08d, Key.DASH_CD, 0.1d),
    SKILL_FOCUS("skill_focus", "기술 집중", "전투", 0, "기술 피해 +6%", "직업 숙련 8", e -> Growth.stat(e, Stat.CLASS) >= 8, Key.SKILL_DMG, 0.06d),
    SKILL_FLOW("skill_flow", "기술의 흐름", "전투", 1, "기술 재사용 −8%", "직업 숙련 18", e -> Growth.stat(e, Stat.CLASS) >= 18, Key.SKILL_CD, 0.08d),
    QUICK_HANDS("quick_hands", "빠른 손", "전투", 0, "기술 재사용 −4%", "지능 10", e -> Growth.stat(e, Stat.INT) >= 10, Key.SKILL_CD, 0.04d),
    PARRY_MASTER("parry_master", "받아치기 명인", "전투", 1, "패링 판정 +2틱 · 패링하면 스태미나 15", "민첩 15 · 힘 10", e -> Growth.stat(e, Stat.AGI) >= 15 && Growth.stat(e, Stat.STR) >= 10, Key.PARRY_TICKS, 2.0d, Key.PARRY_STAMINA, 15.0d),
    IRON_WALL("iron_wall", "철벽", "전투", 0, "가드 중 받는 피해 −15%", "내구 10", e -> Growth.stat(e, Stat.END) >= 10, Key.GUARD_DR, 0.15d),
    STEADY_GUARD("steady_guard", "버티는 가드", "전투", 0, "가드 게이지가 덜 깎임 (+15%)", "내구 8", e -> Growth.stat(e, Stat.END) >= 8, Key.GUARD_GAUGE, 0.15d),
    AWAKEN_SOUL("awaken_soul", "각성의 혼", "전투", 1, "각성 게이지 획득 +15%", "파워 8", e -> Growth.power(e) >= 8, Key.AWAKEN_GAIN, 0.15d),
    ENDLESS_AWAKEN("endless_awaken", "끝나지 않는 각성", "전투", 2, "각성 지속 시간 +30%", "파워 15", e -> Growth.power(e) >= 15, Key.AWAKEN_TIME, 0.3d),
    KILL_RUSH("kill_rush", "살육의 질주", "전투", 0, "적을 쓰러뜨리면 스태미나 20 회복", "민첩 12", e -> Growth.stat(e, Stat.AGI) >= 12, Key.KILL_STAMINA, 20.0d),
    BATTLE_HEAT("battle_heat", "전장의 열기", "전투", 1, "적을 쓰러뜨리면 각성 게이지 +6", "힘 15", e -> Growth.stat(e, Stat.STR) >= 15, Key.KILL_AWAKEN, 6.0d),
    REAPER("reaper", "사신의 걸음", "전투", 2, "쓰러뜨리면 체력 3 · 스태미나 30 · 각성 +5", "힘 25 · 민첩 25", e -> Growth.stat(e, Stat.STR) >= 25 && Growth.stat(e, Stat.AGI) >= 25, Key.KILL_HEAL, 3.0d, Key.KILL_STAMINA, 30.0d, Key.KILL_AWAKEN, 5.0d),
    COUNTER_BREATH("counter_breath", "받아친 숨", "전투", 0, "패링하면 체력 2 회복", "내구 8", e -> Growth.stat(e, Stat.END) >= 8, Key.PARRY_HEAL, 2.0d),
    BATTLE_TRANCE("battle_trance", "전투 무아지경", "전투", 1, "주는 피해 +10% · 받는 피해 +5%", "힘 15", e -> Growth.stat(e, Stat.STR) >= 15, Key.DMG, 0.1d, Key.TAKEN, -0.05d),
    SWORD_SAINT("sword_saint", "검성", "전투", 2, "평타 피해 +12% · 패링 판정 +2틱", "가벼운 무기 35", e -> Growth.stat(e, Stat.LIGHT) >= 35, Key.M1_DMG, 0.12d, Key.PARRY_TICKS, 2.0d),
    LANCER("lancer", "창기병", "전투", 1, "기술 피해 +10% · 대시 재사용 −10%", "중간 무기 25", e -> Growth.stat(e, Stat.MEDIUM) >= 25, Key.SKILL_DMG, 0.1d, Key.DASH_CD, 0.1d),
    BERSERKER("berserker", "광전사", "전투", 1, "체력 30% 이하일 때 피해 +15% · 넉백 저항 +20%", "무거운 무기 25", e -> Growth.stat(e, Stat.HEAVY) >= 25, Key.LOW_HP_DMG, 0.15d, Key.KB_RES, 0.2d),
    BRAWLER("brawler", "싸움꾼", "전투", 0, "맨손 평타 +6% · 콤보 10타 이상 +5%", "힘 6", e -> Growth.stat(e, Stat.STR) >= 6, Key.FIST_DMG, 0.06d, Key.COMBO_DMG, 0.05d),
    OPEN_PALM("open_palm", "장법", "전투", 1, "맨손 평타 +12% · 경직 중인 적 +6%", "힘 22 · 민첩 12", e -> Growth.stat(e, Stat.STR) >= 22 && Growth.stat(e, Stat.AGI) >= 12, Key.FIST_DMG, 0.12d, Key.STUN_DMG, 0.06d),
    MOON_STALKER("moon_stalker", "달빛 추적자", "전투", 0, "밤에 이동 속도 +6% · 피해 +5%", "민첩 6", e -> Growth.stat(e, Stat.AGI) >= 6, Key.NIGHT_SPEED, 0.06d, Key.NIGHT_DMG, 0.05d),
    AMBUSHER("ambusher", "매복자", "전투", 0, "등 뒤에서 피해 +10% · 웅크려 걷기 +30%", "민첩 8", e -> Growth.stat(e, Stat.AGI) >= 8, Key.BACK_DMG, 0.1d, Key.SNEAK, 0.3d),
    TOUGH_BODY("tough_body", "단단한 몸", "생존", 0, "최대 체력 +2", "내구 4", e -> Growth.stat(e, Stat.END) >= 4, Key.HP, 2.0d),
    STEEL_BODY("steel_body", "강철 몸", "생존", 1, "최대 체력 +5% · 방어 +2", "내구 20", e -> Growth.stat(e, Stat.END) >= 20, Key.HP_PCT, 0.05d, Key.ARMOR, 2.0d),
    COLOSSUS("colossus", "거상", "생존", 2, "최대 체력 +15% · 넉백 저항 +30%", "내구 35", e -> Growth.stat(e, Stat.END) >= 35, Key.HP_PCT, 0.15d, Key.KB_RES, 0.3d),
    THICK_HIDE("thick_hide", "두꺼운 가죽", "생존", 0, "방어 +2", "내구 8", e -> Growth.stat(e, Stat.END) >= 8, Key.ARMOR, 2.0d),
    REGENERATOR("regenerator", "재생 체질", "생존", 1, "초당 체력 0.1 회복", "내구 18", e -> Growth.stat(e, Stat.END) >= 18, Key.REGEN, 0.1d),
    TROLL_BLOOD("troll_blood", "트롤의 피", "생존", 2, "초당 체력 0.25 회복 · 받는 회복 +15%", "내구 30", e -> Growth.stat(e, Stat.END) >= 30, Key.REGEN, 0.25d, Key.HEAL_MUL, 0.15d),
    GOOD_HEALER("good_healer", "회복 체질", "생존", 0, "받는 회복 +10%", "내구 6", e -> Growth.stat(e, Stat.END) >= 6, Key.HEAL_MUL, 0.1d),
    FIRE_SKIN("fire_skin", "불에 익은 살", "생존", 0, "화염 피해 −20% · 불타는 시간 −30%", "내구 6", e -> Growth.stat(e, Stat.END) >= 6, Key.FIRE_TAKEN, 0.2d, Key.BURN_TIME, 0.3d),
    CAT_LANDING("cat_landing", "고양이 착지", "생존", 0, "낙하 피해 −30% · 안전 낙하 +2칸", "민첩 6", e -> Growth.stat(e, Stat.AGI) >= 6, Key.FALL_TAKEN, 0.3d, Key.SAFE_FALL, 2.0d),
    ARROW_SENSE("arrow_sense", "화살 감각", "생존", 0, "투사체 피해 −15%", "민첩 10", e -> Growth.stat(e, Stat.AGI) >= 10, Key.PROJ_TAKEN, 0.15d),
    BLAST_WARD("blast_ward", "폭풍 견디기", "생존", 0, "폭발 피해 −25%", "내구 10", e -> Growth.stat(e, Stat.END) >= 10, Key.EXPLO_TAKEN, 0.25d),
    MONSTER_HIDE("monster_hide", "괴물 사냥꾼의 가죽", "생존", 1, "몬스터에게 받는 피해 −10%", "내구 16", e -> Growth.stat(e, Stat.END) >= 16, Key.MOB_TAKEN, 0.1d),
    DUEL_SCARS("duel_scars", "결투의 흉터", "생존", 1, "플레이어에게 받는 피해 −8%", "파워 10", e -> Growth.power(e) >= 10, Key.PLAYER_TAKEN, 0.08d),
    THORN_SKIN("thorn_skin", "가시 피부", "생존", 1, "근접 피해의 15%를 되돌려줌", "내구 20", e -> Growth.stat(e, Stat.END) >= 20, Key.THORNS, 0.15d),
    IRON_WILL("iron_will", "꺾이지 않는 다리", "생존", 0, "넉백 저항 +15%", "힘 8", e -> Growth.stat(e, Stat.STR) >= 8, Key.KB_RES, 0.15d),
    SECOND_WIND("second_wind", "두 번째 숨", "생존", 0, "최대 스태미나 +20", "민첩 6", e -> Growth.stat(e, Stat.AGI) >= 6, Key.STAMINA_MAX, 20.0d),
    MARATHON("marathon", "마라토너", "생존", 1, "스태미나 회복 +15% · 최대 +15", "민첩 18", e -> Growth.stat(e, Stat.AGI) >= 18, Key.STAMINA_REGEN, 0.15d, Key.STAMINA_MAX, 15.0d),
    NIMBLE("nimble", "날렵함", "생존", 0, "이동 속도 +3%", "민첩 5", e -> Growth.stat(e, Stat.AGI) >= 5, Key.SPEED, 0.03d),
    WIND_RUNNER("wind_runner", "바람 달리기", "생존", 1, "이동 속도 +6% · 대시 재사용 −8%", "민첩 22", e -> Growth.stat(e, Stat.AGI) >= 22, Key.SPEED, 0.06d, Key.DASH_CD, 0.08d),
    EVASIVE("evasive", "피하는 법", "생존", 0, "회피기 재사용 −8%", "민첩 8", e -> Growth.stat(e, Stat.AGI) >= 8, Key.EVADE_CD, 0.08d),
    PHANTOM("phantom", "환영", "생존", 2, "회피기 재사용 −20% · 대시 재사용 −15%", "민첩 35", e -> Growth.stat(e, Stat.AGI) >= 35, Key.EVADE_CD, 0.2d, Key.DASH_CD, 0.15d),
    FIRM_STANCE("firm_stance", "굳은 자세", "생존", 1, "가드 중 받는 피해 −20% · 가드 게이지 +20%", "내구 18", e -> Growth.stat(e, Stat.END) >= 18, Key.GUARD_DR, 0.2d, Key.GUARD_GAUGE, 0.2d),
    LAST_STAND("last_stand", "최후의 저항", "생존", 1, "체력 30% 이하일 때 받는 피해 −15%", "내구 22", e -> Growth.stat(e, Stat.END) >= 22, Key.LOW_HP_TAKEN, 0.15d),
    STONE_HEART("stone_heart", "돌의 심장", "생존", 2, "받는 피해 −8%", "내구 40", e -> Growth.stat(e, Stat.END) >= 40, Key.TAKEN, 0.08d),
    DEEP_LUNGS("deep_lungs", "깊은 폐", "생존", 0, "물속에서 숨이 오래감", "내구 4", e -> Growth.stat(e, Stat.END) >= 4, Key.OXYGEN, 1.5d),
    SEAL_SWIM("seal_swim", "물개 헤엄", "생존", 0, "물속 이동 +30%", "민첩 4", e -> Growth.stat(e, Stat.AGI) >= 4, Key.WATER, 0.3d),
    MINER_ARM("miner_arm", "광부의 팔", "생활", 0, "채굴 속도 +15%", "힘 6", e -> Growth.stat(e, Stat.STR) >= 6, Key.MINE, 0.15d),
    DEEP_MINER("deep_miner", "심층 광부", "생활", 1, "채굴 속도 +30% · 행운 +1", "힘 18", e -> Growth.stat(e, Stat.STR) >= 18, Key.MINE, 0.3d, Key.LUCK, 1.0d),
    LONG_ARMS("long_arms", "긴 팔", "생활", 0, "블록에 닿는 거리 +1", "없음", e -> true, Key.REACH, 1.0d),
    ARCHITECT("architect", "건축가", "생활", 1, "블록에 닿는 거리 +2 · 한 칸 턱을 걸어 오름", "지능 12", e -> Growth.stat(e, Stat.INT) >= 12, Key.REACH, 2.0d, Key.STEP, 0.5d),
    LUCKY("lucky", "행운아", "생활", 0, "행운 +1", "없음", e -> true, Key.LUCK, 1.0d),
    TREASURE_NOSE("treasure_nose", "보물 냄새", "생활", 1, "몬스터 드롭 확률 +30%", "지능 10", e -> Growth.stat(e, Stat.INT) >= 10, Key.LOOT, 0.3d),
    FORTUNE_CHILD("fortune_child", "행운의 아이", "생활", 2, "행운 +2 · 몬스터 드롭 확률 +50%", "지능 25", e -> Growth.stat(e, Stat.INT) >= 25, Key.LUCK, 2.0d, Key.LOOT, 0.5d),
    SCHOLAR("scholar", "학자", "생활", 0, "스탯 경험치 +8%", "지능 6", e -> Growth.stat(e, Stat.INT) >= 6, Key.STAT_EXP, 0.08d),
    SAGE("sage", "현자", "생활", 1, "스탯 경험치 +15% · 존재치 +10%", "지능 20", e -> Growth.stat(e, Stat.INT) >= 20, Key.STAT_EXP, 0.15d, Key.EP_GAIN, 0.1d),
    ADVENTURER("adventurer", "모험가", "생활", 0, "존재치 획득 +10%", "없음", e -> true, Key.EP_GAIN, 0.1d),
    LEGEND_SEEKER("legend_seeker", "전설을 좇는 자", "생활", 2, "존재치 획득 +25%", "파워 12", e -> Growth.power(e) >= 12, Key.EP_GAIN, 0.25d),
    MOUNTAIN_GOAT("mountain_goat", "산양", "생활", 0, "한 칸 턱을 걸어 오름 · 점프 +10%", "민첩 4", e -> Growth.stat(e, Stat.AGI) >= 4, Key.STEP, 0.5d, Key.JUMP, 0.1d),
    HIGH_JUMPER("high_jumper", "높이뛰기", "생활", 1, "점프 +20% · 낙하 피해 −20%", "민첩 15", e -> Growth.stat(e, Stat.AGI) >= 15, Key.JUMP, 0.2d, Key.FALL_TAKEN, 0.2d),
    SOFT_STEPS("soft_steps", "소리 없는 걸음", "생활", 0, "웅크려 걷기 속도 +40%", "민첩 6", e -> Growth.stat(e, Stat.AGI) >= 6, Key.SNEAK, 0.4d),
    NIGHT_OWL("night_owl", "올빼미", "생활", 0, "밤에 이동 속도 +8%", "없음", e -> true, Key.NIGHT_SPEED, 0.08d),
    DIVER("diver", "잠수부", "생활", 1, "물속 숨 +3 · 물속 이동 +40%", "내구 10", e -> Growth.stat(e, Stat.END) >= 10, Key.OXYGEN, 3.0d, Key.WATER, 0.4d),
    FOREST_CHILD("forest_child", "숲의 아이", "생활", 0, "채굴 속도 +10% · 이동 속도 +2%", "힘 4", e -> Growth.stat(e, Stat.STR) >= 4, Key.MINE, 0.1d, Key.SPEED, 0.02d),
    BOOKWORM("bookworm", "책벌레", "생활", 0, "스탯 경험치 +5% · 기술 재사용 −3%", "지능 4", e -> Growth.stat(e, Stat.INT) >= 4, Key.STAT_EXP, 0.05d, Key.SKILL_CD, 0.03d),
    ALCHEMY_GENIUS("alchemy_genius", "연성 천재", "직업", 1, "기술 피해 +8% · 기술 재사용 −5%", "연금술사 · 지능 15", e -> "alchemist".equals(e.job) && Growth.stat(e, Stat.INT) >= 15, Key.SKILL_DMG, 0.08d, Key.SKILL_CD, 0.05d),
    TRUTH_SEEKER("truth_seeker", "진리 탐구자", "직업", 2, "기술 재사용 −12% · 최대 스태미나 +30", "연금술사 · 직업 숙련 30", e -> "alchemist".equals(e.job) && Growth.stat(e, Stat.CLASS) >= 30, Key.SKILL_CD, 0.12d, Key.STAMINA_MAX, 30.0d),
    NIGHT_NOBLE("night_noble", "밤의 귀족", "직업", 1, "밤에 피해 +12% · 밤 이동 +8%", "뱀파이어", e -> "vampire".equals(e.job), Key.NIGHT_DMG, 0.12d, Key.NIGHT_SPEED, 0.08d),
    BLOOD_LORD("blood_lord", "혈족의 왕", "직업", 2, "준 피해의 6% 회복 · 최대 체력 +10%", "뱀파이어 · 직업 숙련 30", e -> "vampire".equals(e.job) && Growth.stat(e, Stat.CLASS) >= 30, Key.LIFESTEAL, 0.06d, Key.HP_PCT, 0.1d),
    TRAINEE_GRIT("trainee_grit", "수련의 끈기", "직업", 0, "맨손 평타 +6% · 최대 스태미나 +15", "수련생", e -> "trainee".equals(e.job), Key.FIST_DMG, 0.06d, Key.STAMINA_MAX, 15.0d),
    BEAST_SENSES("beast_senses", "짐승의 감각", "직업", 1, "밤에 피해 +8% · 이동 속도 +4%", "수인", e -> Growth.race(e) == Race.BEAST, Key.NIGHT_DMG, 0.08d, Key.SPEED, 0.04d),
    BLOOD_AWAKENING("blood_awakening", "피의 각성", "직업", 1, "체력 30% 이하일 때 피해 +10% · 각성 게이지 +10%", "혼혈", e -> Growth.race(e) == Race.HALF_BLOOD, Key.LOW_HP_DMG, 0.1d, Key.AWAKEN_GAIN, 0.1d),
    HUMAN_WILL("human_will", "인간의 의지", "직업", 0, "스탯 경험치 +5% · 존재치 +5%", "인간", e -> Growth.race(e) == Race.HUMAN, Key.STAT_EXP, 0.05d, Key.EP_GAIN, 0.05d),
    RED_CORE("red_core", "붉은 핵", "직업", 1, "초당 체력 0.15 회복", "호문쿨루스", e -> Growth.race(e) == Race.HOMUNCULUS, Key.REGEN, 0.15d),
    HOLY_MARK("holy_mark", "성흔의 빛", "직업", 1, "언데드 · 뱀파이어에게 피해 +20%", "성흔자", e -> Growth.race(e) == Race.STIGMATA, Key.UNDEAD_DMG, 0.2d),
    RIPPLE_BREATH("ripple_breath", "파문의 숨", "직업", 1, "스태미나 회복 +20% · 언데드에게 +10%", "파문 계승자", e -> Growth.race(e) == Race.HAMON, Key.STAMINA_REGEN, 0.2d, Key.UNDEAD_DMG, 0.1d),
    PIERCING_EYE("piercing_eye", "꿰뚫는 눈", "직업", 1, "경직 중인 적 +10% · 등 뒤에서 +10%", "마안 보유자", e -> Growth.race(e) == Race.MYSTIC_EYES, Key.STUN_DMG, 0.1d, Key.BACK_DMG, 0.1d),
    OPEN_CIRCUIT("open_circuit", "회로 개방", "직업", 1, "기술 피해 +8% · 각성 게이지 +8%", "마술 가계의 피", e -> Growth.race(e) == Race.MAGE_BLOOD, Key.SKILL_DMG, 0.08d, Key.AWAKEN_GAIN, 0.08d),
    TR_BASICS("tr_basics", "기본기", "직업", 4, "평타 피해 +6% · 콤보 10타 이상 피해 +6%", "수련생", e -> "trainee".equals(e.job), Key.M1_DMG, 0.06d, Key.COMBO_DMG, 0.06d),
    TR_SWEAT("tr_sweat", "땀의 기억", "직업", 4, "스탯 경험치 +10% · 최대 스태미나 +15", "수련생", e -> "trainee".equals(e.job), Key.STAT_EXP, 0.1d, Key.STAMINA_MAX, 15.0d),
    TR_BREAKFALL("tr_breakfall", "낙법", "직업", 4, "낙하 피해 −30% · 회피기 재사용 −8%", "수련생", e -> "trainee".equals(e.job), Key.FALL_TAKEN, 0.3d, Key.EVADE_CD, 0.08d),
    AL_EXCHANGE("al_exchange", "등가교환", "직업", 4, "기술 피해 +12% · 최대 체력 −5% (무언가를 얻으려면 그만한 대가를)", "연금술사", e -> "alchemist".equals(e.job), Key.SKILL_DMG, 0.12d, Key.HP_PCT, -0.05d),
    AL_DECONSTRUCT("al_deconstruct", "이해 · 분해 · 재구축", "직업", 4, "기술 재사용 −8% · 스탯 경험치 +6%", "연금술사", e -> "alchemist".equals(e.job), Key.SKILL_CD, 0.08d, Key.STAT_EXP, 0.06d),
    AL_EARTH("al_earth", "대지를 딛고", "직업", 4, "넉백 저항 +20% · 가드 게이지 +15%", "연금술사", e -> "alchemist".equals(e.job), Key.KB_RES, 0.2d, Key.GUARD_GAUGE, 0.15d),
    AL_CLAP("al_clap", "손뼉 연성", "직업", 4, "기술 재사용 −10% · 각성 게이지 획득 +10% (연성진 없이)", "연금술사 · 진리를 본 자", e -> "alchemist".equals(e.job) && bbc.job.Jobs.rank(e) >= 5, Key.SKILL_CD, 0.1d, Key.AWAKEN_GAIN, 0.1d),
    AL_TOLL("al_toll", "진리의 통행료", "직업", 4, "기술 피해 +10% · 체력 30% 이하일 때 피해 +15%", "연금술사 · 진리를 본 자", e -> "alchemist".equals(e.job) && bbc.job.Jobs.rank(e) >= 5, Key.SKILL_DMG, 0.1d, Key.LOW_HP_DMG, 0.15d),
    VM_NIGHT_LIFE("vm_night_life", "밤의 생명", "직업", 4, "밤에 주는 피해 +10% · 초당 체력 0.15 회복", "뱀파이어", e -> "vampire".equals(e.job), Key.NIGHT_DMG, 0.1d, Key.REGEN, 0.15d),
    VM_FINGER_DRINK("vm_finger_drink", "손끝 흡혈", "직업", 4, "준 피해의 5% 회복 · 처치하면 체력 2", "뱀파이어", e -> "vampire".equals(e.job), Key.LIFESTEAL, 0.05d, Key.KILL_HEAL, 2.0d),
    VM_BEYOND_HUMAN("vm_beyond_human", "인간을 그만둔 힘", "직업", 4, "평타 피해 +8% · 넉백 저항 +15%", "뱀파이어", e -> "vampire".equals(e.job), Key.M1_DMG, 0.08d, Key.KB_RES, 0.15d),
    PH_BOILING("ph_boiling", "500도의 피", "직업", 4, "화염 피해 −50% · 불타는 시간 −60% · 근접 피해 15% 되돌림 (닿으면 데임)", "뱀파이어 · 기둥 속 사내 (열)", e -> bbc.job.vampire.PillarHeat.is(e), Key.FIRE_TAKEN, 0.5d, Key.BURN_TIME, 0.6d, Key.THORNS, 0.15d),
    PH_COOL_TEARS("ph_cool_tears", "울고 나서 냉정", "직업", 4, "체력 30% 이하일 때 피해 +15% · 받는 피해 −10%", "뱀파이어 · 기둥 속 사내 (열)", e -> bbc.job.vampire.PillarHeat.is(e), Key.LOW_HP_DMG, 0.15d, Key.LOW_HP_TAKEN, 0.1d),
    PW_WIND_MODE("pw_wind_mode", "바람을 두른 몸", "직업", 4, "이동 속도 +8% · 대시 재사용 −15%", "뱀파이어 · 기둥 속 사내 (바람)", e -> bbc.job.vampire.PillarWind.is(e), Key.SPEED, 0.08d, Key.DASH_CD, 0.15d),
    PW_WIND_EYES("pw_wind_eyes", "바람으로 보는 눈", "직업", 4, "투사체 피해 −20% · 패링 판정 +2틱", "뱀파이어 · 기둥 속 사내 (바람)", e -> bbc.job.vampire.PillarWind.is(e), Key.PROJ_TAKEN, 0.2d, Key.PARRY_TICKS, 2.0d),
    PL_RADIANT_BLADE("pl_radiant_blade", "휘채활도", "직업", 4, "평타 피해 +10% · 경직 중인 적에게 피해 +10%", "뱀파이어 · 기둥 속 사내 (빛)", e -> bbc.job.vampire.PillarLight.is(e), Key.M1_DMG, 0.1d, Key.STUN_DMG, 0.1d),
    PL_SCHEMER("pl_schemer", "천재의 계략", "직업", 4, "등 뒤에서 피해 +15% · 기술 재사용 −6%", "뱀파이어 · 기둥 속 사내 (빛)", e -> bbc.job.vampire.PillarLight.is(e), Key.BACK_DMG, 0.15d, Key.SKILL_CD, 0.06d),
    UL_PERFECT("ul_perfect", "완전한 생명", "직업", 4, "받는 피해 −8% · 초당 체력 0.3 회복", "뱀파이어 · 완전생물", e -> bbc.job.vampire.UltimateForm.is(e), Key.TAKEN, 0.08d, Key.REGEN, 0.3d),
    UL_ALL_LIFE("ul_all_life", "모든 생물의 힘", "직업", 4, "이동 속도 +6% · 점프 +20% · 낙하 −50% · 물속 숨 +3 · 물속 이동 +50%", "뱀파이어 · 완전생물", e -> bbc.job.vampire.UltimateForm.is(e), Key.SPEED, 0.06d, Key.JUMP, 0.2d, Key.FALL_TAKEN, 0.5d, Key.OXYGEN, 3.0d, Key.WATER, 0.5d),
    PR_FAITH("pr_faith", "신앙의 무게", "직업", 4, "언데드 · 뱀파이어에게 피해 +15% · 받는 회복 +10%", "신부", e -> "priest".equals(e.job), Key.UNDEAD_DMG, 0.15d, Key.HEAL_MUL, 0.1d),
    PR_KEY_DRILL("pr_key_drill", "흑건 수련", "직업", 4, "기술 피해 +5% · 기술 재사용 −6%", "신부", e -> "priest".equals(e.job), Key.SKILL_DMG, 0.05d, Key.SKILL_CD, 0.06d),
    PR_DISCIPLINE("pr_discipline", "교회의 단련", "직업", 4, "최대 스태미나 +20 · 가드 중 받는 피해 −10%", "신부", e -> "priest".equals(e.job), Key.STAMINA_MAX, 20.0d, Key.GUARD_DR, 0.1d),
    PB_BAJI("pb_baji", "팔극권", "직업", 4, "맨손 평타 피해 +10% · 경직 중인 적에게 피해 +8%", "신부 · 체술 대행자", e -> bbc.job.priest.BodyArts.body(e) && !bbc.job.priest.BodyArts.fallen(e), Key.FIST_DMG, 0.1d, Key.STUN_DMG, 0.08d),
    PB_COMMAND_SEALS("pb_command_seals", "예탁 영주", "직업", 4, "각성 게이지 획득 +12% · 각성 지속 +10%", "신부 · 체술 대행자", e -> bbc.job.priest.BodyArts.body(e) && !bbc.job.priest.BodyArts.fallen(e), Key.AWAKEN_GAIN, 0.12d, Key.AWAKEN_TIME, 0.1d),
    PF_ALL_EVIL("pf_all_evil", "이 세상의 모든 악", "직업", 4, "주는 피해 +10% · 근접 피해 10% 되돌림", "신부 · 타락", e -> bbc.job.priest.BodyArts.fallen(e), Key.DMG, 0.1d, Key.THORNS, 0.1d),
    PF_STILL_HEART("pf_still_heart", "멎은 심장", "직업", 4, "체력 30% 이하일 때 받는 피해 −15% · 피해 +12%", "신부 · 타락", e -> bbc.job.priest.BodyArts.fallen(e), Key.LOW_HP_TAKEN, 0.15d, Key.LOW_HP_DMG, 0.12d),
    PK_SEVENTH("pk_seventh", "제7성전의 주인", "직업", 4, "기술 피해 +10% · 각성 지속 +15%", "신부 · 흑건 사수", e -> bbc.job.priest.KeyArts.keys(e), Key.SKILL_DMG, 0.1d, Key.AWAKEN_TIME, 0.15d),
    PK_KEY_THROWER("pk_key_thrower", "흑건 투척술", "직업", 4, "기술 재사용 −10% · 공중 공격 피해 +10%", "신부 · 흑건 사수", e -> bbc.job.priest.KeyArts.keys(e), Key.SKILL_CD, 0.1d, Key.AIR_DMG, 0.1d),
    PS_MACHINE("ps_machine", "축성된 기계 장치", "직업", 4, "최대 체력 +8% · 방어 +3 · 넉백 저항 +15%", "신부 · 의체 집행자", e -> bbc.job.priest.ExecArts.exec(e), Key.HP_PCT, 0.08d, Key.ARMOR, 3.0d, Key.KB_RES, 0.15d),
    PS_HUMAN_HAND("ps_human_hand", "인간의 힘으로", "직업", 4, "언데드 · 뱀파이어에게 피해 +15% · 보스에게 피해 +10%", "신부 · 의체 집행자", e -> bbc.job.priest.ExecArts.exec(e), Key.UNDEAD_DMG, 0.15d, Key.BOSS_DMG, 0.1d),
    WIND_MANTLE("wind_mantle", "바람의 외투", "보스", 2, "이동 속도 +8% · 대시 재사용 −20% · 낙하 −50%", "바람의 전사 처치", e -> false, Key.SPEED, 0.08d, Key.DASH_CD, 0.2d, Key.FALL_TAKEN, 0.5d),
    VACUUM_BLADE("vacuum_blade", "진공의 칼날", "보스", 2, "평타 피해 +10% · 공중 공격 +12%", "바람의 전사 처치", e -> false, Key.M1_DMG, 0.1d, Key.AIR_DMG, 0.12d),
    STORM_HEART("storm_heart", "신사폭풍의 심장", "보스", 2, "기술 피해 +12% · 넉백 저항 +20%", "바람의 전사 처치", e -> false, Key.SKILL_DMG, 0.12d, Key.KB_RES, 0.2d),
    WARRIOR_PRIDE("warrior_pride", "전사의 긍지", "보스", 2, "보스에게 +15% · 받는 피해 −5% · 처치하면 각성 +5", "바람의 전사 처치", e -> false, Key.BOSS_DMG, 0.15d, Key.TAKEN, 0.05d, Key.KILL_AWAKEN, 5.0d);

    public final String id, name, group, effect, cond;
    /** 0 일반 · 1 희귀 · 2 전설 · 4 유니크 (직업 카드) */
    public final int rarity;
    public final Predicate<PlayerData.Entry> ok;
    private final Object[] bonus;
    Talent(String id, String name, String group, int rarity, String effect, String cond, Predicate<PlayerData.Entry> ok, Object... bonus) {
        this.id = id; this.name = name; this.group = group; this.rarity = rarity; this.effect = effect; this.cond = cond; this.ok = ok; this.bonus = bonus;
    }

    public boolean boss() { return "보스".equals(group); }
    /** 유니크 직업 카드: 뽑기에 안 나오고 직업·갈래를 가진 동안만 붙음 */
    public boolean unique() { return rarity == 4; }

    /** 보너스 키를 더함 (bbc.item.Bonus 가 1초마다) */
    public void addTo(EnumMap<Key, Double> m) {
        for (int i = 0; i + 1 < bonus.length; i += 2) m.merge((Key) bonus[i], (Double) bonus[i + 1], Double::sum);
    }

    /** 보스 → 그 보스가 주는 카드 id */
    public static final Map<String, String[]> BOSS_SETS = Map.of(
            "wind", new String[]{"wind_mantle", "vacuum_blade", "storm_heart", "warrior_pride"});

    public static Talent byId(String id) { for (Talent t : values()) if (t.id.equals(id)) return t; return null; }
    public static final int[] WEIGHT = {70, 25, 5};
    public Formatting color() { return unique() ? Formatting.LIGHT_PURPLE : boss() ? Formatting.DARK_AQUA : rarity == 2 ? Formatting.GOLD : rarity == 1 ? Formatting.AQUA : Formatting.WHITE; }
    public Item icon() { return unique() ? Items.AMETHYST_SHARD : boss() ? Items.HEART_OF_THE_SEA : rarity == 2 ? Items.NETHER_STAR : rarity == 1 ? Items.ENCHANTED_BOOK : Items.PAPER; }
    public String rarityName() { return unique() ? "유니크" : boss() ? "보스" : rarity == 2 ? "전설" : rarity == 1 ? "희귀" : "일반"; }
}
