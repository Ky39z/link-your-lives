package ru.syncmod;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;

import java.util.*;

/** Бой со злой ведьмой: свита на половине здоровья и паутина после удара. */
public final class WitchFight {
    static final int MAX_HP = 50;
    private static final String MINION = "syncmod.witch_minion";
    static final String WEAK_SUMMONS = "syncmod.weak_summons";

    private static final String WEAK_MINION = "syncmod.weak_minion";

    public static boolean isMinion(Entity entity) {
        return entity != null && entity.entityTags().contains(MINION);
    }

    public static boolean protects(Entity attacker, Entity target) {
        return target != null && isMinion(attacker) && isWitch(target);
    }
    private static final int WEB_COOLDOWN = 8 * 20; // в тиках

    private static final Set<UUID> SUMMONED = new HashSet<>();
    private static final Map<UUID, Integer> WEB_READY = new HashMap<>();
    private static int ticks;

    private static boolean isWitch(Entity e) {
        return e.getCustomName() != null && Events.WITCH.equals(e.getCustomName().getString());
    }

    private static Block cobweb() {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("cobweb"));
    }

    public static void register() {
        // Ограничиваем и ведьм из старых сохранений, не восстанавливая потерянное HP.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Mob mob) || !mob.entityTags().contains(EventBars.Kind.WITCH.tag)) return;
            AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health != null && health.getBaseValue() > MAX_HP) {
                health.setBaseValue(MAX_HP);
                if (mob.getHealth() > MAX_HP) mob.setHealth(MAX_HP);
            }
        });

        // свита первых пяти ведьм бьёт вдвое слабее (метка переходит и на маленьких слизней)
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Mob mob) || !mob.entityTags().contains(WEAK_MINION)) return;
            AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (damage != null) {
                damage.addOrReplacePermanentModifier(new AttributeModifier(
                        Identifier.fromNamespaceAndPath("syncmod", "weak_minion"), -0.5,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        });

        // ударили ведьму рукой или оружием: под ногами паутина, пока её не сломают
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (protects(source.getEntity(), entity) || protects(source.getDirectEntity(), entity)) return false;
            if (isWitch(entity) && source.getDirectEntity() instanceof ServerPlayer player
                    && !player.isCreative() && ticks >= WEB_READY.getOrDefault(entity.getUUID(), 0)) {
                ServerLevel level = player.level();
                BlockPos pos = player.blockPosition();
                if (level.getBlockState(pos).isAir()) {
                    level.setBlockAndUpdate(pos, cobweb().defaultBlockState());
                    WEB_READY.put(entity.getUUID(), ticks + WEB_COOLDOWN);
                }
            }
            return true;
        });
    }

    static void tick(MinecraftServer server, List<ServerPlayer> players) {
        ticks++;
        if (ticks % 10 != 0) return;
        for (ServerPlayer player : players) {
            for (Mob witch : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48),
                    m -> m.isAlive() && isWitch(m))) {
                if (witch.getHealth() <= witch.getMaxHealth() / 2 && SUMMONED.add(witch.getUUID())) {
                    summon(player.level(), witch);
                }
            }
        }
    }

    // два больших слизня и два пещерных паука
    private static void summon(ServerLevel level, LivingEntity witch) {
        double start = witch.getRandom().nextDouble() * Math.PI * 2;
        List<Mob> placed = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String id = i % 2 == 0 ? "slime" : "cave_spider";
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id));
            if (!(type.create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) continue;
            if (mob instanceof Slime slime) slime.setSize(4, true);
            mob.addTag(MINION);
            if (witch.entityTags().contains(WEAK_SUMMONS))
                mob.addTag(WEAK_MINION); // урон -50%, назначается при появлении в мире
            if (!LootOption.SPREAD.enabled()) {
                mob.setPos(witch.getX(), witch.getY(), witch.getZ());
                level.addFreshEntity(mob);
                continue;
            }
            if (place(level, witch, mob, start + i * Math.PI / 2, placed)) placed.add(mob);
        }
    }

    private static boolean place(ServerLevel level, LivingEntity witch, Mob mob, double angle, List<Mob> placed) {
        for (int attempt = 0; attempt < 48; attempt++) {
            double radius = 5 + witch.getRandom().nextDouble() * 5;
            double a = angle + attempt * 2.399963;
            int x = (int) Math.floor(witch.getX() + Math.cos(a) * radius);
            int z = (int) Math.floor(witch.getZ() + Math.sin(a) * radius);
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3, 4, -4}) {
                BlockPos pos = new BlockPos(x, witch.getBlockY() + dy, z);
                double distance = witch.distanceToSqr(x + 0.5, pos.getY(), z + 0.5);
                if (distance < 25 || distance > 100 ||
                        !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
                mob.setPos(x + 0.5, pos.getY(), z + 0.5);
                var box = mob.getBoundingBox();
                if (!level.noCollision(mob, box) || level.containsAnyLiquid(box)
                        || placed.stream().anyMatch(other -> other.getBoundingBox().intersects(box))) continue;
                return level.addFreshEntity(mob);
            }
        }
        return false;
    }

    static void reset() {
        WEB_READY.clear();
        SUMMONED.clear();
    }
}
