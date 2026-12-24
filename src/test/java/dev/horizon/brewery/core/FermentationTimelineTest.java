package dev.horizon.brewery.core;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FermentationTimelineTest {
    @Test
    void transitionsThroughSecondaryFermentationAndAgingUsingPreviousDeadline() {
        long startedAt = 1_000_000L;
        long firstDeadline = startedAt + 60_000L;
        VesselState initial = new VesselState(
                UUID.randomUUID(), 1, 64, 1, Map.of("WHEAT", 5),
                "beer", "ale", VesselState.Phase.FERMENTING,
                startedAt, firstDeadline, 1.0
        );

        VesselState secondary = FermentationTimeline.advance(initial, 30, 120);
        assertEquals(VesselState.Phase.SECONDARY_FERMENTING, secondary.phase());
        assertEquals(firstDeadline + 30_000L, secondary.readyAt());

        VesselState aging = FermentationTimeline.advance(secondary, 30, 120);
        assertEquals(VesselState.Phase.AGING, aging.phase());
        assertEquals(firstDeadline + 150_000L, aging.readyAt());

        VesselState ready = FermentationTimeline.advance(aging, 30, 120);
        assertEquals(VesselState.Phase.READY, ready.phase());
        assertEquals(0L, ready.readyAt());
    }

    @Test
    void zeroSecondaryTimeKeepsExistingSingleFermentationFlow() {
        long deadline = 5_000_000L;
        VesselState initial = new VesselState(
                UUID.randomUUID(), 0, 64, 0, Map.of("WHEAT", 3),
                "beer", "ale", VesselState.Phase.FERMENTING,
                deadline - 60_000L, deadline, 1.0
        );

        VesselState aging = FermentationTimeline.advance(initial, 0, 90);
        assertEquals(VesselState.Phase.AGING, aging.phase());
        assertEquals(deadline + 90_000L, aging.readyAt());

        VesselState ready = FermentationTimeline.advance(aging, 0, 90);
        assertEquals(VesselState.Phase.READY, ready.phase());
    }
}
