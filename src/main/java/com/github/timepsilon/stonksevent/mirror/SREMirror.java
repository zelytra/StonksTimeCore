package com.github.timepsilon.stonksevent.mirror;

import com.github.timepsilon.Core;
import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.mobeffect.ModMobEffects;
import com.github.timepsilon.stonksevent.AbstractRandomStonksEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.jetbrains.annotations.Nullable;

import static com.github.timepsilon.utils.TimeUtils.stackEffect;

@EventBusSubscriber(modid = Core.MODID)
public class SREMirror extends AbstractRandomStonksEvent {

    public SREMirror(float weight, boolean isPositive, String combination, String name) {
        super(weight, isPositive, combination, name);
    }

    @Override
    public void onStart(Player player) {
        stackEffect(player, new MobEffectInstance(
                ModMobEffects.MIRROR,
                STCConfigServer.CONFIG.SRE_MIRROR_DURATION.getAsInt()*20
        ));
    }

    @Override
    public void onStop(@Nullable Player player) {

    }

    @SubscribeEvent
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        if (!(event.getEntity() instanceof Player)) return;
        // Compare the effects themselves: the holder of a reloaded effect (relog, restart) is a
        // registry reference, not the DeferredHolder, so == / != would never match it
        if (event.getEffect().value() != ModMobEffects.MIRROR.value()) return;
        if (event.getCure() == null) return;
        event.setCanceled(true);
    }
}
