package io.github.c_like_900.simpleresourcenetwork.ponder;

import io.github.c_like_900.simpleresourcenetwork.block.CableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergySourceBlock;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledCableBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlock;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlock;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic compiled Ponder storyboard timeline. Evaluating any fractional tick produces the exact 3D scene state
 * (blocks with slide-in animations, auto-connected cables, beams, moving 3D items, particles, highlights, text
 * callouts, and camera angles), enabling instantaneous forward/backward timeline scrubbing with zero drift.
 */
public final class PonderTimeline {
    public record BlockTrack(
            BlockPos pos,
            BlockState state,
            int appearTick,
            int disappearTick,
            Direction enterFrom,
            Direction exitTo,
            int animTicks,
            boolean basePlate) {}

    public record HighlightTrack(Vec3 min, Vec3 max, int color, int startTick, int endTick) {}

    public record BeamTrack(
            Vec3 from, Vec3 to, int color, int startTick, int endTick, boolean pulses, float thickness) {}

    public record ItemTrack(
            ItemStack stack, List<Vec3> waypoints, int startTick, int endTick, boolean bob, boolean spin, float scale) {
        public ItemTrack(
                ItemStack stack,
                Vec3 from,
                Vec3 to,
                int startTick,
                int endTick,
                boolean bob,
                boolean spin,
                float scale) {
            this(stack, from.equals(to) ? List.of(from) : List.of(from, to), startTick, endTick, bob, spin, scale);
        }
    }

    public record ParticleTrack(Vec3 origin, int color, int count, int startTick, int endTick, float spread) {}

    public record TextTrack(
            Vec3 anchor, int accentColor, String title, String body, int startTick, int endTick, boolean preferRight) {}

    public record CameraTrack(float deltaYaw, float deltaPitch, int startTick, int endTick) {}

    public record ChapterMarker(String label, int tick) {}

    /** Evaluated renderable snapshot at a single point in time. */
    public record EvaluatedBlock(
            BlockPos pos,
            BlockState state,
            float offsetX,
            float offsetY,
            float offsetZ,
            float alpha,
            boolean basePlate) {}

    public record EvaluatedBeam(
            Vec3 from, Vec3 to, int color, float alpha, boolean pulses, float thickness, float phase) {}

    public record EvaluatedItem(ItemStack stack, Vec3 pos, float spinAngle, float scale, float alpha) {}

    public record EvaluatedHighlight(Vec3 min, Vec3 max, int color, float alpha) {}

    public record EvaluatedParticle(Vec3 pos, int color, float size, float alpha) {}

    public record EvaluatedText(
            Vec3 anchor, int accentColor, String title, String body, float alpha, boolean preferRight) {}

    public record Frame(
            double time,
            double centerX,
            double centerY,
            double centerZ,
            float scriptedYaw,
            float scriptedPitch,
            List<EvaluatedBlock> blocks,
            List<EvaluatedHighlight> highlights,
            List<EvaluatedBeam> beams,
            List<EvaluatedItem> items,
            List<EvaluatedParticle> particles,
            List<EvaluatedText> texts) {}

    private static final Map<Direction, BooleanProperty> PIPE_PROPERTIES =
            Map.of(
                    Direction.NORTH,
                    PipeBlock.NORTH,
                    Direction.EAST,
                    PipeBlock.EAST,
                    Direction.SOUTH,
                    PipeBlock.SOUTH,
                    Direction.WEST,
                    PipeBlock.WEST,
                    Direction.UP,
                    PipeBlock.UP,
                    Direction.DOWN,
                    PipeBlock.DOWN);

    private final int totalTicks;
    private final int sizeX;
    private final int sizeZ;
    private final double centerX;
    private final double centerY;
    private final double centerZ;
    private final float baseYaw;
    private final float basePitch;
    private final List<BlockTrack> blockTracks;
    private final List<HighlightTrack> highlights;
    private final List<BeamTrack> beams;
    private final List<ItemTrack> items;
    private final List<ParticleTrack> particles;
    private final List<TextTrack> texts;
    private final List<CameraTrack> cameras;
    private final List<ChapterMarker> chapters;

    public PonderTimeline(
            int totalTicks,
            int sizeX,
            int sizeZ,
            double centerX,
            double centerY,
            double centerZ,
            float baseYaw,
            float basePitch,
            List<BlockTrack> blockTracks,
            List<HighlightTrack> highlights,
            List<BeamTrack> beams,
            List<ItemTrack> items,
            List<ParticleTrack> particles,
            List<TextTrack> texts,
            List<CameraTrack> cameras,
            List<ChapterMarker> chapters) {
        this.totalTicks = Math.max(40, totalTicks);
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.centerX = centerX;
        this.centerY = centerY;
        this.centerZ = centerZ;
        this.baseYaw = baseYaw;
        this.basePitch = basePitch;
        this.blockTracks = List.copyOf(blockTracks);
        this.highlights = List.copyOf(highlights);
        this.beams = List.copyOf(beams);
        this.items = List.copyOf(items);
        this.particles = List.copyOf(particles);
        this.texts = List.copyOf(texts);
        this.cameras = List.copyOf(cameras);
        this.chapters = List.copyOf(chapters);
    }

    public int totalTicks() {
        return totalTicks;
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public float baseYaw() {
        return baseYaw;
    }

    public float basePitch() {
        return basePitch;
    }

    public List<ChapterMarker> chapters() {
        return chapters;
    }

    public Frame evaluate(double rawTime) {
        double time = Math.clamp(rawTime, 0.0, totalTicks);

        // 1. Resolve latest active block track per BlockPos (supports state swaps & hide animations)
        Map<BlockPos, EvaluatedBlock> activeByPos = new LinkedHashMap<>();
        for (BlockTrack track : blockTracks) {
            if (time < track.appearTick()) {
                continue;
            }
            if (track.disappearTick() >= 0 && time >= track.disappearTick() + track.animTicks()) {
                activeByPos.remove(track.pos());
                continue;
            }
            float offsetX = 0.0f;
            float offsetY = 0.0f;
            float offsetZ = 0.0f;
            float alpha = 1.0f;
            int anim = Math.max(1, track.animTicks());
            if (time < track.appearTick() + anim && track.enterFrom() != null) {
                float p = easeOutCubic((float) ((time - track.appearTick()) / anim));
                float dist = (1.0f - p) * 1.15f;
                offsetX = track.enterFrom().getStepX() * dist;
                offsetY = track.enterFrom().getStepY() * dist;
                offsetZ = track.enterFrom().getStepZ() * dist;
                alpha = Math.clamp(p * 1.25f, 0.0f, 1.0f);
            } else if (track.disappearTick() >= 0 && time >= track.disappearTick()) {
                float p = easeInCubic((float) ((time - track.disappearTick()) / anim));
                if (track.exitTo() != null) {
                    float dist = p * 1.15f;
                    offsetX = track.exitTo().getStepX() * dist;
                    offsetY = track.exitTo().getStepY() * dist;
                    offsetZ = track.exitTo().getStepZ() * dist;
                }
                alpha = Math.clamp(1.0f - p, 0.0f, 1.0f);
            }
            if (alpha > 0.02f && !track.state().isAir()) {
                activeByPos.put(
                        track.pos(),
                        new EvaluatedBlock(
                                track.pos(), track.state(), offsetX, offsetY, offsetZ, alpha, track.basePlate()));
            } else {
                activeByPos.remove(track.pos());
            }
        }

        // 2. Auto-connect cable arms (regular, crafting, entangled) to currently visible neighbors
        List<EvaluatedBlock> resolvedBlocks = new ArrayList<>(activeByPos.size());
        for (EvaluatedBlock eb : activeByPos.values()) {
            BlockState connected = resolveCableConnections(eb.pos(), eb.state(), activeByPos);
            resolvedBlocks.add(
                    connected == eb.state()
                            ? eb
                            : new EvaluatedBlock(
                                    eb.pos(),
                                    connected,
                                    eb.offsetX(),
                                    eb.offsetY(),
                                    eb.offsetZ(),
                                    eb.alpha(),
                                    eb.basePlate()));
        }

        // 3. Evaluate highlights
        List<EvaluatedHighlight> evalHighlights = new ArrayList<>();
        for (HighlightTrack h : highlights) {
            if (time < h.startTick() || time > h.endTick()) {
                continue;
            }
            float fade = fadeEnvelope(time, h.startTick(), h.endTick(), 6.0);
            float pulse = 0.78f + 0.22f * (float) Math.sin(time * 0.25);
            evalHighlights.add(new EvaluatedHighlight(h.min(), h.max(), h.color(), fade * pulse));
        }

        // 4. Evaluate 3D beams
        List<EvaluatedBeam> evalBeams = new ArrayList<>();
        for (BeamTrack b : beams) {
            if (time < b.startTick() || time > b.endTick()) {
                continue;
            }
            float fade = fadeEnvelope(time, b.startTick(), b.endTick(), 5.0);
            float phase = (float) (((time - b.startTick()) * 0.055) % 1.0);
            evalBeams.add(new EvaluatedBeam(b.from(), b.to(), b.color(), fade, b.pulses(), b.thickness(), phase));
        }

        // 5. Evaluate 3D moving & floating items
        List<EvaluatedItem> evalItems = new ArrayList<>();
        for (ItemTrack item : items) {
            if (time < item.startTick() || time > item.endTick()) {
                continue;
            }
            double span = Math.max(1.0, item.endTick() - item.startTick());
            double progress = Math.clamp((time - item.startTick()) / span, 0.0, 1.0);
            List<Vec3> pts = item.waypoints();
            Vec3 pos;
            if (pts.size() <= 1) {
                pos = pts.isEmpty() ? Vec3.ZERO : pts.getFirst();
            } else if (pts.size() == 2) {
                Vec3 a = pts.get(0);
                Vec3 b = pts.get(1);
                double eased = easeInOutSine((float) progress);
                double ix = a.x + (b.x - a.x) * eased;
                double iy = a.y + (b.y - a.y) * eased;
                double iz = a.z + (b.z - a.z) * eased;
                if (Math.hypot(b.x - a.x, b.z - a.z) > 0.25) {
                    iy += Math.sin(progress * Math.PI) * 0.22;
                }
                pos = new Vec3(ix, iy, iz);
            } else {
                pos = samplePolyline(pts, easeInOutSine((float) progress));
            }
            if (item.bob()) {
                pos = pos.add(0.0, Math.sin(time * 0.16) * 0.06, 0.0);
            }
            float fade = fadeEnvelope(time, item.startTick(), item.endTick(), 4.0);
            float spin = item.spin() ? (float) ((time * 4.5) % 360.0) : 0.0f;
            evalItems.add(new EvaluatedItem(item.stack(), pos, spin, item.scale(), fade));
        }

        // 6. Evaluate deterministic 3D particles
        List<EvaluatedParticle> evalParticles = new ArrayList<>();
        for (ParticleTrack p : particles) {
            if (time < p.startTick() || time > p.endTick()) {
                continue;
            }
            float fade = fadeEnvelope(time, p.startTick(), p.endTick(), 5.0);
            for (int i = 0; i < p.count(); i++) {
                double seed = (i * 1.61803398875) % 1.0;
                double angle = seed * Math.PI * 2.0 + time * 0.08;
                double cycle = ((time - p.startTick()) * 0.04 + seed) % 1.0;
                double radius = p.spread() * (0.35 + 0.65 * Math.sin(cycle * Math.PI));
                double px = p.origin().x + Math.cos(angle) * radius;
                double py = p.origin().y + cycle * 0.95;
                double pz = p.origin().z + Math.sin(angle) * radius;
                float pAlpha = fade * (float) Math.sin(cycle * Math.PI);
                if (pAlpha > 0.05f) {
                    evalParticles.add(new EvaluatedParticle(new Vec3(px, py, pz), p.color(), 0.075f, pAlpha));
                }
            }
        }

        // 7. Evaluate 2D callout texts
        List<EvaluatedText> evalTexts = new ArrayList<>();
        for (TextTrack t : texts) {
            if (time < t.startTick() || time > t.endTick()) {
                continue;
            }
            float fade = fadeEnvelope(time, t.startTick(), t.endTick(), 7.0);
            if (fade > 0.03f) {
                evalTexts.add(
                        new EvaluatedText(t.anchor(), t.accentColor(), t.title(), t.body(), fade, t.preferRight()));
            }
        }

        // 8. Evaluate scripted camera movement
        float yaw = baseYaw;
        float pitch = basePitch;
        for (CameraTrack cam : cameras) {
            if (time <= cam.startTick()) {
                continue;
            }
            double span = Math.max(1.0, cam.endTick() - cam.startTick());
            float p = easeInOutSine((float) Math.clamp((time - cam.startTick()) / span, 0.0, 1.0));
            yaw += cam.deltaYaw() * p;
            pitch += cam.deltaPitch() * p;
        }

        return new Frame(
                time,
                centerX,
                centerY,
                centerZ,
                yaw,
                pitch,
                List.copyOf(resolvedBlocks),
                List.copyOf(evalHighlights),
                List.copyOf(evalBeams),
                List.copyOf(evalItems),
                List.copyOf(evalParticles),
                List.copyOf(evalTexts));
    }

    private static BlockState resolveCableConnections(
            BlockPos pos, BlockState state, Map<BlockPos, EvaluatedBlock> activeByPos) {
        Block block = state.getBlock();
        boolean isRegular = block instanceof CableBlock;
        boolean isCrafting = block instanceof CraftingCableBlock;
        boolean isEntangled = block instanceof EntangledCableBlock;
        boolean isLogisticPipe = block instanceof LogisticPipeBlock;
        if (!isRegular && !isCrafting && !isEntangled && !isLogisticPipe) {
            return state;
        }
        BlockState updated = state;
        for (Direction dir : Direction.values()) {
            BooleanProperty prop = PIPE_PROPERTIES.get(dir);
            if (!updated.hasProperty(prop)) {
                continue;
            }
            EvaluatedBlock neighbor = activeByPos.get(pos.relative(dir));
            boolean connect = false;
            if (neighbor != null && !neighbor.basePlate()) {
                Block nb = neighbor.state().getBlock();
                if (isLogisticPipe) {
                    LogisticPipeBlock selfPipe = (LogisticPipeBlock) block;
                    if (nb instanceof LogisticPipeBlock otherPipe) {
                        connect = selfPipe.getPipeType().connectsTo(otherPipe.getPipeType());
                    } else {
                        connect = pipeConnectsToNonPipe(selfPipe.getPipeType(), nb);
                    }
                } else if (isEntangled) {
                    if (nb instanceof EntangledCableBlock) {
                        connect = true;
                    } else if (nb instanceof EntangledProviderBlock) {
                        connect = neighbor.state().getValue(EntangledProviderBlock.FACING) != dir.getOpposite();
                    } else if (nb instanceof EntangledPatternStorageBlock) {
                        connect = neighbor.state().getValue(CrafterBlock.FACING) == dir.getOpposite();
                    } else if (nb instanceof CrafterBlock) {
                        connect = neighbor.state().getValue(CrafterBlock.FACING) != dir.getOpposite();
                    }
                } else if (isCrafting) {
                    connect = nb instanceof CraftingCableBlock || isModBlock(nb);
                } else {
                    // Connect regular cable to mod blocks & buses on their back side
                    if (nb instanceof StorageBusBlock) {
                        connect = neighbor.state().getValue(StorageBusBlock.FACING).getOpposite() == dir.getOpposite();
                    } else if (nb instanceof ImportBusBlock) {
                        connect = neighbor.state().getValue(ImportBusBlock.FACING).getOpposite() == dir.getOpposite();
                    } else if (nb instanceof ExportBusBlock) {
                        connect = neighbor.state().getValue(ExportBusBlock.FACING).getOpposite() == dir.getOpposite();
                    } else if (nb instanceof EntangledPatternStorageBlock) {
                        connect = neighbor.state().getValue(CrafterBlock.FACING) != dir.getOpposite();
                    } else {
                        connect =
                                isModBlock(nb)
                                        && !(nb instanceof EntangledCableBlock)
                                        && !(nb instanceof EntangledProviderBlock);
                    }
                }
            }
            updated = updated.setValue(prop, connect);
        }
        return updated;
    }

    private static boolean pipeConnectsToNonPipe(PipeType pipeType, Block nb) {
        if (nb instanceof CableBlock || nb instanceof ControllerBlock) {
            return true;
        }
        if (!(nb instanceof EntityBlock)) {
            return false;
        }
        boolean isFluid = nb instanceof FluidDrawerBlock || nb instanceof FluidVaultBlock;
        boolean isEnergy = nb instanceof EnergyCellBlock || nb instanceof CreativeEnergySourceBlock;
        boolean isGas = nb instanceof GasDrawerBlock || nb instanceof GasVaultBlock;
        boolean isXp = nb instanceof XpObeliskBlock;
        boolean isSource = nb instanceof SourceVesselBlock;
        boolean isSoul = nb instanceof SoulPhylacteryBlock;
        return switch (pipeType) {
            case UNIVERSAL -> true;
            case FLUID -> isFluid;
            case ENERGY -> isEnergy;
            case GAS -> isGas;
            case EXPERIENCE -> isXp;
            case SOURCE -> isSource;
            case SOUL -> isSoul;
            case ITEM -> !isFluid && !isEnergy && !isGas && !isXp && !isSource && !isSoul;
        };
    }

    private static Vec3 samplePolyline(List<Vec3> pts, double t) {
        double clamped = Math.clamp(t, 0.0, 1.0);
        int segs = pts.size() - 1;
        double[] lengths = new double[segs];
        double total = 0.0;
        for (int i = 0; i < segs; i++) {
            double len = pts.get(i).distanceTo(pts.get(i + 1));
            lengths[i] = len;
            total += len;
        }
        if (total <= 1e-6) {
            return pts.getLast();
        }
        double target = total * clamped;
        double acc = 0.0;
        for (int i = 0; i < segs; i++) {
            double segLen = lengths[i];
            if (acc + segLen >= target || i == segs - 1) {
                double local = segLen <= 1e-6 ? 1.0 : Math.clamp((target - acc) / segLen, 0.0, 1.0);
                Vec3 a = pts.get(i);
                Vec3 b = pts.get(i + 1);
                return new Vec3(a.x + (b.x - a.x) * local, a.y + (b.y - a.y) * local, a.z + (b.z - a.z) * local);
            }
            acc += segLen;
        }
        return pts.getLast();
    }

    private static boolean isModBlock(Block block) {
        return block.getDescriptionId().startsWith("block.simple_resource_network.");
    }

    private static float fadeEnvelope(double time, int start, int end, double fadeTicks) {
        double in = Math.clamp((time - start) / fadeTicks, 0.0, 1.0);
        double out = Math.clamp((end - time) / fadeTicks, 0.0, 1.0);
        return (float) Math.min(in, out);
    }

    public static float easeOutCubic(float t) {
        float clamped = Math.clamp(t, 0.0f, 1.0f);
        float inv = 1.0f - clamped;
        return 1.0f - inv * inv * inv;
    }

    private static float easeInCubic(float t) {
        float clamped = Math.clamp(t, 0.0f, 1.0f);
        return clamped * clamped * clamped;
    }

    private static float easeInOutSine(float t) {
        float clamped = Math.clamp(t, 0.0f, 1.0f);
        return (float) (-(Math.cos(Math.PI * clamped) - 1.0) / 2.0);
    }
}
