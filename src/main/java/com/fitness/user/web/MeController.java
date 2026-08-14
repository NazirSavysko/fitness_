package com.fitness.user.web;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/me")
public final class MeController {

    private final CurrentUserProvider currentUserProvider;

    public MeController(CurrentUserProvider currentUserProvider) {
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping(version = "1")
    public MeResponse me() {
        CurrentUser currentUser = currentUserProvider.requireCurrentUser();
        List<String> roles = currentUser.roles().stream()
                .map(Enum::name)
                .sorted(Comparator.naturalOrder())
                .toList();
        return new MeResponse(
                currentUser.userId(),
                currentUser.email(),
                currentUser.emailVerified(),
                roles
        );
    }

    public record MeResponse(
            UUID id,
            @Nullable String email,
            boolean emailVerified,
            List<String> roles
    ) {

        public MeResponse {
            roles = List.copyOf(roles);
        }
    }
}
