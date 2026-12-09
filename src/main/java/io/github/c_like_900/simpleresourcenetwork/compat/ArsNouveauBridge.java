package io.github.c_like_900.simpleresourcenetwork.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Soft, reflection-isolated compatibility bridge for Ars Nouveau Source blocks. Has zero compile-time dependency on Ars
 * Nouveau so offline builds and standalone 26.2 worlds always work cleanly.
 */
public final class ArsNouveauBridge {
    public static final String MOD_ID = "ars_nouveau";

    private static volatile boolean initialized;
    private static volatile boolean available;
    private static @Nullable BlockCapability<?, @Nullable Direction> sourceCapability;

    private ArsNouveauBridge() {}

    public record StorageStats(long stored, long capacity) {}

    public static boolean isModLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    public static @Nullable StorageStats inspectBlock(Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || level.isClientSide() || !level.isLoaded(pos) || !isModLoaded()) {
            return null;
        }
        Object handler = resolveSourceHandler(level, pos, side);
        if (handler == null) {
            return null;
        }
        try {
            Method get = findMethod(handler.getClass(), "getSource");
            Method max = findMethod(handler.getClass(), "getMaxSource");
            if (get != null && max != null) {
                long stored = get.invoke(handler) instanceof Number n ? Math.max(0L, n.longValue()) : 0L;
                long capacity = max.invoke(handler) instanceof Number n ? Math.max(0L, n.longValue()) : 0L;
                if (capacity > 0L) {
                    return new StorageStats(stored, capacity);
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    public static int pullFromBlock(Level level, BlockPos pos, @Nullable Direction side, int maxAmount) {
        if (level == null || level.isClientSide() || maxAmount <= 0 || !level.isLoaded(pos) || !isModLoaded()) {
            return 0;
        }
        Object handler = resolveSourceHandler(level, pos, side);
        if (handler == null) {
            return 0;
        }
        return invokeExtract(handler, maxAmount);
    }

    public static int pushToBlock(Level level, BlockPos pos, @Nullable Direction side, int maxAmount) {
        if (level == null || level.isClientSide() || maxAmount <= 0 || !level.isLoaded(pos) || !isModLoaded()) {
            return 0;
        }
        Object handler = resolveSourceHandler(level, pos, side);
        if (handler == null) {
            return 0;
        }
        return invokeInsert(handler, maxAmount);
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (ArsNouveauBridge.class) {
            if (initialized) {
                return;
            }
            try {
                if (isModLoaded()) {
                    sourceCapability = lookupSourceCapability();
                    available = true;
                }
            } catch (Throwable ignored) {
                available = false;
                sourceCapability = null;
            } finally {
                initialized = true;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable BlockCapability<?, @Nullable Direction> lookupSourceCapability() {
        String[] candidateClasses = {
            "com.hollingsworth.arsnouveau.setup.registry.CapabilityRegistry",
            "com.hollingsworth.arsnouveau.api.registry.CapabilityRegistry"
        };
        String[] candidateFields = {"SOURCE_CAPABILITY", "SOURCE_HANDLER", "SOURCE"};
        for (String className : candidateClasses) {
            try {
                Class<?> registry = Class.forName(className);
                for (String fieldName : candidateFields) {
                    try {
                        Field field = registry.getField(fieldName);
                        Object value = field.get(null);
                        if (value instanceof BlockCapability<?, ?> cap) {
                            return (BlockCapability<?, @Nullable Direction>) cap;
                        }
                    } catch (NoSuchFieldException ignored) {
                        // Try next field name.
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // Try next class name.
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static @Nullable Object resolveSourceHandler(Level level, BlockPos pos, @Nullable Direction side) {
        ensureInit();
        if (!available) {
            return null;
        }
        try {
            if (sourceCapability != null) {
                Object cap = level.getCapability(sourceCapability, pos, side);
                if (cap == null && side != null) {
                    cap = level.getCapability(sourceCapability, pos, null);
                }
                if (cap != null) {
                    return cap;
                }
            }
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity != null && entity.getClass().getName().startsWith("com.hollingsworth.arsnouveau.")) {
                return entity;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static int invokeExtract(Object handler, int maxAmount) {
        try {
            Method extractSim = findMethod(handler.getClass(), "extractSource", int.class, boolean.class);
            if (extractSim != null) {
                Object result = extractSim.invoke(handler, maxAmount, false);
                return result instanceof Number n ? Math.clamp(n.intValue(), 0, maxAmount) : 0;
            }
            Method remove = findMethod(handler.getClass(), "removeSource", int.class);
            Method get = findMethod(handler.getClass(), "getSource");
            if (remove != null && get != null) {
                Object currentObj = get.invoke(handler);
                int current = currentObj instanceof Number n ? Math.max(0, n.intValue()) : 0;
                int toTake = Math.min(current, maxAmount);
                if (toTake > 0) {
                    remove.invoke(handler, toTake);
                    return toTake;
                }
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    private static int invokeInsert(Object handler, int maxAmount) {
        try {
            Method receiveSim = findMethod(handler.getClass(), "receiveSource", int.class, boolean.class);
            if (receiveSim != null) {
                Object result = receiveSim.invoke(handler, maxAmount, false);
                return result instanceof Number n ? Math.clamp(n.intValue(), 0, maxAmount) : 0;
            }
            Method add = findMethod(handler.getClass(), "addSource", int.class);
            Method get = findMethod(handler.getClass(), "getSource");
            Method max = findMethod(handler.getClass(), "getMaxSource");
            if (add != null && get != null && max != null) {
                int current = get.invoke(handler) instanceof Number n ? Math.max(0, n.intValue()) : 0;
                int cap = max.invoke(handler) instanceof Number n ? Math.max(0, n.intValue()) : 0;
                int space = Math.max(0, cap - current);
                int toPush = Math.min(space, maxAmount);
                if (toPush > 0) {
                    add.invoke(handler, toPush);
                    return toPush;
                }
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    private static @Nullable Method findMethod(Class<?> type, String name, Class<?>... params) {
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }
}
