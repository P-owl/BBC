package bbc.move;

import bbc.combat.Combat;
import bbc.combat.Motion;
import bbc.job.JobSkills;
import bbc.job.JobType;
import bbc.job.Jobs;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 직업 이동기의 공통 틀 (기본 키 V, 전투 모드가 아니어도 됨).
 *  - 직업은 JobType.travel() 로 Kit 하나를 돌려줌 (키 입력 → 상태 바꾸기, 매 틱 할 일)
 *  - 몸은 그 플레이어의 클라이언트가 직접 움직임 (client/TravelClient, 렉 없이 매끄럽게). 서버는 "#mv:…" 로 지금 상태만 알림
 *  - 이동기를 쓴 뒤 처음 땅에 내려설 때까지 낙하 피해 없음
 */
public final class Travel {
    private Travel() {}

    public static final int PRESS = 0, PRESS_SNEAK = 1, RELEASE = 2, JUMP = 3, STOP = 4;

    public interface Kit {
        /** 새로 시작. 못 하면 아무것도 안 함 */
        void start(ServerPlayerEntity p, boolean sneak);
        /** 이동 중 키 입력 (PRESS · RELEASE · JUMP · STOP) */
        void key(ServerPlayerEntity p, State s, int key);
        void tick(ServerPlayerEntity p, State s);
        /** 끊길 때 (맞음 · 기술 사용 · 죽음 · 나감) 뒷정리 */
        void cut(ServerPlayerEntity p, State s);
    }

    /** 지금 이동 상태: mode 는 직업이 정한 이름 */
    public static final class State {
        public final Kit kit;
        public String mode;
        public long since = Combat.now();
        public boolean held = true;
        public double x, y, z, top;
        State(Kit kit, String mode) { this.kit = kit; this.mode = mode; }
        public int age() { return (int) (Combat.now() - since); }
        public void to(String m) { mode = m; since = Combat.now(); }
    }

    private static final Map<UUID, State> NOW = new HashMap<>();
    /** 낙하 피해를 막아 주는 중 → 땅에 계속 서 있던 틱 수 */
    private static final Map<UUID, Integer> SAFE = new HashMap<>();
    private static final Map<UUID, Long> READY = new HashMap<>();

    public static State get(ServerPlayerEntity p) { return NOW.get(p.getUuid()); }
    public static boolean active(ServerPlayerEntity p) { return NOW.containsKey(p.getUuid()); }
    /** 전투 중이면 재사용이 긺 (도망 전용이 되지 않게) */
    public static void rest(ServerPlayerEntity p, int ticks) { cooldown(p, bbc.combat.CombatTag.tagged(p) ? Math.max(ticks, 200) : ticks); }
    public static State begin(ServerPlayerEntity p, Kit kit, String mode) {
        State s = new State(kit, mode);
        NOW.put(p.getUuid(), s);
        SAFE.put(p.getUuid(), 0);
        return s;
    }
    /** 이동 끝 (클라이언트도 손을 뗌) */
    public static void end(ServerPlayerEntity p) {
        if (NOW.remove(p.getUuid()) != null) { signal(p, "off"); stepUp(p, false); }
    }
    /** 끊음 — 직업 뒷정리까지 */
    public static void cut(ServerPlayerEntity p) {
        State s = NOW.get(p.getUuid());
        if (s == null) return;
        end(p);
        s.kit.cut(p, s);
    }
    private static final net.minecraft.util.Identifier STEP_ID = net.minecraft.util.Identifier.of("bbc", "travel_step");
    /** 달리는 동안 한 칸 턱을 그냥 넘게 */
    public static void stepUp(ServerPlayerEntity p, boolean on) {
        var a = p.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_STEP_HEIGHT);
        if (a == null) return;
        a.removeModifier(STEP_ID);
        if (on) a.addTemporaryModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(STEP_ID, 0.6, net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE));
    }
    /** 달리기 시작 (client/TravelClient.run): 빠르기 칸/틱 · 뛰어넘는 높이 · 0 자국 없음 1 오선 */
    public static void run(ServerPlayerEntity p, double speed, double jump, int trail) {
        stepUp(p, true);
        signal(p, String.format(java.util.Locale.ROOT, "run:%.3f,%.1f,%d", speed, jump, trail));
    }
    public static void signal(ServerPlayerEntity p, String msg) { Motion.play(p, "#mv:" + msg); }

    /** 디딜 기둥 하나: 본인은 이미 그렸으니 보고 있는 다른 사람에게만 전함 */
    public static void step(ServerPlayerEntity p, bbc.net.StepPayload s) {
        if (!active(p) || !Double.isFinite(s.x() + s.z() + s.top() + s.base()) || p.squaredDistanceTo(s.x(), s.top(), s.z()) > 20 * 20 || s.top() - s.base() > 64 || s.top() < s.base()) return;
        var pkt = new bbc.net.MotionPayload(p.getId(), String.format(java.util.Locale.ROOT, "#mv:step:%.2f,%.2f,%.2f,%.2f", s.x(), s.top(), s.z(), s.base()));
        for (ServerPlayerEntity o : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(p))
            if (o != p && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(o, bbc.net.MotionPayload.ID)) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(o, pkt);
    }

    public static void cooldown(ServerPlayerEntity p, int ticks) { READY.put(p.getUuid(), Combat.now() + ticks); }
    public static int left(ServerPlayerEntity p) { return (int) Math.max(0, READY.getOrDefault(p.getUuid(), 0L) - Combat.now()); }

    /** 클라이언트 키 (CombatMode.onKey 에서) */
    public static void onKey(ServerPlayerEntity p, int key) {
        State s = NOW.get(p.getUuid());
        if (s != null) {
            if (key == RELEASE) s.held = false;
            s.kit.key(p, s, key == PRESS_SNEAK ? PRESS : key);
            return;
        }
        if (key != PRESS && key != PRESS_SNEAK) return;
        JobType jt = Jobs.type(Jobs.entry(p));
        Kit kit = jt == null ? null : jt.travel();
        if (kit == null) { return; }
        if (!p.isAlive() || p.isSpectator() || p.hasVehicle() || p.isFallFlying() || p.getAbilities().flying || Combat.busy(p)) return;
        if (left(p) > 0) { JobSkills.bar(p, "이동기 재사용 " + (left(p) / 20 + 1) + "초", Formatting.GRAY); return; }
        kit.start(p, key == PRESS_SNEAK);
    }

    public static void register() {
        java.util.Objects.requireNonNull(StonePlatform.TYPE);   // 엔티티 등록
        // 발판을 타고 오래 떠 있으면 바닐라가 '날기 금지'로 내보내므로 풀어 둠
        ServerLifecycleEvents.SERVER_STARTED.register(s -> s.setFlightEnabled(true));
        ServerTickEvents.END_SERVER_TICK.register(Travel::tick);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) ->
                !(e instanceof ServerPlayerEntity p && src.isIn(DamageTypeTags.IS_FALL) && SAFE.containsKey(p.getUuid())));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, src, base, taken, blocked) -> {
            if (e instanceof ServerPlayerEntity p && taken > 0 && src.getAttacker() != null) cut(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, srv) -> {
            ServerPlayerEntity p = h.getPlayer();
            State s = NOW.remove(p.getUuid());
            if (s != null) s.kit.cut(p, s);
            SAFE.remove(p.getUuid());
            READY.remove(p.getUuid());
        });
    }

    private static void tick(MinecraftServer server) {
        if (SAFE.isEmpty() && NOW.isEmpty()) return;
        for (ServerPlayerEntity p : new ArrayList<>(server.getPlayerManager().getPlayerList())) {
            UUID id = p.getUuid();
            State s = NOW.get(id);
            if (s != null) {
                if (!p.isAlive() || p.hasVehicle() || !Combat.canAct(p)) cut(p);
                else s.kit.tick(p, s);
            }
            Integer g = SAFE.get(id);
            if (g == null) continue;
            p.fallDistance = 0;
            if (NOW.containsKey(id) || !(p.isOnGround() || p.isTouchingWater()) || onPlatform(p)) SAFE.put(id, 0);
            else if (g >= 4) SAFE.remove(id);
            else SAFE.put(id, g + 1);
        }
    }

    /** 연성 발판 위에 서 있나 (무너지면 떨어지므로 낙하 보호를 유지) */
    public static boolean onPlatform(ServerPlayerEntity p) {
        List<StonePlatform> l = p.getServerWorld().getEntitiesByClass(StonePlatform.class, p.getBoundingBox().expand(0, 0.3, 0), x -> true);
        return !l.isEmpty();
    }
}
