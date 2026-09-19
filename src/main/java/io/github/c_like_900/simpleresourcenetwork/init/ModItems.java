package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry for all Simple Resource Network items.
 */
public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);

    // Block Items
    public static final DeferredItem<BlockItem> CONTROLLER = ITEMS.registerSimpleBlockItem(ModBlocks.CONTROLLER);
    public static final DeferredItem<BlockItem> CABLE = ITEMS.registerSimpleBlockItem(ModBlocks.CABLE);
    public static final DeferredItem<BlockItem> STORAGE_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.STORAGE_BUS);
    public static final DeferredItem<BlockItem> IMPORT_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.IMPORT_BUS);
    public static final DeferredItem<BlockItem> EXPORT_BUS = ITEMS.registerSimpleBlockItem(ModBlocks.EXPORT_BUS);
    public static final DeferredItem<BlockItem> GRID = ITEMS.registerSimpleBlockItem(ModBlocks.GRID);
    public static final DeferredItem<BlockItem> CRAFTING_GRID = ITEMS.registerSimpleBlockItem(ModBlocks.CRAFTING_GRID);

    // Global Upgrades (Tier 1-5)
    public static final DeferredItem<UpgradeItem> UPGRADE_IRON = ITEMS.registerItem(
            "upgrade_iron",
            props -> new UpgradeItem(UpgradeItem.Tier.IRON, props)
    );

    public static final DeferredItem<UpgradeItem> UPGRADE_GOLD = ITEMS.registerItem(
            "upgrade_gold",
            props -> new UpgradeItem(UpgradeItem.Tier.GOLD, props)
    );

    public static final DeferredItem<UpgradeItem> UPGRADE_DIAMOND = ITEMS.registerItem(
            "upgrade_diamond",
            props -> new UpgradeItem(UpgradeItem.Tier.DIAMOND, props)
    );

    public static final DeferredItem<UpgradeItem> UPGRADE_NETHERITE = ITEMS.registerItem(
            "upgrade_netherite",
            props -> new UpgradeItem(UpgradeItem.Tier.NETHERITE, props)
    );

    public static final DeferredItem<UpgradeItem> UPGRADE_END = ITEMS.registerItem(
            "upgrade_end",
            props -> new UpgradeItem(UpgradeItem.Tier.END, props)
    );
}
