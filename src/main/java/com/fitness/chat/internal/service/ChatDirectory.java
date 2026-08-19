package com.fitness.chat.internal.service;

import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The only door from this module to {@code user}, and it is deliberately one method wide: turning
 * sender identifiers into names and photographs.
 *
 * <p>Always in bulk. A page of fifty messages from two people is one call, not fifty — a loop across
 * a module boundary is invisible in a unit test and obvious in production.
 */
@Component
@RequiredArgsConstructor
class ChatDirectory {

    private final UserFacade users;

    Map<UUID, UserSummary> namesOf(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Set<UUID> distinct = new LinkedHashSet<>(userIds);
        return users.findUsers(distinct);
    }
}
