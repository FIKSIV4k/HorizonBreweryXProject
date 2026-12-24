package dev.horizon.brewery.core;

/**
 * Pure, persistence-friendly fermentation stage transitions.
 *
 * Every stage deadline is calculated from the previous deadline rather than
 * the current server tick, so a server restart never adds or removes brewing time.
 */
public final class FermentationTimeline {
    private FermentationTimeline() {
    }

    public static VesselState advance(VesselState current, long secondaryFermentationSeconds, long agingSeconds) {
        if (current == null || current.readyAt() <= 0L) {
            return current;
        }

        long previousDeadline = current.readyAt();

        if (current.phase() == VesselState.Phase.FERMENTING && secondaryFermentationSeconds > 0L) {
            return current.withPhase(
                    current.recipeId(),
                    current.yeastId(),
                    VesselState.Phase.SECONDARY_FERMENTING,
                    current.startedAt(),
                    addSeconds(previousDeadline, secondaryFermentationSeconds),
                    current.quality()
            );
        }

        if ((current.phase() == VesselState.Phase.FERMENTING
                || current.phase() == VesselState.Phase.SECONDARY_FERMENTING)
                && agingSeconds > 0L) {
            return current.withPhase(
                    current.recipeId(),
                    current.yeastId(),
                    VesselState.Phase.AGING,
                    current.startedAt(),
                    addSeconds(previousDeadline, agingSeconds),
                    current.quality()
            );
        }

        if (current.phase() == VesselState.Phase.FERMENTING
                || current.phase() == VesselState.Phase.SECONDARY_FERMENTING
                || current.phase() == VesselState.Phase.AGING) {
            return current.withPhase(
                    current.recipeId(),
                    current.yeastId(),
                    VesselState.Phase.READY,
                    current.startedAt(),
                    0L,
                    current.quality()
            );
        }

        return current;
    }

    private static long addSeconds(long timestamp, long seconds) {
        if (seconds <= 0L) {
            return timestamp;
        }
        if (seconds > (Long.MAX_VALUE - timestamp) / 1_000L) {
            return Long.MAX_VALUE;
        }
        return timestamp + seconds * 1_000L;
    }
}
