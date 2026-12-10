"""재능 카드 목록 (한곳에서 관리). gen_talents.py 가 Talent.java 를, make_card_art.py 가 카드 그림을 여기서 읽음.
항목: (상수, id, 이름, 분류, 등급 0/1/2 (4 = 유니크 직업 카드), 효과 문구, 조건 문구, 조건식, [(보너스 키, 값)…])
조건식: "str>=5&end>=5", "light>=20|medium>=20", "job=alchemist", "race=beast", "power>=5", "" = 항상, "boss" = 보스 처치로만
        직업 카드용: "style=body|fallen|keys|seal" (신부 스타일) · "vroute=heat|wind|light|ultimate" (뱀파이어 갈래) · "jrank>=5" (직업 등급)
유니크(4): 뽑기에 안 나옴 — 그 직업(·갈래)을 가진 동안만 저절로 갖고, 직업을 바꾸면 사라짐 (Growth.jobCards). 직업 3장 + 갈래 2장
보너스 키는 bbc.item.Bonus.Key (비율 0.1 = 10%)
"""

CARDS = [
    # ── 처음 묶음 (효과는 각 시스템에 직접 들어가 있음) ──
    ('HUNTER', 'hunter', '사냥꾼의 허기', '전투', 0, '적을 쓰러뜨리면 체력 5% 회복', '힘 5 · 내구 5', 'str>=5&end>=5', []),
    ('RHYTHM', 'rhythm', '연계의 리듬', '전투', 0, '콤보 5타마다 스태미나 5 회복', '민첩 10', 'agi>=10', []),
    ('HEAVY_FINISH', 'heavy_finish', '무거운 마무리', '전투', 0, '날려보내는 공격 거리 +25%', '힘 15', 'str>=15', []),
    ('SHARP_SWITCH', 'sharp_switch', '날카로운 스위치', '전투', 1, '스위치 캔슬 콤보당 3번', '무기 숙련 아무거나 20', 'light>=20|medium>=20|heavy>=20', []),
    ('PROVOKER', 'provoker', '도발자', '전투', 1, '가드 중인 상대에게 주는 가드 게이지 피해 +30%', '힘 20', 'str>=20', []),
    ('BREATH', 'breath', '숨 고르기', '생존', 0, '3초 가만히 있으면 초당 체력 0.5 회복', '내구 5', 'end>=5', []),
    ('THICK_SKIN', 'thick_skin', '두꺼운 피부', '생존', 0, '최대 체력 +8%', '내구 10', 'end>=10', []),
    ('LEFTOVER', 'leftover', '남은 힘', '생존', 1, '회피기 재사용 30 → 22초', '민첩 15', 'agi>=15', []),
    ('TUMBLER', 'tumbler', '오뚝이', '생존', 1, '다운 후 기상 무적 +6틱', '내구 20', 'end>=20', []),
    ('SHADOW_STEP', 'shadow_step', '그림자 발놀림', '생존', 1, '대시 중 0.3초 투명', '민첩 20', 'agi>=20', []),
    ('ONCE_MORE', 'once_more', '한 번 더', '생존', 2, '체력이 0이 될 때 1로 버티고 1초 무적 (10분에 1번)', '내구 30', 'end>=30', []),
    ('LUMBERJACK', 'lumberjack', '나무꾼', '생활', 0, '나무·광석 채집 시 힘 경험치 2배', '없음', '', []),
    ('SELF_TAUGHT', 'self_taught', '독학', '생활', 1, '독서로 얻는 지능 경험치 +50%', '지능 15', 'int>=15', []),
    ('I_AM_AHEAD', 'i_am_ahead', '내가 우위다', '전투', 2, '콤보 15타 이상에서 피해 보정이 없어짐', '민첩 30', 'agi>=30', []),

    # ═════════ 전투 ═════════
    ('IRON_FIST', 'iron_fist', '무쇠 주먹', '전투', 0, '맨손 평타 피해 +8%', '힘 10', 'str>=10', [('FIST_DMG', .08)]),
    ('BLADE_DANCER', 'blade_dancer', '칼춤', '전투', 0, '평타 피해 +6%', '가벼운 무기 10', 'light>=10', [('M1_DMG', .06)]),
    ('SPEAR_SENSE', 'spear_sense', '창끝의 감각', '전투', 0, '기술 피해 +5%', '중간 무기 10', 'medium>=10', [('SKILL_DMG', .05)]),
    ('HEAVY_HANDS', 'heavy_hands', '묵직한 손', '전투', 0, '경직 중인 적에게 피해 +8%', '무거운 무기 10', 'heavy>=10', [('STUN_DMG', .08)]),
    ('FIRST_STRIKE', 'first_strike', '선수필승', '전투', 0, '체력이 가득한 적에게 피해 +15%', '민첩 10', 'agi>=10', [('FIRST_HIT', .15)]),
    ('BACKSTAB', 'backstab', '등 뒤의 칼', '전투', 1, '등 뒤에서 때리면 피해 +20%', '민첩 20', 'agi>=20', [('BACK_DMG', .20)]),
    ('NIGHT_HUNTER', 'night_hunter', '밤사냥', '전투', 0, '밤에 주는 피해 +8%', '없음', '', [('NIGHT_DMG', .08)]),
    ('SKY_STRIKE', 'sky_strike', '하늘에서 내리치기', '전투', 0, '공중에서 주는 피해 +10%', '민첩 8', 'agi>=8', [('AIR_DMG', .10)]),
    ('COMBO_MASTER', 'combo_master', '연계의 달인', '전투', 1, '콤보 10타 이상일 때 피해 +12%', '민첩 18', 'agi>=18', [('COMBO_DMG', .12)]),
    ('DESPERATE', 'desperate', '배수진', '전투', 1, '체력 30% 이하일 때 피해 +18%', '내구 15', 'end>=15', [('LOW_HP_DMG', .18)]),
    ('CALM_MIND', 'calm_mind', '평정심', '전투', 0, '내 체력이 가득할 때 피해 +8%', '지능 8', 'int>=8', [('FULL_HP_DMG', .08)]),
    ('GIANT_SLAYER', 'giant_slayer', '거인 사냥꾼', '전투', 1, '보스에게 주는 피해 +15%', '힘 20', 'str>=20', [('BOSS_DMG', .15)]),
    ('DUELIST', 'duelist', '결투가', '전투', 0, '플레이어에게 주는 피해 +6%', '파워 5', 'power>=5', [('PLAYER_DMG', .06)]),
    ('EXORCIST', 'exorcist', '퇴마의 손', '전투', 0, '언데드 · 뱀파이어에게 피해 +12%', '없음', '', [('UNDEAD_DMG', .12)]),
    ('BLOODTHIRST', 'bloodthirst', '피의 갈증', '전투', 1, '준 피해의 4%만큼 체력 회복', '힘 18', 'str>=18', [('LIFESTEAL', .04)]),
    ('CRIMSON_EDGE', 'crimson_edge', '붉은 칼날', '전투', 2, '준 피해의 8% 회복 · 주는 피해 +5%', '힘 30 · 내구 20', 'str>=30&end>=20', [('LIFESTEAL', .08), ('DMG', .05)]),
    ('EXECUTIONER', 'executioner', '처형인', '전투', 2, '체력 30% 이하일 때 피해 +25% · 경직 중인 적 +10%', '힘 35', 'str>=35', [('LOW_HP_DMG', .25), ('STUN_DMG', .10)]),
    ('WHIRL_EDGE', 'whirl_edge', '회오리 칼끝', '전투', 1, '평타 피해 +8% · 대시 재사용 −10%', '가벼운 무기 20', 'light>=20', [('M1_DMG', .08), ('DASH_CD', .10)]),
    ('SKILL_FOCUS', 'skill_focus', '기술 집중', '전투', 0, '기술 피해 +6%', '직업 숙련 8', 'class>=8', [('SKILL_DMG', .06)]),
    ('SKILL_FLOW', 'skill_flow', '기술의 흐름', '전투', 1, '기술 재사용 −8%', '직업 숙련 18', 'class>=18', [('SKILL_CD', .08)]),
    ('QUICK_HANDS', 'quick_hands', '빠른 손', '전투', 0, '기술 재사용 −4%', '지능 10', 'int>=10', [('SKILL_CD', .04)]),
    ('PARRY_MASTER', 'parry_master', '받아치기 명인', '전투', 1, '패링 판정 +2틱 · 패링하면 스태미나 15', '민첩 15 · 힘 10', 'agi>=15&str>=10', [('PARRY_TICKS', 2), ('PARRY_STAMINA', 15)]),
    ('IRON_WALL', 'iron_wall', '철벽', '전투', 0, '가드 중 받는 피해 −15%', '내구 10', 'end>=10', [('GUARD_DR', .15)]),
    ('STEADY_GUARD', 'steady_guard', '버티는 가드', '전투', 0, '가드 게이지가 덜 깎임 (+15%)', '내구 8', 'end>=8', [('GUARD_GAUGE', .15)]),
    ('AWAKEN_SOUL', 'awaken_soul', '각성의 혼', '전투', 1, '각성 게이지 획득 +15%', '파워 8', 'power>=8', [('AWAKEN_GAIN', .15)]),
    ('ENDLESS_AWAKEN', 'endless_awaken', '끝나지 않는 각성', '전투', 2, '각성 지속 시간 +30%', '파워 15', 'power>=15', [('AWAKEN_TIME', .30)]),
    ('KILL_RUSH', 'kill_rush', '살육의 질주', '전투', 0, '적을 쓰러뜨리면 스태미나 20 회복', '민첩 12', 'agi>=12', [('KILL_STAMINA', 20)]),
    ('BATTLE_HEAT', 'battle_heat', '전장의 열기', '전투', 1, '적을 쓰러뜨리면 각성 게이지 +6', '힘 15', 'str>=15', [('KILL_AWAKEN', 6)]),
    ('REAPER', 'reaper', '사신의 걸음', '전투', 2, '쓰러뜨리면 체력 3 · 스태미나 30 · 각성 +5', '힘 25 · 민첩 25', 'str>=25&agi>=25', [('KILL_HEAL', 3), ('KILL_STAMINA', 30), ('KILL_AWAKEN', 5)]),
    ('COUNTER_BREATH', 'counter_breath', '받아친 숨', '전투', 0, '패링하면 체력 2 회복', '내구 8', 'end>=8', [('PARRY_HEAL', 2)]),
    ('BATTLE_TRANCE', 'battle_trance', '전투 무아지경', '전투', 1, '주는 피해 +10% · 받는 피해 +5%', '힘 15', 'str>=15', [('DMG', .10), ('TAKEN', -.05)]),
    ('SWORD_SAINT', 'sword_saint', '검성', '전투', 2, '평타 피해 +12% · 패링 판정 +2틱', '가벼운 무기 35', 'light>=35', [('M1_DMG', .12), ('PARRY_TICKS', 2)]),
    ('LANCER', 'lancer', '창기병', '전투', 1, '기술 피해 +10% · 대시 재사용 −10%', '중간 무기 25', 'medium>=25', [('SKILL_DMG', .10), ('DASH_CD', .10)]),
    ('BERSERKER', 'berserker', '광전사', '전투', 1, '체력 30% 이하일 때 피해 +15% · 넉백 저항 +20%', '무거운 무기 25', 'heavy>=25', [('LOW_HP_DMG', .15), ('KB_RES', .20)]),
    ('BRAWLER', 'brawler', '싸움꾼', '전투', 0, '맨손 평타 +6% · 콤보 10타 이상 +5%', '힘 6', 'str>=6', [('FIST_DMG', .06), ('COMBO_DMG', .05)]),
    ('OPEN_PALM', 'open_palm', '장법', '전투', 1, '맨손 평타 +12% · 경직 중인 적 +6%', '힘 22 · 민첩 12', 'str>=22&agi>=12', [('FIST_DMG', .12), ('STUN_DMG', .06)]),
    ('MOON_STALKER', 'moon_stalker', '달빛 추적자', '전투', 0, '밤에 이동 속도 +6% · 피해 +5%', '민첩 6', 'agi>=6', [('NIGHT_SPEED', .06), ('NIGHT_DMG', .05)]),
    ('AMBUSHER', 'ambusher', '매복자', '전투', 0, '등 뒤에서 피해 +10% · 웅크려 걷기 +30%', '민첩 8', 'agi>=8', [('BACK_DMG', .10), ('SNEAK', .30)]),

    # ═════════ 생존 ═════════
    ('TOUGH_BODY', 'tough_body', '단단한 몸', '생존', 0, '최대 체력 +2', '내구 4', 'end>=4', [('HP', 2)]),
    ('STEEL_BODY', 'steel_body', '강철 몸', '생존', 1, '최대 체력 +5% · 방어 +2', '내구 20', 'end>=20', [('HP_PCT', .05), ('ARMOR', 2)]),
    ('COLOSSUS', 'colossus', '거상', '생존', 2, '최대 체력 +15% · 넉백 저항 +30%', '내구 35', 'end>=35', [('HP_PCT', .15), ('KB_RES', .30)]),
    ('THICK_HIDE', 'thick_hide', '두꺼운 가죽', '생존', 0, '방어 +2', '내구 8', 'end>=8', [('ARMOR', 2)]),
    ('REGENERATOR', 'regenerator', '재생 체질', '생존', 1, '초당 체력 0.1 회복', '내구 18', 'end>=18', [('REGEN', .1)]),
    ('TROLL_BLOOD', 'troll_blood', '트롤의 피', '생존', 2, '초당 체력 0.25 회복 · 받는 회복 +15%', '내구 30', 'end>=30', [('REGEN', .25), ('HEAL_MUL', .15)]),
    ('GOOD_HEALER', 'good_healer', '회복 체질', '생존', 0, '받는 회복 +10%', '내구 6', 'end>=6', [('HEAL_MUL', .10)]),
    ('FIRE_SKIN', 'fire_skin', '불에 익은 살', '생존', 0, '화염 피해 −20% · 불타는 시간 −30%', '내구 6', 'end>=6', [('FIRE_TAKEN', .20), ('BURN_TIME', .30)]),
    ('CAT_LANDING', 'cat_landing', '고양이 착지', '생존', 0, '낙하 피해 −30% · 안전 낙하 +2칸', '민첩 6', 'agi>=6', [('FALL_TAKEN', .30), ('SAFE_FALL', 2)]),
    ('ARROW_SENSE', 'arrow_sense', '화살 감각', '생존', 0, '투사체 피해 −15%', '민첩 10', 'agi>=10', [('PROJ_TAKEN', .15)]),
    ('BLAST_WARD', 'blast_ward', '폭풍 견디기', '생존', 0, '폭발 피해 −25%', '내구 10', 'end>=10', [('EXPLO_TAKEN', .25)]),
    ('MONSTER_HIDE', 'monster_hide', '괴물 사냥꾼의 가죽', '생존', 1, '몬스터에게 받는 피해 −10%', '내구 16', 'end>=16', [('MOB_TAKEN', .10)]),
    ('DUEL_SCARS', 'duel_scars', '결투의 흉터', '생존', 1, '플레이어에게 받는 피해 −8%', '파워 10', 'power>=10', [('PLAYER_TAKEN', .08)]),
    ('THORN_SKIN', 'thorn_skin', '가시 피부', '생존', 1, '근접 피해의 15%를 되돌려줌', '내구 20', 'end>=20', [('THORNS', .15)]),
    ('IRON_WILL', 'iron_will', '꺾이지 않는 다리', '생존', 0, '넉백 저항 +15%', '힘 8', 'str>=8', [('KB_RES', .15)]),
    ('SECOND_WIND', 'second_wind', '두 번째 숨', '생존', 0, '최대 스태미나 +20', '민첩 6', 'agi>=6', [('STAMINA_MAX', 20)]),
    ('MARATHON', 'marathon', '마라토너', '생존', 1, '스태미나 회복 +15% · 최대 +15', '민첩 18', 'agi>=18', [('STAMINA_REGEN', .15), ('STAMINA_MAX', 15)]),
    ('NIMBLE', 'nimble', '날렵함', '생존', 0, '이동 속도 +3%', '민첩 5', 'agi>=5', [('SPEED', .03)]),
    ('WIND_RUNNER', 'wind_runner', '바람 달리기', '생존', 1, '이동 속도 +6% · 대시 재사용 −8%', '민첩 22', 'agi>=22', [('SPEED', .06), ('DASH_CD', .08)]),
    ('EVASIVE', 'evasive', '피하는 법', '생존', 0, '회피기 재사용 −8%', '민첩 8', 'agi>=8', [('EVADE_CD', .08)]),
    ('PHANTOM', 'phantom', '환영', '생존', 2, '회피기 재사용 −20% · 대시 재사용 −15%', '민첩 35', 'agi>=35', [('EVADE_CD', .20), ('DASH_CD', .15)]),
    ('FIRM_STANCE', 'firm_stance', '굳은 자세', '생존', 1, '가드 중 받는 피해 −20% · 가드 게이지 +20%', '내구 18', 'end>=18', [('GUARD_DR', .20), ('GUARD_GAUGE', .20)]),
    ('LAST_STAND', 'last_stand', '최후의 저항', '생존', 1, '체력 30% 이하일 때 받는 피해 −15%', '내구 22', 'end>=22', [('LOW_HP_TAKEN', .15)]),
    ('STONE_HEART', 'stone_heart', '돌의 심장', '생존', 2, '받는 피해 −8%', '내구 40', 'end>=40', [('TAKEN', .08)]),
    ('DEEP_LUNGS', 'deep_lungs', '깊은 폐', '생존', 0, '물속에서 숨이 오래감', '내구 4', 'end>=4', [('OXYGEN', 1.5)]),
    ('SEAL_SWIM', 'seal_swim', '물개 헤엄', '생존', 0, '물속 이동 +30%', '민첩 4', 'agi>=4', [('WATER', .30)]),

    # ═════════ 생활 ═════════
    ('MINER_ARM', 'miner_arm', '광부의 팔', '생활', 0, '채굴 속도 +15%', '힘 6', 'str>=6', [('MINE', .15)]),
    ('DEEP_MINER', 'deep_miner', '심층 광부', '생활', 1, '채굴 속도 +30% · 행운 +1', '힘 18', 'str>=18', [('MINE', .30), ('LUCK', 1)]),
    ('LONG_ARMS', 'long_arms', '긴 팔', '생활', 0, '블록에 닿는 거리 +1', '없음', '', [('REACH', 1)]),
    ('ARCHITECT', 'architect', '건축가', '생활', 1, '블록에 닿는 거리 +2 · 한 칸 턱을 걸어 오름', '지능 12', 'int>=12', [('REACH', 2), ('STEP', .5)]),
    ('LUCKY', 'lucky', '행운아', '생활', 0, '행운 +1', '없음', '', [('LUCK', 1)]),
    ('TREASURE_NOSE', 'treasure_nose', '보물 냄새', '생활', 1, '몬스터 드롭 확률 +30%', '지능 10', 'int>=10', [('LOOT', .30)]),
    ('FORTUNE_CHILD', 'fortune_child', '행운의 아이', '생활', 2, '행운 +2 · 몬스터 드롭 확률 +50%', '지능 25', 'int>=25', [('LUCK', 2), ('LOOT', .50)]),
    ('SCHOLAR', 'scholar', '학자', '생활', 0, '스탯 경험치 +8%', '지능 6', 'int>=6', [('STAT_EXP', .08)]),
    ('SAGE', 'sage', '현자', '생활', 1, '스탯 경험치 +15% · 존재치 +10%', '지능 20', 'int>=20', [('STAT_EXP', .15), ('EP_GAIN', .10)]),
    ('ADVENTURER', 'adventurer', '모험가', '생활', 0, '존재치 획득 +10%', '없음', '', [('EP_GAIN', .10)]),
    ('LEGEND_SEEKER', 'legend_seeker', '전설을 좇는 자', '생활', 2, '존재치 획득 +25%', '파워 12', 'power>=12', [('EP_GAIN', .25)]),
    ('MOUNTAIN_GOAT', 'mountain_goat', '산양', '생활', 0, '한 칸 턱을 걸어 오름 · 점프 +10%', '민첩 4', 'agi>=4', [('STEP', .5), ('JUMP', .10)]),
    ('HIGH_JUMPER', 'high_jumper', '높이뛰기', '생활', 1, '점프 +20% · 낙하 피해 −20%', '민첩 15', 'agi>=15', [('JUMP', .20), ('FALL_TAKEN', .20)]),
    ('SOFT_STEPS', 'soft_steps', '소리 없는 걸음', '생활', 0, '웅크려 걷기 속도 +40%', '민첩 6', 'agi>=6', [('SNEAK', .40)]),
    ('NIGHT_OWL', 'night_owl', '올빼미', '생활', 0, '밤에 이동 속도 +8%', '없음', '', [('NIGHT_SPEED', .08)]),
    ('DIVER', 'diver', '잠수부', '생활', 1, '물속 숨 +3 · 물속 이동 +40%', '내구 10', 'end>=10', [('OXYGEN', 3), ('WATER', .40)]),
    ('FOREST_CHILD', 'forest_child', '숲의 아이', '생활', 0, '채굴 속도 +10% · 이동 속도 +2%', '힘 4', 'str>=4', [('MINE', .10), ('SPEED', .02)]),
    ('BOOKWORM', 'bookworm', '책벌레', '생활', 0, '스탯 경험치 +5% · 기술 재사용 −3%', '지능 4', 'int>=4', [('STAT_EXP', .05), ('SKILL_CD', .03)]),

    # ═════════ 직업 · 종족 ═════════
    ('ALCHEMY_GENIUS', 'alchemy_genius', '연성 천재', '직업', 1, '기술 피해 +8% · 기술 재사용 −5%', '연금술사 · 지능 15', 'job=alchemist&int>=15', [('SKILL_DMG', .08), ('SKILL_CD', .05)]),
    ('TRUTH_SEEKER', 'truth_seeker', '진리 탐구자', '직업', 2, '기술 재사용 −12% · 최대 스태미나 +30', '연금술사 · 직업 숙련 30', 'job=alchemist&class>=30', [('SKILL_CD', .12), ('STAMINA_MAX', 30)]),
    ('NIGHT_NOBLE', 'night_noble', '밤의 귀족', '직업', 1, '밤에 피해 +12% · 밤 이동 +8%', '뱀파이어', 'job=vampire', [('NIGHT_DMG', .12), ('NIGHT_SPEED', .08)]),
    ('BLOOD_LORD', 'blood_lord', '혈족의 왕', '직업', 2, '준 피해의 6% 회복 · 최대 체력 +10%', '뱀파이어 · 직업 숙련 30', 'job=vampire&class>=30', [('LIFESTEAL', .06), ('HP_PCT', .10)]),
    ('TRAINEE_GRIT', 'trainee_grit', '수련의 끈기', '직업', 0, '맨손 평타 +6% · 최대 스태미나 +15', '수련생', 'job=trainee', [('FIST_DMG', .06), ('STAMINA_MAX', 15)]),
    ('BEAST_SENSES', 'beast_senses', '짐승의 감각', '직업', 1, '밤에 피해 +8% · 이동 속도 +4%', '수인', 'race=BEAST', [('NIGHT_DMG', .08), ('SPEED', .04)]),
    ('BLOOD_AWAKENING', 'blood_awakening', '피의 각성', '직업', 1, '체력 30% 이하일 때 피해 +10% · 각성 게이지 +10%', '혼혈', 'race=HALF_BLOOD', [('LOW_HP_DMG', .10), ('AWAKEN_GAIN', .10)]),
    ('HUMAN_WILL', 'human_will', '인간의 의지', '직업', 0, '스탯 경험치 +5% · 존재치 +5%', '인간', 'race=HUMAN', [('STAT_EXP', .05), ('EP_GAIN', .05)]),
    ('RED_CORE', 'red_core', '붉은 핵', '직업', 1, '초당 체력 0.15 회복', '호문쿨루스', 'race=HOMUNCULUS', [('REGEN', .15)]),
    ('HOLY_MARK', 'holy_mark', '성흔의 빛', '직업', 1, '언데드 · 뱀파이어에게 피해 +20%', '성흔자', 'race=STIGMATA', [('UNDEAD_DMG', .20)]),
    ('RIPPLE_BREATH', 'ripple_breath', '파문의 숨', '직업', 1, '스태미나 회복 +20% · 언데드에게 +10%', '파문 계승자', 'race=HAMON', [('STAMINA_REGEN', .20), ('UNDEAD_DMG', .10)]),
    ('PIERCING_EYE', 'piercing_eye', '꿰뚫는 눈', '직업', 1, '경직 중인 적 +10% · 등 뒤에서 +10%', '마안 보유자', 'race=MYSTIC_EYES', [('STUN_DMG', .10), ('BACK_DMG', .10)]),
    ('OPEN_CIRCUIT', 'open_circuit', '회로 개방', '직업', 1, '기술 피해 +8% · 각성 게이지 +8%', '마술 가계의 피', 'race=MAGE_BLOOD', [('SKILL_DMG', .08), ('AWAKEN_GAIN', .08)]),

    # ═════════ 유니크 · 직업 카드 (직업 3장 + 갈래 2장 — 직업을 얻으면 같이 생기고, 바꾸면 사라짐) ═════════
    # 수련생 (시험용 직업)
    ('TR_BASICS', 'tr_basics', '기본기', '직업', 4, '평타 피해 +6% · 콤보 10타 이상 피해 +6%', '수련생', 'job=trainee', [('M1_DMG', .06), ('COMBO_DMG', .06)]),
    ('TR_SWEAT', 'tr_sweat', '땀의 기억', '직업', 4, '스탯 경험치 +10% · 최대 스태미나 +15', '수련생', 'job=trainee', [('STAT_EXP', .10), ('STAMINA_MAX', 15)]),
    ('TR_BREAKFALL', 'tr_breakfall', '낙법', '직업', 4, '낙하 피해 −30% · 회피기 재사용 −8%', '수련생', 'job=trainee', [('FALL_TAKEN', .30), ('EVADE_CD', .08)]),
    # 연금술사 (강철의 연금술사: 등가교환 · 이해·분해·재구축 · 땅을 다루는 연성) + 진리를 본 자 (손뼉 연성 · 진리가 받아 간 통행료)
    ('AL_EXCHANGE', 'al_exchange', '등가교환', '직업', 4, '기술 피해 +12% · 최대 체력 −5% (무언가를 얻으려면 그만한 대가를)', '연금술사', 'job=alchemist', [('SKILL_DMG', .12), ('HP_PCT', -.05)]),
    ('AL_DECONSTRUCT', 'al_deconstruct', '이해 · 분해 · 재구축', '직업', 4, '기술 재사용 −8% · 스탯 경험치 +6%', '연금술사', 'job=alchemist', [('SKILL_CD', .08), ('STAT_EXP', .06)]),
    ('AL_EARTH', 'al_earth', '대지를 딛고', '직업', 4, '넉백 저항 +20% · 가드 게이지 +15%', '연금술사', 'job=alchemist', [('KB_RES', .20), ('GUARD_GAUGE', .15)]),
    ('AL_CLAP', 'al_clap', '손뼉 연성', '직업', 4, '기술 재사용 −10% · 각성 게이지 획득 +10% (연성진 없이)', '연금술사 · 진리를 본 자', 'job=alchemist&jrank>=5', [('SKILL_CD', .10), ('AWAKEN_GAIN', .10)]),
    ('AL_TOLL', 'al_toll', '진리의 통행료', '직업', 4, '기술 피해 +10% · 체력 30% 이하일 때 피해 +15%', '연금술사 · 진리를 본 자', 'job=alchemist&jrank>=5', [('SKILL_DMG', .10), ('LOW_HP_DMG', .15)]),
    # 뱀파이어 (석가면: 인간을 넘은 힘 · 손끝 흡혈 · 밤의 생명)
    ('VM_NIGHT_LIFE', 'vm_night_life', '밤의 생명', '직업', 4, '밤에 주는 피해 +10% · 초당 체력 0.15 회복', '뱀파이어', 'job=vampire', [('NIGHT_DMG', .10), ('REGEN', .15)]),
    ('VM_FINGER_DRINK', 'vm_finger_drink', '손끝 흡혈', '직업', 4, '준 피해의 5% 회복 · 처치하면 체력 2', '뱀파이어', 'job=vampire', [('LIFESTEAL', .05), ('KILL_HEAL', 2)]),
    ('VM_BEYOND_HUMAN', 'vm_beyond_human', '인간을 그만둔 힘', '직업', 4, '평타 피해 +8% · 넉백 저항 +15%', '뱀파이어', 'job=vampire', [('M1_DMG', .08), ('KB_RES', .15)]),
    # 기둥 속 사내 · 열 (괴염왕의 유법: 500도로 끓는 피 · 울고 나면 차가워지는 머리)
    ('PH_BOILING', 'ph_boiling', '500도의 피', '직업', 4, '화염 피해 −50% · 불타는 시간 −60% · 근접 피해 15% 되돌림 (닿으면 데임)', '뱀파이어 · 기둥 속 사내 (열)', 'vroute=heat', [('FIRE_TAKEN', .50), ('BURN_TIME', .60), ('THORNS', .15)]),
    ('PH_COOL_TEARS', 'ph_cool_tears', '울고 나서 냉정', '직업', 4, '체력 30% 이하일 때 피해 +15% · 받는 피해 −10%', '뱀파이어 · 기둥 속 사내 (열)', 'vroute=heat', [('LOW_HP_DMG', .15), ('LOW_HP_TAKEN', .10)]),
    # 기둥 속 사내 · 바람 (바람의 유법 · 스스로 눈을 감고 바람으로 봄)
    ('PW_WIND_MODE', 'pw_wind_mode', '바람을 두른 몸', '직업', 4, '이동 속도 +8% · 대시 재사용 −15%', '뱀파이어 · 기둥 속 사내 (바람)', 'vroute=wind', [('SPEED', .08), ('DASH_CD', .15)]),
    ('PW_WIND_EYES', 'pw_wind_eyes', '바람으로 보는 눈', '직업', 4, '투사체 피해 −20% · 패링 판정 +2틱', '뱀파이어 · 기둥 속 사내 (바람)', 'vroute=wind', [('PROJ_TAKEN', .20), ('PARRY_TICKS', 2)]),
    # 기둥 속 사내 · 빛 (휘채활도의 유법 · 무엇이든 이용하는 천재)
    ('PL_RADIANT_BLADE', 'pl_radiant_blade', '휘채활도', '직업', 4, '평타 피해 +10% · 경직 중인 적에게 피해 +10%', '뱀파이어 · 기둥 속 사내 (빛)', 'vroute=light', [('M1_DMG', .10), ('STUN_DMG', .10)]),
    ('PL_SCHEMER', 'pl_schemer', '천재의 계략', '직업', 4, '등 뒤에서 피해 +15% · 기술 재사용 −6%', '뱀파이어 · 기둥 속 사내 (빛)', 'vroute=light', [('BACK_DMG', .15), ('SKILL_CD', .06)]),
    # 완전생물 (햇빛을 이겨 낸 궁극의 생물 · 모든 생물의 능력)
    ('UL_PERFECT', 'ul_perfect', '완전한 생명', '직업', 4, '받는 피해 −8% · 초당 체력 0.3 회복', '뱀파이어 · 완전생물', 'vroute=ultimate', [('TAKEN', .08), ('REGEN', .30)]),
    ('UL_ALL_LIFE', 'ul_all_life', '모든 생물의 힘', '직업', 4, '이동 속도 +6% · 점프 +20% · 낙하 −50% · 물속 숨 +3 · 물속 이동 +50%', '뱀파이어 · 완전생물', 'vroute=ultimate', [('SPEED', .06), ('JUMP', .20), ('FALL_TAKEN', .50), ('OXYGEN', 3), ('WATER', .50)]),
    # 신부 (성당교회: 이단을 사냥하는 신앙 · 흑건 · 대행자 단련)
    ('PR_FAITH', 'pr_faith', '신앙의 무게', '직업', 4, '언데드 · 뱀파이어에게 피해 +15% · 받는 회복 +10%', '신부', 'job=priest', [('UNDEAD_DMG', .15), ('HEAL_MUL', .10)]),
    ('PR_KEY_DRILL', 'pr_key_drill', '흑건 수련', '직업', 4, '기술 피해 +5% · 기술 재사용 −6%', '신부', 'job=priest', [('SKILL_DMG', .05), ('SKILL_CD', .06)]),
    ('PR_DISCIPLINE', 'pr_discipline', '교회의 단련', '직업', 4, '최대 스태미나 +20 · 가드 중 받는 피해 −10%', '신부', 'job=priest', [('STAMINA_MAX', 20), ('GUARD_DR', .10)]),
    # 체술 대행자 (팔극권 · 몸에 맡겨 둔 예탁 영주)
    ('PB_BAJI', 'pb_baji', '팔극권', '직업', 4, '맨손 평타 피해 +10% · 경직 중인 적에게 피해 +8%', '신부 · 체술 대행자', 'style=body', [('FIST_DMG', .10), ('STUN_DMG', .08)]),
    ('PB_COMMAND_SEALS', 'pb_command_seals', '예탁 영주', '직업', 4, '각성 게이지 획득 +12% · 각성 지속 +10%', '신부 · 체술 대행자', 'style=body', [('AWAKEN_GAIN', .12), ('AWAKEN_TIME', .10)]),
    # 타락 (이 세상의 모든 악에 젖은 몸 · 멎은 심장)
    ('PF_ALL_EVIL', 'pf_all_evil', '이 세상의 모든 악', '직업', 4, '주는 피해 +10% · 근접 피해 10% 되돌림', '신부 · 타락', 'style=fallen', [('DMG', .10), ('THORNS', .10)]),
    ('PF_STILL_HEART', 'pf_still_heart', '멎은 심장', '직업', 4, '체력 30% 이하일 때 받는 피해 −15% · 피해 +12%', '신부 · 타락', 'style=fallen', [('LOW_HP_TAKEN', .15), ('LOW_HP_DMG', .12)]),
    # 흑건 사수 (제7성전의 주인 · 흑건 투척술)
    ('PK_SEVENTH', 'pk_seventh', '제7성전의 주인', '직업', 4, '기술 피해 +10% · 각성 지속 +15%', '신부 · 흑건 사수', 'style=keys', [('SKILL_DMG', .10), ('AWAKEN_TIME', .15)]),
    ('PK_KEY_THROWER', 'pk_key_thrower', '흑건 투척술', '직업', 4, '기술 재사용 −10% · 공중 공격 피해 +10%', '신부 · 흑건 사수', 'style=keys', [('SKILL_CD', .10), ('AIR_DMG', .10)]),
    # 의체 집행자 (몸의 7할이 축성된 기계 장치 · 인간의 힘으로 멸함)
    ('PS_MACHINE', 'ps_machine', '축성된 기계 장치', '직업', 4, '최대 체력 +8% · 방어 +3 · 넉백 저항 +15%', '신부 · 의체 집행자', 'style=seal', [('HP_PCT', .08), ('ARMOR', 3), ('KB_RES', .15)]),
    ('PS_HUMAN_HAND', 'ps_human_hand', '인간의 힘으로', '직업', 4, '언데드 · 뱀파이어에게 피해 +15% · 보스에게 피해 +10%', '신부 · 의체 집행자', 'style=seal', [('UNDEAD_DMG', .15), ('BOSS_DMG', .10)]),

    # ═════════ 보스 (처치하면 그 보스의 카드 중 하나) ═════════
    ('WIND_MANTLE', 'wind_mantle', '바람의 외투', '보스', 2, '이동 속도 +8% · 대시 재사용 −20% · 낙하 −50%', '바람의 전사 처치', 'boss', [('SPEED', .08), ('DASH_CD', .20), ('FALL_TAKEN', .50)]),
    ('VACUUM_BLADE', 'vacuum_blade', '진공의 칼날', '보스', 2, '평타 피해 +10% · 공중 공격 +12%', '바람의 전사 처치', 'boss', [('M1_DMG', .10), ('AIR_DMG', .12)]),
    ('STORM_HEART', 'storm_heart', '신사폭풍의 심장', '보스', 2, '기술 피해 +12% · 넉백 저항 +20%', '바람의 전사 처치', 'boss', [('SKILL_DMG', .12), ('KB_RES', .20)]),
    ('WARRIOR_PRIDE', 'warrior_pride', '전사의 긍지', '보스', 2, '보스에게 +15% · 받는 피해 −5% · 처치하면 각성 +5', '바람의 전사 처치', 'boss', [('BOSS_DMG', .15), ('TAKEN', .05), ('KILL_AWAKEN', 5)]),
]

BOSS_SETS = {'wind': ['wind_mantle', 'vacuum_blade', 'storm_heart', 'warrior_pride']}
