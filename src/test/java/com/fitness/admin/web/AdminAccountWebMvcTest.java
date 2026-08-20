package com.fitness.admin.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.admin.internal.service.AdminAccountCard;
import com.fitness.admin.internal.service.AdminAccountService;
import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.configuration.ApiVersionConfiguration;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.GlobalExceptionHandler;
import com.fitness.shared.web.RequestIdFilter;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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

/** docs/53 §10: access, refusals, and what actually comes back over the wire. */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AdminAccountWebMvcTest.WebTestConfiguration.class)
@WebAppConfiguration
class AdminAccountWebMvcTest {

    private static final UUID SUBJECT = UUID.fromString("70000000-0000-4000-8000-000000000001");

    private MockMvc mvc;

    @jakarta.annotation.Resource
    private AdminAccountService accounts;

    @jakarta.annotation.Resource
    private WebApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(accounts);
        mvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .addFilters(new RequestIdFilter())
                .build();
    }

    /** docs/53 §4: method security, not a URL pattern that somebody could route around. */
    @Test
    @DisplayName("An ordinary user is refused every administrative endpoint")
    void aNonAdministratorIsRefused() throws Exception {
        mvc.perform(get("/api/v1/admin/accounts").with(user("u").roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/accounts/{id}", SUBJECT).with(user("u").roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/accounts/{id}/block", SUBJECT)
                        .with(user("u").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"spam\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/admin/accounts/{id}/roles/trainer", SUBJECT)
                        .with(user("u").roles("USER")))
                .andExpect(status().isForbidden());

        verify(accounts, never()).block(any(), any(), any());
    }

    @Test
    void anAnonymousCallerIsRefused() throws Exception {
        mvc.perform(get("/api/v1/admin/accounts")).andExpect(status().isUnauthorized());
    }

    /** docs/13 §13.4: an empty reason is not a reason, and the request never reaches the service. */
    @Test
    void blockingWithoutAReasonIsRejectedAtTheEdge() throws Exception {
        mvc.perform(post("/api/v1/admin/accounts/{id}/block", SUBJECT)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(accounts, never()).block(any(), any(), any());
    }

    @Test
    void blockingWithAReasonPassesItThrough() throws Exception {
        mvc.perform(post("/api/v1/admin/accounts/{id}/block", SUBJECT)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"spam\"}"))
                .andExpect(status().isNoContent());

        // docs/13 §13.3 wants the address the action came from, and MockMvc supplies a real one.
        verify(accounts).block(SUBJECT, "spam", "127.0.0.1");
    }

    @Test
    void anAdministratorBlockingThemselvesGetsAProblemRatherThanASilentSuccess() throws Exception {
        org.mockito.Mockito.doThrow(new ForbiddenException(
                        ErrorCode.ADMIN_SELF_ACTION_NOT_ALLOWED, "not on yourself"))
                .when(accounts).block(any(), any(), any());

        mvc.perform(post("/api/v1/admin/accounts/{id}/block", SUBJECT)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"spam\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_SELF_ACTION_NOT_ALLOWED"));
    }

    /**
     * docs/53 §10 tests 5–9, against the serialised response: counts, and no field that could hold
     * a message, a video, a programme or a session.
     */
    @Test
    void theAccountCardSerialisesCountsAndNothingElse() throws Exception {
        when(accounts.card(SUBJECT)).thenReturn(new AdminAccountCard(
                SUBJECT, "ada@example.test", "Ада", true, Set.of(ApplicationRole.TRAINER),
                AccountState.ACTIVE, null,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-08-01T00:00:00Z"),
                42L, 2L, false));

        mvc.perform(get("/api/v1/admin/accounts/{id}", SUBJECT).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutCount").value(42))
                .andExpect(jsonPath("$.clientCount").value(2))
                .andExpect(jsonPath("$.hasTrainer").value(false))
                .andExpect(jsonPath("$.workouts").doesNotExist())
                .andExpect(jsonPath("$.messages").doesNotExist())
                .andExpect(jsonPath("$.videos").doesNotExist())
                .andExpect(jsonPath("$.plans").doesNotExist())
                .andExpect(jsonPath("$.exercises").doesNotExist());
    }

    /** There is no such route, and this is the test that says so out loud. */
    @Test
    void thereIsNoImpersonationEndpoint() throws Exception {
        mvc.perform(post("/api/v1/admin/accounts/{id}/impersonate", SUBJECT)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/accounts/{id}/token", SUBJECT)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    @Import({
            AdminAccountController.class,
            ApiVersionConfiguration.class,
            GlobalExceptionHandler.class,
            ApiProblemFactory.class
    })
    static class WebTestConfiguration {

        @Bean
        AdminAccountService adminAccountService() {
            return mock(AdminAccountService.class);
        }

        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint((request, response, exception) ->
                                    response.sendError(401)));
            return http.build();
        }
    }
}
