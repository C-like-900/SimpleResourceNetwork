package io.github.c_like_900.simpleresourcenetwork.ponder;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.client.QuantumCapsulePreviewScreen;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.payload.OpenWirelessTerminalPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import org.lwjgl.glfw.GLFW;

/**
 * Registers the 3D Ponder PictureInPicture renderer, configurable Ponder keybind (default [W]), Create-style "Hold [W]
 * to Ponder" item tooltips with live charge-up bar across all inventories/JEI/GridScreen, and triggers PonderScreen
 * once held for ~0.45s.
 */
public final class PonderClientHooks {
    private static final int HOLD_TICKS_REQUIRED = 9;
    private static final int BAR_SEGMENTS = 10;

    private static final KeyMapping.Category PONDER_CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "ponder"));

    private static KeyMapping ponderKey;
    private static KeyMapping openWirelessTerminalKey;
    private static long clientTick;
    private static Item hoveredPonderItem;
    private static ItemStack hoveredCapsuleStack = ItemStack.EMPTY;
    private static long lastHoverTick = -100;
    private static Item chargingItem;
    private static ItemStack chargingCapsuleStack = ItemStack.EMPTY;
    private static int holdTicks;

    private PonderClientHooks() {}

    public static void registerModListeners(IEventBus modEventBus) {
        modEventBus.addListener(PonderClientHooks::onRegisterPipRenderers);
        modEventBus.addListener(PonderClientHooks::onRegisterKeyMappings);
        NeoForge.EVENT_BUS.addListener(PonderClientHooks::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(PonderClientHooks::onClientTick);
    }

    private static void onRegisterPipRenderers(RegisterPictureInPictureRenderersEvent event) {
        event.register(PonderDioramaRenderState.class, PonderDioramaRenderer::new);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(PONDER_CATEGORY);
        ponderKey =
                new KeyMapping(
                        "key." + SimpleResourceNetwork.MODID + ".ponder",
                        InputConstants.Type.KEYSYM,
                        GLFW.GLFW_KEY_W,
                        PONDER_CATEGORY);
        event.register(ponderKey);
        openWirelessTerminalKey =
                new KeyMapping(
                        "key." + SimpleResourceNetwork.MODID + ".open_wireless_terminal",
                        InputConstants.Type.KEYSYM,
                        GLFW.GLFW_KEY_G,
                        PONDER_CATEGORY);
        event.register(openWirelessTerminalKey);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = mc.gui.screen();
        if (screen == null
                || screen instanceof PonderScreen
                || screen instanceof PonderIndexScreen
                || screen instanceof QuantumCapsulePreviewScreen) {
            return;
        }
        ItemStack stack = event.getItemStack();
        String keyLabel = ponderKey != null ? ponderKey.getTranslatedKeyMessage().getString() : "W";

        // Priority 1: Filled Quantum Capsule -> fullscreen GPU 3D content preview on [W] hold!
        if (QuantumCapsuleItem.isFilled(stack)) {
            hoveredCapsuleStack = stack.copy();
            hoveredPonderItem = null;
            lastHoverTick = clientTick;
            boolean chargingThis =
                    holdTicks > 0
                            && !chargingCapsuleStack.isEmpty()
                            && ItemStack.isSameItemSameComponents(chargingCapsuleStack, stack);
            if (chargingThis) {
                int filled =
                        Math.clamp(Math.round((float) holdTicks / HOLD_TICKS_REQUIRED * BAR_SEGMENTS), 0, BAR_SEGMENTS);
                String filledStr = "█".repeat(filled);
                String emptyStr = "░".repeat(BAR_SEGMENTS - filled);
                event.getToolTip()
                        .add(
                                Component.literal("3D-просмотр ")
                                        .withStyle(ChatFormatting.LIGHT_PURPLE)
                                        .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                                        .append(Component.literal(filledStr).withStyle(ChatFormatting.AQUA))
                                        .append(Component.literal(emptyStr).withStyle(ChatFormatting.DARK_GRAY))
                                        .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY)));
            } else {
                event.getToolTip()
                        .add(
                                Component.literal("Удерживайте ")
                                        .withStyle(ChatFormatting.DARK_GRAY)
                                        .append(
                                                Component.literal("[" + keyLabel + "]")
                                                        .withStyle(ChatFormatting.LIGHT_PURPLE))
                                        .append(
                                                Component.literal(" — 3D-предпросмотр содержимого")
                                                        .withStyle(ChatFormatting.GRAY)));
            }
            return;
        }

        if (!PonderRegistry.hasScenes(stack)) {
            return;
        }
        Item item = stack.getItem();
        hoveredPonderItem = item;
        hoveredCapsuleStack = ItemStack.EMPTY;
        lastHoverTick = clientTick;

        if (holdTicks > 0 && item == chargingItem && chargingCapsuleStack.isEmpty()) {
            int filled =
                    Math.clamp(Math.round((float) holdTicks / HOLD_TICKS_REQUIRED * BAR_SEGMENTS), 0, BAR_SEGMENTS);
            String filledStr = "█".repeat(filled);
            String emptyStr = "░".repeat(BAR_SEGMENTS - filled);
            event.getToolTip()
                    .add(
                            Component.literal("Размышление ")
                                    .withStyle(ChatFormatting.GRAY)
                                    .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                                    .append(Component.literal(filledStr).withStyle(ChatFormatting.AQUA))
                                    .append(Component.literal(emptyStr).withStyle(ChatFormatting.DARK_GRAY))
                                    .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY)));
        } else {
            event.getToolTip()
                    .add(
                            Component.literal("Удерживайте ")
                                    .withStyle(ChatFormatting.DARK_GRAY)
                                    .append(Component.literal("[" + keyLabel + "]").withStyle(ChatFormatting.AQUA))
                                    .append(
                                            Component.literal(", чтобы размышлять")
                                                    .withStyle(ChatFormatting.DARK_GRAY)));
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        clientTick++;
        Minecraft mc = Minecraft.getInstance();
        Screen screen = mc.gui.screen();
        if (screen == null) {
            if (openWirelessTerminalKey != null) {
                while (openWirelessTerminalKey.consumeClick()) {
                    if (mc.player != null && mc.level != null && !mc.player.isSpectator() && hasWirelessTerminal(mc)) {
                        ClientPacketDistributor.sendToServer(OpenWirelessTerminalPayload.INSTANCE);
                    }
                }
            }
            resetHold();
            return;
        }
        if (screen instanceof PonderScreen
                || screen instanceof PonderIndexScreen
                || screen instanceof QuantumCapsulePreviewScreen
                || screen.getFocused() instanceof EditBox) {
            resetHold();
            return;
        }

        // Resolve hovered filled Quantum Capsule OR Ponder item from tooltip / active container slot
        ItemStack targetCapsule = ItemStack.EMPTY;
        Item target = null;
        if (!hoveredCapsuleStack.isEmpty() && clientTick - lastHoverTick <= 2) {
            targetCapsule = hoveredCapsuleStack;
        } else if (hoveredPonderItem != null && clientTick - lastHoverTick <= 2) {
            target = hoveredPonderItem;
        } else if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            var slot = containerScreen.getHoveredSlot();
            if (slot != null && slot.hasItem()) {
                if (QuantumCapsuleItem.isFilled(slot.getItem())) {
                    targetCapsule = slot.getItem().copy();
                } else if (PonderRegistry.hasScenes(slot.getItem())) {
                    target = slot.getItem().getItem();
                }
            }
        }

        if ((targetCapsule.isEmpty() && target == null) || !isPonderKeyHeld(mc)) {
            holdTicks = Math.max(0, holdTicks - 2);
            if (holdTicks == 0) {
                chargingItem = null;
                chargingCapsuleStack = ItemStack.EMPTY;
            }
            return;
        }

        if (!targetCapsule.isEmpty()) {
            if (chargingCapsuleStack.isEmpty()
                    || !ItemStack.isSameItemSameComponents(chargingCapsuleStack, targetCapsule)) {
                chargingCapsuleStack = targetCapsule.copy();
                chargingItem = null;
                holdTicks = 1;
            } else {
                holdTicks++;
            }
            if (holdTicks >= HOLD_TICKS_REQUIRED) {
                ItemStack toInspect = chargingCapsuleStack.copy();
                resetHold();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15f));
                QuantumCapsulePreviewScreen.open(toInspect, screen);
            }
            return;
        }

        if (target != chargingItem || !chargingCapsuleStack.isEmpty()) {
            chargingItem = target;
            chargingCapsuleStack = ItemStack.EMPTY;
            holdTicks = 1;
        } else {
            holdTicks++;
        }

        if (holdTicks >= HOLD_TICKS_REQUIRED) {
            Item toOpen = chargingItem;
            resetHold();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            PonderScreen.openFor(toOpen, screen);
        }
    }

    private static boolean isPonderKeyHeld(Minecraft mc) {
        int keyCode = GLFW.GLFW_KEY_W;
        if (ponderKey != null) {
            InputConstants.Key bound = ponderKey.getKey();
            if (bound.getType() != InputConstants.Type.KEYSYM
                    || bound.getValue() == InputConstants.UNKNOWN.getValue()) {
                return false;
            }
            keyCode = bound.getValue();
        }
        return InputConstants.isKeyDown(mc.getWindow(), keyCode);
    }

    private static boolean hasWirelessTerminal(Minecraft mc) {
        var player = mc.player;
        if (player == null) {
            return false;
        }
        if (player.getOffhandItem().getItem() instanceof WirelessTerminalItem) {
            return true;
        }
        for (int slot = 0; slot < 36; slot++) {
            if (player.getInventory().getItem(slot).getItem() instanceof WirelessTerminalItem) {
                return true;
            }
        }
        return false;
    }

    private static void resetHold() {
        holdTicks = 0;
        chargingItem = null;
        hoveredPonderItem = null;
        chargingCapsuleStack = ItemStack.EMPTY;
        hoveredCapsuleStack = ItemStack.EMPTY;
    }
}
