package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class WarehouseDependencyOrderTest {

    private record Move(String source, int sourceTank, String target, int targetTank) {
    }

    @Test
    void movesThatFreeAnotherMovesTargetAreSentFirst() {
        Move intoOccupied = new Move("A", 0, "B", 0);
        Move freesB = new Move("B", 0, "C", 0);

        List<Move> ordered = WarehouseDependencyOrder.order(
            List.of(intoOccupied, freesB),
            move -> new WarehouseDependencyOrder.Slot(move.source(), move.sourceTank()),
            move -> new WarehouseDependencyOrder.Slot(move.target(), move.targetTank()));

        assertEquals(List.of(freesB, intoOccupied), ordered);
    }

    @Test
    void cyclesAreKeptInsteadOfDropped() {
        Move a = new Move("A", 0, "B", 0);
        Move b = new Move("B", 0, "A", 0);

        List<Move> ordered = WarehouseDependencyOrder.order(
            List.of(a, b),
            move -> new WarehouseDependencyOrder.Slot(move.source(), move.sourceTank()),
            move -> new WarehouseDependencyOrder.Slot(move.target(), move.targetTank()));

        assertEquals(2, ordered.size());
    }
}
