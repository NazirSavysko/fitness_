package com.fitness.plan.internal.domain;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The one place ordering is maintained. Every structural change ends here, so {@code order_index}
 * is contiguous from zero with no gaps and no duplicates whichever operation ran.
 */
final class OrderedChildren {

    private OrderedChildren() {
    }

    static void reindex(List<? extends OrderedChild> children) {
        for (int index = 0; index < children.size(); index++) {
            children.get(index).assignOrderIndex(index);
        }
    }

    /**
     * Applies a complete ordered list of identifiers. Returns {@code false} — changing nothing —
     * when the request is not exactly the current set of children, which is what makes the
     * operation idempotent and incapable of leaving a gap.
     */
    static boolean reorder(List<? extends OrderedChild> children, List<UUID> requestedOrder) {
        Set<UUID> requested = new LinkedHashSet<>(requestedOrder);
        if (requested.size() != requestedOrder.size() || requested.size() != children.size()) {
            return false;
        }
        Map<UUID, Integer> positions = new HashMap<>(requestedOrder.size());
        for (int index = 0; index < requestedOrder.size(); index++) {
            positions.put(requestedOrder.get(index), index);
        }
        for (OrderedChild child : children) {
            if (!positions.containsKey(child.getId())) {
                return false;
            }
        }
        children.sort(Comparator.comparingInt(child -> positions.get(child.getId())));
        reindex(children);
        return true;
    }

    static <T extends OrderedChild> Optional<T> byId(List<T> children, UUID id) {
        return children.stream().filter(child -> child.getId().equals(id)).findFirst();
    }
}
