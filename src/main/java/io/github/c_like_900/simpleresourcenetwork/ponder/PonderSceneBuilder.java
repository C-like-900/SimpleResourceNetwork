package io.github.c_like_900.simpleresourcenetwork.ponder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Create-style fluent storyboard DSL for authoring animated 3D Ponder scenes without touching the real game level. */
public final class PonderSceneBuilder {
    public static final int ACCENT_CYAN = 0xFF42D6F0;
    public static final int ACCENT_GOLD = 0xFFF2C84B;
    public static final int ACCENT_GREEN = 0xFF5AE885;
    public static final int ACCENT_ORANGE = 0xFFF59A3D;
    public static final int ACCENT_PURPLE = 0xFFC86BFF;
    public static final int ACCENT_RED = 0xFFEF6461;
    public static final int ACCENT_BLUE = 0xFF56A8FF;

    private static final int DEFAULT_BLOCK_ANIM_TICKS = 12;

    private final int sizeX;
    private final int sizeZ;
    private double centerX;
    private double centerY = 1.6;
    private double centerZ;
    private float baseYaw = -38.0f;
    private float basePitch = 30.0f;
    private int cursor;

    private final List<PonderTimeline.BlockTrack> blocks = new ArrayList<>();
    private final Map<BlockPos, Integer> lastTrackIndexByPos = new LinkedHashMap<>();
    private final List<PonderTimeline.HighlightTrack> highlights = new ArrayList<>();
    private final List<PonderTimeline.BeamTrack> beams = new ArrayList<>();
    private final List<PonderTimeline.ItemTrack> items = new ArrayList<>();
    private final List<PonderTimeline.ParticleTrack> particles = new ArrayList<>();
    private final List<PonderTimeline.TextTrack> texts = new ArrayList<>();
    private final List<PonderTimeline.CameraTrack> cameras = new ArrayList<>();
    private final List<PonderTimeline.ChapterMarker> chapters = new ArrayList<>();

    public PonderSceneBuilder(int sizeX, int sizeZ) {
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.centerX = sizeX / 2.0;
        this.centerZ = sizeZ / 2.0;
    }

    /** Places a classic Create-inspired alternating laboratory checkerboard floor at y = 0. */
    public PonderSceneBuilder showBasePlate() {
        BlockState light = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState dark = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                BlockState tile = ((x + z) & 1) == 0 ? light : dark;
                addBlockTrack(new BlockPos(x, 0, z), tile, 0, null, 1, true);
            }
        }
        return this;
    }

    /** Places a split two-zone baseplate (e.g. Overworld vs Nether/End or Network A vs Network B). */
    public PonderSceneBuilder showSplitBasePlate(
            BlockState leftLight, BlockState leftDark, BlockState rightLight, BlockState rightDark) {
        int split = sizeX / 2;
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                boolean even = ((x + z) & 1) == 0;
                BlockState tile = x < split ? (even ? leftLight : leftDark) : (even ? rightLight : rightDark);
                addBlockTrack(new BlockPos(x, 0, z), tile, 0, null, 1, true);
            }
        }
        return this;
    }

    public PonderSceneBuilder cameraFocus(double cx, double cy, double cz) {
        this.centerX = cx;
        this.centerY = cy;
        this.centerZ = cz;
        return this;
    }

    public PonderSceneBuilder cameraAngles(float yaw, float pitch) {
        this.baseYaw = yaw;
        this.basePitch = pitch;
        return this;
    }

    public PonderSceneBuilder chapter(String label) {
        chapters.add(new PonderTimeline.ChapterMarker(label, cursor));
        return this;
    }

    public PonderSceneBuilder idle(int ticks) {
        cursor += Math.max(0, ticks);
        return this;
    }

    /** Drops a single block into the scene from the given direction with smooth ease-out. */
    public PonderSceneBuilder placeBlock(int x, int y, int z, BlockState state, Direction enterFrom) {
        addBlockTrack(new BlockPos(x, y, z), state, cursor, enterFrom, DEFAULT_BLOCK_ANIM_TICKS, false);
        return this;
    }

    /** Drops a single block into the scene from above (default Create reveal animation). */
    public PonderSceneBuilder placeBlock(int x, int y, int z, BlockState state) {
        return placeBlock(x, y, z, state, Direction.UP);
    }

    /** Instant block state swap (e.g., turning Controller LIT=true or switching Gateway mode). */
    public PonderSceneBuilder swapBlock(int x, int y, int z, BlockState newState) {
        addBlockTrack(new BlockPos(x, y, z), newState, cursor, null, 1, false);
        return this;
    }

    /** Smoothly hides/removes a block starting at the current timeline cursor. */
    public PonderSceneBuilder removeBlock(int x, int y, int z, Direction exitTo) {
        BlockPos pos = new BlockPos(x, y, z);
        Integer idx = lastTrackIndexByPos.get(pos);
        if (idx != null) {
            var old = blocks.get(idx);
            blocks.set(
                    idx,
                    new PonderTimeline.BlockTrack(
                            old.pos(),
                            old.state(),
                            old.appearTick(),
                            cursor,
                            old.enterFrom(),
                            exitTo,
                            DEFAULT_BLOCK_ANIM_TICKS,
                            old.basePlate()));
        }
        return this;
    }

    /** Drops a line of blocks between two coordinates with a slight wave stagger for crisp visual rhythm. */
    public PonderSceneBuilder placeLine(
            int x1, int y1, int z1, int x2, int y2, int z2, BlockState state, Direction enterFrom, int staggerTicks) {
        int steps = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        int sx = Integer.compare(x2, x1);
        int sy = Integer.compare(y2, y1);
        int sz = Integer.compare(z2, z1);
        for (int i = 0; i <= steps; i++) {
            addBlockTrack(
                    new BlockPos(x1 + sx * i, y1 + sy * i, z1 + sz * i),
                    state,
                    cursor + i * staggerTicks,
                    enterFrom,
                    DEFAULT_BLOCK_ANIM_TICKS,
                    false);
        }
        return this;
    }

    public PonderSceneBuilder highlight(int x, int y, int z, int color, int durationTicks) {
        return highlightBox(x, y, z, x + 1, y + 1, z + 1, color, durationTicks);
    }

    public PonderSceneBuilder highlightBox(
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ,
            int color,
            int durationTicks) {
        highlights.add(
                new PonderTimeline.HighlightTrack(
                        new Vec3(minX, minY, minZ),
                        new Vec3(maxX, maxY, maxZ),
                        color,
                        cursor,
                        cursor + Math.max(1, durationTicks)));
        return this;
    }

    public PonderSceneBuilder beam(
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            int color,
            int durationTicks,
            boolean pulses) {
        return beam(x1, y1, z1, x2, y2, z2, color, durationTicks, pulses, 0.085f);
    }

    public PonderSceneBuilder beam(
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            int color,
            int durationTicks,
            boolean pulses,
            float thickness) {
        beams.add(
                new PonderTimeline.BeamTrack(
                        new Vec3(x1, y1, z1),
                        new Vec3(x2, y2, z2),
                        color,
                        cursor,
                        cursor + Math.max(1, durationTicks),
                        pulses,
                        thickness));
        return this;
    }

    public PonderSceneBuilder moveItem(
            ItemStack stack, double x1, double y1, double z1, double x2, double y2, double z2, int durationTicks) {
        items.add(
                new PonderTimeline.ItemTrack(
                        stack.copy(),
                        new Vec3(x1, y1, z1),
                        new Vec3(x2, y2, z2),
                        cursor,
                        cursor + Math.max(1, durationTicks),
                        false,
                        true,
                        0.52f));
        return this;
    }

    public PonderSceneBuilder moveItemDelayed(
            int delayTicks,
            ItemStack stack,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            int durationTicks) {
        int start = cursor + Math.max(0, delayTicks);
        items.add(
                new PonderTimeline.ItemTrack(
                        stack.copy(),
                        new Vec3(x1, y1, z1),
                        new Vec3(x2, y2, z2),
                        start,
                        start + Math.max(1, durationTicks),
                        false,
                        true,
                        0.52f));
        return this;
    }

    public static Vec3 pt(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    public PonderSceneBuilder moveItemPath(ItemStack stack, int durationTicks, Vec3... waypoints) {
        return moveItemPathDelayed(0, stack, durationTicks, waypoints);
    }

    public PonderSceneBuilder moveItemPathDelayed(
            int delayTicks, ItemStack stack, int durationTicks, Vec3... waypoints) {
        int start = cursor + Math.max(0, delayTicks);
        items.add(
                new PonderTimeline.ItemTrack(
                        stack.copy(),
                        List.of(waypoints),
                        start,
                        start + Math.max(1, durationTicks),
                        false,
                        true,
                        0.52f));
        return this;
    }

    public PonderSceneBuilder floatingItem(
            ItemStack stack, double x, double y, double z, int durationTicks, float scale) {
        Vec3 pos = new Vec3(x, y, z);
        items.add(
                new PonderTimeline.ItemTrack(
                        stack.copy(), pos, pos, cursor, cursor + Math.max(1, durationTicks), true, true, scale));
        return this;
    }

    public PonderSceneBuilder particles(
            double x, double y, double z, int color, int count, int durationTicks, float spread) {
        particles.add(
                new PonderTimeline.ParticleTrack(
                        new Vec3(x, y, z), color, count, cursor, cursor + Math.max(1, durationTicks), spread));
        return this;
    }

    /** Displays a Create-style floating Russian callout card anchored to a 3D world point. */
    public PonderSceneBuilder text(
            int durationTicks,
            double anchorX,
            double anchorY,
            double anchorZ,
            int accentColor,
            String title,
            String body,
            boolean preferRight) {
        texts.add(
                new PonderTimeline.TextTrack(
                        new Vec3(anchorX, anchorY, anchorZ),
                        accentColor,
                        title,
                        body,
                        cursor,
                        cursor + Math.max(1, durationTicks),
                        preferRight));
        return this;
    }

    public PonderSceneBuilder text(
            int durationTicks,
            double anchorX,
            double anchorY,
            double anchorZ,
            int accentColor,
            String title,
            String body) {
        return text(durationTicks, anchorX, anchorY, anchorZ, accentColor, title, body, anchorX >= centerX);
    }

    public PonderSceneBuilder rotateCamera(float deltaYaw, float deltaPitch, int durationTicks) {
        cameras.add(new PonderTimeline.CameraTrack(deltaYaw, deltaPitch, cursor, cursor + Math.max(1, durationTicks)));
        return this;
    }

    private void addBlockTrack(
            BlockPos pos, BlockState state, int appearTick, Direction enterFrom, int animTicks, boolean basePlate) {
        Integer previousIdx = lastTrackIndexByPos.get(pos);
        if (previousIdx != null) {
            var prev = blocks.get(previousIdx);
            if (prev.disappearTick() < 0) {
                blocks.set(
                        previousIdx,
                        new PonderTimeline.BlockTrack(
                                prev.pos(),
                                prev.state(),
                                prev.appearTick(),
                                appearTick,
                                prev.enterFrom(),
                                null,
                                1,
                                prev.basePlate()));
            }
        }
        int newIdx = blocks.size();
        blocks.add(new PonderTimeline.BlockTrack(pos, state, appearTick, -1, enterFrom, null, animTicks, basePlate));
        lastTrackIndexByPos.put(pos, newIdx);
    }

    public PonderTimeline build() {
        int maxEnd = Math.max(cursor + 20, 60);
        for (var t : texts) {
            maxEnd = Math.max(maxEnd, t.endTick() + 10);
        }
        for (var b : beams) {
            maxEnd = Math.max(maxEnd, b.endTick() + 5);
        }
        for (var it : items) {
            maxEnd = Math.max(maxEnd, it.endTick() + 5);
        }
        return new PonderTimeline(
                maxEnd,
                sizeX,
                sizeZ,
                centerX,
                centerY,
                centerZ,
                baseYaw,
                basePitch,
                blocks,
                highlights,
                beams,
                items,
                particles,
                texts,
                cameras,
                chapters);
    }
}
