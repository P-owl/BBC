"""talent_data.py → src/main/java/bbc/grow/Talent.java (손으로 고치지 말고 이걸 고쳐서 다시 실행)
python3 tools/gen_talents.py  (city-ability 폴더에서)"""
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
from talent_data import CARDS, BOSS_SETS

STATS = {'str': 'STR', 'end': 'END', 'agi': 'AGI', 'int': 'INT', 'light': 'LIGHT', 'medium': 'MEDIUM', 'heavy': 'HEAVY', 'class': 'CLASS'}


def cond(expr):
    if expr == '':
        return 'e -> true'
    if expr == 'boss':
        return 'e -> false'
    ors = []
    for alt in expr.split('|'):
        ands = []
        for term in alt.split('&'):
            if term.startswith('job='):
                ands.append('"%s".equals(e.job)' % term[4:])
            elif term.startswith('race='):
                ands.append('Growth.race(e) == Race.%s' % term[5:])
            elif term.startswith('style='):
                ands.append({'body': 'bbc.job.priest.BodyArts.body(e) && !bbc.job.priest.BodyArts.fallen(e)', 'fallen': 'bbc.job.priest.BodyArts.fallen(e)',
                             'keys': 'bbc.job.priest.KeyArts.keys(e)', 'seal': 'bbc.job.priest.ExecArts.exec(e)'}[term[6:]])
            elif term.startswith('vroute='):
                ands.append({'heat': 'bbc.job.vampire.PillarHeat.is(e)', 'wind': 'bbc.job.vampire.PillarWind.is(e)',
                             'light': 'bbc.job.vampire.PillarLight.is(e)', 'ultimate': 'bbc.job.vampire.UltimateForm.is(e)'}[term[7:]])
            elif term.startswith('jrank>='):
                ands.append('bbc.job.Jobs.rank(e) >= %s' % term[7:])
            elif term.startswith('power>='):
                ands.append('Growth.power(e) >= %s' % term[7:])
            else:
                k, v = term.split('>=')
                ands.append('Growth.stat(e, Stat.%s) >= %s' % (STATS[k], v))
        ors.append(' && '.join(ands))
    return 'e -> ' + ' || '.join('(%s)' % o if len(ors) > 1 else o for o in ors)


def q(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


lines = []
for c in CARDS:
    const, id_, name, group, rar, eff, ctext, cexpr, bonus = c
    b = ''.join(', Key.%s, %sd' % (k, repr(float(v))) for k, v in bonus)
    lines.append('    %s(%s, %s, %s, %d, %s, %s, %s%s)' % (const, q(id_), q(name), q(group), rar, q(eff), q(ctext), cond(cexpr), b))

sets = ',\n'.join('            %s, new String[]{%s}' % (q(k), ', '.join(q(x) for x in v)) for k, v in BOSS_SETS.items())

java = '''package bbc.grow;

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
''' + ',\n'.join(lines) + ''';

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
''' + sets + ''');

    public static Talent byId(String id) { for (Talent t : values()) if (t.id.equals(id)) return t; return null; }
    public static final int[] WEIGHT = {70, 25, 5};
    public Formatting color() { return unique() ? Formatting.LIGHT_PURPLE : boss() ? Formatting.DARK_AQUA : rarity == 2 ? Formatting.GOLD : rarity == 1 ? Formatting.AQUA : Formatting.WHITE; }
    public Item icon() { return unique() ? Items.AMETHYST_SHARD : boss() ? Items.HEART_OF_THE_SEA : rarity == 2 ? Items.NETHER_STAR : rarity == 1 ? Items.ENCHANTED_BOOK : Items.PAPER; }
    public String rarityName() { return unique() ? "유니크" : boss() ? "보스" : rarity == 2 ? "전설" : rarity == 1 ? "희귀" : "일반"; }
}
'''
open('src/main/java/bbc/grow/Talent.java', 'w').write(java)
print(len(CARDS), 'cards')
