package com.github.timepsilon.stonksevent;

import com.github.timepsilon.Core;
import net.minecraft.server.ServerTickRateManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * This Class manages global events, meaning something that happens to every player / the world.
 * For individual, player related events, we go through effects
 */
@EventBusSubscriber(modid = Core.MODID)
public class StonksEventManager {

    private static final HashMap<AbstractRandomStonksEvent,Float> currentEventsTimer = new HashMap<>();

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (currentEventsTimer.isEmpty()) return;

        ServerTickRateManager tickManager = event.getServer().tickRateManager();
        float toSubtract = tickManager.millisecondsPerTick()/1000f;


        // Collect expired events first: stopping an event calls removeEvent(), which mutates the map.
        // Doing it while iterating throws a ConcurrentModificationException as soon as another event is running.
        List<AbstractRandomStonksEvent> expired = new ArrayList<>();

        // Iterate over a snapshot so that tick() implementations may safely add/remove events
        for (Map.Entry<AbstractRandomStonksEvent, Float> entry : new ArrayList<>(currentEventsTimer.entrySet())) {
            AbstractRandomStonksEvent sre = entry.getKey();
            float remaining = entry.getValue() - toSubtract;
            currentEventsTimer.computeIfPresent(sre, (k, v) -> remaining);

            if (sre instanceof TickableSRE tickable) {
                tickable.tick();
            }

            if (remaining < 0) {
                expired.add(sre);
            }
        }

        for (AbstractRandomStonksEvent sre : expired) {
            sre.stop(null);
            // Make sure the event is gone even if its onStop() does not remove it
            currentEventsTimer.remove(sre);
        }
    }

    public static void addEvent(AbstractRandomStonksEvent event, float duration) {
        // We assume the event has been started beforehand
        // duration in seconds

        currentEventsTimer.compute(event, (k,v) -> v == null ? duration : v + duration);
    }

    public static void removeEvent(AbstractRandomStonksEvent event) {
        // We assume that the event has been stopped beforehand

        Iterator<Map.Entry<AbstractRandomStonksEvent, Float>> mapIterator = currentEventsTimer.entrySet().iterator();
        while (mapIterator.hasNext()) {
            Map.Entry<AbstractRandomStonksEvent, Float> entry = mapIterator.next();

            if (entry.getKey() == event) {
                mapIterator.remove();
            }

        }
    }

    public static boolean isEventRunning(StonksEventType event) {
        return currentEventsTimer.containsKey(event.getEvent());
    }

    public static HashMap<AbstractRandomStonksEvent,Float> getCurrentEventsTimer() {
        return currentEventsTimer;
    }

}
