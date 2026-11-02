package io.github.c_like_900.simpleresourcenetwork.client.gui;

/** Converts a projected world anchor to HUD coordinates and clamps position without resizing the card. */
public final class HudCardAnchor {
    private static final int RIGHT_GAP = 16;
    private static final int UP_GAP = 12;
    private static final int SCREEN_MARGIN = 4;

    public record Position(int x, int y) {}

    private HudCardAnchor() {}

    /** NDC uses +Y upwards; GUI coordinates use +Y downwards. No perspective scaling is applied to the card. */
    public static Position position(
            double ndcX, double ndcY, int viewportWidth, int viewportHeight, int cardWidth, int cardHeight) {
        if (!Double.isFinite(ndcX)
                || !Double.isFinite(ndcY)
                || viewportWidth <= 0
                || viewportHeight <= 0
                || cardWidth <= 0
                || cardHeight <= 0) {
            return null;
        }
        double desiredX = (ndcX + 1.0) * 0.5 * viewportWidth + RIGHT_GAP;
        double desiredY = (1.0 - ndcY) * 0.5 * viewportHeight - cardHeight - UP_GAP;
        if (!Double.isFinite(desiredX) || !Double.isFinite(desiredY)) {
            return null;
        }
        return new Position(
                clampToViewport(desiredX, viewportWidth, cardWidth),
                clampToViewport(desiredY, viewportHeight, cardHeight));
    }

    private static int clampToViewport(double desired, int viewport, int card) {
        // Oversized cards stay at the origin rather than acquiring negative coordinates or changing scale.
        int available = Math.max(0, viewport - card);
        int margin = Math.min(SCREEN_MARGIN, available / 2);
        return (int) Math.round(Math.clamp(desired, margin, available - margin));
    }
}
