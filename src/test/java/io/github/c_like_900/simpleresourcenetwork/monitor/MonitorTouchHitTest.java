package io.github.c_like_900.simpleresourcenetwork.monitor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Pure unit verification of 3D-to-2D touch hit-testing across all 4 facings, multi-block panels, and text scales. */
public final class MonitorTouchHitTest {
    private static int checks;

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("MonitorTouchHitTest: " + msg);
        }
    }

    public static void main(String[] args) {
        BlockPos anchor = new BlockPos(10, 65, 20);
        int[] fourButtons = {20, 20, 20, 20};

        // Test every horizontal facing on a 2x2 panel at 100% scale
        for (Direction facing : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Direction right = facing.getCounterClockWise();
            var layout = MonitorTextLayout.measure(2, 2, fourButtons, 100);
            float scale = MonitorTextLayout.scale(100);

            // Every rendered cell center must map back to its exact row index
            for (MonitorTextLayout.Cell cell : layout.cells()) {
                float cx = cell.x() + cell.width() * 0.5f;
                float cy = cell.y() + cell.height() * 0.5f;
                double rightBlocks = cx * scale - 0.47;
                double downBlocks = cy * scale - 0.47;
                double wx = anchor.getX() + 0.5 + rightBlocks * right.getStepX() + facing.getStepX() * 0.5;
                double wy = anchor.getY() + 0.5 - downBlocks;
                double wz = anchor.getZ() + 0.5 + rightBlocks * right.getStepZ() + facing.getStepZ() * 0.5;

                int hit =
                        MonitorTouchHit.findHitRow(
                                anchor, facing, 2, 2, 100, fourButtons, new Vec3(wx, wy, wz), facing);
                check(hit == cell.row(), "facing " + facing + " hits exact row " + cell.row() + " (got " + hit + ")");

                // Clicking opposite/side face must NEVER trigger a button
                int wrongFace =
                        MonitorTouchHit.findHitRow(
                                anchor, facing, 2, 2, 100, fourButtons, new Vec3(wx, wy, wz), facing.getOpposite());
                check(wrongFace == -1, "back face never triggers touch button for " + facing);
            }

            // Clicking header band (y = 8px) must return -1 so it opens settings instead
            double headerDown = 8.0 * scale - 0.47;
            double hx = anchor.getX() + 0.5 + facing.getStepX() * 0.5;
            double hy = anchor.getY() + 0.5 - headerDown;
            double hz = anchor.getZ() + 0.5 + facing.getStepZ() * 0.5;
            check(
                    MonitorTouchHit.findHitRow(anchor, facing, 2, 2, 100, fourButtons, new Vec3(hx, hy, hz), facing)
                            == -1,
                    "header click never hits a row for " + facing);
        }

        // Verify multi-column wide panel (4x1) hits columns accurately at 100% scale, plus scaled 150% panel
        int[] eightButtons = {20, 20, 20, 20, 20, 20, 20, 20};
        var wideLayout = MonitorTextLayout.measure(4, 1, eightButtons, 100);
        check(
                wideLayout.cells().stream().map(MonitorTextLayout.Cell::x).distinct().count() >= 2,
                "4x1 panel splits buttons across columns");
        float scale100 = MonitorTextLayout.scale(100);
        Direction rightSouth = Direction.SOUTH.getCounterClockWise();
        for (MonitorTextLayout.Cell cell : wideLayout.cells()) {
            double rightBlocks = (cell.x() + cell.width() * 0.5f) * scale100 - 0.47;
            double downBlocks = (cell.y() + cell.height() * 0.5f) * scale100 - 0.47;
            Vec3 hitPos =
                    new Vec3(
                            anchor.getX() + 0.5 + rightBlocks * rightSouth.getStepX(),
                            anchor.getY() + 0.5 - downBlocks,
                            anchor.getZ() + 1.0);
            int hit =
                    MonitorTouchHit.findHitRow(
                            anchor, Direction.SOUTH, 4, 1, 100, eightButtons, hitPos, Direction.SOUTH);
            check(hit == cell.row(), "wide multi-column panel hits exact row " + cell.row());
        }
        var scaledLayout = MonitorTextLayout.measure(3, 2, fourButtons, 150);
        float scale150 = MonitorTextLayout.scale(150);
        for (MonitorTextLayout.Cell cell : scaledLayout.cells()) {
            double rightBlocks = (cell.x() + cell.width() * 0.5f) * scale150 - 0.47;
            double downBlocks = (cell.y() + cell.height() * 0.5f) * scale150 - 0.47;
            Vec3 hitPos =
                    new Vec3(
                            anchor.getX() + 0.5 + rightBlocks * rightSouth.getStepX(),
                            anchor.getY() + 0.5 - downBlocks,
                            anchor.getZ() + 1.0);
            int hit =
                    MonitorTouchHit.findHitRow(
                            anchor, Direction.SOUTH, 3, 2, 150, fourButtons, hitPos, Direction.SOUTH);
            check(hit == cell.row(), "150% scaled panel hits exact row " + cell.row());
        }

        System.out.println("MonitorTouchHitTest: " + checks + " checks passed.");
    }
}
