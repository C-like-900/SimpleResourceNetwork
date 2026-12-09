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
 * Soft, reflection-isolated compatibility bridge for Industrial Foregoing: Souls blocks. Safely degrades to a no-op
 * when Industrial Foregoing: Souls is not installed.
 */
public final class IndustrialForegoingSoulsBridge {
    public static final String SOULS_MOD_ID = "industrialforegoingsouls";
    public static final String BASE_MOD_ID = "industrialforegoing";

    private static volatile boolean initialized;
    private static volatile boolean available;
    private static @Nullable BlockCapability<?, @Nullable Direction> soulCapability;

    private IndustrialForegoingSoulsBridge() {}

    public record StorageStats(long stored, long capacity) {}

    public static boolean isModLoaded() {
        ModList list = ModList.get();
        return list.isLoaded(SOULS_MOD_ID) || list.isLoaded(BASE_MOD_ID);
    }

    public static @Nullable StorageStats inspectBlock(Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || level.isClientSide() || !level.isLoaded(pos) || !isModLoaded()) {
            return null;
        }
        Object handler = resolveSoulHandler(level, pos, side);
        if (handler == null) {
            return null;
        }
        long capacity = readCapacity(handler);
        if (capacity <= 0L) {
            return null;
        }
        long stored = readCount(handler);
        return new StorageStats(stored, capacity);
    }

    public static int pullFromBlock(Level level, BlockPos pos, @Nullable Direction side, int maxAmount) {
        if (level == null || level.isClientSide() || maxAmount <= 0 || !level.isLoaded(pos) || !isModLoaded()) {
            return 0;
        }
        Object handler = resolveSoulHandler(level, pos, side);
        if (handler == null) {
            return 0;
        }
        return invokeExtract(handler, maxAmount);
    }

    public static int pushToBlock(Level level, BlockPos pos, @Nullable Direction side, int maxAmount) {
        if (level == null || level.isClientSide() || maxAmount <= 0 || !level.isLoaded(pos) || !isModLoaded()) {
            return 0;
        }
        Object handler = resolveSoulHandler(level, pos, side);
        if (handler == null) {
            return 0;
        }
        return invokeInsert(handler, maxAmount);
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (IndustrialForegoingSoulsBridge.class) {
            if (initialized) {
                return;
            }
            try {
                if (isModLoaded()) {
                    soulCapability = lookupSoulCapability();
                    available = true;
                }
            } catch (Throwable ignored) {
                available = false;
                soulCapability = null;
            } finally {
                initialized = true;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable BlockCapability<?, @Nullable Direction> lookupSoulCapability() {
        String[] candidateClasses = {
            "com.buuz135.industrialforegoingsouls.capabilities.SoulCapabilities",
            "com.buuz135.industrialforegoingsouls.SoulCapabilities"
        };
        String[] candidateFields = {"BLOCK", "SOUL_CAPABILITY", "SOUL_HANDLER"};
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
                        // Try next field.
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // Try next class.
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static @Nullable Object resolveSoulHandler(Level level, BlockPos pos, @Nullable Direction side) {
        ensureInit();
        if (!available) {
            return null;
        }
        try {
            if (soulCapability != null) {
                Object cap = level.getCapability(soulCapability, pos, side);
                if (cap == null && side != null) {
                    cap = level.getCapability(soulCapability, pos, null);
                }
                if (cap != null) {
                    return cap;
                }
            }
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity != null && entity.getClass().getName().startsWith("com.buuz135.industrialforegoing")) {
                return entity;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static int invokeExtract(Object handler, int maxAmount) {
        try {
            Method use = findMethod(handler.getClass(), "useSouls", int.class);
            if (use != null) {
                int current = readCount(handler);
                int toTake = Math.min(current, maxAmount);
                if (toTake > 0) {
                    Object res = use.invoke(handler, toTake);
                    if (res instanceof Boolean b) {
                        return b ? toTake : 0;
                    }
                    if (res instanceof Number n) {
                        return Math.clamp(n.intValue(), 0, toTake);
                    }
                    return toTake;
                }
            }
            Method extract = findMethod(handler.getClass(), "extractSouls", int.class, boolean.class);
            if (extract != null) {
                Object res = extract.invoke(handler, maxAmount, false);
                return res instanceof Number n ? Math.clamp(n.intValue(), 0, maxAmount) : 0;
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    private static int invokeInsert(Object handler, int maxAmount) {
        try {
            Method add = findMethod(handler.getClass(), "addSouls", int.class);
            if (add != null) {
                int current = readCount(handler);
                int cap = readCapacity(handler);
                int space = cap > 0 ? Math.max(0, cap - current) : maxAmount;
                int toPush = Math.min(space, maxAmount);
                if (toPush > 0) {
                    Object res = add.invoke(handler, toPush);
                    if (res instanceof Boolean b) {
                        return b ? toPush : 0;
                    }
                    if (res instanceof Number n) {
                        return Math.clamp(n.intValue(), 0, toPush);
                    }
                    return toPush;
                }
            }
            Method insert = findMethod(handler.getClass(), "insertSouls", int.class, boolean.class);
            if (insert != null) {
                Object res = insert.invoke(handler, maxAmount, false);
                return res instanceof Number n ? Math.clamp(n.intValue(), 0, maxAmount) : 0;
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    private static int readCount(Object handler) {
        for (String methodName : new String[] {"getSoulBuffer", "getSouls", "getSoulAmount"}) {
            Method m = findMethod(handler.getClass(), methodName);
            if (m != null) {
                try {
                    if (m.invoke(handler) instanceof Number n) {
                        return Math.max(0, n.intValue());
                    }
                } catch (Throwable ignored) {
                    // Continue.
                }
            }
        }
        return 0;
    }

    private static int readCapacity(Object handler) {
        for (String methodName : new String[] {"getMaxSouls", "getSoulCapacity", "getMaxSoulBuffer"}) {
            Method m = findMethod(handler.getClass(), methodName);
            if (m != null) {
                try {
                    if (m.invoke(handler) instanceof Number n) {
                        return Math.max(0, n.intValue());
                    }
                } catch (Throwable ignored) {
                    // Continue.
                }
            }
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
