package io.github.c_like_900.simpleresourcenetwork.capsule;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;

import org.jetbrains.annotations.Nullable;

/** Client-side hook bridge so common {@link QuantumCapsuleItem} can trigger smooth drag-selection cleanly. */
public final class CapsuleClientBridge {
    public interface DragHooks {
        void startDrag(InteractionHand hand, BlockPos anchorPos, int maxSide, String dimension);

        @Nullable
        BlockPos finishDragAndConsume(InteractionHand hand);
    }

    private static volatile @Nullable DragHooks hooks;

    private CapsuleClientBridge() {}

    public static void install(DragHooks clientHooks) {
        hooks = clientHooks;
    }

    public static void startDrag(InteractionHand hand, BlockPos anchorPos, int maxSide, String dimension) {
        DragHooks h = hooks;
        if (h != null) {
            h.startDrag(hand, anchorPos, maxSide, dimension);
        }
    }

    public static @Nullable BlockPos finishDragAndConsume(InteractionHand hand) {
        DragHooks h = hooks;
        return h != null ? h.finishDragAndConsume(hand) : null;
    }
}
