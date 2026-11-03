package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.BlankPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.ControllerBlockItem;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayBlockItem;

import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry for all Simple Resource Network items. */
public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);

    // Block Items
    public static final DeferredItem<BlockItem> CONTROLLER =
            ITEMS.registerItem(
                    "controller",
                    props -> new ControllerBlockItem(ModBlocks.CONTROLLER.get(), props.useBlockDescriptionPrefix()));
    public static final DeferredItem<BlockItem> CABLE = ITEMS.registerSimpleBlockItem(ModBlocks.CABLE);
    public static final DeferredItem<BlockItem> STORAGE_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.STORAGE_BUS);
    public static final DeferredItem<BlockItem> IMPORT_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.IMPORT_BUS);
    public static final DeferredItem<BlockItem> EXPORT_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.EXPORT_BUS);
    public static final DeferredItem<BlockItem> GRID = ITEMS.registerSimpleBlockItem(ModBlocks.GRID);
    public static final DeferredItem<BlockItem> PATTERN_TERMINAL =
            ITEMS.registerSimpleBlockItem(ModBlocks.PATTERN_TERMINAL);
    public static final DeferredItem<BlockItem> CRAFTER = ITEMS.registerSimpleBlockItem(ModBlocks.CRAFTER);
    public static final DeferredItem<BlockItem> AUTOCRAFT_TERMINAL =
            ITEMS.registerSimpleBlockItem(ModBlocks.AUTOCRAFT_TERMINAL);
    public static final DeferredItem<BlockItem> INTERFACE = ITEMS.registerSimpleBlockItem(ModBlocks.INTERFACE);
    public static final DeferredItem<BlockItem> WIRELESS_TRANSCEIVER =
            ITEMS.registerItem(
                    "wireless_transceiver",
                    props ->
                            new RelayBlockItem(
                                    ModBlocks.WIRELESS_TRANSCEIVER.get(), props.useBlockDescriptionPrefix()));
    public static final DeferredItem<BlockItem> DIMENSIONAL_TRANSCEIVER =
            ITEMS.registerItem(
                    "dimensional_transceiver",
                    props ->
                            new RelayBlockItem(
                                    ModBlocks.DIMENSIONAL_TRANSCEIVER.get(), props.useBlockDescriptionPrefix()));
    public static final DeferredItem<BlockItem> PATTERN_STORAGE =
            ITEMS.registerSimpleBlockItem(ModBlocks.PATTERN_STORAGE);
    public static final DeferredItem<BlockItem> STORAGE_DRAWER =
            ITEMS.registerSimpleBlockItem(ModBlocks.STORAGE_DRAWER);
    public static final DeferredItem<BlockItem> CRAFTING_CABLE =
            ITEMS.registerSimpleBlockItem(ModBlocks.CRAFTING_CABLE);

    // Tools
    public static final DeferredItem<NetworkLinkerItem> NETWORK_LINKER =
            ITEMS.registerItem("network_linker", NetworkLinkerItem::new);

    // Global Upgrades (Tier 1-5)
    public static final DeferredItem<UpgradeItem> UPGRADE_IRON =
            ITEMS.registerItem("upgrade_iron", props -> new UpgradeItem(UpgradeItem.Tier.IRON, props));

    public static final DeferredItem<UpgradeItem> UPGRADE_GOLD =
            ITEMS.registerItem("upgrade_gold", props -> new UpgradeItem(UpgradeItem.Tier.GOLD, props));

    public static final DeferredItem<UpgradeItem> UPGRADE_DIAMOND =
            ITEMS.registerItem("upgrade_diamond", props -> new UpgradeItem(UpgradeItem.Tier.DIAMOND, props));

    public static final DeferredItem<UpgradeItem> UPGRADE_NETHERITE =
            ITEMS.registerItem("upgrade_netherite", props -> new UpgradeItem(UpgradeItem.Tier.NETHERITE, props));

    public static final DeferredItem<UpgradeItem> UPGRADE_END =
            ITEMS.registerItem("upgrade_end", props -> new UpgradeItem(UpgradeItem.Tier.END, props));

    // Autocrafting Patterns
    public static final DeferredItem<BlankPatternItem> BLANK_PATTERN =
            ITEMS.registerItem("blank_pattern", BlankPatternItem::new);

    public static final DeferredItem<CraftingPatternItem> CRAFTING_PATTERN =
            ITEMS.registerItem("crafting_pattern", CraftingPatternItem::new);

    // Wireless Terminal
    public static final DeferredItem<WirelessTerminalItem> WIRELESS_TERMINAL =
            ITEMS.registerItem("wireless_terminal", WirelessTerminalItem::new);
}
