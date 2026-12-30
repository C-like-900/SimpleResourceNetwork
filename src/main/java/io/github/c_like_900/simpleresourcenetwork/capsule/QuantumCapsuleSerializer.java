package io.github.c_like_900.simpleresourcenetwork.capsule;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * Spatial capture, full-BlockEntity NBT serialization, GZIP compression, collision validation, and 2-pass rotated
 * deployment engine for the 3-tier Quantum Capsules (3×3×3, 9×9×9, 15×15×15).
 */
public final class QuantumCapsuleSerializer {
    private static final long MAX_UNCOMPRESSED_NBT_BYTES = 8L * 1024 * 1024;
    private static final Set<String> CAPSULE_ITEM_IDS =
            Set.of(
                    SimpleResourceNetwork.MODID + ":quantum_capsule_small",
                    SimpleResourceNetwork.MODID + ":quantum_capsule",
                    SimpleResourceNetwork.MODID + ":quantum_capsule_large");
    private static final String CAPSULE_COMP_ID = SimpleResourceNetwork.MODID + ":quantum_capsule_data";

    private static final int CACHE_LIMIT = 24;
    private static final Map<Integer, DecodedCapsule> DECODE_CACHE =
            new LinkedHashMap<>(CACHE_LIMIT + 1, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Integer, DecodedCapsule> eldest) {
                    return size() > CACHE_LIMIT;
                }
            };

    public record CapturedBlock(int x, int y, int z, BlockState state, @Nullable CompoundTag blockEntityTag) {}

    public record DecodedCapsule(int sizeX, int sizeY, int sizeZ, List<CapturedBlock> blocks) {
        public static final DecodedCapsule EMPTY = new DecodedCapsule(0, 0, 0, List.of());

        public boolean isEmpty() {
            return blocks.isEmpty() || sizeX <= 0 || sizeY <= 0 || sizeZ <= 0;
        }
    }

    public record CaptureResult(
            boolean success, String message, @Nullable QuantumCapsuleData data, int capturedCount, int energyUsed) {}

    public record DeployResult(boolean success, String message, int deployedCount, int obstructedCount) {}

    private QuantumCapsuleSerializer() {}

    public static Rotation toMinecraftRotation(int steps) {
        return switch (QuantumCapsuleMath.normalizeRotation(steps)) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** Convenience cubic capture helper wrapping {@link #captureBounds}. */
    public static CaptureResult captureRegion(
            ServerLevel level,
            BlockPos origin,
            int size,
            QuantumCapsuleData currentData,
            boolean creativeFree,
            int extraNetworkEnergy,
            @Nullable IntConsumer drainNetworkEnergy) {
        int s = Math.clamp(size, 1, QuantumCapsuleMath.MAX_SIZE);
        return captureBounds(
                level,
                origin,
                origin.offset(s - 1, s - 1, s - 1),
                s,
                QuantumCapsuleMath.MAX_STORED_ENERGY,
                currentData,
                creativeFree,
                extraNetworkEnergy,
                drainNetworkEnergy);
    }

    /**
     * Captures every allowed non-air block + full BlockEntity NBT inside the inclusive bounding box {@code [p1 .. p2]},
     * validates it against {@code maxSide}, removes captured blocks cleanly without dropping duplicate container loot,
     * and returns the updated {@link QuantumCapsuleData}.
     */
    public static CaptureResult captureBounds(
            ServerLevel level,
            BlockPos corner1,
            BlockPos corner2,
            int maxSide,
            int maxEnergyCap,
            QuantumCapsuleData currentData,
            boolean creativeFree,
            int extraNetworkEnergy,
            @Nullable IntConsumer drainNetworkEnergy) {
        int limit = Math.clamp(maxSide, 1, QuantumCapsuleMath.MAX_SIZE);
        int x0 = Math.min(corner1.getX(), corner2.getX());
        int y0 = Math.min(corner1.getY(), corner2.getY());
        int z0 = Math.min(corner1.getZ(), corner2.getZ());
        int x1 = Math.max(corner1.getX(), corner2.getX());
        int y1 = Math.max(corner1.getY(), corner2.getY());
        int z1 = Math.max(corner1.getZ(), corner2.getZ());

        int spanX = x1 - x0 + 1;
        int spanY = y1 - y0 + 1;
        int spanZ = z1 - z0 + 1;
        if (spanX > limit || spanY > limit || spanZ > limit) {
            return new CaptureResult(
                    false,
                    "Область "
                            + spanX
                            + "×"
                            + spanY
                            + "×"
                            + spanZ
                            + " превышает лимит капсулы ("
                            + limit
                            + "×"
                            + limit
                            + "×"
                            + limit
                            + ")",
                    null,
                    0,
                    0);
        }

        HolderLookup.Provider registries = level.registryAccess();

        record RawEntry(BlockPos worldPos, BlockState state, @Nullable CompoundTag beTag) {}
        List<RawEntry> raw = new ArrayList<>();
        int skippedBlacklisted = 0;

        for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.isInWorldBounds(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                    if (QuantumCapsuleMath.isBlacklistedBlockId(blockId)) {
                        skippedBlacklisted++;
                        continue;
                    }
                    CompoundTag beTag = null;
                    BlockEntity be = level.getBlockEntity(pos);
                    if (be != null) {
                        beTag = be.saveWithoutMetadata(registries);
                        if (containsNestedFilledCapsule(beTag)) {
                            return new CaptureResult(
                                    false, "Нельзя упаковать заполненную Квантовую капсулу внутрь другой!", null, 0, 0);
                        }
                    }
                    raw.add(new RawEntry(pos, state, beTag));
                }
            }
        }

        if (raw.isEmpty()) {
            String msg =
                    skippedBlacklisted > 0
                            ? "В области только защищённые блоки (бедрок/командные блоки)"
                            : "В выделенной области нет блоков для захвата";
            return new CaptureResult(false, msg, null, 0, 0);
        }

        int energyCost = creativeFree ? 0 : QuantumCapsuleMath.captureEnergyCost(raw.size(), maxEnergyCap);
        int localEnergy = currentData.storedEnergy();
        int totalAvailable = localEnergy + Math.max(0, extraNetworkEnergy);
        if (!creativeFree && totalAvailable < energyCost) {
            return new CaptureResult(
                    false,
                    "Недостаточно энергии: нужно " + energyCost + " FE (доступно " + totalAvailable + " FE)",
                    null,
                    0,
                    0);
        }

        // Compute tight bounding box around captured non-air blocks
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (RawEntry e : raw) {
            minX = Math.min(minX, e.worldPos().getX());
            minY = Math.min(minY, e.worldPos().getY());
            minZ = Math.min(minZ, e.worldPos().getZ());
            maxX = Math.max(maxX, e.worldPos().getX());
            maxY = Math.max(maxY, e.worldPos().getY());
            maxZ = Math.max(maxZ, e.worldPos().getZ());
        }
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;

        List<CapturedBlock> normalized = new ArrayList<>(raw.size());
        Map<String, Integer> idCounts = new HashMap<>();
        int beCount = 0;
        for (RawEntry e : raw) {
            if (e.beTag() != null) {
                beCount++;
            }
            normalized.add(
                    new CapturedBlock(
                            e.worldPos().getX() - minX,
                            e.worldPos().getY() - minY,
                            e.worldPos().getZ() - minZ,
                            e.state(),
                            e.beTag()));
            String id = BuiltInRegistries.BLOCK.getKey(e.state().getBlock()).toString();
            idCounts.merge(id, 1, Integer::sum);
        }

        byte[] payload;
        try {
            payload = encodeCompressed(sizeX, sizeY, sizeZ, normalized);
        } catch (IOException ex) {
            SimpleResourceNetwork.LOGGER.error("Failed to compress Quantum Capsule payload", ex);
            return new CaptureResult(false, "Ошибка сжатия данных капсулы", null, 0, 0);
        }
        if (payload.length > QuantumCapsuleMath.MAX_PAYLOAD_BYTES) {
            return new CaptureResult(false, "Слишком большой объём NBT внутри области (> 1 МБ)", null, 0, 0);
        }

        int remainingLocal = localEnergy;
        if (!creativeFree && energyCost > 0) {
            int fromLocal = Math.min(remainingLocal, energyCost);
            remainingLocal -= fromLocal;
            int fromNetwork = energyCost - fromLocal;
            if (fromNetwork > 0 && drainNetworkEnergy != null) {
                drainNetworkEnergy.accept(fromNetwork);
            }
        }

        // Safely clear original blocks WITHOUT dropping duplicate chest loot or cascading breaks
        for (RawEntry e : raw) {
            BlockEntity be = level.getBlockEntity(e.worldPos());
            if (be instanceof Clearable clearable) {
                clearable.clearContent();
            }
            if (be != null) {
                level.removeBlockEntity(e.worldPos());
            }
        }
        int cutFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (RawEntry e : raw) {
            level.setBlock(e.worldPos(), Blocks.AIR.defaultBlockState(), cutFlags);
        }
        for (RawEntry e : raw) {
            level.updateNeighborsAt(e.worldPos(), Blocks.AIR, null);
        }

        String summary = buildSummary(idCounts);
        QuantumCapsuleData nextData =
                new QuantumCapsuleData(
                        true,
                        0,
                        remainingLocal,
                        sizeX,
                        sizeY,
                        sizeZ,
                        normalized.size(),
                        beCount,
                        summary,
                        payload,
                        false,
                        BlockPos.ZERO,
                        BlockPos.ZERO,
                        "");

        String okMsg =
                "Захвачено: "
                        + normalized.size()
                        + " бл. ("
                        + sizeX
                        + "×"
                        + sizeY
                        + "×"
                        + sizeZ
                        + ")"
                        + (beCount > 0 ? " · " + beCount + " BE" : "");
        return new CaptureResult(true, okMsg, nextData, normalized.size(), energyCost);
    }

    /**
     * Checks every target world cell for a rotated deployment and returns the list of obstructed world positions (empty
     * list = completely clear to deploy).
     */
    public static List<BlockPos> findDeployObstructions(
            Level level, BlockPos origin, DecodedCapsule decoded, int rotationSteps) {
        if (decoded == null || decoded.isEmpty()) {
            return List.of();
        }
        List<BlockPos> blocked = new ArrayList<>();
        for (CapturedBlock b : decoded.blocks()) {
            int[] rot =
                    QuantumCapsuleMath.rotateLocal(
                            b.x(), b.y(), b.z(), decoded.sizeX(), decoded.sizeZ(), rotationSteps);
            BlockPos target = origin.offset(rot[0], rot[1], rot[2]);
            if (!level.isInWorldBounds(target)) {
                blocked.add(target);
                continue;
            }
            BlockState existing = level.getBlockState(target);
            if (!existing.isAir() && !existing.canBeReplaced()) {
                blocked.add(target);
            }
        }
        return blocked;
    }

    /** Deploys every captured block &amp; BlockEntity rotated cleanly at {@code origin}. */
    public static DeployResult deployRegion(ServerLevel level, BlockPos origin, QuantumCapsuleData data) {
        if (data == null || !data.hasContent()) {
            return new DeployResult(false, "Капсула пуста", 0, 0);
        }
        DecodedCapsule decoded = decode(data, level.registryAccess());
        if (decoded.isEmpty()) {
            return new DeployResult(false, "Не удалось распаковать содержимое капсулы", 0, 0);
        }

        int rotSteps = data.rotationSteps();
        List<BlockPos> obstructions = findDeployObstructions(level, origin, decoded, rotSteps);
        if (!obstructions.isEmpty()) {
            return new DeployResult(
                    false,
                    "Область высадки перекрыта (" + obstructions.size() + " бл. мешают)",
                    0,
                    obstructions.size());
        }

        Rotation mcRot = toMinecraftRotation(rotSteps);
        record PlacedEntry(BlockPos pos, BlockState state, @Nullable CompoundTag beTag) {}
        List<PlacedEntry> solidPass = new ArrayList<>();
        List<PlacedEntry> detailPass = new ArrayList<>();

        for (CapturedBlock b : decoded.blocks()) {
            int[] rot = QuantumCapsuleMath.rotateLocal(b.x(), b.y(), b.z(), decoded.sizeX(), decoded.sizeZ(), rotSteps);
            BlockPos target = origin.offset(rot[0], rot[1], rot[2]).immutable();
            BlockState rotatedState = b.state().rotate(mcRot);
            PlacedEntry entry = new PlacedEntry(target, rotatedState, b.blockEntityTag());
            if (rotatedState.isSolidRender()) {
                solidPass.add(entry);
            } else {
                detailPass.add(entry);
            }
        }

        int placeFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (PlacedEntry e : solidPass) {
            level.setBlock(e.pos(), e.state(), placeFlags);
        }
        for (PlacedEntry e : detailPass) {
            level.setBlock(e.pos(), e.state(), placeFlags);
        }

        HolderLookup.Provider registries = level.registryAccess();
        List<PlacedEntry> all = new ArrayList<>(solidPass.size() + detailPass.size());
        all.addAll(solidPass);
        all.addAll(detailPass);

        for (PlacedEntry e : all) {
            if (e.beTag() != null) {
                BlockEntity be = level.getBlockEntity(e.pos());
                if (be != null) {
                    CompoundTag copy = e.beTag().copy();
                    copy.remove("x");
                    copy.remove("y");
                    copy.remove("z");
                    be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, copy));
                    be.setChanged();
                }
            }
        }

        for (PlacedEntry e : all) {
            level.sendBlockUpdated(e.pos(), e.state(), e.state(), Block.UPDATE_ALL);
            level.updateNeighborsAt(e.pos(), e.state().getBlock(), null);
        }

        return new DeployResult(
                true,
                "Развёрнуто блоков: " + all.size() + " (поворот " + QuantumCapsuleMath.rotationDegrees(rotSteps) + "°)",
                all.size(),
                0);
    }

    /** Convenience helper for unit/client tests to pack synthetic blocks straight into a {@link QuantumCapsuleData}. */
    public static QuantumCapsuleData packForTesting(
            int sizeX, int sizeY, int sizeZ, List<CapturedBlock> blocks, int storedEnergy) {
        try {
            byte[] payload = encodeCompressed(sizeX, sizeY, sizeZ, blocks);
            Map<String, Integer> counts = new HashMap<>();
            int beCount = 0;
            for (CapturedBlock b : blocks) {
                if (b.blockEntityTag() != null) {
                    beCount++;
                }
                counts.merge(BuiltInRegistries.BLOCK.getKey(b.state().getBlock()).toString(), 1, Integer::sum);
            }
            return new QuantumCapsuleData(
                    true,
                    0,
                    storedEnergy,
                    sizeX,
                    sizeY,
                    sizeZ,
                    blocks.size(),
                    beCount,
                    buildSummary(counts),
                    payload,
                    false,
                    BlockPos.ZERO,
                    BlockPos.ZERO,
                    "");
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to pack test capsule", ex);
        }
    }

    public static DecodedCapsule decode(QuantumCapsuleData data, HolderLookup.Provider registries) {
        if (data == null || !data.hasContent()) {
            return DecodedCapsule.EMPTY;
        }
        int key = data.payloadHash();
        synchronized (DECODE_CACHE) {
            DecodedCapsule cached = DECODE_CACHE.get(key);
            if (cached != null && cached.blocks().size() == data.blockCount()) {
                return cached;
            }
        }
        DecodedCapsule decoded = decodeUncached(data.compressedPayload(), registries);
        if (!decoded.isEmpty()) {
            synchronized (DECODE_CACHE) {
                DECODE_CACHE.put(key, decoded);
            }
        }
        return decoded;
    }

    private static byte[] encodeCompressed(int sizeX, int sizeY, int sizeZ, List<CapturedBlock> blocks)
            throws IOException {
        CompoundTag root = new CompoundTag();
        root.putInt("v", 1);
        root.putInt("sx", sizeX);
        root.putInt("sy", sizeY);
        root.putInt("sz", sizeZ);

        Map<BlockState, Integer> paletteIndex = new LinkedHashMap<>();
        ListTag paletteTag = new ListTag();
        ListTag blocksTag = new ListTag();

        for (CapturedBlock b : blocks) {
            int pIdx =
                    paletteIndex.computeIfAbsent(
                            b.state(),
                            st -> {
                                int idx = paletteTag.size();
                                paletteTag.add(NbtUtils.writeBlockState(st));
                                return idx;
                            });
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", b.x());
            entry.putInt("y", b.y());
            entry.putInt("z", b.z());
            entry.putInt("p", pIdx);
            if (b.blockEntityTag() != null && !b.blockEntityTag().isEmpty()) {
                entry.put("be", b.blockEntityTag().copy());
            }
            blocksTag.add(entry);
        }

        root.put("palette", paletteTag);
        root.put("blocks", blocksTag);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        NbtIo.writeCompressed(root, baos);
        return baos.toByteArray();
    }

    private static DecodedCapsule decodeUncached(byte[] bytes, HolderLookup.Provider registries) {
        if (bytes == null || bytes.length == 0) {
            return DecodedCapsule.EMPTY;
        }
        try {
            CompoundTag root =
                    NbtIo.readCompressed(
                            new ByteArrayInputStream(bytes), NbtAccounter.create(MAX_UNCOMPRESSED_NBT_BYTES));
            int sx = root.getIntOr("sx", 0);
            int sy = root.getIntOr("sy", 0);
            int sz = root.getIntOr("sz", 0);
            if (sx <= 0 || sy <= 0 || sz <= 0) {
                return DecodedCapsule.EMPTY;
            }
            HolderGetter<Block> blockLookup = registries.lookupOrThrow(Registries.BLOCK);
            ListTag paletteTag = root.getListOrEmpty("palette");
            List<BlockState> palette = new ArrayList<>(paletteTag.size());
            for (int i = 0; i < paletteTag.size(); i++) {
                CompoundTag stTag = paletteTag.getCompoundOrEmpty(i);
                palette.add(NbtUtils.readBlockState(blockLookup, stTag));
            }
            ListTag blocksTag = root.getListOrEmpty("blocks");
            List<CapturedBlock> out = new ArrayList<>(blocksTag.size());
            for (int i = 0; i < blocksTag.size(); i++) {
                CompoundTag entry = blocksTag.getCompoundOrEmpty(i);
                int pIdx = entry.getIntOr("p", -1);
                if (pIdx < 0 || pIdx >= palette.size()) {
                    continue;
                }
                int x = entry.getIntOr("x", 0);
                int y = entry.getIntOr("y", 0);
                int z = entry.getIntOr("z", 0);
                CompoundTag beTag = entry.contains("be") ? entry.getCompoundOrEmpty("be").copy() : null;
                out.add(new CapturedBlock(x, y, z, palette.get(pIdx), beTag));
            }
            return new DecodedCapsule(sx, sy, sz, List.copyOf(out));
        } catch (IOException ex) {
            SimpleResourceNetwork.LOGGER.warn("Failed to decode Quantum Capsule payload", ex);
            return DecodedCapsule.EMPTY;
        }
    }

    /** Recursively inspects a BlockEntity's NBT so a filled Quantum Capsule can never be nested inside another one. */
    public static boolean containsNestedFilledCapsule(@Nullable Tag tag) {
        if (tag == null) {
            return false;
        }
        if (tag instanceof CompoundTag compound) {
            if (compound.contains(CAPSULE_COMP_ID)) {
                CompoundTag cData = compound.getCompoundOrEmpty(CAPSULE_COMP_ID);
                if (cData.getBooleanOr("filled", false)) {
                    return true;
                }
            }
            String id = compound.getStringOr("id", "");
            if (CAPSULE_ITEM_IDS.contains(id) && compound.contains("components")) {
                CompoundTag comps = compound.getCompoundOrEmpty("components");
                if (comps.contains(CAPSULE_COMP_ID)
                        && comps.getCompoundOrEmpty(CAPSULE_COMP_ID).getBooleanOr("filled", false)) {
                    return true;
                }
            }
            for (String key : compound.keySet()) {
                if (containsNestedFilledCapsule(compound.get(key))) {
                    return true;
                }
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                if (containsNestedFilledCapsule(list.get(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String buildSummary(Map<String, Integer> counts) {
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed());
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(3, sorted.size());
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                sb.append(';');
            }
            sb.append(sorted.get(i).getKey()).append('=').append(sorted.get(i).getValue());
        }
        return sb.toString();
    }
}
