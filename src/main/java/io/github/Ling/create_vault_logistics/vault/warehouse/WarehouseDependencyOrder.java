package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Orders move intents so that a source tank/slot is drained before another move tries to
 * use the same slot as its destination. Cycles are left in their original order: the
 * package network's staging is the temporary buffer for those.
 */
final class WarehouseDependencyOrder {

    record Slot(String address, int tank) {
    }

    private WarehouseDependencyOrder() {
    }

    static <M> List<M> order(List<M> moves, Function<M, Slot> source,
                             Function<M, Slot> target) {
        if (moves.size() < 2) {
            return moves;
        }
        Map<Slot, List<Integer>> producers = new HashMap<>();
        for (int i = 0; i < moves.size(); i++) {
            producers.computeIfAbsent(source.apply(moves.get(i)), ignored -> new ArrayList<>())
                .add(i);
        }
        List<List<Integer>> edges = new ArrayList<>(moves.size());
        for (int i = 0; i < moves.size(); i++) {
            edges.add(new ArrayList<>());
        }
        for (int i = 0; i < moves.size(); i++) {
            Slot targetSlot = target.apply(moves.get(i));
            for (int producer : producers.getOrDefault(targetSlot, List.of())) {
                if (producer != i) {
                    // The producer must run first; list it as this move's prerequisite.
                    edges.get(i).add(producer);
                }
            }
        }

        List<M> ordered = new ArrayList<>(moves.size());
        Set<Integer> done = new HashSet<>();
        Set<Integer> visiting = new HashSet<>();
        for (int i = 0; i < moves.size(); i++) {
            visit(i, edges, visiting, done, ordered, moves);
        }
        return ordered;
    }

    private static <M> void visit(int node, List<List<Integer>> edges, Set<Integer> visiting,
                                  Set<Integer> done, List<M> ordered, List<M> moves) {
        if (done.contains(node) || !visiting.add(node)) {
            return;
        }
        for (int next : edges.get(node)) {
            visit(next, edges, visiting, done, ordered, moves);
        }
        visiting.remove(node);
        if (done.add(node)) {
            ordered.add(moves.get(node));
        }
    }
}
