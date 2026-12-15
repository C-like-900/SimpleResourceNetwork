package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Encoded crafting pattern containing 3x3 recipe inputs and the output stack. Right-clicking while sneaking clears it
 * back to a blank pattern.
 */
public class CraftingPatternItem extends Item {
    public CraftingPatternItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static PatternData getPatternData(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return PatternData.EMPTY;
        }
        PatternData data = stack.get(ModDataComponents.PATTERN_DATA.get());
        return data != null ? data : PatternData.EMPTY;
    }

    public static void setPatternData(ItemStack stack, PatternData data) {
        stack.set(ModDataComponents.PATTERN_DATA.get(), data);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            net.minecraft.world.item.component.TooltipDisplay display,
            java.util.function.Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);

        PatternData data = getPatternData(stack);
        if (data.isValid()) {
            if (data.isProcessing()) {
                tooltipAdder.accept(Component.literal("[ ⚙ Рецепт обработки ]").withStyle(ChatFormatting.AQUA));
            } else {
                tooltipAdder.accept(Component.literal("[ ⚒ Рецепт верстака ]").withStyle(ChatFormatting.YELLOW));
            }
            List<ItemStack> outputs = data.outputs();
            if (outputs.size() > 1 || (outputs.size() >= 1 && data.hasResourceOutputs())) {
                tooltipAdder.accept(Component.literal("Выходы:").withStyle(ChatFormatting.GOLD));
                for (ItemStack out : outputs) {
                    if (out != null && !out.isEmpty()) {
                        tooltipAdder.accept(
                                Component.literal("  + " + out.getHoverName().getString() + " x" + out.getCount())
                                        .withStyle(ChatFormatting.YELLOW));
                    }
                }
            } else if (!outputs.isEmpty() && !data.output().isEmpty()) {
                ItemStack output = data.output();
                tooltipAdder.accept(
                        Component.translatable(
                                        "tooltip.simple_resource_network.pattern_output",
                                        output.getHoverName(),
                                        output.getCount())
                                .withStyle(ChatFormatting.GOLD));
            } else if (data.hasResourceOutputs()) {
                tooltipAdder.accept(Component.literal("Выходы:").withStyle(ChatFormatting.GOLD));
            }
            for (PatternResourceEntry resOut : data.resourceOutputs()) {
                ChatFormatting color =
                        resOut.kind() == PatternResourceEntry.Kind.FLUID ? ChatFormatting.AQUA : ChatFormatting.GREEN;
                tooltipAdder.accept(
                        Component.literal(
                                        "  + ["
                                                + resOut.kind().label()
                                                + "] "
                                                + resOut.displayName()
                                                + " "
                                                + resOut.formatAmount())
                                .withStyle(color));
            }

            tooltipAdder.accept(
                    Component.translatable("tooltip.simple_resource_network.pattern_inputs")
                            .withStyle(ChatFormatting.GRAY));

            if (data.isProcessing()) {
                if (data.hasItemInputs()) {
                    tooltipAdder.accept(
                            Component.literal("Шаги выполняются по порядку:").withStyle(ChatFormatting.GRAY));
                }
                for (int i = 0; i < data.inputs().size(); i++) {
                    ItemStack ingredient = data.inputs().get(i);
                    if (ingredient.isEmpty()) {
                        continue;
                    }
                    PatternStep step = data.step(i);
                    String options =
                            (step.sneaking() ? ", красться" : "")
                                    + (step.redstoneAfter() ? ", затем редстоун" : "")
                                    + (step.target() == PatternStep.AUTO ? "" : ", цель " + (step.target() + 1));
                    tooltipAdder.accept(
                            Component.literal(
                                            "  "
                                                    + (i + 1)
                                                    + ". "
                                                    + ingredient.getHoverName().getString()
                                                    + " ×"
                                                    + ingredient.getCount()
                                                    + " — "
                                                    + step.mode().label()
                                                    + options)
                                    .withStyle(ChatFormatting.DARK_GRAY));
                }
                for (PatternResourceEntry resIn : data.resourceInputs()) {
                    ChatFormatting color =
                            resIn.kind() == PatternResourceEntry.Kind.FLUID
                                    ? ChatFormatting.AQUA
                                    : ChatFormatting.GREEN;
                    tooltipAdder.accept(
                            Component.literal(
                                            "  • ["
                                                    + resIn.kind().label()
                                                    + "] "
                                                    + resIn.displayName()
                                                    + " "
                                                    + resIn.formatAmount())
                                    .withStyle(color));
                }
            } else {
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (ItemStack in : data.inputs()) {
                    if (in != null && !in.isEmpty()) {
                        String name = in.getHoverName().getString();
                        counts.put(name, counts.getOrDefault(name, 0) + in.getCount());
                    }
                }

                for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                    tooltipAdder.accept(
                            Component.literal("  - " + entry.getKey() + " x" + entry.getValue())
                                    .withStyle(ChatFormatting.DARK_GRAY));
                }
            }

            tooltipAdder.accept(
                    Component.translatable("tooltip.simple_resource_network.pattern_clear_hint")
                            .withStyle(ChatFormatting.DARK_AQUA));
        } else {
            tooltipAdder.accept(
                    Component.translatable("tooltip.simple_resource_network.pattern_empty")
                            .withStyle(ChatFormatting.RED));
        }
    }

    @Override
    public net.minecraft.world.InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                stack.shrink(1);
                ItemStack blank = new ItemStack(ModItems.BLANK_PATTERN.get());
                if (!player.getInventory().add(blank)) {
                    player.drop(blank, false);
                }
            }
            level.playSound(
                    player,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS,
                    0.5f,
                    1.2f);
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        return super.use(level, player, hand);
    }
}
