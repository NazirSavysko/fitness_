package com.fitness.auth.web;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.auth.internal.service.AccountDeletionService;
import com.fitness.auth.internal.service.AccountRegistrationService;
import com.fitness.auth.internal.service.AuthErrors;
import com.fitness.auth.internal.service.AuthenticationService;
import com.fitness.auth.internal.service.EmailVerificationService;
import com.fitness.auth.internal.service.PasswordService;
import com.fitness.auth.internal.service.SessionService;
import com.fitness.auth.internal.token.IssuedTokenPair;
import com.fitness.auth.internal.token.RefreshTokenService;
import com.fitness.auth.web.dto.AuthRequests.ChangePasswordRequest;
import com.fitness.auth.web.dto.AuthRequests.ForgotPasswordRequest;
import com.fitness.auth.web.dto.AuthRequests.LoginRequest;
import com.fitness.auth.web.dto.AuthRequests.RegisterRequest;
import com.fitness.auth.web.dto.AuthRequests.ResendVerificationRequest;
import com.fitness.auth.web.dto.AuthRequests.ResetPasswordRequest;
import com.fitness.auth.web.dto.AuthRequests.VerifyEmailRequest;
import com.fitness.auth.web.dto.AuthResponses.AccessTokenResponse;
import com.fitness.auth.web.dto.AuthResponses.DeletionScheduledResponse;
import com.fitness.auth.web.dto.AuthResponses.RegisteredResponse;
import com.fitness.auth.web.dto.AuthResponses.SessionListResponse;
import com.fitness.auth.web.dto.AuthResponses.SessionResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The endpoints of {@code docs/27-auth.md} §27.9. */
@RestController
@RequestMapping("/api/{version}/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AccountRegistrationService registrations;
    private final AuthenticationService authentication;
    private final EmailVerificationService emailVerification;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AccountDeletionService accountDeletions;
    private final RefreshTokenService refreshTokens;
    private final RefreshTokenCookies cookies;
    private final CurrentUserProvider currentUsers;

    @PostMapping(path = "/register", version = "1")
    public ResponseEntity<RegisteredResponse> register(@Valid @RequestBody RegisterRequest request) {
        AccountRegistrationService.RegisteredAccount account =
                registrations.register(request.email(), request.password());
        return ResponseEntity.created(URI.create("/api/v1/me"))
                .body(new RegisteredResponse(account.id(), account.email(), account.emailVerified()));
    }

    @PostMapping(path = "/login", version = "1")
    public ResponseEntity<AccessTokenResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        IssuedTokenPair tokens = authentication.login(
                request.email(),
                request.password(),
                clientAddress(httpRequest),
                httpRequest.getHeader(HttpHeaders.USER_AGENT));
        return tokenResponse(tokens);
    }

    @PostMapping(path = "/refresh", version = "1")
    public ResponseEntity<AccessTokenResponse> refresh(
            @CookieValue(name = RefreshTokenCookies.COOKIE_NAME, required = false)
            @Nullable String refreshCookie) {
        return tokenResponse(authentication.refresh(requireRefreshToken(refreshCookie)));
    }

    @PostMapping(path = "/logout", version = "1")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshTokenCookies.COOKIE_NAME, required = false)
            @Nullable String refreshCookie) {
        String presented = RefreshTokenCookies.read(refreshCookie);
        if (presented != null) {
            authentication.logout(presented);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .build();
    }

    @PostMapping(path = "/logout-all", version = "1")
    public ResponseEntity<Void> logoutAll() {
        authentication.logoutEverywhere(currentUser().userId());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .build();
    }

    @PostMapping(path = "/verify-email", version = "1")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        emailVerification.verify(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/verify-email/resend", version = "1")
    public ResponseEntity<Void> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        emailVerification.resend(request.email());
        return ResponseEntity.accepted().build();
    }

    /** Always 200: a different answer for a registered address would leak the address. */
    @PostMapping(path = "/password/forgot", version = "1")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwords.requestReset(request.email());
        return ResponseEntity.ok().build();
    }

    @PostMapping(path = "/password/reset", version = "1")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwords.reset(request.token(), request.newPassword());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .build();
    }

    @PostMapping(path = "/password/change", version = "1")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @CookieValue(name = RefreshTokenCookies.COOKIE_NAME, required = false)
            @Nullable String refreshCookie) {
        String presented = RefreshTokenCookies.read(refreshCookie);
        UUID keptSessionId = presented == null
                ? null
                : refreshTokens.sessionOf(presented).orElse(null);
        passwords.change(
                currentUser().userId(), request.currentPassword(), request.newPassword(), keptSessionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/sessions", version = "1")
    public SessionListResponse sessions(
            @CookieValue(name = RefreshTokenCookies.COOKIE_NAME, required = false)
            @Nullable String refreshCookie) {
        String presented = RefreshTokenCookies.read(refreshCookie);
        UUID currentSessionId = presented == null
                ? null
                : refreshTokens.sessionOf(presented).orElse(null);
        return new SessionListResponse(sessions.list(currentUser().userId(), currentSessionId).stream()
                .map(session -> new SessionResponse(
                        session.id(),
                        session.createdAt(),
                        session.lastUsedAt(),
                        session.ipAddress(),
                        session.userAgent(),
                        session.current()))
                .toList());
    }

    @DeleteMapping(path = "/sessions/{sessionId}", version = "1")
    public ResponseEntity<Void> terminateSession(@PathVariable UUID sessionId) {
        sessions.terminate(currentUser().userId(), sessionId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Requests deletion of the caller's own account (docs/03 §3.2).
     *
     * <p>202 rather than 204: nothing has been erased yet. The account stops being usable at once,
     * but the data survives the thirty-day grace period, and the response carries the date it runs
     * out so the client can say when rather than "soon". Cancelling within that window goes through
     * an administrator (docs/03 §3.2, docs/13 §13.1) and arrives with the {@code admin} module.
     */
    @DeleteMapping(path = "/account", version = "1")
    public ResponseEntity<DeletionScheduledResponse> requestAccountDeletion() {
        Instant erasedAfter = accountDeletions.requestDeletion(currentUser().userId());
        return ResponseEntity.accepted()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .body(new DeletionScheduledResponse(erasedAfter));
    }

    private ResponseEntity<AccessTokenResponse> tokenResponse(IssuedTokenPair tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        cookies.issue(tokens.refreshToken(), tokens.refreshTokenTtl()).toString())
                .body(AccessTokenResponse.bearer(
                        tokens.accessToken(), tokens.accessTokenTtl().toSeconds()));
    }

    private static String requireRefreshToken(@Nullable String cookieValue) {
        String presented = RefreshTokenCookies.read(cookieValue);
        if (presented == null) {
            throw AuthErrors.missingRefreshToken();
        }
        return presented;
    }

    private CurrentUser currentUser() {
        return currentUsers.requireCurrentUser();
    }

    private static @Nullable String clientAddress(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        return remoteAddress == null || remoteAddress.isBlank() ? null : remoteAddress;
    }
}
