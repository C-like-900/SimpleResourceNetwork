package io.github.c_like_900.simpleresourcenetwork.gas;

import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import java.util.List;

/** Pure regression checks for GasFormat, ChemicalResource, GasDrawerData, and GasVaultData codecs. */
public final class GasFormatTest {
    private static int checks;

    public static void main(String[] args) {
        check(GasFormat.formatAmount(0).equals("0 mB"), "zero formats as 0 mB");
        check(GasFormat.formatAmount(500).equals("500 mB"), "sub-bucket formats in mB");
        check(GasFormat.formatAmount(1_000).equals("1 B"), "exact bucket formats cleanly");
        check(GasFormat.formatAmount(64_000).equals("64 B"), "64 buckets format cleanly");
        check(GasFormat.formatAmount(2_500).equals("2.5 B"), "fractional bucket keeps one decimal");
        check(GasFormat.formatAmount(1_500_000).equals("1.5 kB"), "kilobuckets format cleanly");
        check(GasFormat.formatAmount(2_000_000_000L).equals("2 MB"), "megabuckets format cleanly");
        check(GasFormat.formatAmount(3_500_000_000_000L).equals("3.5 GB"), "gigabuckets format cleanly");
        check(GasFormat.compactCellAmount(750).equals("750m"), "compact sub-bucket");
        check(GasFormat.compactCellAmount(32_000).equals("32B"), "compact buckets");
        check(GasFormat.compactCellAmount(4_000_000).equals("4kB"), "compact kilobuckets");
        check(GasFormat.compactCellAmount(2_000_000_000L).equals("2MB"), "compact megabuckets");
        check(GasFormat.fill(0, 1000) == 0f, "empty fill is 0");
        check(GasFormat.fill(500, 1000) == 0.5f, "half fill is 0.5");
        check(GasFormat.fill(5000, 1000) == 1f, "over-capacity clamps to 1");

        ChemicalResource hydrogen = ChemicalResource.of("mekanism:hydrogen");
        ChemicalResource oxygen = ChemicalResource.of(Identifier.fromNamespaceAndPath("mekanism", "oxygen"));
        check(!hydrogen.isEmpty() && hydrogen.namespace().equals("mekanism"), "parsed hydrogen resource");
        check(ChemicalResource.EMPTY.isEmpty(), "EMPTY chemical is empty");
        check(ChemicalResource.of("mekanism:empty").isEmpty(), "mekanism:empty normalizes to EMPTY");
        check(hydrogen.getHoverName().getString().equals("Водород"), "builtin Russian name for hydrogen");
        check((hydrogen.getTintColor() & 0xFF000000) != 0, "hydrogen tint is opaque");
        check(!ChemicalResource.catalogEntries().isEmpty(), "builtin gas catalog is populated");

        GasDrawerData drawerData = new GasDrawerData(hydrogen, 64_000L, true);
        var drawerJson = GasDrawerData.CODEC.encodeStart(JsonOps.INSTANCE, drawerData).getOrThrow();
        check(
                GasDrawerData.CODEC.parse(JsonOps.INSTANCE, drawerJson).getOrThrow().equals(drawerData),
                "GasDrawerData JSON codec round-trips");

        GasVaultData vaultData =
                new GasVaultData(
                        List.of(
                                new GasVaultData.Cell(0, hydrogen, 32_000L),
                                new GasVaultData.Cell(5, oxygen, 128_000L)));
        var vaultJson = GasVaultData.CODEC.encodeStart(JsonOps.INSTANCE, vaultData).getOrThrow();
        check(
                GasVaultData.CODEC.parse(JsonOps.INSTANCE, vaultJson).getOrThrow().equals(vaultData)
                        && vaultData.getTotalStoredMb() == 160_000L,
                "GasVaultData JSON codec round-trips and sums total");

        System.out.println("GasFormat: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("GasFormatTest: " + message);
        }
    }
}
