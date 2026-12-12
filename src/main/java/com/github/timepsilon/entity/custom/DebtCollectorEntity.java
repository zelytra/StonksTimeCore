package com.github.timepsilon.entity.custom;

import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.debt.DebtCollectorManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Debt Collector: a man in a suit who shows up on the horizon of one player and slowly walks to them, and only
 * them. Nobody else sees or hears it, no mob targets it, and it cannot be hurt. If it is stuck, or if its target
 * gets too far, it vanishes and shows up somewhere else on the horizon. If it reaches its target, the target dies
 * and pays for it ({@link DebtCollectorManager#onCaught}).
 * <p>
 * It is never saved: the {@link DebtCollectorManager} spawns a new one when needed.
 */
public class DebtCollectorEntity extends PathfinderMob {

    /** Under this distance the player is told to RUN, and is slowed down and blinded */
    public static final double RUN_DISTANCE = 10;
    /** Above this distance from its target, the collector shows up somewhere else on the horizon */
    public static final double MAX_DISTANCE = 96;
    private static final double CATCH_DISTANCE = 1.3;
    /** Every this many ticks, the collector must have walked at least {@link #STUCK_MIN_MOVE} blocks */
    private static final int STUCK_CHECK_TICKS = 100;
    private static final double STUCK_MIN_MOVE = 1.5;
    /** Stuck this many times: walls no longer stop it, hiding in a box of blocks does not save the player */
    private static final int STUCK_BEFORE_PHASING = 2;
    /** Blocks per tick when walking through walls */
    private static final double PHASING_SPEED = 0.1;

    @Nullable
    private UUID targetId;
    private Vec3 lastCheckpoint = Vec3.ZERO;
    private int age = 0;
    /** How many times it got stuck since it showed up for the first time; never reset by a relocation */
    private int stuckCount = 0;
    /** Walking through the walls, straight to its target */
    private boolean phasing = false;
    /** Whether the RUN title was shown since this collector showed up */
    private boolean runShown = false;
    /** Ticks before the next distant cue, footstep and heartbeat */
    private int nextCue = 100;
    private int nextStep = 0;
    private int nextHeartbeat = 0;

    public DebtCollectorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setSilent(true); // its sounds are only sent to its target
        this.setInvulnerable(true);
        this.setPersistenceRequired();
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.FOLLOW_RANGE, MAX_DISTANCE + 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    public void setTarget(ServerPlayer player) {
        this.targetId = player.getUUID();
    }

    @Nullable
    public UUID getTargetId() {
        return targetId;
    }

    /** A new spot on the horizon: everything starts again, the RUN title included */
    public void resetApproach() {
        this.lastCheckpoint = this.position();
        this.age = 0;
        this.runShown = false;
        this.nextCue = 60 + this.random.nextInt(100);
        this.getNavigation().stop();
        setPhasing(false);
    }

    public boolean isPhasing() {
        return phasing;
    }

    private void setPhasing(boolean phasing) {
        this.phasing = phasing;
        this.noPhysics = phasing;
        this.setNoGravity(phasing);
        if (phasing) this.getNavigation().stop();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;

        ServerPlayer target = targetId == null ? null
                : ((ServerLevel) this.level()).getServer().getPlayerList().getPlayer(targetId);
        if (target == null || target.level() != this.level() || !DebtCollectorManager.isHunted(target, this)) {
            this.discard();
            return;
        }
        age++;

        double distance = this.distanceTo(target);
        this.getLookControl().setLookAt(target, 360, 360);

        // Caught
        if (distance < CATCH_DISTANCE || this.getBoundingBox().inflate(0.2).intersects(target.getBoundingBox())) {
            DebtCollectorManager.onCaught(target, this);
            return;
        }

        // Too far, or stuck: somewhere else on the horizon
        if (distance > MAX_DISTANCE) {
            DebtCollectorManager.relocate(target, this);
            return;
        }
        if (!phasing && age % STUCK_CHECK_TICKS == 0) {
            boolean stuck = this.position().distanceTo(lastCheckpoint) < STUCK_MIN_MOVE;
            lastCheckpoint = this.position();
            if (stuck && ++stuckCount >= STUCK_BEFORE_PHASING) {
                // Walled in, out of reach, on a pillar...: it comes anyway, through the blocks
                setPhasing(true);
                playFrom(target, this.position().subtract(target.position()).normalize(), Math.min(distance, 6),
                        sound(SoundEvents.SCULK_SHRIEKER_SHRIEK), 1.0f, 0.5f);
            } else if (stuck) {
                DebtCollectorManager.relocate(target, this);
                return;
            }
        }

        if (phasing) {
            // Straight to the player, walls and air alike
            Vec3 to = target.position().subtract(this.position());
            double step = PHASING_SPEED * (distance <= RUN_DISTANCE ? 1.3 : 1.0);
            Vec3 move = to.length() <= step ? to : to.normalize().scale(step);
            this.setDeltaMovement(move);
            this.setPos(this.getX() + move.x, this.getY() + move.y, this.getZ() + move.z);
            this.setYRot((float) (Math.atan2(to.z, to.x) * 180 / Math.PI) - 90);
            this.yBodyRot = this.getYRot();
            this.yHeadRot = this.getYRot();
        } else {
            // Walks to the player, a bit faster once close
            double speed = STCConfigServer.CONFIG.DEBT_COLLECTOR_SPEED.get();
            if (this.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) != speed) {
                this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
            }
            if (age % 10 == 1) {
                this.getNavigation().moveTo(target, distance <= RUN_DISTANCE ? 1.3 : 1.0);
            }
        }

        haunt(target, distance);
    }

    /** Sounds, title and effects, all sent to the target only */
    private void haunt(ServerPlayer target, double distance) {
        Vec3 toCollector = this.position().subtract(target.position()).normalize();

        // Far: a distant noise now and then, coming from its direction
        if (--nextCue <= 0) {
            nextCue = distance > 30 ? 300 + random.nextInt(300) : 120 + random.nextInt(160);
            Holder<SoundEvent> cue = random.nextBoolean() ? SoundEvents.AMBIENT_CAVE : SoundEvents.SOUL_ESCAPE;
            playFrom(target, toCollector, Math.min(distance, 12), cue, 0.6f, 0.5f + random.nextFloat() * 0.3f);
        }

        // Closer: its footsteps, from its direction, louder and louder
        if (distance <= 32 && this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4 && --nextStep <= 0) {
            nextStep = distance <= RUN_DISTANCE ? 6 : 10;
            float volume = (float) (0.15 + 0.6 * (1 - distance / 32));
            playFrom(target, toCollector, Math.min(distance, 8), stepSound(), volume, 0.6f);
        }

        // Even closer: the heartbeat of the player, faster and faster
        if (distance <= 24 && --nextHeartbeat <= 0) {
            nextHeartbeat = (int) Math.max(8, distance * 1.6);
            playFrom(target, Vec3.ZERO, 0, sound(SoundEvents.WARDEN_HEARTBEAT), (float) (0.4 + (24 - distance) / 24), 1.0f);
        }

        if (distance > RUN_DISTANCE) return;

        // RUN, slowed down and in the dark
        if (age % 10 == 0 || !runShown) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, true));
        }
        if (!runShown) {
            runShown = true;
            target.connection.send(new ClientboundSetTitlesAnimationPacket(0, 50, 20));
            target.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("info.stonkstimecore.debt_collector.run").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
            target.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("info.stonkstimecore.debt_collector.run_subtitle").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC)));
            playFrom(target, Vec3.ZERO, 0, sound(SoundEvents.ELDER_GUARDIAN_CURSE), 1.0f, 0.6f);
            playFrom(target, toCollector, Math.min(distance, 4), sound(SoundEvents.WARDEN_ROAR), 1.0f, 0.7f);
        }
    }

    private Holder<SoundEvent> stepSound() {
        BlockPos pos = this.getBlockPosBelowThatAffectsMyMovement();
        BlockState below = this.level().getBlockState(pos);
        return sound(below.isAir() ? SoundEvents.STONE_STEP : below.getSoundType(this.level(), pos, this).getStepSound());
    }

    private static Holder<SoundEvent> sound(SoundEvent event) {
        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event);
    }

    /**
     * Plays a sound to the target only, {@code distance} blocks away from them in the given direction.
     * Sounds further than 16 blocks are not heard: a far collector is heard close, but from the right direction.
     */
    public static void playFrom(ServerPlayer target, Vec3 direction, double distance, Holder<SoundEvent> sound, float volume, float pitch) {
        Vec3 at = target.getEyePosition().add(direction.scale(distance));
        target.connection.send(new ClientboundSoundPacket(sound, SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, target.getRandom().nextLong()));
    }

    // Only its target sees it
    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return targetId != null && targetId.equals(player.getUUID());
    }

    // Walking through walls: blocks do not push it out
    @Override
    protected void moveTowardsClosestSpace(double x, double y, double z) {
        if (!phasing) super.moveTowardsClosestSpace(x, y, z);
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (!phasing) super.travel(travelVector);
    }

    // Never saved: the manager spawns a new one when needed
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void checkDespawn() {}

    // No mob targets it
    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    // Cannot be hurt, except by /kill and the void
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD);
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    // Others cannot see it: it must not touch anything they would notice
    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {}

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
