package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleData;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;
import io.github.c_like_900.simpleresourcenetwork.capsule.client.QuantumCapsulePreviewScreen;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * Client smoke check for Stage V (Quantum Capsule GPU 3D Preview): packs a realistic 5×2×5 End Portal ring with Eyes,
 * Spawner, Chest (with BlockEntity NBT badge), and Controller into a Quantum Capsule, opens {@link
 * QuantumCapsulePreviewScreen}, verifies rotation &amp; Y-slice controls, and captures a visual screenshot.
 */
final class QuantumCapsuleClientChecks {
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void openPreviewScreen() {
        List<QuantumCapsuleSerializer.CapturedBlock> blocks = new ArrayList<>();
        // 5x5 End Portal Frame ring at y=0 (12 frames with eyes!)
        for (int i = 1; i <= 3; i++) {
            blocks.add(
                    new QuantumCapsuleSerializer.CapturedBlock(
                            i,
                            0,
                            0,
                            Blocks.END_PORTAL_FRAME
                                    .defaultBlockState()
                                    .setValue(EndPortalFrameBlock.FACING, Direction.SOUTH)
                                    .setValue(EndPortalFrameBlock.HAS_EYE, true),
                            null));
            blocks.add(
                    new QuantumCapsuleSerializer.CapturedBlock(
                            i,
                            0,
                            4,
                            Blocks.END_PORTAL_FRAME
                                    .defaultBlockState()
                                    .setValue(EndPortalFrameBlock.FACING, Direction.NORTH)
                                    .setValue(EndPortalFrameBlock.HAS_EYE, true),
                            null));
            blocks.add(
                    new QuantumCapsuleSerializer.CapturedBlock(
                            0,
                            0,
                            i,
                            Blocks.END_PORTAL_FRAME
                                    .defaultBlockState()
                                    .setValue(EndPortalFrameBlock.FACING, Direction.EAST)
                                    .setValue(EndPortalFrameBlock.HAS_EYE, true),
                            null));
            blocks.add(
                    new QuantumCapsuleSerializer.CapturedBlock(
                            4,
                            0,
                            i,
                            Blocks.END_PORTAL_FRAME
                                    .defaultBlockState()
                                    .setValue(EndPortalFrameBlock.FACING, Direction.WEST)
                                    .setValue(EndPortalFrameBlock.HAS_EYE, true),
                            null));
        }
        // Center Spawner + Chest + Controller with NBT marker tags
        CompoundTag fakeBe = new CompoundTag();
        fakeBe.putString("srn_marker", "demo");
        blocks.add(new QuantumCapsuleSerializer.CapturedBlock(2, 0, 2, Blocks.SPAWNER.defaultBlockState(), fakeBe));
        blocks.add(new QuantumCapsuleSerializer.CapturedBlock(2, 1, 2, Blocks.CHEST.defaultBlockState(), fakeBe));
        blocks.add(
                new QuantumCapsuleSerializer.CapturedBlock(
                        2, 1, 1, ModBlocks.CONTROLLER.get().defaultBlockState(), fakeBe));

        QuantumCapsuleData data = QuantumCapsuleSerializer.packForTesting(5, 2, 5, blocks, 420_000);
        ItemStack stack = new ItemStack(CapsuleFeature.CAPSULE_ITEM.get());
        QuantumCapsuleItem.setData(stack, data);
        check(QuantumCapsuleItem.isFilled(stack), "synthetic filled Quantum Capsule created cleanly");
        check(CapsuleFeature.CAPSULE_SMALL.get().getMaxSide() == 3, "Small capsule tier = 3");
        check(CapsuleFeature.CAPSULE_LARGE.get().getMaxSide() == 15, "Large capsule tier = 15");
        var clampedFar =
                io.github.c_like_900.simpleresourcenetwork.client.NetworkLinkerRenderer.clampLineToRenderDistance(
                        new net.minecraft.world.phys.Vec3(0, 64, 0),
                        new net.minecraft.world.phys.Vec3(1_000_000, 64, 0),
                        192.0);
        check(Math.abs(clampedFar.x - 192.0) < 0.01, "1M-block transceiver beam clips cleanly to render distance");

        QuantumCapsulePreviewScreen.open(stack, null);
    }

    void verifyPreviewAndCleanup() {
        var mc = Minecraft.getInstance();
        Screen scr = mc.gui.screen();
        check(scr instanceof QuantumCapsulePreviewScreen, "QuantumCapsulePreviewScreen opened cleanly");
        var preview = (QuantumCapsulePreviewScreen) scr;
        check(preview.getDecoded().blocks().size() == 15, "decoded all 15 blocks for GPU 3D rendering");
        check(preview.getSummaryRowCount() == 4, "sidebar aggregated 4 unique block types");

        int rotBefore = preview.getRotationSteps();
        clickButtonStartingWith(preview, "Поворот:");
        check(preview.getRotationSteps() == (rotBefore + 1) % 4, "Rotate button cycles 90° smoothly");

        clickButtonStartingWith(preview, "Срез Y:");
        check(preview.getMaxSliceY() == 0, "Y-slice button cuts to layer 0");
        clickButtonStartingWith(preview, "Срез Y:");
        check(preview.getMaxSliceY() == 1, "Y-slice button restores top layer");

        mc.gui.setScreen(null);
    }

    private void clickButtonStartingWith(Screen screen, String prefix) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(b -> b.getMessage().getString().startsWith(prefix))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing QuantumCapsulePreview button: " + prefix));
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
        checks++;
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("QuantumCapsuleClientChecks: " + msg);
        }
    }
}
