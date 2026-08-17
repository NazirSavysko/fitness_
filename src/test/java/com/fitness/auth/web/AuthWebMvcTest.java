package com.fitness.auth.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.auth.internal.service.AccountRegistrationService;
import com.fitness.auth.internal.service.AuthErrors;
import com.fitness.auth.internal.service.AuthenticationService;
import com.fitness.auth.internal.service.EmailVerificationService;
import com.fitness.auth.internal.service.PasswordService;
import com.fitness.auth.internal.service.SessionService;
import com.fitness.auth.internal.token.IssuedTokenPair;
import com.fitness.auth.internal.token.RefreshTokenService;
import com.fitness.configuration.ApiVersionConfiguration;
import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.GlobalExceptionHandler;
import com.fitness.shared.web.RequestIdFilter;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** The HTTP contract of the auth endpoints: what leaks, what does not, and what is refused. */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AuthWebMvcTest.WebTestConfiguration.class)
@WebAppConfiguration
class AuthWebMvcTest {

    private MockMvc mvc;

    @jakarta.annotation.Resource
    private AccountRegistrationService registrations;

    @jakarta.annotation.Resource
    private AuthenticationService authentication;

    @jakarta.annotation.Resource
    private PasswordService passwords;

    @jakarta.annotation.Resource
    private EmailVerificationService emailVerification;

    @jakarta.annotation.Resource
    private com.fitness.auth.internal.service.AccountDeletionService accountDeletions;

    @jakarta.annotation.Resource
    private WebApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(registrations, authentication, passwords, emailVerification, accountDeletions);
        mvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .addFilters(new RequestIdFilter())
                .build();
    }

    /**
     * No payload can ask for a role. The request record has no such component, so whether the
     * extra fields are rejected outright or dropped, the service is called with an address and a
     * password and the account it creates is a plain {@code USER}.
     */
    @Test
    void registrationCannotRequestARole() throws Exception {
        when(registrations.register(any(), any())).thenReturn(
                new AccountRegistrationService.RegisteredAccount(
                        UUID.randomUUID(), "member@example.test", false));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.test",
                                 "password":"correct horse battery staple",
                                 "roles":["ADMIN"],"role":"ADMIN","admin":true}"""))
                .andExpect(result -> org.assertj.core.api.Assertions
                        .assertThat(result.getResponse().getStatus())
                        .isIn(201, 400))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("ADMIN"))));

        verify(registrations, never()).register(any(), org.mockito.ArgumentMatchers.contains("ADMIN"));
        org.assertj.core.api.Assertions.assertThat(
                        java.util.Arrays.stream(
                                        com.fitness.auth.web.dto.AuthRequests.RegisterRequest.class
                                                .getRecordComponents())
                                .map(java.lang.reflect.RecordComponent::getName)
                                .toList())
                .containsExactly("email", "password");
    }

    /**
     * docs/03 §3.2: asking to be deleted is accepted, not carried out. 202 rather than 204 says so,
     * and the response carries the date the data actually goes so the client can name it.
     */
    @Test
    void requestingAccountDeletionIsAcceptedAndClearsTheRefreshCookie() throws Exception {
        java.time.Instant erasedAfter = java.time.Instant.parse("2026-09-16T10:00:00Z");
        when(accountDeletions.requestDeletion(any())).thenReturn(erasedAfter);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/auth/account")
                        .with(user("member")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.erasedAfter").value("2026-09-16T10:00:00Z"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("Max-Age=0")));

        verify(accountDeletions).requestDeletion(
                UUID.fromString("10000000-0000-0000-0000-000000000001"));
    }

    @Test
    void requestingAccountDeletionRequiresAuthentication() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/auth/account"))
                .andExpect(status().isUnauthorized());

        verify(accountDeletions, never()).requestDeletion(any());
    }

    @Test
    void registrationAcceptsAnAddressAndPasswordAndReturnsNoSecret() throws Exception {
        UUID id = UUID.randomUUID();
        when(registrations.register(any(), any())).thenReturn(
                new AccountRegistrationService.RegisteredAccount(id, "member@example.test", false));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.test","password":"correct horse battery staple"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void aShortPasswordIsRejectedAndTheValueIsNotEchoed() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.test","password":"short1234"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("short1234"))));
    }

    @Test
    void loginPutsTheRefreshTokenInAnHttpOnlyCookieAndNotInTheBody() throws Exception {
        when(authentication.login(any(), any(), any(), any())).thenReturn(new IssuedTokenPair(
                "access-token-value", Duration.ofMinutes(15),
                "refresh-token-value", Duration.ofDays(30), UUID.randomUUID()));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.test","password":"correct horse battery staple"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token-value"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.allOf(
                                org.hamcrest.Matchers.containsString("HttpOnly"),
                                org.hamcrest.Matchers.containsString("SameSite=Strict"),
                                org.hamcrest.Matchers.containsString("Path=/api/v1/auth"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("refresh-token-value"))));
    }

    @Test
    void anUnknownAddressAndAWrongPasswordProduceTheSameResponse() throws Exception {
        when(authentication.login(any(), any(), any(), any()))
                .thenThrow(AuthErrors.invalidCredentials());

        String unknown = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@example.test","password":"correct horse battery staple"}"""))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        String wrongPassword = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.test","password":"a completely wrong one"}"""))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(withoutRequestId(unknown))
                .isEqualTo(withoutRequestId(wrongPassword));
    }

    @Test
    void forgotPasswordAnswers200ForAnUnknownAddress() throws Exception {
        mvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@example.test"}"""))
                .andExpect(status().isOk());

        verify(passwords).requestReset("nobody@example.test");
    }

    @Test
    void refreshWithoutTheCookieIsRefused() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isBadRequest());

        verify(authentication, never()).refresh(any());
    }

    @Test
    void logoutAllRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/v1/auth/logout-all"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/auth/logout-all").with(user("member").roles("USER")))
                .andExpect(status().isNoContent());
    }

    private static String withoutRequestId(String body) {
        return body.replaceAll("\"requestId\"\\s*:\\s*\"[^\"]*\"", "\"requestId\":\"\"")
                .replaceAll("\"instance\"\\s*:\\s*\"[^\"]*\"", "\"instance\":\"\"");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    @Import({
            AuthController.class,
            ApiVersionConfiguration.class,
            GlobalExceptionHandler.class,
            ApiProblemFactory.class
    })
    static class WebTestConfiguration {

        @Bean
        AccountRegistrationService accountRegistrationService() {
            return mock(AccountRegistrationService.class);
        }

        @Bean
        AuthenticationService authenticationService() {
            return mock(AuthenticationService.class);
        }

        @Bean
        EmailVerificationService emailVerificationService() {
            return mock(EmailVerificationService.class);
        }

        @Bean
        PasswordService passwordService() {
            return mock(PasswordService.class);
        }

        @Bean
        SessionService sessionService() {
            return mock(SessionService.class);
        }

        @Bean
        com.fitness.auth.internal.service.AccountDeletionService accountDeletionService() {
            return mock(com.fitness.auth.internal.service.AccountDeletionService.class);
        }

        @Bean
        RefreshTokenService refreshTokenService() {
            return mock(RefreshTokenService.class);
        }

        @Bean
        CurrentUserProvider currentUserProvider() {
            CurrentUserProvider provider = mock(CurrentUserProvider.class);
            when(provider.requireCurrentUser()).thenReturn(new com.fitness.auth.api.CurrentUser(
                    UUID.fromString("10000000-0000-0000-0000-000000000001"),
                    "member@example.test",
                    true,
                    java.util.Set.of(com.fitness.auth.api.ApplicationRole.USER)));
            return provider;
        }

        @Bean
        RefreshTokenCookies refreshTokenCookies() {
            MockEnvironment environment = new MockEnvironment();
            environment.setActiveProfiles("local");
            return new RefreshTokenCookies(environment);
        }

        /** Mirrors production: the anonymous auth endpoints are open, everything else is not. */
        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(authorize -> authorize
                            .requestMatchers(org.springframework.http.HttpMethod.POST,
                                    "/api/*/auth/register",
                                    "/api/*/auth/login",
                                    "/api/*/auth/refresh",
                                    "/api/*/auth/logout",
                                    "/api/*/auth/verify-email",
                                    "/api/*/auth/verify-email/resend",
                                    "/api/*/auth/password/forgot",
                                    "/api/*/auth/password/reset").permitAll()
                            .anyRequest().authenticated())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint((request, response, exception) -> response.sendError(401)));
            return http.build();
        }
    }
}
