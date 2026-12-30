package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.teleport.TeleportFeature;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Creative tab registry for Simple Resource Network. */
public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register(
                    "main",
                    () ->
                            CreativeModeTab.builder()
                                    .title(Component.translatable("itemGroup." + SimpleResourceNetwork.MODID))
                                    .icon(() -> new ItemStack(ModBlocks.CONTROLLER.get()))
                                    .displayItems(
                                            (params, output) -> {
                                                // Network Infrastructure Blocks
                                                output.accept(ModBlocks.CONTROLLER.get());
                                                output.accept(ModBlocks.CABLE.get());
                                                output.accept(ModBlocks.STORAGE_BUS.get());
                                                output.accept(ModBlocks.IMPORT_BUS.get());
                                                output.accept(ModBlocks.EXPORT_BUS.get());
                                                output.accept(ModBlocks.GRID.get());
                                                output.accept(ModBlocks.PATTERN_TERMINAL.get());
                                                output.accept(ModBlocks.CRAFTER.get());
                                                output.accept(ModBlocks.AUTOCRAFT_TERMINAL.get());
                                                output.accept(ModBlocks.INTERFACE.get());
                                                output.accept(GatewayFeature.ITEM.get());
                                                output.accept(AnchorFeature.ITEM.get());
                                                output.accept(SchematicFeature.PROJECTOR_ITEM.get());
                                                output.accept(ModBlocks.WIRELESS_TRANSCEIVER.get());
                                                output.accept(ModBlocks.DIMENSIONAL_TRANSCEIVER.get());
                                                output.accept(ModBlocks.PATTERN_STORAGE.get());
                                                output.accept(ModBlocks.STORAGE_DRAWER.get());
                                                output.accept(ModBlocks.CRAFTING_CABLE.get());
                                                output.accept(EntangledFeature.STORAGE_ITEM.get());
                                                output.accept(EntangledFeature.PROVIDER_ITEM.get());
                                                output.accept(EntangledFeature.CABLE_ITEM.get());
                                                output.accept(MonitorFeature.ITEM.get());
                                                output.accept(RedstoneFeature.ITEM.get());
                                                output.accept(SpawnControlFeature.SUPPRESSOR_ITEM.get());
                                                output.accept(SpawnControlFeature.MODULATOR_ITEM.get());
                                                output.accept(TeleportFeature.PAD_ITEM.get());
                                                output.accept(PotionFeature.ITEM.get());
                                                output.accept(AutomationFeature.TICK_ACCELERATOR_ITEM.get());
                                                output.accept(AutomationFeature.BLOCK_PLACER_ITEM.get());
                                                output.accept(AutomationFeature.BLOCK_BREAKER_ITEM.get());
                                                output.accept(QuarryFeature.ITEM.get());
                                                output.accept(GeneratorFeature.ITEM.get());
                                                output.accept(AntimatterFeature.ITEM.get());
                                                output.accept(DeconstructorFeature.ITEM.get());
                                                output.accept(AntimatterFeature.ANTIMATTER.get());
                                                output.accept(CreativeEnergyFeature.ITEM.get());
                                                output.accept(BulkStorageFeature.ITEM.get());
                                                output.accept(FluidFeature.DRAWER_ITEM.get());
                                                output.accept(FluidFeature.VAULT_ITEM.get());
                                                output.accept(GasFeature.DRAWER_ITEM.get());
                                                output.accept(GasFeature.VAULT_ITEM.get());
                                                output.accept(EnergyCellFeature.ITEM.get());
                                                output.accept(XpObeliskFeature.ITEM.get());
                                                output.accept(EssenceFeature.SOURCE_ITEM.get());
                                                output.accept(EssenceFeature.SOUL_ITEM.get());

                                                // Autonomous Logistic Pipes
                                                output.accept(PipeFeature.ITEM_PIPE_ITEM.get());
                                                output.accept(PipeFeature.FLUID_PIPE_ITEM.get());
                                                output.accept(PipeFeature.ENERGY_PIPE_ITEM.get());
                                                output.accept(PipeFeature.GAS_PIPE_ITEM.get());
                                                output.accept(PipeFeature.XP_PIPE_ITEM.get());
                                                output.accept(PipeFeature.SOURCE_PIPE_ITEM.get());
                                                output.accept(PipeFeature.SOUL_PIPE_ITEM.get());
                                                output.accept(PipeFeature.UNIVERSAL_ITEM.get());

                                                // Legacy upgrade IDs remain registered solely for old-save migration.

                                                // Patterns & Tools
                                                output.accept(ModItems.BLANK_PATTERN.get());
                                                output.accept(ModItems.CRAFTING_PATTERN.get());
                                                output.accept(ModItems.NETWORK_LINKER.get());
                                                output.accept(PipeFeature.WRENCH.get());
                                                output.accept(SchematicFeature.BLANK_BLUEPRINT.get());
                                                output.accept(SchematicFeature.BLUEPRINT.get());
                                                output.accept(CapsuleFeature.CAPSULE_SMALL.get().getDefaultInstance());
                                                output.accept(CapsuleFeature.CAPSULE_ITEM.get().getDefaultInstance());
                                                output.accept(CapsuleFeature.CAPSULE_LARGE.get().getDefaultInstance());
                                                output.accept(TeleportFeature.RETURN_ITEM.get().getDefaultInstance());

                                                // Wireless Terminal
                                                output.accept(ModItems.WIRELESS_TERMINAL.get().getDefaultInstance());
                                            })
                                    .build());
}
