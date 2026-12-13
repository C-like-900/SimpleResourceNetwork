package io.github.c_like_900.simpleresourcenetwork.ponder;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client-only registry mapping ponderable blocks and items to their ordered 3D animated Ponder scenes and catalog
 * categories. Lazily initialized once all deferred blocks/items are registered.
 */
public final class PonderRegistry {
    public record CatalogGroup(String title, int accentColor, List<Item> items) {}

    private static final Map<Item, List<PonderScene>> SCENES_BY_ITEM = new LinkedHashMap<>();
    private static final List<CatalogGroup> CATALOG_GROUPS = new ArrayList<>();
    private static boolean initialized;

    private PonderRegistry() {}

    public static void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        SCENES_BY_ITEM.clear();
        CATALOG_GROUPS.clear();
        PonderInfraScenes.register();
        PonderAutocraftScenes.register();
        PonderStorageScenes.register();
    }

    /** Registers a scene under one or more related blocks/items (first item is its primary display subject). */
    public static void register(PonderScene scene, ItemLike... subjects) {
        for (ItemLike subject : subjects) {
            Item item = subject.asItem();
            SCENES_BY_ITEM.computeIfAbsent(item, ignored -> new ArrayList<>()).add(scene);
        }
    }

    /** Registers a catalog section shown in PonderIndexScreen. */
    public static void registerGroup(String title, int accentColor, ItemLike... items) {
        List<Item> list = new ArrayList<>(items.length);
        for (ItemLike itemLike : items) {
            list.add(itemLike.asItem());
        }
        CATALOG_GROUPS.add(new CatalogGroup(title, accentColor, List.copyOf(list)));
    }

    public static boolean hasScenes(Item item) {
        ensureInitialized();
        List<PonderScene> list = SCENES_BY_ITEM.get(item);
        return list != null && !list.isEmpty();
    }

    public static boolean hasScenes(ItemStack stack) {
        return !stack.isEmpty() && hasScenes(stack.getItem());
    }

    public static List<PonderScene> scenesFor(Item item) {
        ensureInitialized();
        return List.copyOf(SCENES_BY_ITEM.getOrDefault(item, List.of()));
    }

    public static List<CatalogGroup> catalogGroups() {
        ensureInitialized();
        return List.copyOf(CATALOG_GROUPS);
    }

    public static int totalUniqueSceneCount() {
        ensureInitialized();
        return (int) SCENES_BY_ITEM.values().stream().flatMap(List::stream).map(PonderScene::id).distinct().count();
    }
}
