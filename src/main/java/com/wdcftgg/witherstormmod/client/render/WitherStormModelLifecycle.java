package com.wdcftgg.witherstormmod.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

public final class WitherStormModelLifecycle {
    public static final long IDLE_EVICT_TICKS = 600L;
    private static final long EVICT_CHECK_INTERVAL_TICKS = 40L;

    private static final Set<WitherStormRenderer> MAIN_RENDERERS =
            Collections.newSetFromMap(new WeakHashMap<WitherStormRenderer, Boolean>());
    private static final Set<WitherStormSegmentRenderer> SEGMENT_RENDERERS =
            Collections.newSetFromMap(new WeakHashMap<WitherStormSegmentRenderer, Boolean>());

    private static long activeTicks = 0L;
    private static Field compiledField;
    private static Field displayListField;
    private static boolean fieldsResolved = false;

    private WitherStormModelLifecycle() {
    }

    public static synchronized void registerRenderer(WitherStormRenderer renderer) {
        if (renderer != null) {
            MAIN_RENDERERS.add(renderer);
        }
    }

    public static synchronized void registerSegmentRenderer(WitherStormSegmentRenderer renderer) {
        if (renderer != null) {
            SEGMENT_RENDERERS.add(renderer);
        }
    }

    public static long getActiveTicks() {
        return activeTicks;
    }

    public static void tickActive() {
        activeTicks++;
        if (activeTicks % EVICT_CHECK_INTERVAL_TICKS != 0L) return;
        evictIdleModels(IDLE_EVICT_TICKS);
    }

    public static void evictIdleModels(long maxIdleTicks) {
        long now = activeTicks;
        List<WitherStormRenderer> mainSnapshot;
        List<WitherStormSegmentRenderer> segmentSnapshot;
        synchronized (WitherStormModelLifecycle.class) {
            mainSnapshot = new ArrayList<WitherStormRenderer>(MAIN_RENDERERS);
            segmentSnapshot = new ArrayList<WitherStormSegmentRenderer>(SEGMENT_RENDERERS);
        }
        for (WitherStormRenderer renderer : mainSnapshot) {
            if (renderer != null) {
                renderer.evictIdleModels(now, maxIdleTicks);
            }
        }
        for (WitherStormSegmentRenderer renderer : segmentSnapshot) {
            if (renderer != null) {
                renderer.evictIdleModel(now, maxIdleTicks);
            }
        }
    }

    public static void clearAll() {
        List<WitherStormRenderer> mainSnapshot;
        List<WitherStormSegmentRenderer> segmentSnapshot;
        synchronized (WitherStormModelLifecycle.class) {
            mainSnapshot = new ArrayList<WitherStormRenderer>(MAIN_RENDERERS);
            segmentSnapshot = new ArrayList<WitherStormSegmentRenderer>(SEGMENT_RENDERERS);
        }
        for (WitherStormRenderer renderer : mainSnapshot) {
            if (renderer != null) {
                renderer.clearModelCaches();
            }
        }
        for (WitherStormSegmentRenderer renderer : segmentSnapshot) {
            if (renderer != null) {
                renderer.clearModelCache();
            }
        }
    }

    public static void disposeModel(ModelBase model) {
        if (model == null || model.boxList == null || model.boxList.isEmpty()) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || !minecraft.isCallingFromMinecraftThread()) return;
        if (!resolveModelRendererFields()) return;
        for (ModelRenderer renderer : model.boxList) {
            if (renderer == null) continue;
            try {
                if (compiledField.getBoolean(renderer)) {
                    int displayList = displayListField.getInt(renderer);
                    if (displayList != 0) {
                        GLAllocation.deleteDisplayLists(displayList);
                    }
                    compiledField.setBoolean(renderer, false);
                    displayListField.setInt(renderer, 0);
                }
            } catch (IllegalAccessException ignored) {
            }
        }
    }

    private static boolean resolveModelRendererFields() {
        if (fieldsResolved) {
            return compiledField != null && displayListField != null;
        }
        fieldsResolved = true;
        compiledField = findField(ModelRenderer.class, "field_78812_q", "compiled");
        displayListField = findField(ModelRenderer.class, "field_78811_r", "displayList");
        return compiledField != null && displayListField != null;
    }

    private static Field findField(Class<?> owner, String... names) {
        for (String name : names) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }
}
