package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

class CheckpointFailureReasonTest {

    @Test
    void classifiesNormalCapacityFailures() {
        assertTrue(CheckpointFailureReason.classify("item destination rejected 1 stack(s)")
            .contains(CheckpointFailureReason.ITEM_CAPACITY));
        assertTrue(CheckpointFailureReason.classify("fluid Water x1000mB has no target capacity/filter")
            .contains(CheckpointFailureReason.FLUID_CAPACITY));
        assertTrue(CheckpointFailureReason.classify("no gas target accepted Air")
            .contains(CheckpointFailureReason.GAS_CAPACITY));
    }

    @Test
    void classifiesPortQueueAndSourceFailures() {
        assertTrue(CheckpointFailureReason.classify("no send ports: no plain packager on the staging container")
            .contains(CheckpointFailureReason.NO_SEND_PORT));
        assertTrue(CheckpointFailureReason.classify("send port enqueue failed for A")
            .contains(CheckpointFailureReason.SEND_QUEUE));
        assertTrue(CheckpointFailureReason.classify("could not extract fluid source package at slot 0")
            .contains(CheckpointFailureReason.SOURCE_PACKAGE));
    }

    @Test
    void unknownFailuresStillGetAReason() {
        assertEquals(Set.of(CheckpointFailureReason.UNKNOWN),
            CheckpointFailureReason.classify("something unexpected"));
        assertTrue(CheckpointFailureReason.classify("").isEmpty());
    }
}
