package io.github.c_like_900.simpleresourcenetwork.monitor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Pure 3D-to-2D hit-testing for interactive multi-block Monitor panels. Uses the exact coordinate transform of {@link
 * MonitorRenderer} and {@link MonitorTextLayout} so touch targets match rendered button tiles across all 4 facings,
 * 1×1..8×8 panel sizes, multi-column layouts, and 50%..300% text scales.
 */
public final class MonitorTouchHit {
    private static final float EDGE_OFFSET_BLOCKS = 0.47f;
    private static final float CELL_PAD_X = 2f;
    private static final float CELL_PAD_TOP = 2f;
    private static final float CELL_PAD_BOTTOM = 1f;

    private MonitorTouchHit() {}

    /**
     * Resolves which row index in {@code rowHeights} was clicked on the front face of a multi-block Monitor, or {@code
     * -1} if the click missed every row or hit a non-screen face.
     */
    public static int findHitRow(
            BlockPos anchorPos,
            Direction facing,
            int panelWidth,
            int panelHeight,
            int scalePercent,
            int[] rowHeights,
            Vec3 hitLocation,
            Direction hitFace) {
        if (anchorPos == null
                || facing == null
                || hitLocation == null
                || hitFace != facing
                || rowHeights == null
                || rowHeights.length == 0
                || panelWidth < 1
                || panelWidth > MonitorPanelLayout.MAX_SIDE
                || panelHeight < 1
                || panelHeight > MonitorPanelLayout.MAX_SIDE) {
            return -1;
        }
        Direction right = facing.getCounterClockWise();
        double dx = hitLocation.x - (anchorPos.getX() + 0.5);
        double dy = hitLocation.y - (anchorPos.getY() + 0.5);
        double dz = hitLocation.z - (anchorPos.getZ() + 0.5);

        float rightBlocks = (float) (dx * right.getStepX() + dz * right.getStepZ()) + EDGE_OFFSET_BLOCKS;
        float downBlocks = EDGE_OFFSET_BLOCKS - (float) dy;
        float scale = MonitorTextLayout.scale(scalePercent);
        float canvasX = rightBlocks / scale;
        float canvasY = downBlocks / scale;

        MonitorTextLayout.Layout layout = MonitorTextLayout.measure(panelWidth, panelHeight, rowHeights, scalePercent);
        for (MonitorTextLayout.Cell cell : layout.cells()) {
            if (canvasX >= cell.x() - CELL_PAD_X
                    && canvasX <= cell.x() + cell.width() + CELL_PAD_X
                    && canvasY >= cell.y() - CELL_PAD_TOP
                    && canvasY <= cell.y() + cell.height() - CELL_PAD_BOTTOM) {
                return cell.row();
            }
        }
        return -1;
    }
}
