package bbc.job.kotone;

import bbc.combat.Combat;
import bbc.job.Stamina;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 코토네 무대 하나 (학마스의 '레슨 한 판'). 전투 모드를 켜면 시작하고 끄면 끝난다.
 * 턴: 손패 3장(1·2·3키) 중 1장을 쓰면 다음 턴, 5초 안 쓰면 휴식 턴. 버프는 턴 단위로 줄어든다.
 * 숫자 단위는 원작과 같게 둔다 (체력 비용 4, 원기 +4 …). 스태미나로 바꿀 땐 STAMINA_PER_COST 를 곱한다.
 */
public final class Stage {
    public static final int HAND = 3;
    /** 이만큼 카드를 안 쓰면 휴식 턴 (틱) */
    public static final int TURN_TICKS = 100;
    /** 체력 비용 1 = 스태미나 5 */
    public static final double STAMINA_PER_COST = 5;
    /** 받는 피해 1 = 원기 4 */
    public static final double GENKI_PER_HP = 4;

    public enum Stance { NONE, PRESERVE, STRONG, FULL }

    final ServerPlayerEntity p;
    final Cards.Route route;
    final List<Cards.Card> draw = new ArrayList<>(), discard = new ArrayList<>(), gone = new ArrayList<>();
    final Cards.Card[] hand = new Cards.Card[HAND];
    int turn;
    long turnAt, busyUntil, busyFrom, nextTurnAt = -1;
    int uses;

    // ── 버프 (원작 이름을 우리말로) ──
    int good, great, focus, impression, motivation, enth, fullVal, costDown, genkiBlock;
    double genki;
    Stance stance = Stance.NONE;
    int stanceLv;
    boolean goodAt, greatAt, costDownAt, genkiBlockAt;
    int extraNext, drawNext;
    /** 이번 카드만 호조 효과 2배 (센터 포지션) */
    boolean centerDouble;
    final Set<String> onceUsed = new HashSet<>();
    /** 루트 유물 발동 횟수 (돼지꿈 저금통 1번 · 비 갠 뒤 무지개 4번) */
    int relicUses;

    // ── 심사 무대 (각성) ──
    boolean exam;
    double score;

    Stage(ServerPlayerEntity p, Cards.Route route) {
        this.p = p;
        this.route = route;
        draw.addAll(Cards.deck(route));
        Collections.shuffle(draw);
    }

    static long now() { return Combat.now(); }

    boolean busy() { return now() < busyUntil; }

    // ═════════ 턴 ═════════

    void startTurn() {
        turn++;
        if (impression > 0) impression--;          // 턴 시작: 호인상 −1
        uses = 1 + extraNext;
        extraNext = 0;
        if (fullVal >= 10 && stance != Stance.FULL) {   // 전력값 10 → 이번 턴 전력 (원작: 턴 시작에 들어감)
            fullVal -= 10;
            releasePreserve();
            stance = Stance.FULL; stanceLv = 1;
            uses++;
            KtFx.full(p);
        }
        for (int i = 0; i < HAND; i++) hand[i] = null;
        int n = HAND + drawNext;
        drawNext = 0;
        // 첫 턴: 루트 고유 카드(기본으로 손에 들어오는 카드)부터
        if (turn == 1) for (Cards.Card c : new ArrayList<>(draw)) if (c.opener()) { put(c); draw.remove(c); n--; }
        for (int k = 0; k < n; k++) { Cards.Card c = pull(); if (c == null) break; if (!put(c)) { discard.add(c); } }
        goodAt = good > 0; greatAt = great > 0; costDownAt = costDown > 0; genkiBlockAt = genkiBlock > 0;
        turnAt = now();
    }

    /** 턴 끝: 호인상 → 그만큼 관객(적)에게 어필 · 열의 0 · 턴 버프 −1 · 손패 버림 */
    void endTurn() {
        if (impression > 0) Cards.pulse(this);
        enth = 0;
        if (goodAt && good > 0) good--;
        if (greatAt && great > 0) great--;
        if (costDownAt && costDown > 0) costDown--;
        if (genkiBlockAt && genkiBlock > 0) genkiBlock--;
        if (stance == Stance.FULL) { stance = Stance.NONE; stanceLv = 0; }
        for (int i = 0; i < HAND; i++) if (hand[i] != null) { discard.add(hand[i]); hand[i] = null; }
    }

    void nextTurn() { endTurn(); startTurn(); }

    Cards.Card pull() {
        if (draw.isEmpty()) {
            if (discard.isEmpty()) return null;
            draw.addAll(discard); discard.clear();
            Collections.shuffle(draw);
        }
        return draw.remove(draw.size() - 1);
    }

    boolean put(Cards.Card c) {
        for (int i = 0; i < HAND; i++) if (hand[i] == null) { hand[i] = c; return true; }
        return false;
    }

    /** 카드 n장 더 뽑기 (손이 가득이면 다음 턴으로) */
    void drawNow(int n) {
        for (int k = 0; k < n; k++) {
            boolean room = false;
            for (Cards.Card h : hand) if (h == null) { room = true; break; }
            if (!room) { drawNext += n - k; return; }
            Cards.Card c = pull();
            if (c == null) return;
            put(c);
        }
    }

    boolean handEmpty() { for (Cards.Card c : hand) if (c != null) return false; return true; }

    // ═════════ 비용 · 원기 ═════════

    /** 지금 상태에서 이 카드의 체력 비용 (지침 · 소비 체력 감소 반영) */
    int cost(Cards.Card c) {
        double k = c.cost();
        switch (stance) {
            case PRESERVE -> k *= stanceLv >= 2 ? 0.25 : 0.5;
            case STRONG -> { k *= 2; if (stanceLv >= 2) k += 1; }
            default -> { }
        }
        if (costDown > 0) k *= 0.5;
        return (int) Math.ceil(k - 1e-6);
    }

    boolean affordable(int cost) { return genki + Stamina.get(p) / STAMINA_PER_COST + 1e-6 >= cost; }

    /** 원기 먼저, 모자란 만큼 스태미나 */
    boolean pay(int cost) {
        if (!affordable(cost)) return false;
        double fromGenki = Math.min(genki, cost);
        double rest = (cost - fromGenki) * STAMINA_PER_COST;
        if (rest > 0 && !Stamina.spend(p, rest)) return false;
        genki -= fromGenki;
        return true;
    }

    /** 원기 얻기 (의욕만큼 더, 원기 증가 무효면 0). fixed = 고정 원기 (영향 없음) */
    void addGenki(double n, boolean fixed) {
        if (n <= 0) return;
        if (!fixed) { if (genkiBlock > 0) return; n += motivation; }
        genki += n;
    }

    // ═════════ 지침 (비 갠 뒤 무지개) ═════════

    void releasePreserve() {
        if (stance != Stance.PRESERVE) return;
        enth += stanceLv >= 2 ? 8 : 5;
        if (stanceLv >= 2) addGenki(5, true);
        uses++;
        stance = Stance.NONE; stanceLv = 0;
    }

    void toStrong() {
        if (stance == Stance.FULL) return;
        if (stance == Stance.STRONG) { stanceLv = 2; return; }
        releasePreserve();
        stance = Stance.STRONG; stanceLv = 1;
    }

    void toPreserve(int lv) {
        if (stance == Stance.FULL) return;
        if (stance == Stance.PRESERVE) { stanceLv = Math.max(stanceLv + 1, lv) >= 2 ? 2 : 1; return; }
        stance = Stance.PRESERVE; stanceLv = Math.min(2, lv);
    }

    // ═════════ 어필 (피해 = 원작의 파라미터) ═════════

    /** 카드 어필 값 → 지금 버프를 다 넣은 값 */
    double param(double base) {
        double v = base + focus + enth;
        double mul = 1;
        if (good > 0) mul += 0.5 * (centerDouble ? 2 : 1) + (great > 0 ? 0.1 * good : 0);   // 호조 +50% · 절호조: 호조 남은 턴마다 +10%
        switch (stance) {
            case PRESERVE -> mul *= stanceLv >= 2 ? 0.25 : 0.5;
            case STRONG -> mul *= stanceLv >= 2 ? 2.5 : 2.0;
            case FULL -> mul *= 3.0;
            default -> { }
        }
        return Math.ceil(Math.max(0, v) * mul - 1e-6);
    }

    String stanceName() {
        return switch (stance) {
            case PRESERVE -> stanceLv >= 2 ? "온존2" : "온존";
            case STRONG -> stanceLv >= 2 ? "강기2" : "강기";
            case FULL -> "전력";
            default -> "";
        };
    }
}
