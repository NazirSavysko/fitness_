package com.fitness.user.web;

import com.fitness.user.internal.service.ClientProfileService;
import com.fitness.user.internal.service.ClientProfileView;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 2 of docs/09 §9.4: the fitness profile at the top of the client card.
 *
 * <p>Read-only, and narrower than the owner's own profile — no address, no settings, no logins
 * (docs/02 §2.3). The access check is the interceptor {@code coaching} registers in front of every
 * {@code /clients/{clientId}} route; by the time this method runs, the caller is this person's
 * active trainer or the request is already a 404.
 */
@RestController
@RequestMapping("/api/{version}/clients/{clientId}")
@RequiredArgsConstructor
public class ClientProfileController {

    private final ClientProfileService clients;

    @GetMapping(path = "/profile", version = "1")
    public ClientProfileView profile(@PathVariable UUID clientId) {
        return clients.of(clientId);
    }
}
