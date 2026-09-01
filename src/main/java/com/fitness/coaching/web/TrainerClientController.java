package com.fitness.coaching.web;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.coaching.internal.service.TrainerClientService;
import com.fitness.shared.web.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 1 of docs/09 §9.4: the people this trainer works with.
 *
 * <p>Names and photographs only — <strong>no activity</strong>. Recent activity lives in
 * {@code workout} at level 7, and this module sits at level 3; reaching up for it is the one thing
 * docs/49 §3 forbids outright. The screen asks this endpoint and the activity endpoint and merges
 * the two, which is what docs/22 §22.1 means by returning entities rather than screens.
 *
 * <p>There is no {@code clientId} in the path and none is needed: a trainer can only ever be handed
 * their own clients.
 */
@RestController
@RequestMapping("/api/{version}/trainer/clients")
@RequiredArgsConstructor
public class TrainerClientController {

    private final TrainerClientService clients;
    private final CurrentUserProvider currentUsers;

    @GetMapping(version = "1")
    public PageResponse<TrainerClientService.TrainerClientView> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return PageResponse.from(clients.listFor(
                currentUsers.requireCurrentUser().userId(), PageRequest.of(page, size)));
    }
}
