package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Vanilla StructureTemplate and Create `.nbt` compatible encoder/decoder with strict Survival BlockEntity NBT
 * sanitization (only cosmetic sign/banner/name tags survive; inventories, loot tables, and command tags are stripped).
 */
public final class SchematicNbtCodec {
    private static final long MAX_UNCOMPRESSED_NBT_BYTES = 8L * 1024L * 1024L;

    private static final Set<String> SAFE_BE_KEYS =
            Set.of("front_text", "back_text", "is_waxed", "patterns", "banner_patterns", "CustomName", "color");

    private SchematicNbtCodec() {}

    /** Captures a world bounding box [pos1..pos2] into a vanilla/Create-compatible `.nbt` schematic. */
    public static SchematicContent captureRegion(ServerLevel level, BlockPos pos1, BlockPos pos2, boolean captureFluids)
            throws IOException {
        int minX = Math.min(pos1.getX(), pos2.getX());
        int minY = Math.min(pos1.getY(), pos2.getY());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int maxY = Math.max(pos1.getY(), pos2.getY());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());

        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        if (sizeX <= 0
                || sizeY <= 0
                || sizeZ <= 0
                || sizeX > SchematicLimits.MAX_CAPTURE_SIDE
                || sizeY > SchematicLimits.MAX_CAPTURE_SIDE
                || sizeZ > SchematicLimits.MAX_CAPTURE_SIDE
                || (long) sizeX * (long) sizeY * (long) sizeZ > SchematicLimits.MAX_CAPTURE_VOLUME) {
            throw new IllegalArgumentException(
                    "Область превышает лимит сканирования ("
                            + SchematicLimits.MAX_CAPTURE_SIDE
                            + " по оси / "
                            + SchematicLimits.MAX_CAPTURE_VOLUME
                            + " блоков)");
        }

        Map<BlockState, Integer> paletteIndex = new HashMap<>();
        List<BlockState> palette = new ArrayList<>();
        List<SchematicContent.BlockEntry> entries = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    cursor.set(minX + x, minY + y, minZ + z);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    if (!captureFluids && state.getBlock() instanceof LiquidBlock) {
                        continue;
                    }
                    if (SchematicMaterialMapper.isIgnorable(state)) {
                        continue;
                    }
                    int idx =
                            paletteIndex.computeIfAbsent(
                                    state,
                                    s -> {
                                        palette.add(s);
                                        return palette.size() - 1;
                                    });
                    CompoundTag safeBe = null;
                    BlockEntity be = level.getBlockEntity(cursor);
                    if (be != null) {
                        safeBe = sanitizeBlockEntityNbt(be.saveWithoutMetadata(level.registryAccess()));
                    }
                    entries.add(new SchematicContent.BlockEntry(x, y, z, idx, safeBe));
                }
            }
        }

        byte[] compressed = encodeCompressed(sizeX, sizeY, sizeZ, palette, entries);
        if (compressed.length > SchematicLimits.MAX_FILE_BYTES) {
            throw new IllegalArgumentException(
                    "Схема превышает максимальный размер файла (" + (SchematicLimits.MAX_FILE_BYTES / 1024) + " КБ)");
        }
        String hash = sha256Hex(compressed);
        return new SchematicContent(sizeX, sizeY, sizeZ, palette, entries, compressed, hash);
    }

    /** Encodes raw structure lists into a compressed vanilla/Create StructureTemplate `.nbt` byte array. */
    public static byte[] encodeCompressed(
            int sizeX, int sizeY, int sizeZ, List<BlockState> palette, List<SchematicContent.BlockEntry> entries)
            throws IOException {
        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());

        ListTag sizeTag = new ListTag();
        sizeTag.add(IntTag.valueOf(sizeX));
        sizeTag.add(IntTag.valueOf(sizeY));
        sizeTag.add(IntTag.valueOf(sizeZ));
        root.put("size", sizeTag);

        ListTag paletteTag = new ListTag();
        for (BlockState state : palette) {
            paletteTag.add(NbtUtils.writeBlockState(state));
        }
        root.put("palette", paletteTag);

        ListTag blocksTag = new ListTag();
        for (SchematicContent.BlockEntry entry : entries) {
            CompoundTag blockTag = new CompoundTag();
            ListTag posTag = new ListTag();
            posTag.add(IntTag.valueOf(entry.x()));
            posTag.add(IntTag.valueOf(entry.y()));
            posTag.add(IntTag.valueOf(entry.z()));
            blockTag.put("pos", posTag);
            blockTag.putInt("state", entry.paletteIndex());
            if (entry.safeNbt() != null && !entry.safeNbt().isEmpty()) {
                blockTag.put("nbt", entry.safeNbt().copy());
            }
            blocksTag.add(blockTag);
        }
        root.put("blocks", blocksTag);
        root.put("entities", new ListTag());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(root, out);
        return out.toByteArray();
    }

    /** Parses a compressed vanilla/Create `.nbt` schematic into {@link SchematicContent}. */
    public static SchematicContent parse(byte[] compressedBytes, HolderLookup.Provider registries) throws IOException {
        if (compressedBytes == null || compressedBytes.length == 0) {
            throw new IllegalArgumentException("Пустой файл чертежа");
        }
        if (compressedBytes.length > SchematicLimits.MAX_FILE_BYTES) {
            throw new IllegalArgumentException(
                    "Файл чертежа превышает лимит " + (SchematicLimits.MAX_FILE_BYTES / 1024) + " КБ");
        }
        CompoundTag root =
                NbtIo.readCompressed(
                        new ByteArrayInputStream(compressedBytes), NbtAccounter.create(MAX_UNCOMPRESSED_NBT_BYTES));
        ListTag sizeTag = root.getListOrEmpty("size");
        if (sizeTag.size() < 3) {
            throw new IllegalArgumentException("В .nbt отсутствует корректный тег size");
        }
        int sizeX = sizeTag.getIntOr(0, 0);
        int sizeY = sizeTag.getIntOr(1, 0);
        int sizeZ = sizeTag.getIntOr(2, 0);
        if (sizeX <= 0
                || sizeY <= 0
                || sizeZ <= 0
                || sizeX > SchematicLimits.MAX_CAPTURE_SIDE
                || sizeY > SchematicLimits.MAX_CAPTURE_SIDE
                || sizeZ > SchematicLimits.MAX_CAPTURE_SIDE
                || (long) sizeX * (long) sizeY * (long) sizeZ > SchematicLimits.MAX_CAPTURE_VOLUME) {
            throw new IllegalArgumentException(
                    "Габариты чертежа (" + sizeX + "×" + sizeY + "×" + sizeZ + ") вне допустимых пределов");
        }

        HolderLookup<Block> blockLookup = registries.lookupOrThrow(Registries.BLOCK);
        ListTag paletteTag = root.getListOrEmpty("palette");
        if (paletteTag.isEmpty()) {
            ListTag multiPalettes = root.getListOrEmpty("palettes");
            if (!multiPalettes.isEmpty()) {
                paletteTag = multiPalettes.getListOrEmpty(0);
            }
        }
        List<BlockState> palette = new ArrayList<>(paletteTag.size());
        for (int i = 0; i < paletteTag.size(); i++) {
            CompoundTag stateTag = paletteTag.getCompoundOrEmpty(i);
            BlockState parsed =
                    stateTag.isEmpty()
                            ? Blocks.AIR.defaultBlockState()
                            : NbtUtils.readBlockState(blockLookup, stateTag);
            palette.add(parsed);
        }

        ListTag blocksTag = root.getListOrEmpty("blocks");
        List<SchematicContent.BlockEntry> entries = new ArrayList<>(blocksTag.size());
        for (int i = 0; i < blocksTag.size(); i++) {
            CompoundTag blockTag = blocksTag.getCompoundOrEmpty(i);
            ListTag posTag = blockTag.getListOrEmpty("pos");
            if (posTag.size() < 3) {
                continue;
            }
            int x = posTag.getIntOr(0, -1);
            int y = posTag.getIntOr(1, -1);
            int z = posTag.getIntOr(2, -1);
            int stateIdx = blockTag.getIntOr("state", -1);
            if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
                continue;
            }
            if (stateIdx < 0 || stateIdx >= palette.size()) {
                continue;
            }
            BlockState state = palette.get(stateIdx);
            if (state.isAir()) {
                continue;
            }
            CompoundTag rawBe = blockTag.getCompoundOrEmpty("nbt");
            CompoundTag safeBe = rawBe.isEmpty() ? null : sanitizeBlockEntityNbt(rawBe);
            entries.add(new SchematicContent.BlockEntry(x, y, z, stateIdx, safeBe));
        }

        String hash = sha256Hex(compressedBytes);
        return new SchematicContent(sizeX, sizeY, sizeZ, palette, entries, compressedBytes, hash);
    }

    /** Keeps strictly whitelisted cosmetic BlockEntity tags (sign text, banner patterns, custom name). */
    public static @Nullable CompoundTag sanitizeBlockEntityNbt(@Nullable CompoundTag raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        CompoundTag clean = new CompoundTag();
        for (String key : SAFE_BE_KEYS) {
            if (raw.contains(key)) {
                var tag = raw.get(key);
                if (tag != null) {
                    clean.put(key, tag.copy());
                }
            }
        }
        return clean.isEmpty() ? null : clean;
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes)).toLowerCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static boolean isValidSha256(@Nullable String hash) {
        if (hash == null || hash.length() != 64) {
            return false;
        }
        for (int i = 0; i < 64; i++) {
            char c = hash.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    /**
     * Produces a safe local schematic base name (without `.nbt`) supporting Latin, Cyrillic, digits, spaces, _ and -.
     */
    public static String sanitizeFileName(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.toLowerCase(Locale.ROOT).endsWith(".nbt")) {
            trimmed = trimmed.substring(0, trimmed.length() - 4).trim();
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < trimmed.length() && out.length() < 48; i++) {
            char c = trimmed.charAt(i);
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '-') {
                out.append(c);
            }
        }
        return out.toString().trim();
    }
}
