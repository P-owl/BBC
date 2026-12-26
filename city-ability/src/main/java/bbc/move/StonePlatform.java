package bbc.move;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * 밟고 설 수 있는 연성 기둥의 꼭대기 (3×3칸, 두께 1). 지형은 안 건드리고, 아래로 이어진 기둥은 그림뿐 (client/TravelClient).
 * 정해진 시간이 지나면 무너짐. 저장되지 않아서 서버를 껐다 켜도 남지 않음
 */
public final class StonePlatform extends Entity {
    public static final EntityType<StonePlatform> TYPE = Registry.register(Registries.ENTITY_TYPE, Identifier.of("bbc", "stone_platform"),
            EntityType.Builder.<StonePlatform>create(StonePlatform::new, SpawnGroup.MISC).dimensions(3f, 1f).maxTrackingRange(10).disableSaving().makeFireImmune().build("stone_platform"));
    /** 기둥 전체 높이 (칸, 이 엔티티 윗면에서 아래로) */
    private static final TrackedData<Integer> HEIGHT = DataTracker.registerData(StonePlatform.class, TrackedDataHandlerRegistry.INTEGER);
    private int life = 200;

    public StonePlatform(EntityType<? extends StonePlatform> type, World world) {
        super(type, world);
        this.noClip = true;
        this.ignoreCameraFrustum = true;   // 기둥이 아래로 길어서 발판이 화면 밖이어도 그림
        setNoGravity(true);
    }

    /** 윗면이 topY 인 발판. life 틱 뒤 무너짐 */
    public static StonePlatform spawn(ServerWorld w, double x, double topY, double z, int height, int life) {
        StonePlatform s = new StonePlatform(TYPE, w);
        s.refreshPositionAndAngles(x, topY - 1, z, 0, 0);
        s.dataTracker.set(HEIGHT, height);
        s.life = life;
        w.spawnEntity(s);
        return s;
    }

    public int columnHeight() { return dataTracker.get(HEIGHT); }

    @Override protected void initDataTracker(DataTracker.Builder b) { b.add(HEIGHT, 1); }
    @Override protected void readCustomDataFromNbt(NbtCompound nbt) {}
    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {}
    @Override public boolean isCollidable() { return true; }
    @Override public boolean isPushable() { return false; }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld w)) return;
        BlockState st = Blocks.POLISHED_ANDESITE.getDefaultState();
        int left = life - age;
        if (left > 0) {
            if (left <= 20 && left % 4 == 0)   // 무너지기 1초 전: 부스러기가 떨어짐
                w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, st), getX(), getY() + 0.1, getZ(), 14, 1.2, 0.2, 1.2, 0.05);
            return;
        }
        for (int y = 0; y < columnHeight(); y++)
            w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, st), getX(), getY() + 0.5 - y, getZ(), 12, 1.1, 0.4, 1.1, 0.08);
        w.playSound(null, getBlockPos(), SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.PLAYERS, 1.6f, 0.6f);
        discard();
    }
}
