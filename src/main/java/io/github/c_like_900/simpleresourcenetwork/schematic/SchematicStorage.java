package io.github.c_like_900.simpleresourcenetwork.schematic;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Dual-side schematic file manager:
 *
 * <ul>
 *   <li><b>Client local folder:</b> {@code <gameDir>/schematics/*.nbt} (directly compatible with Create / vanilla).
 *   <li><b>Server world cache:</b> {@code <world>/data/srn_schematics/<sha256>.nbt} with in-memory LRU cache.
 * </ul>
 */
public final class SchematicStorage {
    public record LocalFileEntry(String baseName, long sizeBytes, long lastModifiedMs) {}

    private static final int CACHE_LIMIT = 64;

    private static final Map<String, SchematicContent> SERVER_CACHE =
            Collections.synchronizedMap(
                    new LinkedHashMap<>(CACHE_LIMIT, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, SchematicContent> eldest) {
                            return size() > CACHE_LIMIT;
                        }
                    });

    private static final Map<String, SchematicContent> CLIENT_CACHE =
            Collections.synchronizedMap(
                    new LinkedHashMap<>(CACHE_LIMIT, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, SchematicContent> eldest) {
                            return size() > CACHE_LIMIT;
                        }
                    });

    private SchematicStorage() {}

    // =========================================================================
    // Client local <gameDir>/schematics/ folder
    // =========================================================================

    public static Path localSchematicsDir() {
        return FMLPaths.GAMEDIR.get().resolve("schematics");
    }

    public static List<LocalFileEntry> listLocalSchematics() {
        Path dir = localSchematicsDir();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<LocalFileEntry> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".nbt"))
                    .forEach(
                            path -> {
                                try {
                                    String raw = path.getFileName().toString();
                                    String base = raw.substring(0, raw.length() - 4);
                                    long size = Files.size(path);
                                    long mtime = Files.getLastModifiedTime(path).toMillis();
                                    if (size > 0 && size <= SchematicLimits.MAX_FILE_BYTES) {
                                        entries.add(new LocalFileEntry(base, size, mtime));
                                    }
                                } catch (IOException ignored) {
                                    // Skip unreadable file entry.
                                }
                            });
        } catch (IOException e) {
            SimpleResourceNetwork.LOGGER.warn("Failed to scan local schematics folder: {}", e.getMessage());
        }
        entries.sort(Comparator.comparingLong(LocalFileEntry::lastModifiedMs).reversed());
        return entries;
    }

    public static boolean localSchematicExists(String rawName) {
        String safe = SchematicNbtCodec.sanitizeFileName(rawName);
        if (safe.isEmpty()) {
            return false;
        }
        Path file = localSchematicsDir().resolve(safe + ".nbt");
        return Files.isRegularFile(file);
    }

    public static Path saveLocalSchematic(String rawName, byte[] compressedBytes) throws IOException {
        String safe = SchematicNbtCodec.sanitizeFileName(rawName);
        if (safe.isEmpty()) {
            throw new IllegalArgumentException("Некорректное имя файла чертежа");
        }
        if (compressedBytes == null
                || compressedBytes.length == 0
                || compressedBytes.length > SchematicLimits.MAX_FILE_BYTES) {
            throw new IllegalArgumentException("Некорректный размер файла чертежа");
        }
        Path dir = localSchematicsDir();
        Files.createDirectories(dir);
        Path target = dir.resolve(safe + ".nbt").normalize();
        if (!target.startsWith(dir.normalize())) {
            throw new SecurityException("Path traversal rejected");
        }
        Files.write(target, compressedBytes);
        return target;
    }

    public static byte @Nullable [] readLocalSchematic(String rawName) throws IOException {
        String safe = SchematicNbtCodec.sanitizeFileName(rawName);
        if (safe.isEmpty()) {
            return null;
        }
        Path dir = localSchematicsDir().normalize();
        Path target = dir.resolve(safe + ".nbt").normalize();
        if (!target.startsWith(dir) || !Files.isRegularFile(target)) {
            return null;
        }
        long size = Files.size(target);
        if (size <= 0L || size > SchematicLimits.MAX_FILE_BYTES) {
            throw new IllegalArgumentException(
                    "Файл превышает лимит " + (SchematicLimits.MAX_FILE_BYTES / 1024) + " КБ");
        }
        return Files.readAllBytes(target);
    }

    public static boolean deleteLocalSchematic(String rawName) {
        String safe = SchematicNbtCodec.sanitizeFileName(rawName);
        if (safe.isEmpty()) {
            return false;
        }
        Path dir = localSchematicsDir().normalize();
        Path target = dir.resolve(safe + ".nbt").normalize();
        if (!target.startsWith(dir)) {
            return false;
        }
        try {
            return Files.deleteIfExists(target);
        } catch (IOException ignored) {
            return false;
        }
    }

    // =========================================================================
    // Server world data/srn_schematics/<sha256>.nbt content-addressed store
    // =========================================================================

    public static Path serverCacheDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("srn_schematics");
    }

    public static boolean hasServerSchematic(MinecraftServer server, String sha256) {
        if (!SchematicNbtCodec.isValidSha256(sha256)) {
            return false;
        }
        if (SERVER_CACHE.containsKey(sha256)) {
            return true;
        }
        Path file = serverCacheDir(server).resolve(sha256 + ".nbt");
        return Files.isRegularFile(file);
    }

    public static SchematicContent saveServerSchematic(
            MinecraftServer server, byte[] compressedBytes, HolderLookup.Provider registries) throws IOException {
        SchematicContent parsed = SchematicNbtCodec.parse(compressedBytes, registries);
        Path dir = serverCacheDir(server);
        Files.createDirectories(dir);
        Path target = dir.resolve(parsed.sha256() + ".nbt");
        if (!Files.isRegularFile(target)) {
            Files.write(target, compressedBytes);
        }
        SERVER_CACHE.put(parsed.sha256(), parsed);
        return parsed;
    }

    public static @Nullable SchematicContent loadServerSchematic(
            MinecraftServer server, String sha256, HolderLookup.Provider registries) {
        if (server == null || !SchematicNbtCodec.isValidSha256(sha256)) {
            return null;
        }
        SchematicContent cached = SERVER_CACHE.get(sha256);
        if (cached != null) {
            return cached;
        }
        Path file = serverCacheDir(server).resolve(sha256 + ".nbt");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            SchematicContent parsed = SchematicNbtCodec.parse(bytes, registries);
            SERVER_CACHE.put(sha256, parsed);
            return parsed;
        } catch (Exception e) {
            SimpleResourceNetwork.LOGGER.warn("Failed to load schematic {}: {}", sha256, e.getMessage());
            return null;
        }
    }

    public static byte @Nullable [] readServerSchematicBytes(MinecraftServer server, String sha256) {
        if (server == null || !SchematicNbtCodec.isValidSha256(sha256)) {
            return null;
        }
        SchematicContent cached = SERVER_CACHE.get(sha256);
        if (cached != null) {
            return cached.compressedNbt();
        }
        Path file = serverCacheDir(server).resolve(sha256 + ".nbt");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException ignored) {
            return null;
        }
    }

    // =========================================================================
    // Client in-memory parsed cache (for 3D Hologram rendering)
    // =========================================================================

    public static @Nullable SchematicContent getClientCached(String sha256) {
        return SchematicNbtCodec.isValidSha256(sha256) ? CLIENT_CACHE.get(sha256) : null;
    }

    public static void putClientCached(SchematicContent content) {
        if (content != null && SchematicNbtCodec.isValidSha256(content.sha256())) {
            CLIENT_CACHE.put(content.sha256(), content);
        }
    }

    public static void clearCaches() {
        SERVER_CACHE.clear();
        CLIENT_CACHE.clear();
    }
}
