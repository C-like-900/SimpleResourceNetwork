package io.github.c_like_900.simpleresourcenetwork.compat.jei;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.client.BlockBreakerScreen;
import io.github.c_like_900.simpleresourcenetwork.automation.client.BlockPlacerScreen;
import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.client.AutocraftTerminalScreen;
import io.github.c_like_900.simpleresourcenetwork.client.ExportBusScreen;
import io.github.c_like_900.simpleresourcenetwork.client.GridScreen;
import io.github.c_like_900.simpleresourcenetwork.client.ImportBusScreen;
import io.github.c_like_900.simpleresourcenetwork.client.PatternTerminalScreen;
import io.github.c_like_900.simpleresourcenetwork.client.StorageBusScreen;
import io.github.c_like_900.simpleresourcenetwork.client.gui.BusFilterUi;
import io.github.c_like_900.simpleresourcenetwork.client.gui.TerminalFilterSidebar;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.ExportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ImportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.StorageBusMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.UniversalFilterBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;
import io.github.c_like_900.simpleresourcenetwork.network.payload.BusFilterClickPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.JeiTransferPatternPayload;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannel;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannelConfig;
import io.github.c_like_900.simpleresourcenetwork.pipe.client.PipeEndpointScreen;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserMath;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.potion.client.PotionDiffuserScreen;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.client.SpatialQuarryScreen;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.teleport.TeleportFeature;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Full JEI 26.2 integration plugin for Simple Resource Network. Loaded strictly by JEI via {@link JeiPlugin} — zero
 * hard runtime dependency when JEI is not installed.
 *
 * <ul>
 *   <li>Universal {@code +} recipe transfer into Pattern Terminal (both 3x3 crafting and processing with items/fluids)
 *   <li>Ghost ingredient drag-and-drop (items &amp; fluids) into Buses, Pipes, Potion Diffuser, Placer, Breaker, Quarry
 *   <li>GUI exclusion zones for TerminalFilterSidebar and WirelessTerminalTabs
 *   <li>Informational cards for signature SRN machines &amp; hiding legacy migration-only upgrade items
 * </ul>
 */
@JeiPlugin
public final class SrnJeiPlugin implements IModPlugin {
    private static final Identifier UID = Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "jei_plugin");
    private static final int WIRELESS_TABS_WIDTH = 24;

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addUniversalRecipeTransferHandler(new PatternTerminalTransferHandler());
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // 1. GUI Exclusion Areas so JEI never covers our Filter Sidebar or Wireless Mode Tabs
        registration.addGuiContainerHandler(
                GridScreen.class,
                new IGuiContainerHandler<>() {
                    @Override
                    public List<Rect2i> getGuiExtraAreas(GridScreen screen) {
                        List<Rect2i> areas = new ArrayList<>(2);
                        areas.add(
                                new Rect2i(
                                        screen.getLeftPos() - TerminalFilterSidebar.BOOKMARK_WIDTH,
                                        screen.getTopPos() + 4,
                                        TerminalFilterSidebar.BOOKMARK_WIDTH + 2,
                                        screen.getImageHeight() - 8));
                        if (screen.getMenu().isWireless()) {
                            areas.add(
                                    new Rect2i(
                                            screen.getLeftPos() + screen.getImageWidth(),
                                            screen.getTopPos(),
                                            WIRELESS_TABS_WIDTH,
                                            screen.getImageHeight()));
                        }
                        return areas;
                    }
                });

        registration.addGuiContainerHandler(
                PatternTerminalScreen.class,
                new IGuiContainerHandler<>() {
                    @Override
                    public List<Rect2i> getGuiExtraAreas(PatternTerminalScreen screen) {
                        if (!screen.getMenu().isWireless()) {
                            return List.of();
                        }
                        return List.of(
                                new Rect2i(
                                        screen.getLeftPos() + screen.getImageWidth(),
                                        screen.getTopPos(),
                                        WIRELESS_TABS_WIDTH,
                                        screen.getImageHeight()));
                    }
                });

        registration.addGuiContainerHandler(
                AutocraftTerminalScreen.class,
                new IGuiContainerHandler<>() {
                    @Override
                    public List<Rect2i> getGuiExtraAreas(AutocraftTerminalScreen screen) {
                        if (!screen.getMenu().isWireless()) {
                            return List.of();
                        }
                        return List.of(
                                new Rect2i(
                                        screen.getLeftPos() + screen.getImageWidth(),
                                        screen.getTopPos(),
                                        WIRELESS_TABS_WIDTH,
                                        screen.getImageHeight()));
                    }
                });

        // 2. Ghost Ingredient Drag & Drop Handlers (Items & Fluids) across all filter-bearing SRN screens
        registration.addGhostIngredientHandler(
                ImportBusScreen.class, new UniversalBusGhostHandler<>(ImportBusMenu.FILTER_ROW_Y));
        registration.addGhostIngredientHandler(
                ExportBusScreen.class, new UniversalBusGhostHandler<>(ExportBusMenu.FILTER_ROW_Y));
        registration.addGhostIngredientHandler(
                StorageBusScreen.class, new UniversalBusGhostHandler<>(StorageBusMenu.FILTER_ROW_Y));
        registration.addGhostIngredientHandler(PipeEndpointScreen.class, new PipeGhostHandler());
        registration.addGhostIngredientHandler(PotionDiffuserScreen.class, new PotionDiffuserGhostHandler());
        registration.addGhostIngredientHandler(BlockPlacerScreen.class, new BlockPlacerGhostHandler());
        registration.addGhostIngredientHandler(BlockBreakerScreen.class, new BlockBreakerGhostHandler());
        registration.addGhostIngredientHandler(SpatialQuarryScreen.class, new SpatialQuarryGhostHandler());
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addIngredientInfo(
                ModBlocks.CONTROLLER.get(),
                Component.literal(
                        "Сердце сети Simple Resource Network. Хранит FE, управляет Древом развития, телеметрией"
                                + " ресурсов и 2D/3D Схемой сети."));
        registration.addIngredientInfo(
                ModItems.NETWORK_LINKER.get(),
                Component.literal(
                        "Связывает 2 ретранслятора (ПКМ -> ПКМ) и Квантовые плиты 1:1. Ctrl+ПКМ по ретранслятору"
                                + " запоминает его для 1-клик полевого подключения Проектора материи и Квантового"
                                + " бура."));
        registration.addIngredientInfo(
                SchematicFeature.PROJECTOR_ITEM.get(),
                Component.literal(
                        "Материализует чертежи .nbt (включая 3D-тайлинг) прямо из хранилищ сети. Подключается кабелем"
                                + " или в 1 клик Сетевым связывателем с запомненным ретранслятором."));
        registration.addIngredientInfo(
                QuarryFeature.ITEM.get(),
                Component.literal(
                        "Добывает руды и блоки прямо в сеть. В режиме «Чистая добыча» замещает добытые руды камнем"
                                + " или глубинным сланцем без дыр в мире. Поддерживает полевую связь (Ctrl+ПКМ по"
                                + " ретранслятору)."));
        registration.addIngredientInfo(
                TeleportFeature.PAD_ITEM.get(),
                Component.literal(
                        "Свяжите две плиты 1:1 Инструментом связывания и встаньте на плиту на 2 секунды для"
                                + " мгновенного переноса за FE сети."));
        registration.addIngredientInfo(
                TeleportFeature.RETURN_ITEM.get(),
                Component.literal(
                        "Shift+ПКМ по Квантовой плите привязывает точку возврата и заряжает предмет от сети (до 200k"
                                + " FE). Удерживайте ПКМ 2 секунды из любого мира, чтобы вернуться домой."));
        registration.addIngredientInfo(
                PotionFeature.ITEM.get(),
                Component.literal(
                        "Раздаёт до 4 эффектов зелий в радиусе 16..48 бл., забирая зелья из сети с ×6 длительностью и"
                                + " возвращая пустые пузырьки обратно. Нулевой расход при отсутствии целей."));
        registration.addIngredientInfo(
                AutomationFeature.TICK_ACCELERATOR_ITEM.get(),
                Component.literal(
                        "Ускоряет рост культур и работу механизмов перед соплом до ×8 за FE/т. Встроена защита от"
                                + " саморазгона."));
        registration.addIngredientInfo(
                AutomationFeature.BLOCK_BREAKER_ITEM.get(),
                Component.literal(
                        "Добывает блок перед соплом прямо в хранилище сети. Поддерживает режим «Только зрелые"
                                + " культуры» (не трогает недозревшие растения и цветущий аметист), Шёлковое касание и"
                                + " Удачу II."));
        registration.addIngredientInfo(
                RedstoneFeature.ITEM.get(),
                Component.literal(
                        "Логический маяк сети: следит за запасами, FE, крафтом, игроками рядом, а также работает как"
                                + " беспроводной редстоун-мост (Радио-передатчик / Радио-приёмник с логикой И/ИЛИ)."));
        registration.addIngredientInfo(
                SpawnControlFeature.MODULATOR_ITEM.get(),
                Component.literal(
                        "Примыкает к ванильному рассаднику монстров и модифицирует спавн (скорость, стая, без ИИ с"
                                + " сохранением физики, ослабление до 1❤, тихий спавн) за расходники из сети."));
        registration.addIngredientInfo(
                DeconstructorFeature.ITEM.get(),
                Component.literal("Разбирает ненужные предметы обратно на ингредиенты с КПД 25..50% напрямую в сеть."));
        registration.addIngredientInfo(
                CapsuleFeature.CAPSULE_ITEM.get(),
                Component.literal(
                        "Зажмите ПКМ по блоку и протяните рамку в пространстве, затем Shift+ПКМ — постройка целиком"
                                + " перенесётся в капсулу. Удерживайте [W] в инвентаре для 3D-предпросмотра."));
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        // Hide migration-only legacy upgrade tokens from the JEI item list to keep catalog clean
        List<ItemStack> legacy =
                List.of(
                        new ItemStack(ModItems.UPGRADE_IRON.get()),
                        new ItemStack(ModItems.UPGRADE_GOLD.get()),
                        new ItemStack(ModItems.UPGRADE_DIAMOND.get()),
                        new ItemStack(ModItems.UPGRADE_NETHERITE.get()),
                        new ItemStack(ModItems.UPGRADE_END.get()));
        runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, legacy);
    }

    // =========================================================================
    // Universal Recipe Transfer (+) for Pattern Terminal (Crafting & Processing)
    // =========================================================================

    private static final class PatternTerminalTransferHandler
            implements IUniversalRecipeTransferHandler<PatternTerminalMenu> {
        @Override
        public Class<? extends PatternTerminalMenu> getContainerClass() {
            return PatternTerminalMenu.class;
        }

        @Override
        public Optional<MenuType<PatternTerminalMenu>> getMenuType() {
            return Optional.of(ModMenuTypes.PATTERN_TERMINAL_MENU.get());
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(
                PatternTerminalMenu menu,
                Object recipe,
                IRecipeSlotsView recipeSlots,
                Player player,
                boolean maxTransfer,
                boolean doTransfer) {
            boolean isCrafting = isCraftingRecipe(recipe);
            List<IRecipeSlotView> inputSlots = recipeSlots.getSlotViews(RecipeIngredientRole.INPUT);
            List<IRecipeSlotView> outputSlots = recipeSlots.getSlotViews(RecipeIngredientRole.OUTPUT);

            List<ItemStack> inputItems = new ArrayList<>();
            List<ItemStack> outputItems = new ArrayList<>();
            List<PatternResourceEntry> inputResources = new ArrayList<>();
            List<PatternResourceEntry> outputResources = new ArrayList<>();

            if (isCrafting) {
                for (int i = 0; i < Math.min(9, inputSlots.size()); i++) {
                    ItemStack displayed = extractDisplayedItem(inputSlots.get(i));
                    inputItems.add(displayed.isEmpty() ? ItemStack.EMPTY : displayed.copyWithCount(1));
                }
            } else {
                for (IRecipeSlotView slot : inputSlots) {
                    ItemStack item = extractDisplayedItem(slot);
                    if (!item.isEmpty()) {
                        mergeItem(inputItems, item);
                    } else {
                        PatternResourceEntry fluid = extractDisplayedFluid(slot);
                        if (fluid != null) {
                            mergeResource(inputResources, fluid);
                        }
                    }
                }
                for (IRecipeSlotView slot : outputSlots) {
                    ItemStack item = extractDisplayedItem(slot);
                    if (!item.isEmpty()) {
                        mergeItem(outputItems, item);
                    } else {
                        PatternResourceEntry fluid = extractDisplayedFluid(slot);
                        if (fluid != null) {
                            mergeResource(outputResources, fluid);
                        }
                    }
                }
            }

            if (inputItems.stream().allMatch(ItemStack::isEmpty) && inputResources.isEmpty()) {
                return null;
            }
            if (doTransfer) {
                ClientPacketDistributor.sendToServer(
                        new JeiTransferPatternPayload(
                                menu.containerId,
                                !isCrafting,
                                inputItems,
                                outputItems,
                                inputResources,
                                outputResources));
            }
            return null;
        }

        private static boolean isCraftingRecipe(Object recipe) {
            if (recipe instanceof CraftingRecipe) {
                return true;
            }
            return recipe instanceof RecipeHolder<?> holder && holder.value() instanceof CraftingRecipe;
        }

        private static ItemStack extractDisplayedItem(IRecipeSlotView slot) {
            Optional<ItemStack> shown = slot.getDisplayedItemStack();
            if (shown.isPresent() && !shown.get().isEmpty()) {
                return shown.get().copy();
            }
            return slot.getItemStacks()
                    .filter(s -> !s.isEmpty())
                    .findFirst()
                    .map(ItemStack::copy)
                    .orElse(ItemStack.EMPTY);
        }

        private static @Nullable PatternResourceEntry extractDisplayedFluid(IRecipeSlotView slot) {
            Optional<FluidStack> shown = slot.getDisplayedIngredient(NeoForgeTypes.FLUID_STACK);
            FluidStack fs =
                    shown.filter(f -> !f.isEmpty())
                            .orElseGet(
                                    () ->
                                            slot.getIngredients(NeoForgeTypes.FLUID_STACK)
                                                    .filter(f -> !f.isEmpty())
                                                    .findFirst()
                                                    .orElse(FluidStack.EMPTY));
            if (fs.isEmpty() || fs.getFluid() == Fluids.EMPTY) {
                return null;
            }
            return PatternResourceEntry.ofFluid(fs.getFluid(), Math.max(1L, fs.getAmount()));
        }

        private static void mergeItem(List<ItemStack> target, ItemStack add) {
            for (ItemStack existing : target) {
                if (ItemStack.isSameItemSameComponents(existing, add)) {
                    existing.setCount(Math.min(64 * 16, existing.getCount() + add.getCount()));
                    return;
                }
            }
            if (target.size() < JeiTransferPatternPayload.MAX_ITEMS) {
                target.add(add.copy());
            }
        }

        private static void mergeResource(List<PatternResourceEntry> target, PatternResourceEntry add) {
            for (int i = 0; i < target.size(); i++) {
                PatternResourceEntry existing = target.get(i);
                if (existing.sameType(add)) {
                    target.set(i, existing.withAmount(existing.amount() + add.amount()));
                    return;
                }
            }
            if (target.size() < JeiTransferPatternPayload.MAX_RESOURCES) {
                target.add(add);
            }
        }
    }

    // =========================================================================
    // Ghost Ingredient Drag & Drop Handlers
    // =========================================================================

    private static final class UniversalBusGhostHandler<
                    M extends net.minecraft.world.inventory.AbstractContainerMenu & UniversalFilterBusMenu,
                    S extends AbstractContainerScreen<M>>
            implements IGhostIngredientHandler<S> {
        private final int filterRowY;

        UniversalBusGhostHandler(int filterRowY) {
            this.filterRowY = filterRowY;
        }

        @Override
        public <I> List<Target<I>> getTargetsTyped(S screen, ITypedIngredient<I> ingredient, boolean doStart) {
            BusFilterEntry resolved = toBusFilterEntry(ingredient);
            if (resolved == null || resolved.isEmpty()) {
                return List.of();
            }
            List<Target<I>> targets = new ArrayList<>(UniversalBusFilter.SLOTS);
            int baseX = screen.getLeftPos() + BusFilterUi.SLOT_X_OFFSET;
            int baseY = screen.getTopPos() + filterRowY;
            for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
                final int slot = i;
                Rect2i rect = new Rect2i(baseX + slot * BusFilterUi.SLOT_SIZE, baseY, 18, 18);
                targets.add(
                        new Target<>() {
                            @Override
                            public Rect2i getArea() {
                                return rect;
                            }

                            @Override
                            public void accept(I value) {
                                ClientPacketDistributor.sendToServer(
                                        new BusFilterClickPayload(
                                                screen.getMenu().menuContainerId(),
                                                slot,
                                                BusFilterClickPayload.ACTION_SET_EXACT,
                                                resolved));
                            }
                        });
            }
            return targets;
        }

        @Override
        public void onComplete() {}

        private static @Nullable BusFilterEntry toBusFilterEntry(ITypedIngredient<?> ingredient) {
            Optional<ItemStack> item = ingredient.getItemStack();
            if (item.isPresent() && !item.get().isEmpty()) {
                return BusFilterEntry.ofItem(item.get());
            }
            Optional<FluidStack> fluid = ingredient.getIngredient(NeoForgeTypes.FLUID_STACK);
            if (fluid.isPresent() && !fluid.get().isEmpty() && fluid.get().getFluid() != Fluids.EMPTY) {
                Identifier id = BuiltInRegistries.FLUID.getKey(fluid.get().getFluid());
                return BusFilterEntry.ofFluid(id);
            }
            return null;
        }
    }

    private static final class PipeGhostHandler implements IGhostIngredientHandler<PipeEndpointScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(
                PipeEndpointScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            PipeChannel ch = screen.getSelectedChannel();
            if (!ch.supportsFilter()) {
                return List.of();
            }
            ItemStack itemSample = ItemStack.EMPTY;
            String fluidId = "";
            if (ch == PipeChannel.ITEM) {
                Optional<ItemStack> opt = ingredient.getItemStack();
                if (opt.isEmpty() || opt.get().isEmpty()) {
                    return List.of();
                }
                itemSample = opt.get().copyWithCount(1);
            } else if (ch == PipeChannel.FLUID) {
                Optional<FluidStack> opt = ingredient.getIngredient(NeoForgeTypes.FLUID_STACK);
                if (opt.isEmpty() || opt.get().isEmpty() || opt.get().getFluid() == Fluids.EMPTY) {
                    return List.of();
                }
                fluidId = BuiltInRegistries.FLUID.getKey(opt.get().getFluid()).toString();
            } else {
                return List.of();
            }

            final ItemStack finalItem = itemSample;
            final String finalFluidId = fluidId;
            List<Target<I>> targets = new ArrayList<>(PipeChannelConfig.FILTER_SLOTS);
            int y = screen.getFilterSlotY();
            for (int i = 0; i < PipeChannelConfig.FILTER_SLOTS; i++) {
                final int slot = i;
                Rect2i rect = new Rect2i(screen.getFilterSlotX(slot), y, 18, 18);
                targets.add(
                        new Target<>() {
                            @Override
                            public Rect2i getArea() {
                                return rect;
                            }

                            @Override
                            public void accept(I value) {
                                screen.applyJeiGhostFilter(slot, finalItem, finalFluidId);
                            }
                        });
            }
            return targets;
        }

        @Override
        public void onComplete() {}
    }

    private static final class PotionDiffuserGhostHandler implements IGhostIngredientHandler<PotionDiffuserScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(
                PotionDiffuserScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            Optional<ItemStack> opt = ingredient.getItemStack();
            if (opt.isEmpty() || opt.get().isEmpty()) {
                return List.of();
            }
            PotionContents pc = opt.get().get(DataComponents.POTION_CONTENTS);
            if (pc == null || !pc.hasEffects()) {
                return List.of();
            }
            ItemStack sample = opt.get().copyWithCount(1);
            List<Target<I>> targets = new ArrayList<>(PotionDiffuserMath.CHANNEL_COUNT);
            int x = screen.getFilterSlotX();
            for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
                final int slot = i;
                Rect2i rect = new Rect2i(x, screen.getFilterSlotY(slot), 240, 18);
                targets.add(
                        new Target<>() {
                            @Override
                            public Rect2i getArea() {
                                return rect;
                            }

                            @Override
                            public void accept(I value) {
                                screen.assignFilterSlot(slot, sample);
                            }
                        });
            }
            return targets;
        }

        @Override
        public void onComplete() {}
    }

    private static final class BlockPlacerGhostHandler implements IGhostIngredientHandler<BlockPlacerScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(
                BlockPlacerScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            Optional<ItemStack> opt = ingredient.getItemStack();
            if (opt.isEmpty() || opt.get().isEmpty() || !(opt.get().getItem() instanceof BlockItem)) {
                return List.of();
            }
            ItemStack sample = opt.get().copyWithCount(1);
            Rect2i rect = new Rect2i(screen.getFilterSlotX(), screen.getFilterSlotY(), 220, 18);
            return List.of(
                    new Target<>() {
                        @Override
                        public Rect2i getArea() {
                            return rect;
                        }

                        @Override
                        public void accept(I value) {
                            screen.assignFilterSlot(sample);
                        }
                    });
        }

        @Override
        public void onComplete() {}
    }

    private static final class BlockBreakerGhostHandler implements IGhostIngredientHandler<BlockBreakerScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(
                BlockBreakerScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            Optional<ItemStack> opt = ingredient.getItemStack();
            if (opt.isEmpty() || opt.get().isEmpty()) {
                return List.of();
            }
            ItemStack sample = opt.get().copyWithCount(1);
            Rect2i rect = new Rect2i(screen.getFilterSlotX(), screen.getFilterSlotY(), 236, 18);
            return List.of(
                    new Target<>() {
                        @Override
                        public Rect2i getArea() {
                            return rect;
                        }

                        @Override
                        public void accept(I value) {
                            screen.assignFilterSlot(sample);
                        }
                    });
        }

        @Override
        public void onComplete() {}
    }

    private static final class SpatialQuarryGhostHandler implements IGhostIngredientHandler<SpatialQuarryScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(
                SpatialQuarryScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            Optional<ItemStack> opt = ingredient.getItemStack();
            if (opt.isEmpty() || opt.get().isEmpty()) {
                return List.of();
            }
            ItemStack sample = opt.get().copyWithCount(1);
            Rect2i rect = new Rect2i(screen.getFilterSlotX(), screen.getFilterSlotY(), 248, 18);
            return List.of(
                    new Target<>() {
                        @Override
                        public Rect2i getArea() {
                            return rect;
                        }

                        @Override
                        public void accept(I value) {
                            screen.assignFilterSlot(sample);
                        }
                    });
        }

        @Override
        public void onComplete() {}
    }
}
