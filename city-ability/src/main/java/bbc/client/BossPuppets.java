package bbc.client;

import bbc.boss.PillarBossEntity;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 보스 꼭두각시: 서버의 보스 몸(PillarBossEntity)은 그리지 않고, 같은 자리에 클라이언트에만 있는 플레이어(이 꼭두각시)를 세움.
 * 꼭두각시는 진짜 플레이어 모델이라 playerAnimator 모션 · 팔꿈치 굽힘 · 뿔 · 칼날 같은 플레이어 그리기가 그대로 들어감.
 * 매 틱 끝에 보스 몸의 자리 · 방향 · 맞은 빛 · 쓰러짐을 옮겨 적고, 보스에게 온 모션은 꼭두각시에게 틂 (BbcClient 모션 수신).
 * 꼭두각시는 조준에 안 잡혀서 (canHit false) 때리면 보스 몸이 맞음.
 */
public final class BossPuppets {
    private BossPuppets() {}

    static final Identifier WIND_SKIN = Identifier.of("bbc", "textures/entity/boss/wind_warrior.png");
    private static final Map<Integer, Puppet> MAP = new HashMap<>();

    static final class Puppet extends OtherClientPlayerEntity {
        final Identifier skin;
        Puppet(ClientWorld w, String name, Identifier skin) {
            super(w, new GameProfile(UUID.randomUUID(), name));
            this.skin = skin;
            getDataTracker().set(PLAYER_MODEL_PARTS, (byte) 0x7F);   // 겉옷 층 (모자 · 소매 · 바지) 보이게
        }
        @Override public SkinTextures getSkinTextures() { return new SkinTextures(skin, null, null, null, SkinTextures.Model.WIDE, false); }
        @Override public boolean canHit() { return false; }
        @Override public boolean isPushable() { return false; }
        @Override public boolean isCollidable() { return false; }
        @Override protected void updateLimbs(boolean flutter) { }   // 다리 흔들기는 보스 몸 움직임으로 (BossPuppets.tick)
    }

    /** 보스 몸의 꼭두각시 (없으면 만듦) */
    static AbstractClientPlayerEntity get(Entity carrier) {
        if (!(carrier instanceof PillarBossEntity b) || !(carrier.getWorld() instanceof ClientWorld w)) return null;
        Puppet p = MAP.get(b.getId());
        if (p != null && !p.isRemoved()) return p;
        p = new Puppet(w, "바람의 전사", WIND_SKIN);
        p.setId(Integer.MAX_VALUE - 1000 - b.getId());   // 서버 엔티티 번호와 겹치지 않게
        copy(b, p, true);
        w.addEntity(p);
        MAP.put(b.getId(), p);
        return p;
    }

    /** 매 틱 끝 (월드가 다 움직인 뒤): 보스 몸 → 꼭두각시 */
    static void tick(MinecraftClient c) {
        if (c.world == null) { MAP.clear(); return; }
        for (Entity e : c.world.getEntities()) if (e instanceof PillarBossEntity b) {
            AbstractClientPlayerEntity p = get(b);
            if (p instanceof Puppet pp) copy(b, pp, false);
        }
        Iterator<Map.Entry<Integer, Puppet>> it = MAP.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            Entity carrier = c.world.getEntityById(en.getKey());
            if (carrier instanceof PillarBossEntity && !carrier.isRemoved()) continue;
            c.world.removeEntity(en.getValue().getId(), Entity.RemovalReason.DISCARDED);
            it.remove();
        }
    }

    private static void copy(PillarBossEntity b, Puppet p, boolean first) {
        p.setPosition(b.getX(), b.getY(), b.getZ());
        p.prevX = first ? b.getX() : b.prevX; p.prevY = first ? b.getY() : b.prevY; p.prevZ = first ? b.getZ() : b.prevZ;
        p.lastRenderX = first ? b.getX() : b.lastRenderX; p.lastRenderY = first ? b.getY() : b.lastRenderY; p.lastRenderZ = first ? b.getZ() : b.lastRenderZ;
        p.setYaw(b.getYaw()); p.prevYaw = b.prevYaw;
        p.setPitch(b.getPitch()); p.prevPitch = b.prevPitch;
        p.bodyYaw = b.bodyYaw; p.prevBodyYaw = b.prevBodyYaw;
        p.headYaw = b.headYaw; p.prevHeadYaw = b.prevHeadYaw;
        p.hurtTime = b.hurtTime; p.maxHurtTime = b.maxHurtTime; p.deathTime = b.deathTime;
        p.setOnGround(b.isOnGround());
        p.setInvisible(b.isInvisible());
        p.setVelocity(b.getVelocity());
        if (!first) {
            double dx = b.getX() - b.prevX, dz = b.getZ() - b.prevZ;
            p.limbAnimator.updateLimbs((float) Math.min(1.0, Math.sqrt(dx * dx + dz * dz) * 4.0), 0.4f);
        }
    }

    static void clear() { MAP.clear(); }

    /** 보스 몸은 그리지 않음 (꼭두각시가 그 자리에 그려짐) */
    public static final class CarrierRenderer extends EntityRenderer<PillarBossEntity> {
        public CarrierRenderer(EntityRendererFactory.Context ctx) { super(ctx); this.shadowRadius = 0f; }
        @Override public Identifier getTexture(PillarBossEntity entity) { return WIND_SKIN; }
        @Override public void render(PillarBossEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) { }
    }
}
