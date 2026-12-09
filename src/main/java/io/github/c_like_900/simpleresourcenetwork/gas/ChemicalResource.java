package io.github.c_like_900.simpleresourcenetwork.gas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable chemical/gas resource identifier (Mekanism-compatible without a compile-time dependency). Resolves live
 * display names and tint colors from Mekanism when installed, with clean Russian fallbacks for standalone worlds.
 */
public record ChemicalResource(Identifier id) {
    public static final Identifier EMPTY_ID = Identifier.fromNamespaceAndPath("mekanism", "empty");
    public static final ChemicalResource EMPTY = new ChemicalResource(EMPTY_ID);

    public record CatalogEntry(Identifier id, String displayName, int tintColor) {}

    private static final Map<Identifier, CatalogEntry> BUILTIN_CATALOG = buildBuiltinCatalog();

    public static final Codec<ChemicalResource> OPTIONAL_CODEC =
            Identifier.CODEC.xmap(ChemicalResource::of, ChemicalResource::id);

    public static final Codec<ChemicalResource> CODEC =
            OPTIONAL_CODEC.validate(
                    resource ->
                            resource.isEmpty()
                                    ? DataResult.error(() -> "Chemical resource cannot be empty")
                                    : DataResult.success(resource));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChemicalResource> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(OPTIONAL_CODEC);

    public ChemicalResource {
        id = id == null ? EMPTY_ID : id;
    }

    public static ChemicalResource of(Identifier id) {
        if (id == null || EMPTY_ID.equals(id)) {
            return EMPTY;
        }
        return new ChemicalResource(id);
    }

    public static ChemicalResource of(String idString) {
        if (idString == null || idString.isBlank()) {
            return EMPTY;
        }
        Identifier parsed = Identifier.tryParse(idString.trim());
        return parsed == null ? EMPTY : of(parsed);
    }

    public boolean isEmpty() {
        return EMPTY_ID.equals(id);
    }

    public String namespace() {
        return id.getNamespace();
    }

    public Component getHoverName() {
        if (isEmpty()) {
            return Component.literal("Пусто");
        }
        Component live = MekanismChemicalBridge.getDisplayName(id);
        if (live != null) {
            return live;
        }
        CatalogEntry entry = BUILTIN_CATALOG.get(id);
        if (entry != null) {
            return Component.literal(entry.displayName());
        }
        return Component.literal(humanizePath(id.getPath()));
    }

    public int getTintColor() {
        if (isEmpty()) {
            return 0xFF4EC79A;
        }
        int liveTint = MekanismChemicalBridge.getTintColor(id);
        if (liveTint != 0) {
            return ensureOpaque(liveTint);
        }
        CatalogEntry entry = BUILTIN_CATALOG.get(id);
        if (entry != null) {
            return ensureOpaque(entry.tintColor());
        }
        return deterministicColor(id.toString());
    }

    /** Returns live Mekanism chemicals when loaded, merged with built-in Mekanism defaults for standalone selection. */
    public static List<CatalogEntry> catalogEntries() {
        Map<Identifier, CatalogEntry> merged = new LinkedHashMap<>();
        for (CatalogEntry live : MekanismChemicalBridge.listRegisteredChemicals()) {
            if (live != null && live.id() != null && !EMPTY_ID.equals(live.id())) {
                merged.put(live.id(), live);
            }
        }
        for (CatalogEntry builtin : BUILTIN_CATALOG.values()) {
            merged.putIfAbsent(builtin.id(), builtin);
        }
        return List.copyOf(new ArrayList<>(merged.values()));
    }

    private static Map<Identifier, CatalogEntry> buildBuiltinCatalog() {
        Map<Identifier, CatalogEntry> map = new LinkedHashMap<>();
        registerBuiltin(map, "hydrogen", "Водород", 0xFFE8F4FF);
        registerBuiltin(map, "oxygen", "Кислород", 0xFF7CD3F7);
        registerBuiltin(map, "water_vapor", "Водяной пар", 0xFFCBDCE6);
        registerBuiltin(map, "chlorine", "Хлор", 0xFFCFE86B);
        registerBuiltin(map, "sulfur_dioxide", "Диоксид серы", 0xFFD9C97A);
        registerBuiltin(map, "sulfur_trioxide", "Триоксид серы", 0xFFC7A95A);
        registerBuiltin(map, "sulfuric_acid", "Серная кислота", 0xFFE2BE44);
        registerBuiltin(map, "hydrogen_chloride", "Хлороводород", 0xFFA4DB93);
        registerBuiltin(map, "hydrofluoric_acid", "Плавиковая кислота", 0xFFB8E26B);
        registerBuiltin(map, "uranium_oxide", "Оксид урана", 0xFFC9D957);
        registerBuiltin(map, "uranium_hexafluoride", "Гексафторид урана", 0xFF8BD85F);
        registerBuiltin(map, "ethene", "Этилен", 0xFFE6DCEB);
        registerBuiltin(map, "sodium", "Натрий", 0xFFE5E6D3);
        registerBuiltin(map, "superheated_sodium", "Перегретый натрий", 0xFFD96945);
        registerBuiltin(map, "brine", "Рассол", 0xFFF2DF8D);
        registerBuiltin(map, "lithium", "Литий", 0xFFD8B04C);
        registerBuiltin(map, "osmium", "Осмий", 0xFF5A809C);
        registerBuiltin(map, "fissile_fuel", "Делящееся топливо", 0xFF53A864);
        registerBuiltin(map, "nuclear_waste", "Ядерные отходы", 0xFF5B6D2E);
        registerBuiltin(map, "spent_nuclear_waste", "Отработанные ядерные отходы", 0xFF3E4A24);
        registerBuiltin(map, "plutonium", "Плутоний", 0xFF38C9A4);
        registerBuiltin(map, "polonium", "Полоний", 0xFF3CB39A);
        registerBuiltin(map, "antimatter", "Антиматерия (газ)", 0xFFD06EFF);
        registerBuiltin(map, "deuterium", "Дейтерий", 0xFFE86C6C);
        registerBuiltin(map, "tritium", "Тритий", 0xFF52D188);
        registerBuiltin(map, "fusion_fuel", "Термоядерное топливо", 0xFFCF58D4);
        registerBuiltin(map, "steam", "Пар", 0xFFD2E2EA);
        return Collections.unmodifiableMap(map);
    }

    private static void registerBuiltin(Map<Identifier, CatalogEntry> map, String path, String name, int tint) {
        Identifier id = Identifier.fromNamespaceAndPath("mekanism", path);
        map.put(id, new CatalogEntry(id, name, tint));
    }

    private static String humanizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "Газ";
        }
        String[] parts = path.split("[_/\\-]+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.isEmpty() ? path : sb.toString();
    }

    private static int deterministicColor(String key) {
        int hash = key.hashCode();
        int r = 96 + ((hash >>> 16) & 0x7F);
        int g = 112 + ((hash >>> 8) & 0x7F);
        int b = 96 + (hash & 0x7F);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int ensureOpaque(int argb) {
        return (argb & 0xFF000000) == 0 ? (0xFF000000 | argb) : argb;
    }
}
