package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterOpeningData;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPackets;
import io.github.c_like_900.simpleresourcenetwork.filter.ItemAttribute;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalSearch;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;
import java.util.UUID;

/** Server integration checks for semantic ItemAttributes, nested negated FilterGroups, persistence, and menus. */
final class FilterSystemChecks {
    private final ServerLevel level;
    private int checks;

    private FilterSystemChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new FilterSystemChecks(level);
        suite.semanticAttributes();
        suite.negatedGroupMatching();
        suite.controllerPersistence();
        suite.menuAndGridOpenFlow();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Filter system check failed: " + message);
        }
    }

    private void semanticAttributes() {
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack steak = new ItemStack(Items.COOKED_BEEF);
        ItemStack coal = new ItemStack(Items.COAL);
        ItemStack stone = new ItemStack(Items.STONE);
        ItemStack potion = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
        ItemStack renamed = new ItemStack(Items.IRON_INGOT);
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Special Ingot"));
        ItemStack enchantedSword = sword.copy();
        var enchantments = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        enchantedSword.enchant(enchantments.getOrThrow(Enchantments.SHARPNESS), 3);

        check(ItemAttribute.TOOL.matches(pickaxe, level), "pickaxe matches TOOL");
        check(!ItemAttribute.BLOCK.matches(pickaxe, level), "pickaxe is not BLOCK");
        check(ItemAttribute.NON_BLOCK.matches(pickaxe, level), "pickaxe matches NON_BLOCK");
        check(ItemAttribute.DAMAGEABLE.matches(pickaxe, level), "pickaxe matches DAMAGEABLE");
        check(ItemAttribute.ENCHANTABLE.matches(pickaxe, level), "pickaxe matches ENCHANTABLE");
        check(
                ItemAttribute.SWORD.matches(sword, level) && ItemAttribute.WEAPON.matches(sword, level),
                "sword matches SWORD/WEAPON");
        check(ItemAttribute.FOOD.matches(steak, level), "steak matches FOOD");
        check(ItemAttribute.FUEL.matches(coal, level), "coal matches FUEL");
        check(!ItemAttribute.FUEL.matches(stone, level), "stone is not FUEL");
        check(
                ItemAttribute.BLOCK.matches(stone, level) && ItemAttribute.STACKABLE.matches(stone, level),
                "stone matches BLOCK+STACKABLE");
        check(
                ItemAttribute.POTION.matches(potion, level) && ItemAttribute.UNSTACKABLE.matches(potion, level),
                "potion matches POTION+UNSTACKABLE");
        check(ItemAttribute.RENAMED.matches(renamed, level), "renamed iron matches RENAMED");
        check(ItemAttribute.ENCHANTED.matches(enchantedSword, level), "sharpness sword matches ENCHANTED");
        check(!ItemAttribute.ENCHANTED.matches(sword, level), "plain sword is not ENCHANTED");
    }

    private void negatedGroupMatching() {
        var notGemsAndSwords =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Без драгоценностей и мечей",
                        "minecraft:iron_ingot",
                        0,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ATTRIBUTE, "non_block", false)),
                                        new TerminalFilter.FilterNode.Group(
                                                new TerminalFilter.FilterGroup(
                                                        false,
                                                        true,
                                                        List.of(
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        new TerminalFilter.Rule(
                                                                                TerminalFilter.RuleType.ATTRIBUTE,
                                                                                "sword",
                                                                                false)),
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        new TerminalFilter.Rule(
                                                                                TerminalFilter.RuleType.TAG,
                                                                                "c:gems",
                                                                                false))))))));

        check(notGemsAndSwords.matches(new ItemStack(Items.IRON_INGOT), level), "NOT(sword OR gems) allows iron ingot");
        check(!notGemsAndSwords.matches(new ItemStack(Items.DIAMOND), level), "NOT(sword OR gems) excludes diamond");
        check(
                !notGemsAndSwords.matches(new ItemStack(Items.IRON_SWORD), level),
                "NOT(sword OR gems) excludes iron sword");
        check(!notGemsAndSwords.matches(new ItemStack(Items.STONE), level), "top-level non_block excludes stone block");
    }

    private void controllerPersistence() {
        BlockPos pos = new BlockPos(2_400, 120, 2_400);
        level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        ControllerBlockEntity controller = (ControllerBlockEntity) level.getBlockEntity(pos);
        var filter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Топливо без угля",
                        "minecraft:charcoal",
                        0,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ATTRIBUTE, "fuel", false)),
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ITEM, "minecraft:coal", true)))));
        controller.setTerminalFilters(List.of(filter));

        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        controller.saveWithId(output);
        CompoundTag saved = output.buildResult();

        BlockPos reloadPos = pos.east(2);
        level.setBlock(reloadPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        ControllerBlockEntity reloaded = (ControllerBlockEntity) level.getBlockEntity(reloadPos);
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));

        check(reloaded.getTerminalFilters().equals(List.of(filter)), "controller NBT round-trips nested FilterGroup");
        check(
                reloaded.getTerminalFilters().getFirst().matches(new ItemStack(Items.OAK_PLANKS), level)
                        && !reloaded.getTerminalFilters().getFirst().matches(new ItemStack(Items.COAL), level),
                "reloaded controller filter evaluates FUEL AND NOT coal accurately");

        // Opening data round-trip check
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        var snapshot = new FilterPackets.Snapshot(1, "test/ctrl", 1, List.of(filter), "");
        FilterOpeningData.write(buf, snapshot);
        TerminalFilterState clientState = new TerminalFilterState();
        FilterOpeningData.read(buf, clientState);
        check(clientState.filters().equals(List.of(filter)), "FilterOpeningData preserves expression over wire");
    }

    private void menuAndGridOpenFlow() {
        BlockPos ctrlPos = new BlockPos(2_420, 120, 2_420);
        BlockPos gridPos = ctrlPos.east();
        level.setBlock(ctrlPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(gridPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(gridPos, ModBlocks.GRID.get().defaultBlockState(), 3);
        ControllerBlockEntity controller = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        GridBlockEntity grid = (GridBlockEntity) level.getBlockEntity(gridPos);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());

        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "filter_tester"));
        player.setPos(gridPos.getX() + 0.5, gridPos.getY() + 1.0, gridPos.getZ() + 0.5);

        GridMenu gridMenu = new GridMenu(11, player.getInventory(), grid);
        player.containerMenu = gridMenu;
        check(
                gridMenu.clickMenuButton(player, GridMenu.OPEN_FILTERS_BUTTON),
                "GridMenu accepts OPEN_FILTERS_BUTTON click");

        var exprFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Еда",
                        "minecraft:apple",
                        0,
                        new TerminalFilter.FilterGroup(
                                false,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ATTRIBUTE, "food", false)))));
        FilterManagerMenu filterMenu = new FilterManagerMenu(12, player.getInventory(), controller);
        player.containerMenu = filterMenu;
        filterMenu.handleEdit(
                player,
                new FilterPackets.Edit(
                        12, controller.getFilterRevision(), FilterPackets.Edit.UPSERT, exprFilter.id(), exprFilter, 0));
        check(
                controller.getTerminalFilters().stream()
                        .anyMatch(f -> f.id().equals(exprFilter.id()) && f.expression().isPresent()),
                "FilterManagerMenu persists ATTRIBUTE + FilterGroup edit to controller");

        // Wildcard * tag/item rule + server validation + live ItemStack search
        var wildcardFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Стержни*",
                        "minecraft:stick",
                        1,
                        new TerminalFilter.FilterGroup(
                                false,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "*rod*", false)),
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ITEM, "*_rod", false)))));
        check(
                wildcardFilter.matches(new ItemStack(Items.STICK), level)
                        && wildcardFilter.matches(new ItemStack(Items.END_ROD), level)
                        && !wildcardFilter.matches(new ItemStack(Items.STONE), level),
                "wildcard rule matches live sticks via #*rod* tag and end_rod via *_rod id");
        check(
                TerminalSearch.matches(new ItemStack(Items.STICK), "#*rod")
                        && TerminalSearch.matches(new ItemStack(Items.BLAZE_ROD), "#*rod")
                        && TerminalSearch.matches(new ItemStack(Items.END_ROD), "*rod")
                        && TerminalSearch.matches(new ItemStack(ModBlocks.CABLE.get()), "@simple*"),
                "TerminalSearch handles live ItemStack #*rod, *rod, and @mod*");
        filterMenu.handleEdit(
                player,
                new FilterPackets.Edit(
                        12,
                        controller.getFilterRevision(),
                        FilterPackets.Edit.UPSERT,
                        wildcardFilter.id(),
                        wildcardFilter,
                        1));
        check(
                controller.getTerminalFilters().stream().anyMatch(f -> f.id().equals(wildcardFilter.id())),
                "FilterManagerMenu validates and persists wildcard rule with *");
        player.containerMenu = player.inventoryMenu;
    }
}
