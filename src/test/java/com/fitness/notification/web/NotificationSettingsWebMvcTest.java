package com.fitness.notification.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.configuration.ApiVersionConfiguration;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationSettingsPatch;
import com.fitness.notification.internal.service.NotificationSettingsService;
import com.fitness.notification.internal.service.NotificationSettingsView;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.GlobalExceptionHandler;
import com.fitness.shared.web.RequestIdFilter;
import java.util.Set;
import java.util.TreeMap;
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

/** The settings screen of docs/12 §12.2, as a client sees it. */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = NotificationSettingsWebMvcTest.WebTestConfiguration.class)
@WebAppConfiguration
class NotificationSettingsWebMvcTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-4000-8000-00000000000a");

    private MockMvc mvc;

    @jakarta.annotation.Resource
    private NotificationSettingsService settings;

    @jakarta.annotation.Resource
    private CurrentUserProvider currentUsers;

    @jakarta.annotation.Resource
    private WebApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(settings, currentUsers);
        mvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .addFilters(new RequestIdFilter())
                .build();
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                USER_ID, "ada@example.test", true, Set.of(ApplicationRole.USER)));
        when(settings.read(USER_ID)).thenReturn(view());
        when(settings.update(eq(USER_ID), any())).thenReturn(view());
    }

    @Test
    void theScreenShowsEveryOptionalTypeAndTheTwoSwitches() throws Exception {
        mvc.perform(get("/api/v1/me/notification-settings").with(user("u").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionalEnabled").value(true))
                .andExpect(jsonPath("$.digestMode").value(false))
                .andExpect(jsonPath("$.types.MESSAGE_RECEIVED").value(true));
    }

    /** docs/12 §12.2: the security types are not offered, because there is nothing to decide. */
    @Test
    void theScreenDoesNotOfferASwitchForASecurityType() throws Exception {
        mvc.perform(get("/api/v1/me/notification-settings").with(user("u").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.types.PASSWORD_RESET").doesNotExist());
    }

    @Test
    void aPatchAppliesOnlyWhatItCarries() throws Exception {
        mvc.perform(patch("/api/v1/me/notification-settings")
                        .with(user("u").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"digestMode\":true,\"types\":{\"MESSAGE_RECEIVED\":false}}"))
                .andExpect(status().isOk());

        verify(settings).update(eq(USER_ID), any(NotificationSettingsPatch.class));
    }

    @Test
    @DisplayName("Switching off a security type is refused rather than quietly accepted")
    void switchingOffASecurityTypeIsRefused() throws Exception {
        when(settings.update(eq(USER_ID), any())).thenThrow(new BadRequestException(
                ErrorCode.NOTIFICATION_TYPE_NOT_OPTIONAL, "PASSWORD_RESET cannot be switched off"));

        mvc.perform(patch("/api/v1/me/notification-settings")
                        .with(user("u").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"types\":{\"PASSWORD_RESET\":false}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_TYPE_NOT_OPTIONAL"));
    }

    @Test
    void anUnknownTypeIsRejectedBeforeAnythingIsWritten() throws Exception {
        mvc.perform(patch("/api/v1/me/notification-settings")
                        .with(user("u").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"types\":{\"NOT_A_TYPE\":false}}"))
                .andExpect(status().isBadRequest());

        verify(settings, never()).update(any(), any());
    }

    @Test
    void anAnonymousCallerSeesNothing() throws Exception {
        mvc.perform(get("/api/v1/me/notification-settings"))
                .andExpect(status().isUnauthorized());
    }

    private static NotificationSettingsView view() {
        TreeMap<NotificationType, Boolean> types = new TreeMap<>();
        types.put(NotificationType.MESSAGE_RECEIVED, true);
        types.put(NotificationType.PLAN_ASSIGNED, true);
        return new NotificationSettingsView(true, false, types);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    @Import({
            NotificationSettingsController.class,
            ApiVersionConfiguration.class,
            GlobalExceptionHandler.class,
            ApiProblemFactory.class
    })
    static class WebTestConfiguration {

        @Bean
        NotificationSettingsService notificationSettingsService() {
            return mock(NotificationSettingsService.class);
        }

        @Bean
        CurrentUserProvider currentUserProvider() {
            return mock(CurrentUserProvider.class);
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
