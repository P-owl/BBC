package bbc.boss;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** 보스 등록 · 소환 */
public final class Bosses {
    private Bosses() {}

    public static final EntityType<PillarBossEntity> PILLAR_BOSS = Registry.register(Registries.ENTITY_TYPE, Identifier.of("bbc", "pillar_boss"),
            EntityType.Builder.create(PillarBossEntity::new, SpawnGroup.MONSTER).dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(12).build("pillar_boss"));

    public static void register() {
        FabricDefaultAttributeRegistry.register(PILLAR_BOSS, PillarBossEntity.attributes());
    }

    /** /bbc admin pillarboss: 내 앞 7칸에 바람의 전사 */
    public static void spawnWind(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PillarBossEntity b = PILLAR_BOSS.create(w);
        if (b == null) return;
        Vec3d look = bbc.combat.Combat.horizontal(p.getRotationVec(1f));
        Vec3d pos = p.getPos().add(look.multiply(7));
        b.refreshPositionAndAngles(pos.x, pos.y, pos.z, p.getYaw() + 180, 0);
        b.setHealth(b.getMaxHealth());
        w.spawnEntity(b);
        bbc.job.vampire.BossWind.onSpawn(b, w);
    }
}
