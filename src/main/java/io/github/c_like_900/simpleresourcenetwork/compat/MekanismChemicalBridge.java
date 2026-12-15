package io.github.c_like_900.simpleresourcenetwork.compat;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.network.IChemicalStorageNode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Soft, reflection-isolated compatibility bridge for Mekanism's unified Chemical API ({@code Chemical}, {@code
 * ChemicalStack}, {@code IChemicalHandler}). Zero compile-time dependency on Mekanism; degrades cleanly to a no-op when
 * Mekanism is absent, and exposes full block/item/pipe compatibility when Mekanism is installed.
 */
public final class MekanismChemicalBridge {
    public static final String MOD_ID = "mekanism";

    private static volatile boolean initialized;
    private static volatile boolean available;

    private static @Nullable Class<?> chemicalHandlerClass;
    private static @Nullable Class<?> chemicalStackClass;
    private static @Nullable Class<?> actionClass;
    private static @Nullable Object actionExecute;
    private static @Nullable Object actionSimulate;
    private static @Nullable Object emptyChemicalStack;
    private static @Nullable BlockCapability<?, @Nullable Direction> blockCapability;
    private static @Nullable ItemCapability<?, @Nullable Void> itemCapability;
    private static @Nullable Registry<?> chemicalRegistry;

    private MekanismChemicalBridge() {}

    public static boolean isModLoaded() {
        ModList list = ModList.get();
        return list != null && list.isLoaded(MOD_ID);
    }

    /**
     * Registers native Mekanism {@code IChemicalHandler} block capabilities on our gas storage block entities whenever
     * Mekanism is loaded so Pressurized Tubes and Mekanism machines connect seamlessly.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends BlockEntity & IChemicalStorageNode> void registerBlockCapability(
            RegisterCapabilitiesEvent event, BlockEntityType<T> blockEntityType) {
        registerBlockCapability(event, blockEntityType, IChemicalStorageNode::getChemicalHandler);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends BlockEntity> void registerBlockCapability(
            RegisterCapabilitiesEvent event,
            BlockEntityType<T> blockEntityType,
            java.util.function.Function<T, IChemicalStorageHandler> handlerGetter) {
        if (!isModLoaded()) {
            return;
        }
        ensureInit();
        if (!available || blockCapability == null || chemicalHandlerClass == null) {
            return;
        }
        try {
            BlockCapability rawCap = blockCapability;
            event.registerBlockEntity(
                    rawCap, blockEntityType, (be, side) -> createMekanismProxy(handlerGetter.apply(be)));
        } catch (Throwable ignored) {
            // Safely ignore if Mekanism version uses an incompatible capability signature.
        }
    }

    public static @Nullable IChemicalStorageHandler getBlockHandler(
            Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || level.isClientSide() || !level.isLoaded(pos) || !isModLoaded()) {
            return null;
        }
        ensureInit();
        if (!available || blockCapability == null) {
            return null;
        }
        try {
            Object raw = level.getCapability(blockCapability, pos, side);
            if (raw == null && side != null) {
                raw = level.getCapability(blockCapability, pos, null);
            }
            return raw == null ? null : new ExternalChemicalHandlerAdapter(raw);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean hasItemHandler(ItemStack stack) {
        return getItemHandler(stack) != null;
    }

    public static @Nullable IChemicalStorageHandler getItemHandler(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isModLoaded()) {
            return null;
        }
        ensureInit();
        if (!available || itemCapability == null) {
            return null;
        }
        try {
            Object raw = stack.getCapability(itemCapability);
            return raw == null ? null : new ExternalChemicalHandlerAdapter(raw);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ChemicalResource getFirstContainedChemical(ItemStack stack) {
        IChemicalStorageHandler handler = getItemHandler(stack);
        if (handler == null) {
            return ChemicalResource.EMPTY;
        }
        for (int i = 0, size = handler.size(); i < size; i++) {
            ChemicalResource res = handler.getResource(i);
            if (res != null && !res.isEmpty() && handler.getAmount(i) > 0L) {
                return res;
            }
        }
        return ChemicalResource.EMPTY;
    }

    public static @Nullable Component getDisplayName(Identifier id) {
        if (id == null || !isModLoaded()) {
            return null;
        }
        Object chemical = lookupChemical(id);
        if (chemical == null) {
            return null;
        }
        try {
            for (String methodName : new String[] {"getTextComponent", "getName"}) {
                Method m = findMethod(chemical.getClass(), methodName);
                if (m != null && m.invoke(chemical) instanceof Component comp) {
                    return comp;
                }
            }
            Method keyMethod = findMethod(chemical.getClass(), "getTranslationKey");
            if (keyMethod != null && keyMethod.invoke(chemical) instanceof String key && !key.isEmpty()) {
                return Component.translatable(key);
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    public static int getTintColor(Identifier id) {
        if (id == null || !isModLoaded()) {
            return 0;
        }
        Object chemical = lookupChemical(id);
        if (chemical == null) {
            return 0;
        }
        try {
            for (String methodName : new String[] {"getTint", "getColorRepresentation"}) {
                Method m = findMethod(chemical.getClass(), methodName);
                if (m != null && m.invoke(chemical) instanceof Number n) {
                    int rgb = n.intValue();
                    if (rgb != 0) {
                        return (rgb & 0xFF000000) == 0 ? (0xFF000000 | rgb) : rgb;
                    }
                }
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    public static @Nullable Identifier getIconLocation(Identifier id) {
        if (id == null || !isModLoaded()) {
            return null;
        }
        Object chemical = lookupChemical(id);
        if (chemical == null) {
            return null;
        }
        try {
            Method m = findMethod(chemical.getClass(), "getIcon");
            if (m != null) {
                Object result = m.invoke(chemical);
                if (result instanceof Identifier loc) {
                    return loc;
                }
                if (result != null) {
                    return Identifier.tryParse(result.toString());
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    public static List<String> getTagIds(Identifier id) {
        if (id == null || !isModLoaded()) {
            return List.of();
        }
        ensureInit();
        if (!available || chemicalRegistry == null) {
            return List.of();
        }
        try {
            var opt = chemicalRegistry.get(id);
            if (opt.isEmpty()) {
                return List.of();
            }
            Holder<?> holder = opt.get();
            List<String> tags = new ArrayList<>();
            holder.tags().forEach(tagKey -> tags.add(tagKey.location().toString()));
            return tags;
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    public static List<ChemicalResource.CatalogEntry> listRegisteredChemicals() {
        if (!isModLoaded()) {
            return List.of();
        }
        ensureInit();
        if (!available || chemicalRegistry == null) {
            return List.of();
        }
        List<ChemicalResource.CatalogEntry> entries = new ArrayList<>();
        try {
            for (Identifier key : chemicalRegistry.keySet()) {
                if (key == null || ChemicalResource.EMPTY_ID.equals(key)) {
                    continue;
                }
                Component name = getDisplayName(key);
                int tint = getTintColor(key);
                entries.add(
                        new ChemicalResource.CatalogEntry(
                                key, name != null ? name.getString() : key.getPath(), tint != 0 ? tint : 0xFF4EC79A));
            }
        } catch (Throwable ignored) {
            return List.of();
        }
        return entries;
    }

    /**
     * Atomically transfers up to {@code maxAmount} mB of {@code filter} (or the first available gas when {@code
     * filter.isEmpty()}) from {@code source} to {@code destination}. Returns the moved chemical and amount.
     */
    public record TransferResult(ChemicalResource resource, long amount) {
        public static final TransferResult NONE = new TransferResult(ChemicalResource.EMPTY, 0L);

        public boolean moved() {
            return !resource.isEmpty() && amount > 0L;
        }
    }

    public static TransferResult moveFirst(
            IChemicalStorageHandler source,
            IChemicalStorageHandler destination,
            ChemicalResource filter,
            long maxAmount) {
        if (source == null || destination == null || maxAmount <= 0L) {
            return TransferResult.NONE;
        }
        ChemicalResource safeFilter = filter == null ? ChemicalResource.EMPTY : filter;
        for (int srcSlot = 0, srcSize = source.size(); srcSlot < srcSize; srcSlot++) {
            ChemicalResource candidate = source.getResource(srcSlot);
            if (candidate == null || candidate.isEmpty()) {
                continue;
            }
            if (!safeFilter.isEmpty() && !safeFilter.equals(candidate)) {
                continue;
            }
            long available = source.getAmount(srcSlot);
            if (available <= 0L) {
                continue;
            }
            long desired = Math.min(available, maxAmount);
            long simExtracted = source.extract(srcSlot, candidate, desired, true);
            if (simExtracted <= 0L) {
                continue;
            }
            long simAccepted = insertAcrossSlots(destination, candidate, simExtracted, true);
            if (simAccepted <= 0L) {
                continue;
            }
            long extracted = source.extract(srcSlot, candidate, simAccepted, false);
            if (extracted <= 0L) {
                continue;
            }
            long inserted = insertAcrossSlots(destination, candidate, extracted, false);
            long leftover = extracted - inserted;
            if (leftover > 0L) {
                source.insert(srcSlot, candidate, leftover, false);
            }
            if (inserted > 0L) {
                return new TransferResult(candidate, inserted);
            }
        }
        return TransferResult.NONE;
    }

    public static long insertAcrossSlots(
            IChemicalStorageHandler handler, ChemicalResource resource, long amount, boolean simulate) {
        if (handler == null || resource == null || resource.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        // Pass 1: stack into slots that already contain this chemical so multi-cell vaults never fragment.
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0L; slot++) {
            if (resource.equals(handler.getResource(slot))) {
                long moved = handler.insert(slot, resource, remaining, simulate);
                if (moved > 0L) {
                    remaining -= Math.min(remaining, moved);
                }
            }
        }
        // Pass 2: use empty slots for any remainder.
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0L; slot++) {
            if (handler.getResource(slot).isEmpty()) {
                long moved = handler.insert(slot, resource, remaining, simulate);
                if (moved > 0L) {
                    remaining -= Math.min(remaining, moved);
                }
            }
        }
        return amount - remaining;
    }

    public static long extractAcrossSlots(
            IChemicalStorageHandler handler, ChemicalResource resource, long amount, boolean simulate) {
        if (handler == null || resource == null || resource.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0L; slot++) {
            if (resource.equals(handler.getResource(slot))) {
                long moved = handler.extract(slot, resource, remaining, simulate);
                if (moved > 0L) {
                    remaining -= Math.min(remaining, moved);
                }
            }
        }
        return amount - remaining;
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (MekanismChemicalBridge.class) {
            if (initialized) {
                return;
            }
            try {
                if (isModLoaded()) {
                    chemicalHandlerClass = Class.forName("mekanism.api.chemical.IChemicalHandler");
                    chemicalStackClass = Class.forName("mekanism.api.chemical.ChemicalStack");
                    actionClass = Class.forName("mekanism.api.Action");
                    actionExecute = actionClass.getField("EXECUTE").get(null);
                    actionSimulate = actionClass.getField("SIMULATE").get(null);
                    emptyChemicalStack = chemicalStackClass.getField("EMPTY").get(null);
                    chemicalRegistry = lookupChemicalRegistry();
                    lookupCapabilities();
                    available =
                            chemicalHandlerClass != null && chemicalStackClass != null && emptyChemicalStack != null;
                }
            } catch (Throwable ignored) {
                available = false;
            } finally {
                initialized = true;
            }
        }
    }

    private static @Nullable Registry<?> lookupChemicalRegistry() {
        try {
            Class<?> api = Class.forName("mekanism.api.MekanismAPI");
            Field regField = api.getField("CHEMICAL_REGISTRY");
            if (regField.get(null) instanceof Registry<?> reg) {
                return reg;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void lookupCapabilities() {
        String[] capabilityClasses = {
            "mekanism.common.capabilities.Capabilities",
            "mekanism.api.capabilities.Capabilities",
            "mekanism.common.capabilities.MekanismCapabilities"
        };
        for (String className : capabilityClasses) {
            try {
                Class<?> caps = Class.forName(className);
                try {
                    Field chemField = caps.getField("CHEMICAL");
                    Object holder = chemField.get(null);
                    if (holder != null) {
                        Method blockMethod = findMethod(holder.getClass(), "block");
                        if (blockMethod != null && blockMethod.invoke(holder) instanceof BlockCapability<?, ?> cap) {
                            blockCapability = (BlockCapability<?, @Nullable Direction>) cap;
                        }
                        Method itemMethod = findMethod(holder.getClass(), "item");
                        if (itemMethod != null && itemMethod.invoke(holder) instanceof ItemCapability<?, ?> cap) {
                            itemCapability = (ItemCapability<?, @Nullable Void>) cap;
                        }
                    }
                } catch (NoSuchFieldException ignored) {
                    // Try direct capability field names.
                }
                if (blockCapability == null) {
                    for (String field : new String[] {"CHEMICAL_HANDLER", "CHEMICAL_BLOCK"}) {
                        try {
                            Object value = caps.getField(field).get(null);
                            if (value instanceof BlockCapability<?, ?> cap) {
                                blockCapability = (BlockCapability<?, @Nullable Direction>) cap;
                                break;
                            }
                        } catch (NoSuchFieldException ignored) {
                            // Continue.
                        }
                    }
                }
                if (itemCapability == null) {
                    for (String field : new String[] {"CHEMICAL_HANDLER_ITEM", "CHEMICAL_ITEM"}) {
                        try {
                            Object value = caps.getField(field).get(null);
                            if (value instanceof ItemCapability<?, ?> cap) {
                                itemCapability = (ItemCapability<?, @Nullable Void>) cap;
                                break;
                            }
                        } catch (NoSuchFieldException ignored) {
                            // Continue.
                        }
                    }
                }
                if (blockCapability != null || itemCapability != null) {
                    return;
                }
            } catch (ClassNotFoundException ignored) {
                // Try next candidate class.
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    private static @Nullable Object lookupChemical(Identifier id) {
        ensureInit();
        if (!available || chemicalRegistry == null || id == null || ChemicalResource.EMPTY_ID.equals(id)) {
            return null;
        }
        try {
            return chemicalRegistry.getValue(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static @Nullable Object createChemicalStack(ChemicalResource resource, long amount) {
        ensureInit();
        if (!available || chemicalStackClass == null || emptyChemicalStack == null) {
            return null;
        }
        if (resource == null || resource.isEmpty() || amount <= 0L || chemicalRegistry == null) {
            return emptyChemicalStack;
        }
        try {
            var holderOpt = chemicalRegistry.get(resource.id());
            if (holderOpt.isPresent()) {
                Holder<?> holder = holderOpt.get();
                for (Constructor<?> ctor : chemicalStackClass.getConstructors()) {
                    Class<?>[] params = ctor.getParameterTypes();
                    if (params.length == 2 && params[1] == long.class && Holder.class.isAssignableFrom(params[0])) {
                        return ctor.newInstance(holder, amount);
                    }
                }
            }
            Object rawChemical = chemicalRegistry.getValue(resource.id());
            if (rawChemical != null) {
                for (Constructor<?> ctor : chemicalStackClass.getConstructors()) {
                    Class<?>[] params = ctor.getParameterTypes();
                    if (params.length == 2
                            && params[1] == long.class
                            && params[0].isAssignableFrom(rawChemical.getClass())) {
                        return ctor.newInstance(rawChemical, amount);
                    }
                }
            }
        } catch (Throwable ignored) {
            return emptyChemicalStack;
        }
        return emptyChemicalStack;
    }

    private static ChemicalResource resourceFromStack(@Nullable Object stack) {
        if (stack == null) {
            return ChemicalResource.EMPTY;
        }
        try {
            Method isEmpty = findMethod(stack.getClass(), "isEmpty");
            if (isEmpty != null && Boolean.TRUE.equals(isEmpty.invoke(stack))) {
                return ChemicalResource.EMPTY;
            }
            Method getId = findMethod(stack.getClass(), "getTypeRegistryName");
            if (getId != null) {
                Object key = getId.invoke(stack);
                if (key instanceof Identifier id) {
                    return ChemicalResource.of(id);
                }
                if (key != null) {
                    return ChemicalResource.of(key.toString());
                }
            }
            Method getHolder = findMethod(stack.getClass(), "getChemicalHolder");
            if (getHolder != null && getHolder.invoke(stack) instanceof Holder<?> holder) {
                var keyOpt = holder.unwrapKey();
                if (keyOpt.isPresent()) {
                    return ChemicalResource.of(keyOpt.get().identifier());
                }
            }
            Method getChemical = findMethod(stack.getClass(), "getChemical");
            if (getChemical == null) {
                getChemical = findMethod(stack.getClass(), "getType");
            }
            if (getChemical != null && chemicalRegistry != null) {
                Object chem = getChemical.invoke(stack);
                if (chem != null) {
                    @SuppressWarnings("unchecked")
                    Identifier key = ((Registry<Object>) chemicalRegistry).getKey(chem);
                    if (key != null) {
                        return ChemicalResource.of(key);
                    }
                }
            }
        } catch (Throwable ignored) {
            return ChemicalResource.EMPTY;
        }
        return ChemicalResource.EMPTY;
    }

    private static long amountFromStack(@Nullable Object stack) {
        if (stack == null) {
            return 0L;
        }
        try {
            Method getAmount = findMethod(stack.getClass(), "getAmount");
            if (getAmount != null && getAmount.invoke(stack) instanceof Number n) {
                return Math.max(0L, n.longValue());
            }
        } catch (Throwable ignored) {
            return 0L;
        }
        return 0L;
    }

    private static boolean isSimulateAction(@Nullable Object action) {
        if (action == null) {
            return false;
        }
        if (action == actionSimulate) {
            return true;
        }
        if (action == actionExecute) {
            return false;
        }
        try {
            Method simulate = findMethod(action.getClass(), "simulate");
            if (simulate != null && simulate.invoke(action) instanceof Boolean b) {
                return b;
            }
        } catch (Throwable ignored) {
            // Fall back to name check.
        }
        return "SIMULATE".equalsIgnoreCase(action.toString());
    }

    private static Object createMekanismProxy(IChemicalStorageHandler handler) {
        Objects.requireNonNull(chemicalHandlerClass);
        InvocationHandler invocation =
                (proxy, method, args) -> {
                    String name = method.getName();
                    return switch (name) {
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "toString" -> "SRNChemicalProxy(" + handler + ")";
                        case "getChemicalTanks" -> handler.size();
                        case "getChemicalInTank" -> {
                            int tank = ((Number) args[0]).intValue();
                            yield createChemicalStack(handler.getResource(tank), handler.getAmount(tank));
                        }
                        case "setChemicalInTank" -> null;
                        case "getChemicalTankCapacity" -> {
                            int tank = ((Number) args[0]).intValue();
                            yield handler.getCapacity(tank, ChemicalResource.EMPTY);
                        }
                        case "isValid" -> {
                            int tank = ((Number) args[0]).intValue();
                            yield handler.isValid(tank, resourceFromStack(args[1]));
                        }
                        case "insertChemical" -> handleProxyInsert(handler, args);
                        case "extractChemical" -> handleProxyExtract(handler, args);
                        default -> defaultReturnValue(method.getReturnType());
                    };
                };
        return Proxy.newProxyInstance(
                chemicalHandlerClass.getClassLoader(), new Class<?>[] {chemicalHandlerClass}, invocation);
    }

    private static Object handleProxyInsert(IChemicalStorageHandler handler, @Nullable Object[] args) {
        if (args == null) {
            return emptyChemicalStack;
        }
        if (args.length == 3) {
            int tank = ((Number) args[0]).intValue();
            Object stack = args[1];
            boolean simulate = isSimulateAction(args[2]);
            ChemicalResource res = resourceFromStack(stack);
            long amount = amountFromStack(stack);
            if (res.isEmpty() || amount <= 0L) {
                return emptyChemicalStack;
            }
            long accepted = handler.insert(tank, res, amount, simulate);
            long remainder = Math.max(0L, amount - accepted);
            return remainder <= 0L ? emptyChemicalStack : createChemicalStack(res, remainder);
        }
        if (args.length == 2) {
            Object stack = args[0];
            boolean simulate = isSimulateAction(args[1]);
            ChemicalResource res = resourceFromStack(stack);
            long amount = amountFromStack(stack);
            if (res.isEmpty() || amount <= 0L) {
                return emptyChemicalStack;
            }
            long accepted = insertAcrossSlots(handler, res, amount, simulate);
            long remainder = Math.max(0L, amount - accepted);
            return remainder <= 0L ? emptyChemicalStack : createChemicalStack(res, remainder);
        }
        return emptyChemicalStack;
    }

    private static Object handleProxyExtract(IChemicalStorageHandler handler, @Nullable Object[] args) {
        if (args == null) {
            return emptyChemicalStack;
        }
        if (args.length == 3) {
            int tank = ((Number) args[0]).intValue();
            long amount = ((Number) args[1]).longValue();
            boolean simulate = isSimulateAction(args[2]);
            ChemicalResource res = handler.getResource(tank);
            if (res.isEmpty() || amount <= 0L) {
                return emptyChemicalStack;
            }
            long extracted = handler.extract(tank, res, amount, simulate);
            return extracted <= 0L ? emptyChemicalStack : createChemicalStack(res, extracted);
        }
        if (args.length == 2) {
            boolean simulate = isSimulateAction(args[1]);
            if (args[0] instanceof Number num) {
                long amount = num.longValue();
                if (amount <= 0L) {
                    return emptyChemicalStack;
                }
                for (int i = 0, size = handler.size(); i < size; i++) {
                    ChemicalResource res = handler.getResource(i);
                    if (!res.isEmpty() && handler.getAmount(i) > 0L) {
                        long extracted = extractAcrossSlots(handler, res, amount, simulate);
                        return extracted <= 0L ? emptyChemicalStack : createChemicalStack(res, extracted);
                    }
                }
                return emptyChemicalStack;
            }
            ChemicalResource res = resourceFromStack(args[0]);
            long amount = amountFromStack(args[0]);
            if (res.isEmpty() || amount <= 0L) {
                return emptyChemicalStack;
            }
            long extracted = extractAcrossSlots(handler, res, amount, simulate);
            return extracted <= 0L ? emptyChemicalStack : createChemicalStack(res, extracted);
        }
        return emptyChemicalStack;
    }

    private static @Nullable Object defaultReturnValue(Class<?> returnType) {
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        return null;
    }

    private static @Nullable Method findMethod(Class<?> type, String name, Class<?>... params) {
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    /** Wraps an external Mekanism {@code IChemicalHandler} behind our Mekanism-free {@link IChemicalStorageHandler}. */
    private static final class ExternalChemicalHandlerAdapter implements IChemicalStorageHandler {
        private final Object delegate;

        private ExternalChemicalHandlerAdapter(Object delegate) {
            this.delegate = delegate;
        }

        @Override
        public int size() {
            try {
                Method m = findMethod(delegate.getClass(), "getChemicalTanks");
                if (m != null && m.invoke(delegate) instanceof Number n) {
                    return Math.max(0, n.intValue());
                }
            } catch (Throwable ignored) {
                return 0;
            }
            return 0;
        }

        @Override
        public ChemicalResource getResource(int slot) {
            return resourceFromStack(getTankStack(slot));
        }

        @Override
        public long getAmount(int slot) {
            return amountFromStack(getTankStack(slot));
        }

        @Override
        public long getCapacity(int slot, ChemicalResource resource) {
            try {
                Method m = findMethod(delegate.getClass(), "getChemicalTankCapacity", int.class);
                if (m != null && m.invoke(delegate, slot) instanceof Number n) {
                    return Math.max(0L, n.longValue());
                }
            } catch (Throwable ignored) {
                return 0L;
            }
            return 0L;
        }

        @Override
        public boolean isValid(int slot, ChemicalResource resource) {
            if (resource == null || resource.isEmpty() || chemicalStackClass == null) {
                return false;
            }
            try {
                Object stack = createChemicalStack(resource, 1L);
                Method m = findMethod(delegate.getClass(), "isValid", int.class, chemicalStackClass);
                return m != null && Boolean.TRUE.equals(m.invoke(delegate, slot, stack));
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Override
        public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (resource == null
                    || resource.isEmpty()
                    || amount <= 0L
                    || chemicalStackClass == null
                    || actionClass == null) {
                return 0L;
            }
            try {
                Object stack = createChemicalStack(resource, amount);
                Object action = simulate ? actionSimulate : actionExecute;
                Method m =
                        findMethod(delegate.getClass(), "insertChemical", int.class, chemicalStackClass, actionClass);
                if (m == null) {
                    return 0L;
                }
                Object remainder = m.invoke(delegate, slot, stack, action);
                long leftover = amountFromStack(remainder);
                return Math.max(0L, amount - leftover);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        @Override
        public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (amount <= 0L || actionClass == null) {
                return 0L;
            }
            ChemicalResource stored = getResource(slot);
            if (stored.isEmpty()) {
                return 0L;
            }
            if (resource != null && !resource.isEmpty() && !stored.equals(resource)) {
                return 0L;
            }
            try {
                Object action = simulate ? actionSimulate : actionExecute;
                Method m = findMethod(delegate.getClass(), "extractChemical", int.class, long.class, actionClass);
                if (m == null) {
                    return 0L;
                }
                Object extracted = m.invoke(delegate, slot, amount, action);
                return amountFromStack(extracted);
            } catch (Throwable ignored) {
                return 0L;
            }
        }

        private @Nullable Object getTankStack(int slot) {
            try {
                Method m = findMethod(delegate.getClass(), "getChemicalInTank", int.class);
                return m == null ? null : m.invoke(delegate, slot);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}
