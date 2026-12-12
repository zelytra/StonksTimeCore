package com.github.timepsilon.debt;

import com.github.timepsilon.Core;
import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.entity.ModEntities;
import com.github.timepsilon.entity.custom.DebtCollectorEntity;
import com.github.timepsilon.packets.server.DebtCollectorScreamerPacket;
import com.github.timepsilon.time.PlayerOutData;
import com.github.timepsilon.utils.HealthUtils;
import com.github.timepsilon.utils.TimeUtils;
import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Decides who the {@link DebtCollectorEntity} hunts, and spawns it on the horizon of its target.
 * <ul>
 *     <li><b>Bankrupt players</b> are hunted until caught. Once caught (or when going bankrupt), the next hunt
 *     starts after {@code debtCollectorCooldown} seconds, give or take 50%.</li>
 *     <li><b>Some nights</b> ({@code debtCollectorNightChance}), a random player that is not bankrupt is hunted
 *     for {@code debtCollectorNightDuration} seconds: a push towards bankruptcy.</li>
 * </ul>
 * A caught player dies, and {@code debtCollectorPenalty} seconds are added to their debt, or taken from their
 * account if they are not bankrupt (which can make them bankrupt).
 * <p>
 * Hunts are kept in memory only: after a restart, bankrupt players wait for a new cooldown and the night hunt
 * is over.
 */
@EventBusSubscriber(modid = Core.MODID)
public final class DebtCollectorManager {

    public static final ResourceKey<DamageType> DEBT_COLLECTOR_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Core.MODID, "debt_collector"));

    private static final double SPAWN_MIN_DISTANCE = 40;
    private static final double SPAWN_MAX_DISTANCE = 56;
    private static final int SPAWN_ATTEMPTS = 24;
    /** Night starts at this time of the day (in ticks, 0 to 24000) */
    private static final long NIGHT_START = 13000;
    private static final long NIGHT_END = 23000;

    public enum HuntType { BANKRUPT, NIGHT }

    private static final class Hunt {
        final HuntType type;
        /** Game time at which a night hunt ends; unused for bankrupt hunts */
        final long end;
        @Nullable UUID collector;

        Hunt(HuntType type, long end) {
            this.type = type;
            this.end = end;
        }
    }

    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();
    /** Caught players, and the game time at which they die, once the screamer is over */
    private static final Map<UUID, Long> PENDING_DEATHS = new HashMap<>();
    private static final int SCREAMER_TICKS = 32;
    /** Game time at which the next bankrupt hunt of each bankrupt player starts */
    private static final Map<UUID, Long> NEXT_HUNT = new HashMap<>();
    /** The last day a night hunt was rolled */
    private static long lastNightRolled = -1;

    private DebtCollectorManager() {}

    /** Kills the caught players once their screamer is over */
    private static void killCaught(MinecraftServer server, long now) {
        if (PENDING_DEATHS.isEmpty()) return;
        Iterator<Map.Entry<UUID, Long>> it = PENDING_DEATHS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (now < entry.getValue()) continue;
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !player.isAlive()) continue; // gone or already dead: the penalty was taken anyway
            DebtCollectorEntity.playFrom(player, Vec3.ZERO, 0, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WARDEN_SONIC_BOOM), 1.0f, 0.5f);
            DamageSource source = new DamageSource(server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DEBT_COLLECTOR_DAMAGE));
            player.hurt(source, HealthUtils.LETHAL_DAMAGE);
        }
    }

    /** Whether the player was caught and is about to die */
    public static boolean isBeingCollected(UUID uuid) {
        return PENDING_DEATHS.containsKey(uuid);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        killCaught(server, now);
        if (now % 20 != 0) return;

        if (!STCConfigServer.CONFIG.DEBT_COLLECTOR_ENABLED.getAsBoolean()) {
            if (!HUNTS.isEmpty()) {
                for (UUID uuid : new ArrayList<>(HUNTS.keySet())) endHunt(server, uuid);
            }
            NEXT_HUNT.clear();
            return;
        }

        PlayerOutData out = PlayerOutData.getPlayerOutData(server);
        RandomSource random = server.overworld().getRandom();

        // Bankrupt players: a new hunt once the cooldown is over
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            if (!out.isOut(uuid)) {
                NEXT_HUNT.remove(uuid);
                continue;
            }
            Long next = NEXT_HUNT.get(uuid);
            if (next == null) {
                NEXT_HUNT.put(uuid, now + cooldown(random));
            } else if (now >= next && !HUNTS.containsKey(uuid) && !PENDING_DEATHS.containsKey(uuid)) {
                startHunt(player, HuntType.BANKRUPT, -1);
            }
        }

        rollNightHunt(server, out, random, now);

        // Ends what must end, and makes sure every hunt has its collector
        Iterator<Map.Entry<UUID, Hunt>> it = HUNTS.entrySet().iterator();
        List<UUID> ended = new ArrayList<>();
        while (it.hasNext()) {
            Map.Entry<UUID, Hunt> entry = it.next();
            UUID uuid = entry.getKey();
            Hunt hunt = entry.getValue();
            boolean bankrupt = out.isOut(uuid);
            if ((hunt.type == HuntType.BANKRUPT && !bankrupt) || (hunt.type == HuntType.NIGHT && (bankrupt || now >= hunt.end))) {
                ended.add(uuid);
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !canBeHunted(player)) {
                discardCollector(server, hunt); // comes back when the player can be hunted again
                continue;
            }
            if (findCollector(player.serverLevel(), hunt) == null) {
                discardCollector(server, hunt);
                spawnCollector(player, hunt);
            }
        }
        for (UUID uuid : ended) {
            Hunt hunt = HUNTS.get(uuid);
            endHunt(server, uuid);
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && hunt.type == HuntType.NIGHT && !out.isOut(uuid)) {
                player.sendSystemMessage(Component.translatable("info.stonkstimecore.debt_collector.gave_up")
                        .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
        }
    }

    /** Once a night, maybe, a random player that is not bankrupt yet is hunted */
    private static void rollNightHunt(MinecraftServer server, PlayerOutData out, RandomSource random, long now) {
        ServerLevel overworld = server.overworld();
        long dayTime = overworld.getDayTime() % 24000;
        long day = overworld.getDayTime() / 24000;
        if (dayTime < NIGHT_START || dayTime >= NIGHT_END || lastNightRolled == day) return;
        lastNightRolled = day;

        if (random.nextDouble() >= STCConfigServer.CONFIG.DEBT_COLLECTOR_NIGHT_CHANCE.get()) return;

        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!out.isOut(player.getUUID()) && !HUNTS.containsKey(player.getUUID()) && canBeHunted(player)) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) return;

        ServerPlayer target = candidates.get(random.nextInt(candidates.size()));
        startHunt(target, HuntType.NIGHT, now + STCConfigServer.CONFIG.DEBT_COLLECTOR_NIGHT_DURATION_NOT_BANKRUPT.getAsInt() * 20L);
    }

    private static long cooldown(RandomSource random) {
        return (long) (STCConfigServer.CONFIG.DEBT_COLLECTOR_COOLDOWN_BANKRUPT.getAsInt() * 20L * (0.5 + random.nextDouble()));
    }

    /** Creative and spectator players are left alone */
    private static boolean canBeHunted(ServerPlayer player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /** Starts a hunt on the player, replacing the one they had. Its collector shows up within a second */
    public static void startHunt(ServerPlayer player, HuntType type, long end) {
        endHunt(player.server, player.getUUID());
        HUNTS.put(player.getUUID(), new Hunt(type, end));
        Core.LOGGER.info("The Debt Collector is coming for {} ({})", player.getGameProfile().getName(), type);
        // Something is wrong, but the player does not know what yet
        DebtCollectorEntity.playFrom(player, Vec3.ZERO, 0, SoundEvents.AMBIENT_CAVE, 1.0f, 0.5f);
    }

    /** Ends the hunt on the player, if any, and removes its collector */
    public static boolean endHunt(MinecraftServer server, UUID uuid) {
        Hunt hunt = HUNTS.remove(uuid);
        if (hunt == null) return false;
        discardCollector(server, hunt);
        return true;
    }

    /** Admin: calls the hunt off. A bankrupt player gets a new cooldown, instead of being hunted again right away */
    public static boolean dismiss(MinecraftServer server, UUID uuid) {
        boolean ended = endHunt(server, uuid);
        if (NEXT_HUNT.containsKey(uuid)) {
            NEXT_HUNT.put(uuid, server.overworld().getGameTime() + cooldown(server.overworld().getRandom()));
        }
        return ended;
    }

    /** Whether the collector is the one hunting this player right now */
    public static boolean isHunted(ServerPlayer player, DebtCollectorEntity collector) {
        Hunt hunt = HUNTS.get(player.getUUID());
        return hunt != null && collector.getUUID().equals(hunt.collector) && canBeHunted(player);
    }

    @Nullable
    private static DebtCollectorEntity findCollector(ServerLevel level, Hunt hunt) {
        if (hunt.collector == null) return null;
        Entity entity = level.getEntity(hunt.collector);
        return entity instanceof DebtCollectorEntity collector && collector.isAlive() ? collector : null;
    }

    private static void discardCollector(MinecraftServer server, Hunt hunt) {
        if (hunt.collector == null) return;
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(hunt.collector);
            if (entity != null) entity.discard();
        }
        hunt.collector = null;
    }

    private static void spawnCollector(ServerPlayer player, Hunt hunt) {
        ServerLevel level = player.serverLevel();
        Vec3 spot = findHorizonSpot(level, player);
        if (spot == null) return; // nowhere to stand around the player, tried again in a second

        DebtCollectorEntity collector = ModEntities.DEBT_COLLECTOR.get().create(level);
        if (collector == null) return;
        collector.moveTo(spot.x, spot.y, spot.z, player.getRandom().nextFloat() * 360, 0);
        collector.setTarget(player);
        collector.resetApproach();
        collector.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(spot)), MobSpawnType.EVENT, null);
        if (!level.addFreshEntity(collector)) return;
        hunt.collector = collector.getUUID();
    }

    /** The collector is stuck or too far: it shows up somewhere else on the horizon */
    public static void relocate(ServerPlayer player, DebtCollectorEntity collector) {
        Vec3 spot = findHorizonSpot(player.serverLevel(), player);
        if (spot == null) {
            collector.discard(); // spawned again later
            return;
        }
        collector.teleportTo(spot.x, spot.y, spot.z);
        collector.setDeltaMovement(Vec3.ZERO);
        collector.resetApproach();
    }

    /**
     * A spot where a player could stand, in a random direction, about {@link #SPAWN_MIN_DISTANCE} to
     * {@link #SPAWN_MAX_DISTANCE} blocks away and around the height of the player (so it works in caves and in
     * the Nether too). Closer spots are tried when nothing is found far away.
     */
    @Nullable
    static Vec3 findHorizonSpot(ServerLevel level, ServerPlayer player) {
        RandomSource random = player.getRandom();
        for (int attempt = 0; attempt < SPAWN_ATTEMPTS; attempt++) {
            // Further attempts come closer, down to 16 blocks
            double shrink = 1 - (double) attempt / SPAWN_ATTEMPTS * 0.7;
            double distance = (SPAWN_MIN_DISTANCE + random.nextDouble() * (SPAWN_MAX_DISTANCE - SPAWN_MIN_DISTANCE)) * shrink;
            double angle = random.nextDouble() * Math.PI * 2;
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            // It must be able to walk from there: the chunk must be loaded and ticking
            if (!level.isPositionEntityTicking(new BlockPos(x, player.getBlockY(), z))) continue;

            BlockPos found = findStandingY(level, x, player.getBlockY(), z, 16);
            if (found != null) return Vec3.atBottomCenterOf(found);
        }
        return null;
    }

    /** The closest height to {@code y} where a player could stand at x, z, or null */
    @Nullable
    private static BlockPos findStandingY(Level level, int x, int y, int z, int range) {
        for (int offset = 0; offset <= range; offset++) {
            for (int sign : new int[]{1, -1}) {
                if (offset == 0 && sign < 0) continue;
                BlockPos feet = new BlockPos(x, y + offset * sign, z);
                if (level.isOutsideBuildHeight(feet)) continue;
                if (canStand(level, feet)) return feet;
            }
        }
        return null;
    }

    private static boolean canStand(Level level, BlockPos feet) {
        BlockPos below = feet.below();
        return level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getFluidState(feet).isEmpty()
                && level.getFluidState(feet.above()).isEmpty();
    }

    /** The collector reached its target: they die and pay */
    public static void onCaught(ServerPlayer player, DebtCollectorEntity collector) {
        MinecraftServer server = player.server;
        Hunt hunt = HUNTS.remove(player.getUUID());
        collector.discard();
        if (hunt == null) return;

        boolean isOut = PlayerOutData.getPlayerOutData(server).isOut(player.getUUID());
        int penalty = isOut
                ? STCConfigServer.CONFIG.DEBT_COLLECTOR_PENALTY_BANKRUPT.getAsInt() * STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt()
                : STCConfigServer.CONFIG.DEBT_COLLECTOR_PENALTY_NOT_BANKRUPT.getAsInt() * STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt();
        if (isOut) {
            DebtData.getPlayerDebtData(server).addDebt(player.getUUID(), penalty);
        } else {
            // Taken before the death: a player left with nothing goes bankrupt when dying
            BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getUUID(), BankAccount.Type.PLAYER);
            account.deduct(Math.min(penalty, account.getBalance()), true);
        }
        Core.LOGGER.info("The Debt Collector caught {} ({})", player.getGameProfile().getName(), hunt.type);

        // Its face, full screen: the player is frozen and dies once the screamer is over (the death screen would hide it)
        CatnipServices.NETWORK.sendToClient(player, new DebtCollectorScreamerPacket());
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SCREAMER_TICKS + 20, 9, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SCREAMER_TICKS + 20, 0, false, false, false));
        PENDING_DEATHS.put(player.getUUID(), server.overworld().getGameTime() + SCREAMER_TICKS);
        player.sendSystemMessage(Component.translatable("info.stonkstimecore.debt_collector.caught",
                        TimeUtils.secondsToTime(penalty / STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt()))
                .withStyle(ChatFormatting.DARK_RED));

        // The next visit, if still bankrupt
        NEXT_HUNT.put(player.getUUID(), server.overworld().getGameTime() + cooldown(player.getRandom()));
    }

    /** Admin: the remaining seconds before the next hunt of a bankrupt player, or -1 */
    public static long secondsBeforeNextHunt(MinecraftServer server, UUID uuid) {
        Long next = NEXT_HUNT.get(uuid);
        return next == null ? -1 : Math.max(0, (next - server.overworld().getGameTime()) / 20);
    }

    @Nullable
    public static HuntType getHunt(UUID uuid) {
        Hunt hunt = HUNTS.get(uuid);
        return hunt == null ? null : hunt.type;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Hunt hunt = HUNTS.get(event.getEntity().getUUID());
        if (hunt != null && event.getEntity().getServer() != null) discardCollector(event.getEntity().getServer(), hunt);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HUNTS.clear();
        NEXT_HUNT.clear();
        PENDING_DEATHS.clear();
        lastNightRolled = -1;
    }
}
