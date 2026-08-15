package com.fitness.auth.web.dto;

import com.fitness.auth.web.validation.StrongPassword;
import com.fitness.auth.web.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Every request body of the auth module.
 *
 * <p>{@code RegisterRequest} has an address and a password and nothing else. There is no role
 * field to ignore or strip: {@code USER} is decided by the service, so no payload can ask for
 * anything more.
 */
public final class AuthRequests {

    private AuthRequests() {
    }

    public record RegisterRequest(
            @NotBlank @ValidEmail String email,
            @NotBlank @StrongPassword String password
    ) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 200) String password
    ) {
    }

    public record VerifyEmailRequest(@NotBlank @Size(max = 128) String token) {
    }

    public record ResendVerificationRequest(@NotBlank @Size(max = 254) String email) {
    }

    public record ForgotPasswordRequest(@NotBlank @Size(max = 254) String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 128) String token,
            @NotBlank @StrongPassword String newPassword
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 200) String currentPassword,
            @NotBlank @StrongPassword String newPassword
    ) {
    }
}
