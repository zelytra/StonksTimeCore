package com.github.timepsilon.stonksevent.lifelink;

import com.github.timepsilon.Core;
import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.mobeffect.ModMobEffects;
import com.github.timepsilon.stonksevent.AbstractRandomStonksEvent;
import com.github.timepsilon.stonksevent.StonksEventManager;
import com.github.timepsilon.stonksevent.StonksEventType;
import com.github.timepsilon.time.PlayerOutData;
import com.github.timepsilon.utils.TimeUtils;
import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerHeartTypeEvent;

import javax.annotation.Nullable;

import static com.github.timepsilon.enumextensions.ModHeartTypes.LIFELINK_HEART;
import static com.github.timepsilon.stonksevent.lifelink.LifeLinkEffect.LIFELINK_DAMAGE;

@EventBusSubscriber(modid = Core.MODID)
public class SRELifeLink extends AbstractRandomStonksEvent {

    public SRELifeLink(float weight, boolean isPositive, String combination, String name) {
        super(weight, isPositive, combination, name);
    }

    @Override
    public void onStart(Player player) {
        StonksEventManager.addEvent(this, STCConfigServer.CONFIG.SRE_LIFELINK_DURATION.get());

        applyToAll(player);
    }

    @Override
    public void onStop(Player player) {
        StonksEventManager.removeEvent(this);
        for (Player p : player.getServer().getPlayerList().getPlayers()) {
            p.removeEffect(ModMobEffects.LIFE_LINK);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getSource().is(LIFELINK_DAMAGE) || event.getSource().is(DamageTypes.GENERIC_KILL)) return;
        if (!event.getEntity().getActiveEffectsMap().containsKey(ModMobEffects.LIFE_LINK)) return;

        PlayerOutData timer = PlayerOutData.getPlayerOutData(player.getServer());
        boolean isOut = timer.isOut(player.getUUID());

        player.sendSystemMessage(Component.translatable("sre.stonkstimecore.lifelink.you_died").withStyle(ChatFormatting.RED));
        if (!isOut) {
            BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getUUID(), BankAccount.Type.PLAYER);
            TimeUtils.loseAndExplodeOnDeath(account, player, event.getSource().getWeaponItem());
        }

        DamageSource source = new DamageSource(
                player.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(LIFELINK_DAMAGE)
        );
        for (Player p : player.getServer().getPlayerList().getPlayers()) {
            p.sendSystemMessage(Component.translatable("sre.stonkstimecore.lifelink.everyone_dies", player.getName().getString()).withStyle(ChatFormatting.DARK_RED));
            if (!p.isDeadOrDying()) {
                p.hurt(source, Float.MAX_VALUE);
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();

        if (!StonksEventManager.isEventRunning(StonksEventType.LIFELINK)) return;
        applyToAll(player);
    }

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();

        if (!StonksEventManager.isEventRunning(StonksEventType.LIFELINK)) return;
        applyToAll(player);
    }

    @SubscribeEvent
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        if (!(event.getEntity() instanceof Player)) return;
        // Only protect the lifelink effect: milk, totems, other events... must still be able to remove other effects
        if (!isLifeLink(event.getEffect())) return;
        if (!StonksEventManager.isEventRunning(StonksEventType.LIFELINK)) return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEffectExpire(MobEffectEvent.Expired event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getEffectInstance() == null || !isLifeLink(event.getEffectInstance().getEffect())) return;
        if (!StonksEventManager.isEventRunning(StonksEventType.LIFELINK)) return;
        if (getRemainingTicks() <= 0) return;

        applyToAll(player);
        // applyToAll refreshed the expiring instance in place, but LivingEntity#tickEffects
        // still removes it unless the Expired event is canceled
        event.setCanceled(true);
    }

    private static boolean isLifeLink(@Nullable Holder<MobEffect> effect) {
        return effect != null && effect.value() == ModMobEffects.LIFE_LINK.value();
    }

    private static int getRemainingTicks() {
        return (int) (20*StonksEventManager.getCurrentEventsTimer().getOrDefault(StonksEventType.LIFELINK.getEvent(), 0f));
    }

    public static void applyToAll(Player player) {
        for (Player p : player.getServer().getPlayerList().getPlayers()) {
            p.addEffect(new MobEffectInstance(
                    ModMobEffects.LIFE_LINK,
                    getRemainingTicks(),
                    0,
                    true,
                    true,
                    true
            ));
        }
    }

    // Client only
    @SubscribeEvent
    public static void onRenderHealth(PlayerHeartTypeEvent event) {
        if (event.getEntity().getActiveEffectsMap().containsKey(ModMobEffects.LIFE_LINK)) {
            event.setType(LIFELINK_HEART.getValue());
        }
    }
}
