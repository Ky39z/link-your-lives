package ru.syncmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Случайные испытания. Периоды в секундах. */
public class Events {
    public static final String WITCH = "Злая ведьма";
    public static final String MITE = "Пугливый эндермит";
    public static final int SWAP = 0, JUMP = 1, BRUTE = 2, WITCH_T = 3, MITE_T = 4, RULE = 5, DIZZY = 6;
    /** Дополнительные числа меню. */
    public static final int MITES = 0, FAKE = 1, TURN_MIN = 2, TURN_MAX = 3, F3_DARK = 4, BELL = 5, JUMP_SOUND = 6, WITCH_BELL = 7, RULE_SELF = 8, RULE_SAME = 9;

    /** Зелья ведьмы: включено, секунды, уровень. Замедление, усталость, отравление, урон, слабость. */
    public static final int[][] POTIONS = {{1, 90, 4}, {1, 90, 3}, {1, 30, 2}, {1, 1, 1}, {0, 40, 1}};

    /** Переключатели в порядке меню. */
    /** Разозлённые эндермены: кто из них на какого игрока. */
    private static final Map<UUID, UUID> PROVOKED = new HashMap<>();

    public final boolean[] on = new boolean[13];
    /** Для каждого события: минимум, самое частое, максимум. */
    public final int[][] period = {
            {60, 180, 300}, {10, 14, 90}, {60, 120, 180}, {300, 420, 600}, {60, 90, 150}, {30, 30, 30}, {60, 90, 180}};
    /** Эндермитов на игрока, шанс фальшивой рокировки в %, поворот от и до в градусах. */
    public static final int BRUTE_BAR = 10, WITCH_BAR = 11, SWAP_SCREEN = 12;
    public final int[] extra = {3, 30, 90, 180, 100, 1, 1, 1, 1, 0, 1, 1, 1};
    private final int[] left = new int[7];
    /** Кто сейчас рядом со всей командой в Энде, и когда ему снова можно дать слепоту. */
    private final Set<UUID> together = new HashSet<>();
    private final Map<UUID, Integer> blindReady = new HashMap<>();
    private int ticks, waveLeft, lastAction, dragonReady;

    public Events() {
        Arrays.fill(on, true);
        reset();
    }

    public void reset() {
        Arrays.fill(left, -1);
        waveLeft = 0;
        Restrictions.clear();
        PROVOKED.clear();
        Soup.reset();
        WitchFight.reset();
        Run.reset();
        together.clear();
        blindReady.clear();
    }

    public void resetTimer(int slot) {
        left[slot] = -1;
        if (slot == RULE) Restrictions.clear();
    }

    private static int random(RandomSource r, int min, int max) {
        return min + r.nextInt(max - min + 1);
    }

    /** Случайное число с пиком на peak (треугольное распределение). */
    private int sample(RandomSource r, int slot) {
        int min = period[slot][0], peak = period[slot][1], max = period[slot][2];
        if (max <= min) return min;
        double u = r.nextDouble();
        double value = u < (double) (peak - min) / (max - min)
                ? min + Math.sqrt(u * (max - min) * (peak - min))
                : max - Math.sqrt((1 - u) * (max - min) * (max - peak));
        return (int) Math.round(value);
    }

    /** Отсчитывает секунду; true, когда событию пора случиться. */
    private boolean due(RandomSource r, int slot) {
        if (left[slot] < 0) left[slot] = sample(r, slot);
        if (left[slot] > 0) left[slot]--;
        return left[slot] == 0;
    }

    private static void say(List<ServerPlayer> players, String text) {
        players.forEach(p -> p.sendSystemMessage(Component.literal(text)));
    }

    private static void sound(Entity at, String name, float volume) {
        at.level().playSound(null, at.blockPosition(),
                SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(name)),
                SoundSource.HOSTILE, volume, 1.0f);
    }

    private static String id(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
    }

    private static List<Mob> near(ServerPlayer p, String name) {
        return p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                m -> m.isAlive() && m.getCustomName() != null && name.equals(m.getCustomName().getString()));
    }

    public void tick(MinecraftServer server) {
        ticks++;
        Soup.tick();
        if (ticks % 20 == 0) {
            Run.second(server);
            // дракон умирает: таймер останавливается
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level().dimension() != Level.END) continue;
                for (var dragon : p.level().getDragons()) {
                    if (dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING) {
                        Run.dragonKilled(server);
                    }
                }
            }
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
                .filter(p -> !p.isCreative() && !p.isSpectator() && p.getHealth() > 0).toList();
        if (players.isEmpty()) return;
        controlWitches(players); // каждый тик
        WitchFight.tick(server, players);
        if (ticks % 2 == 0) {
            controlMites(players);
            angerEndermen(server, players);
            if (on[6]) checkSeparation(players);
        }
        if (ticks % 20 != 0) return; // остальное раз в секунду
        Board.update(server, players, on[10]);
        RandomSource r = players.get(0).level().getRandom();

        if (on[5]) {
            boolean jumpNow = due(r, JUMP);
            if (jumpNow) {
            if (extra[JUMP_SOUND] == 1) { // сигнал в момент прыжка: это ивент, а не друг
                players.forEach(p -> sound(p, "block.note_block.pling", 1.0f));
            }
            for (ServerPlayer p : players) {
                if (!p.onGround() || Soup.immune(p.getUUID())) continue;
                Vec3 v = p.getKnownMovement();
                p.setDeltaMovement(v.x, 0.42, v.z);
                p.connection.send(new ClientboundSetEntityMotionPacket(p));
            }
            left[JUMP] = -1;
            }
        }

        if (on[4] && players.size() > 1) {
            boolean newCycle = left[SWAP] < 0;
            boolean now = due(r, SWAP);
            if (left[SWAP] > 0 && left[SWAP] <= 3)
                announceSwap(players, left[SWAP], false, newCycle || left[SWAP] == 3);
            if (now) {
                boolean fake = r.nextInt(100) < extra[FAKE];
                if (!fake) swap(players);
                announceSwap(players, 0, fake, newCycle);
                left[SWAP] = -1;
            }
        }

        if (on[11] && due(r, DIZZY)) {
            for (ServerPlayer p : players) {
                if (p.isPassenger() || Soup.immune(p.getUUID())) continue;
                float angle = random(r, extra[TURN_MIN], extra[TURN_MAX]) * (r.nextBoolean() ? 1 : -1);
                // всё относительное: позиция и скорость не меняются, только поворот
                p.teleportTo(p.level(), 0, 0, 0, EnumSet.of(Relative.X, Relative.Y, Relative.Z,
                        Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z),
                        angle, 0, false);
            }
            left[DIZZY] = -1;
        }

        if (on[6]) tickDarkness(players, r);

        List<ServerPlayer> nether = in(players, Level.NETHER);
        if (on[7] && !nether.isEmpty() && due(r, BRUTE)) {
            ServerPlayer victim = nether.get(r.nextInt(nether.size()));
            Mob brute = spawnNear(victim, "piglin_brute", r);
            if (brute != null) {
                EventBars.track(brute, EventBars.Kind.BRUTE);
                brute.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 0));      // скорость I, 10 секунд
                victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0)); // слепота на 3 секунды
                if (extra[BELL] == 1) sound(brute, "block.bell.use", 3.0f); // колокол там, где появился пиглин
                left[BRUTE] = -1;
            }
        }

        List<ServerPlayer> overworld = in(players, Level.OVERWORLD);
        if (on[8] && !overworld.isEmpty() && due(r, WITCH_T)) {
            if (overworld.stream().anyMatch(p -> !near(p, WITCH).isEmpty())) {
                left[WITCH_T] = -1;
            } else {
                Mob witch = spawnNear(overworld.get(r.nextInt(overworld.size())), "witch", r);
                if (witch != null) {
                    EventBars.track(witch, EventBars.Kind.WITCH);
                    witch.setCustomName(Component.literal(WITCH));
                    witch.setPersistenceRequired();
                    // Каждая следующая ведьма получает ещё 5 HP до общего лимита.
                    int previous = Run.nextWitch(server);
                    if (previous < 5) witch.addTag(WitchFight.WEAK_SUMMONS);
                    AttributeInstance maxHealth = witch.getAttribute(Attributes.MAX_HEALTH);
                    if (maxHealth != null) {
                        maxHealth.setBaseValue(Math.min(WitchFight.MAX_HP, maxHealth.getBaseValue() + 5.0 * previous));
                        witch.setHealth(witch.getMaxHealth());
                    }
                    witch.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 1));
                    witch.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0));
                    witch.addEffect(new MobEffectInstance(MobEffects.SPEED, -1, 3)); // скорость IV
                    if (extra[WITCH_BELL] == 1) sound(witch, "block.bell.use", 3.0f);
                    left[WITCH_T] = -1;
                }
            }
        }

        List<ServerPlayer> end = in(players, Level.END);
        // Чаще появляются эндермены: раз в 10 секунд по 2 рядом с каждым (не больше 30 вокруг, чтобы не лагало)
        if (on[9] && ticks % 200 == 0) {
            for (ServerPlayer p : end) {
                int around = p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                        m -> id(m).equals("enderman")).size();
                if (around >= 30) continue;
                for (int i = 0; i < 2; i++) spawnAt(p, "enderman", r.nextDouble() * Math.PI * 2, 12, 24, r);
            }
        }
        if (on[9] && !end.isEmpty() && due(r, MITE_T)) {
            if (end.stream().anyMatch(p -> !near(p, MITE).isEmpty())) {
                left[MITE_T] = -1;
            } else {
                // Несколько эндермитов с разных сторон от каждого игрока
                boolean spawned = false;
                for (ServerPlayer p : end) {
                    double start = r.nextDouble() * Math.PI * 2;
                    for (int i = 0; i < extra[MITES]; i++) {
                        Mob mite = spawnAt(p, "endermite", start + i * Math.PI * 2 / extra[MITES], 5, 8, r);
                        if (mite == null) continue;
                        mite.setCustomName(Component.literal(MITE));
                        mite.setPersistenceRequired(); // иначе эндермит исчезает через 2 минуты
                        Soup.MITES.put(mite.getUUID(), p.getUUID());
                        spawned = true;
                    }
                }
                if (spawned) left[MITE_T] = -1;
            }
        }

        if (on[10]) {
            boolean change = left[RULE] <= 0 || --left[RULE] == 0;
            if (change) left[RULE] = sample(r, RULE);
            Restrictions.assignAll(players, change, r, extra[RULE_SELF] == 1, extra[RULE_SAME] == 1);
        }
    }

    int ruleTicksLeft() {
        return on[10] ? Math.max(0, left[RULE] * 20 - ticks % 20) : 0;
    }

    private static List<ServerPlayer> in(List<ServerPlayer> players, net.minecraft.resources.ResourceKey<Level> dim) {
        return players.stream().filter(p -> p.level().dimension() == dim).toList();
    }

    private void announceSwap(List<ServerPlayer> players, int seconds, boolean fake, boolean first) {
        boolean countdown = seconds > 0;
        if (extra[SWAP_SCREEN] == 0) {
            say(players, countdown ? "Рокировка через " + seconds + "…"
                    : fake ? "Обманка! Все остались на местах." : "Вы поменялись местами.");
            return;
        }
        Component title = Component.empty();
        Component subtitle = Component.empty();
        if (first) title = Component.literal("РОКИРОВКА").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD);
        if (countdown) {
            var timer = Component.literal("▶  " + seconds + "  ◀").withStyle(ChatFormatting.BOLD,
                    seconds == 1 ? ChatFormatting.RED : ChatFormatting.YELLOW);
            if (first) subtitle = timer;
            else title = timer;
        } else if (fake) {
            title = Component.literal("ОБМАНКА!").withStyle(ChatFormatting.BOLD, ChatFormatting.RED);
            subtitle = Component.literal("Все остались на местах").withStyle(ChatFormatting.GRAY);
        } else {
            subtitle = Component.literal("Вы поменялись местами").withStyle(ChatFormatting.AQUA);
        }
        for (ServerPlayer player : players) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(0, countdown ? 17 : 24, countdown ? 3 : 10));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }

    private void swap(List<ServerPlayer> players) {
        record Spot(ServerLevel level, Vec3 pos, float yaw, float pitch) { }
        List<Spot> spots = players.stream()
                .map(p -> new Spot(p.level(), p.position(), p.getYRot(), p.getXRot())).toList();
        for (int i = 0; i < players.size(); i++) {
            Spot s = spots.get((i + 1) % spots.size());
            ServerPlayer p = players.get(i);
            p.stopRiding();
            p.teleportTo(s.level(), s.pos().x, s.pos().y, s.pos().z, Set.of(), s.yaw(), s.pitch(), true);
            p.fallDistance = 0;
        }
    }

    // Тьма в Энде: союзники далеко и действия дракона
    private void tickDarkness(List<ServerPlayer> players, RandomSource r) {
        List<ServerPlayer> end = in(players, Level.END);
        if (end.isEmpty()) {
            waveLeft = 0;
            return;
        }
        // рывок дракона на игрока или посадка на портал: тьма всем на 4 секунды
        int action = 0;
        for (var dragon : end.get(0).level().getDragons()) {
            var phase = dragon.getPhaseManager().getCurrentPhase().getPhase();
            if (phase == EnderDragonPhase.CHARGING_PLAYER) action = 1;
            else if (phase == EnderDragonPhase.LANDING_APPROACH || phase == EnderDragonPhase.LANDING) action = 2;
        }
        if (action != 0 && action != lastAction && ticks >= dragonReady) {
            waveLeft = 4;
            dragonReady = ticks + 25 * 20; // не чаще раза в 25 секунд
        }
        lastAction = action;

        // на тех, кто вне Энда, тьма переходит, только если оставшиеся в Энде разошлись
        boolean apart = end.stream().anyMatch(a -> end.stream().anyMatch(b -> a.distanceTo(b) > 5));
        if (apart) {
            for (ServerPlayer p : players) {
                if (p.level().dimension() != Level.END) {
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
                }
            }
        }

        boolean wave = waveLeft > 0;
        if (wave) waveLeft--;
        for (ServerPlayer p : end) {
            // тьма, если хоть один союзник дальше 5 блоков (или в другом измерении)
            boolean alone = players.stream()
                    .anyMatch(o -> o != p && (o.level() != p.level() || o.distanceTo(p) > 5));
            if (wave || alone) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        }
    }

    // В момент расхождения: короткая слепота и сразу тьма (слепота не чаще раза в 7,5 секунды)
    private void checkSeparation(List<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            boolean near = p.level().dimension() == Level.END && players.stream()
                    .allMatch(o -> o == p || o.level() == p.level() && o.distanceTo(p) <= 5);
            if (near) {
                if (players.size() > 1) together.add(p.getUUID());
            } else if (together.remove(p.getUUID()) && p.level().dimension() == Level.END) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
                if (ticks >= blindReady.getOrDefault(p.getUUID(), 0)) {
                    p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false)); // 2,5 секунды
                    blindReady.put(p.getUUID(), ticks + 150);
                }
            }
        }
    }

    // Ведьма держит дистанцию: отходит, если игрок ближе 7 блоков, и не шагает в пропасть или лаву
    private void controlWitches(List<ServerPlayer> players) {
        for (ServerPlayer player : in(players, Level.OVERWORLD)) {
            for (Mob witch : near(player, WITCH)) {
                if (witch.distanceTo(player) >= 7) continue;
                Vec3 away = witch.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                for (float turn : new float[]{0f, 0.8f, -0.8f, 1.6f, -1.6f}) {
                    Vec3 goal = witch.position().add(away.yRot(turn).scale(2));
                    if (!safe((ServerLevel) witch.level(), BlockPos.containing(goal))) continue;
                    witch.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, 1.2);
                    break;
                }
            }
        }
    }

    private static boolean safe(ServerLevel level, BlockPos pos) {
        for (int dy = 1; dy >= -3; dy--) {
            BlockPos at = pos.above(dy);
            if (!level.getFluidState(at).isEmpty()) return false;
            if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) return true;
        }
        return false;
    }

    // Эндермит: убегает без тьмы, нападает при тьме, эндермены злятся на него
    private void controlMites(List<ServerPlayer> players) {
        for (ServerPlayer player : in(players, Level.END)) {
            for (Mob mite : near(player, MITE)) {
                ServerPlayer closest = in(players, Level.END).stream()
                        .min(Comparator.comparingDouble(mite::distanceTo)).orElse(player);
                if (closest.hasEffect(MobEffects.DARKNESS)) {
                    mite.setTarget(closest);
                } else {
                    mite.setTarget(null);
                    double distance = mite.distanceTo(closest);
                    if (distance < 4.5) { // отбегает, чтобы не дотянулись
                        Vec3 away = mite.position().subtract(closest.position()).multiply(1, 0, 1).normalize().scale(6);
                        Vec3 goal = mite.position().add(away);
                        mite.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.8);
                    } else if (distance > 6) { // не уходит далеко, держит эндерменов рядом с вами
                        mite.getNavigation().moveTo(closest.getX(), closest.getY(), closest.getZ(), 1.4);
                    } else {
                        mite.getNavigation().stop();
                    }
                }
                mite.level().getEntitiesOfClass(Mob.class, mite.getBoundingBox().inflate(16),
                                m -> id(m).equals("enderman"))
                        .forEach(m -> {
                            if (m.getTarget() == null) m.setTarget(mite);
                            if (!isMite(m.getTarget())) return;
                            // посмотрели на заагренного на эндермита: переключается на игрока
                            players.stream().filter(p -> looksAt(p, m)).findFirst().ifPresent(p -> provoke(m, p));
                        });
            }
        }
    }

    private static boolean isMite(Entity e) {
        return e != null && e.getCustomName() != null && MITE.equals(e.getCustomName().getString());
    }

    /** Вызывается при ударе по эндермену. */
    public static void onHit(Entity victim, ServerPlayer attacker) {
        if (victim instanceof Mob m && id(m).equals("enderman") && isMite(m.getTarget())) provoke(m, attacker);
    }

    private static void provoke(Mob enderman, ServerPlayer player) {
        PROVOKED.put(enderman.getUUID(), player.getUUID());
        enderman.setTarget(player);
    }

    // Держит злость на игроке, чтобы эндермен не вернулся к эндермиту
    private static void angerEndermen(MinecraftServer server, List<ServerPlayer> players) {
        PROVOKED.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getValue());
            if (player == null || !players.contains(player)) return true;
            if (!(player.level().getEntity(entry.getKey()) instanceof Mob m) || !m.isAlive()) return true;
            m.setTarget(player);
            return false;
        });
    }

    // Та же проверка взгляда, что в обычной игре; тыква на голове защищает
    private static boolean looksAt(ServerPlayer p, Mob m) {
        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
        if (BuiltInRegistries.ITEM.getKey(head.getItem()).getPath().equals("carved_pumpkin")) return false;
        Vec3 to = m.getEyePosition().subtract(p.getEyePosition());
        double distance = to.length();
        return distance < 64 && p.getViewVector(1.0f).dot(to.normalize()) > 1 - 0.025 / distance
                && p.hasLineOfSight(m);
    }

    private static Mob spawnNear(ServerPlayer target, String name, RandomSource r) {
        for (int i = 0; i < 4; i++) {
            Mob mob = spawnAt(target, name, r.nextDouble() * Math.PI * 2, 4, 8, r);
            if (mob != null) return mob;
        }
        return null; // места нет, попробуем через секунду
    }

    /** Ставит моба в заданной стороне от игрока. */
    private static Mob spawnAt(ServerPlayer target, String name, double angle, int min, int max, RandomSource r) {
        ServerLevel level = target.level();
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name));
        for (int i = 0; i < 10; i++) {
            double a = angle + (r.nextDouble() - 0.5) * 0.8;
            int distance = random(r, min, max);
            BlockPos base = target.blockPosition().offset(
                    (int) Math.round(Math.cos(a) * distance), 0, (int) Math.round(Math.sin(a) * distance));
            for (int dy = 4; dy >= -4; dy--) {
                BlockPos pos = base.above(dy);
                if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                        && level.getFluidState(pos).isEmpty()
                        && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
                    return type.spawn(level, pos, EntitySpawnReason.EVENT) instanceof Mob mob ? mob : null;
                }
            }
        }
        return null;
    }
}
