package com.wdcftgg.witherstormmod.common.event;

import com.wdcftgg.witherstormmod.Tags;
import com.wdcftgg.witherstormmod.common.access.EntityLivingBaseDeathProtectionAccess;
import com.wdcftgg.witherstormmod.common.capability.WitherSicknessCapability;
import com.wdcftgg.witherstormmod.common.capability.WitherSicknessTracker;
import com.wdcftgg.witherstormmod.common.config.WitherStormConfig;
import com.wdcftgg.witherstormmod.common.entity.SickenedMobEntity;
import com.wdcftgg.witherstormmod.common.entity.SupplementalEntities;
import com.wdcftgg.witherstormmod.common.entity.WitherStormEntity;
import com.wdcftgg.witherstormmod.common.init.ModEffects;
import com.wdcftgg.witherstormmod.common.network.ModNetwork;
import com.wdcftgg.witherstormmod.common.potion.WitherSicknessEffect;
import com.wdcftgg.witherstormmod.common.taint.TaintingManager;
import com.wdcftgg.witherstormmod.common.world.BowelsDimensions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.living.PotionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;


@Mod.EventBusSubscriber(modid = Tags.MOD_ID)
public final class WitherSicknessEvents {
    private static final Map<World, Set<EntityLivingBase>> ACTIVE_STORMS =
            new WeakHashMap<World, Set<EntityLivingBase>>();
    private static final Map<World, Map<EntityLivingBase, WeakReference<WitherSicknessTracker>>> ACTIVE_TRACKERS =
            new WeakHashMap<World, Map<EntityLivingBase, WeakReference<WitherSicknessTracker>>>();
    private static final Map<World, Set<WitherSicknessTracker>> PAUSED_TRACKERS =
            new WeakHashMap<World, Set<WitherSicknessTracker>>();

    private WitherSicknessEvents() {
    }

    public static void trackActive(WitherSicknessTracker tracker) {
        if (tracker == null) return;
        EntityLivingBase entity = tracker.getEntity();
        if (entity == null || entity.world == null || entity.world.isRemote || entity.isDead) return;
        if (tracker.isPermanentlyImmune()) return;
        Map<EntityLivingBase, WeakReference<WitherSicknessTracker>> map = ACTIVE_TRACKERS.get(entity.world);
        if (map == null) {
            map = new WeakHashMap<EntityLivingBase, WeakReference<WitherSicknessTracker>>();
            ACTIVE_TRACKERS.put(entity.world, map);
        }
        WeakReference<WitherSicknessTracker> existing = map.get(entity);
        if (existing == null || existing.get() != tracker) {
            map.put(entity, new WeakReference<WitherSicknessTracker>(tracker));
        }
    }

    private static void pauseTracker(World world, WitherSicknessTracker tracker) {
        Set<WitherSicknessTracker> paused = PAUSED_TRACKERS.get(world);
        if (paused == null) {
            paused = Collections.newSetFromMap(new WeakHashMap<WitherSicknessTracker, Boolean>());
            PAUSED_TRACKERS.put(world, paused);
        }
        paused.add(tracker);
    }

    private static void resumePausedTrackers(World world) {
        Set<WitherSicknessTracker> paused = PAUSED_TRACKERS.remove(world);
        if (paused == null || paused.isEmpty()) return;
        for (WitherSicknessTracker tracker : paused) {
            if (tracker == null || tracker.isPermanentlyImmune()) continue;
            EntityLivingBase living = tracker.getEntity();
            if (living == null || living.world == null || living.world.isRemote
                    || living.isDead || !living.isAddedToWorld()) continue;
            if (tracker.needsServerTick()) {
                trackActive(tracker);
            }
        }
    }

    private static WitherSicknessTracker getTrackedOrLookup(
            Map<EntityLivingBase, WeakReference<WitherSicknessTracker>> activeTrackers,
            EntityLivingBase living) {
        if (activeTrackers != null) {
            WeakReference<WitherSicknessTracker> ref = activeTrackers.get(living);
            if (ref != null) {
                WitherSicknessTracker tracked = ref.get();
                if (tracked != null) return tracked;
            }
        }
        return WitherSicknessCapability.get(living);
    }

    private static void trackStorm(World world, EntityLivingBase storm) {
        Set<EntityLivingBase> set = ACTIVE_STORMS.get(world);
        if (set == null) {
            set = Collections.newSetFromMap(new WeakHashMap<EntityLivingBase, Boolean>());
            ACTIVE_STORMS.put(world, set);
        }
        set.add(storm);
    }

    private static List<EntityLivingBase> collectActiveStorms(World world) {
        Set<EntityLivingBase> tracked = ACTIVE_STORMS.get(world);
        if (tracked == null || tracked.isEmpty()) return null;
        List<EntityLivingBase> active = null;
        Iterator<EntityLivingBase> iterator = tracked.iterator();
        while (iterator.hasNext()) {
            EntityLivingBase storm = iterator.next();
            if (storm == null || storm.isDead || storm.world != world || !storm.isAddedToWorld()) {
                iterator.remove();
                continue;
            }
            if (!storm.isEntityAlive()) continue;
            int phase = storm instanceof WitherStormEntity
                    ? ((WitherStormEntity) storm).getPhase()
                    : ((SupplementalEntities.WitherStormSegmentEntity) storm).getPhase();
            if (phase > 1) {
                if (active == null) active = new ArrayList<EntityLivingBase>(2);
                active.add(storm);
            }
        }
        if (tracked.isEmpty()) {
            ACTIVE_STORMS.remove(world);
        }
        return active;
    }

    @SubscribeEvent
    public static void attachCapability(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityLivingBase
                && !(event.getObject() instanceof SickenedMobEntity)) {
            event.addCapability(WitherSicknessCapability.ID,
                    new WitherSicknessCapability.Provider((EntityLivingBase) event.getObject()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoinWorld(EntityJoinWorldEvent event) {
        World world = event.getWorld();
        if (world.isRemote) return;
        Entity entity = event.getEntity();
        if (entity instanceof WitherStormEntity
                || entity instanceof SupplementalEntities.WitherStormSegmentEntity) {
            trackStorm(world, (EntityLivingBase) entity);
            return;
        }
        if (entity instanceof EntityLivingBase && !(entity instanceof SickenedMobEntity)) {
            WitherSicknessTracker tracker = WitherSicknessCapability.get((EntityLivingBase) entity);
            if (tracker != null && tracker.needsServerTick() && !tracker.isPermanentlyImmune()) {
                trackActive(tracker);
            }
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world.isRemote) return;
        ACTIVE_STORMS.remove(world);
        ACTIVE_TRACKERS.remove(world);
        PAUSED_TRACKERS.remove(world);
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.world.isRemote) return;
        World world = event.world;
        boolean enabled = WitherStormConfig.witherSicknessEnabled;
        if (enabled) {
            resumePausedTrackers(world);
        }
        Map<EntityLivingBase, WeakReference<WitherSicknessTracker>> activeTrackers = ACTIVE_TRACKERS.get(world);
        boolean isBowels = enabled && world.provider.getDimension() == BowelsDimensions.DIMENSION_ID;

        List<EntityLivingBase> activeStorms = null;
        if (enabled && !isBowels) {
            activeStorms = collectActiveStorms(world);
        }

        if (!isBowels && activeStorms == null && (activeTrackers == null || activeTrackers.isEmpty())) {
            return;
        }

        Set<EntityLivingBase> nearbyEntities = null;
        if (isBowels) {
            List<Entity> loadedEntities = world.loadedEntityList;
            for (int i = 0, size = loadedEntities.size(); i < size; i++) {
                Entity entity = loadedEntities.get(i);
                if (!(entity instanceof EntityLivingBase) || entity.isDead
                        || entity instanceof SickenedMobEntity
                        || entity instanceof WitherStormEntity
                        || entity instanceof SupplementalEntities.WitherStormSegmentEntity) continue;
                EntityLivingBase living = (EntityLivingBase) entity;
                WitherSicknessTracker tracker = getTrackedOrLookup(activeTrackers, living);
                if (tracker != null) tracker.setNearStorm(true);
            }
            activeTrackers = ACTIVE_TRACKERS.get(world);
        } else if (activeStorms != null) {
            nearbyEntities = Collections.newSetFromMap(new IdentityHashMap<EntityLivingBase, Boolean>());
            for (int i = 0, stormCount = activeStorms.size(); i < stormCount; i++) {
                EntityLivingBase storm = activeStorms.get(i);
                AxisAlignedBB searchBox = storm instanceof WitherStormEntity
                        ? ((WitherStormEntity) storm).getSearchBox()
                        : ((SupplementalEntities.WitherStormSegmentEntity) storm).getSearchBox();
                List<EntityLivingBase> candidates = world.getEntitiesWithinAABB(
                        EntityLivingBase.class, searchBox.grow(0.5D));
                for (int j = 0, candidateCount = candidates.size(); j < candidateCount; j++) {
                    EntityLivingBase living = candidates.get(j);
                    if (living == null || living.isDead
                            || living instanceof SickenedMobEntity
                            || living instanceof WitherStormEntity
                            || living instanceof SupplementalEntities.WitherStormSegmentEntity) continue;
                    if (!searchBox.contains(living.getPositionVector())) continue;
                    if (nearbyEntities.add(living)) {
                        WitherSicknessTracker tracker = getTrackedOrLookup(activeTrackers, living);
                        if (tracker != null) tracker.setNearStorm(true);
                    }
                }
            }
            activeTrackers = ACTIVE_TRACKERS.get(world);
        }

        if (activeTrackers == null || activeTrackers.isEmpty()) return;
        List<WitherSicknessTracker> snapshot = new ArrayList<WitherSicknessTracker>(activeTrackers.size());
        Iterator<Map.Entry<EntityLivingBase, WeakReference<WitherSicknessTracker>>> entryIterator =
                activeTrackers.entrySet().iterator();
        while (entryIterator.hasNext()) {
            Map.Entry<EntityLivingBase, WeakReference<WitherSicknessTracker>> entry = entryIterator.next();
            WeakReference<WitherSicknessTracker> ref = entry.getValue();
            WitherSicknessTracker tracker = ref == null ? null : ref.get();
            if (tracker == null) {
                entryIterator.remove();
            } else {
                snapshot.add(tracker);
            }
        }
        for (int i = 0, size = snapshot.size(); i < size; i++) {
            WitherSicknessTracker tracker = snapshot.get(i);
            EntityLivingBase living = tracker.getEntity();
            if (living == null || living.world == null || living.isDead) {
                if (living != null) activeTrackers.remove(living);
                continue;
            }
            if (living.world != world) {
                activeTrackers.remove(living);
                if (!living.world.isRemote && living.isAddedToWorld()
                        && tracker.needsServerTick() && !tracker.isPermanentlyImmune()) {
                    trackActive(tracker);
                }
                continue;
            }
            if (!living.isAddedToWorld()) {
                activeTrackers.remove(living);
                continue;
            }
            if (!enabled) {
                tracker.tick();
                activeTrackers.remove(living);
                if (!living.isDead && tracker.hasActiveState() && !tracker.isPermanentlyImmune()) {
                    pauseTracker(world, tracker);
                }
                continue;
            }
            if (!isBowels) {
                boolean nearStorm = nearbyEntities != null && nearbyEntities.contains(living);
                tracker.setNearStorm(nearStorm);
            }
            tracker.tick();
            if (living.isDead || !tracker.needsServerTick() || tracker.isPermanentlyImmune()) {
                activeTrackers.remove(living);
            }
        }
        if (activeTrackers.isEmpty()) {
            ACTIVE_TRACKERS.remove(world);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntityLiving().world.isRemote || !WitherStormConfig.sickenedMobConversions
                || event.getSource() != WitherSicknessEffect.DAMAGE_SOURCE) return;
        if (TaintingManager.convertEntity(event.getEntityLiving(), true)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPotionRemove(PotionEvent.PotionRemoveEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (((EntityLivingBaseDeathProtectionAccess) entity)
                .witherstormmod$isDeathProtectionActive()
                && event.getPotion() == ModEffects.WITHER_SICKNESS) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        WitherSicknessTracker original = WitherSicknessCapability.get(event.getOriginal());
        WitherSicknessTracker replacement = WitherSicknessCapability.get(event.getEntityPlayer());
        if (original == null || replacement == null) return;
        replacement.copyFrom(original);
        if (!WitherStormConfig.keepSicknessAfterRespawn) {
            replacement.resetInfection();
            return;
        }
        PotionEffect effect = event.getOriginal().getActivePotionEffect(ModEffects.WITHER_SICKNESS);
        if (effect != null) {
            PotionEffect copied = new PotionEffect(effect);
            copied.setCurativeItems(Collections.emptyList());
            event.getEntityPlayer().addPotionEffect(copied);
        }
    }

    @SubscribeEvent
    public static void onCheckDespawn(LivingSpawnEvent.AllowDespawn event) {
        WitherSicknessTracker tracker = WitherSicknessCapability.get(event.getEntityLiving());
        if (tracker != null && !tracker.isActuallyImmune()
                && (tracker.isInfected() || tracker.isBeingCured())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        synchronizePlayer(event.player);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
        synchronizePlayer(event.player);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerRespawnEvent event) {
        synchronizePlayer(event.player);
    }

    @SubscribeEvent
    public static void onPlayerStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP)
                || !(event.getTarget() instanceof EntityLivingBase)) return;
        EntityLivingBase target = (EntityLivingBase) event.getTarget();
        WitherSicknessTracker tracker = WitherSicknessCapability.get(target);
        if (tracker != null && (tracker.hasActiveState() || target instanceof EntityPlayer)) {
            ModNetwork.syncWitherSicknessTo(target, tracker.write(),
                    (EntityPlayerMP) event.getEntityPlayer());
        }
    }

    private static void synchronizePlayer(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) return;
        WitherSicknessTracker tracker = WitherSicknessCapability.get(player);
        if (tracker != null) {
            ModNetwork.syncWitherSicknessTo(player, tracker.writeForDirectSync(), (EntityPlayerMP) player);
            if (tracker.needsServerTick() && !tracker.isPermanentlyImmune()) {
                trackActive(tracker);
            }
        }
    }
}
