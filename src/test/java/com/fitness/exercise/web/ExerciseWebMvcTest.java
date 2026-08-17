package com.fitness.exercise.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.configuration.ApiVersionConfiguration;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.service.ExerciseAdminService;
import com.fitness.exercise.internal.service.ExerciseCardView;
import com.fitness.exercise.internal.service.ExerciseCatalogService;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.internal.service.FavoriteService;
import com.fitness.exercise.internal.service.ReferenceView;
import com.fitness.exercise.internal.service.SubmissionService;
import com.fitness.exercise.internal.service.SubmissionView;
import com.fitness.exercise.internal.domain.SubmissionStatus;
import com.fitness.exercise.internal.video.VideoUrlResolver;
import com.fitness.exercise.internal.video.VimeoUrlParser;
import com.fitness.exercise.internal.video.YouTubeUrlParser;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.NotFoundException;
import com.fitness.shared.error.PreconditionFailedException;
import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.GlobalExceptionHandler;
import com.fitness.shared.web.RequestIdFilter;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = ExerciseWebMvcTest.WebTestConfiguration.class)
@WebAppConfiguration
class ExerciseWebMvcTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID EXERCISE_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID MUSCLE_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID EQUIPMENT_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");

    private MockMvc mvc;

    @jakarta.annotation.Resource
    private ExerciseCatalogService catalog;

    @jakarta.annotation.Resource
    private FavoriteService favorites;

    @jakarta.annotation.Resource
    private SubmissionService submissions;

    @jakarta.annotation.Resource
    private ExerciseAdminService admin;

    @jakarta.annotation.Resource
    private ExerciseReferenceService references;

    @jakarta.annotation.Resource
    private CurrentUserProvider currentUsers;

    @jakarta.annotation.Resource
    private WebApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(catalog, favorites, submissions, admin, references, currentUsers);
        mvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .addFilters(new RequestIdFilter())
                .build();
        when(currentUsers.requireCurrentUser()).thenReturn(currentUser(true, ApplicationRole.USER));
        when(references.isKnownMuscleGroup(any())).thenReturn(true);
        when(references.unknownEquipmentIds(any())).thenReturn(Set.of());
        when(references.activeEquipmentCodes(any())).thenReturn(Set.of());
        when(catalog.search(any(), any())).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(1);
            return Page.empty(pageable);
        });
    }

    @Test
    void v1BrowseIsAuthenticatedAndUsesDefaultPagination() throws Exception {
        mvc.perform(get("/api/v1/exercises").with(user("user").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));

        verify(catalog).search(any(), eq(org.springframework.data.domain.PageRequest.of(0, 20)));
    }

    @Test
    void unauthenticatedBrowseIs401AndUnsupportedVersionIs400() throws Exception {
        mvc.perform(get("/api/v1/exercises"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v2/exercises").with(user("user").roles("USER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unverifiedUserMayBrowseButCannotMutateFavoriteOrSubmit() throws Exception {
        when(currentUsers.requireCurrentUser()).thenReturn(currentUser(false, ApplicationRole.USER));

        mvc.perform(get("/api/v1/exercises").with(user("user").roles("USER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/exercises")
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation("\"WEIGHT_REPS\"", "[]")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/exercises/{id}/favorite", EXERCISE_ID)
                        .with(user("user").roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/exercises/{id}/submissions", EXERCISE_ID)
                        .with(user("user").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void createdSubmissionLocationCanBeResolvedByItsOwner() throws Exception {
        UUID submissionId = UUID.fromString("50000000-0000-0000-0000-000000000001");
        SubmissionView submission = new SubmissionView(
                submissionId,
                EXERCISE_ID,
                USER_ID,
                SubmissionStatus.PENDING,
                null,
                null,
                null,
                null,
                Instant.parse("2026-08-14T12:00:00Z"),
                0L
        );
        when(submissions.submit(EXERCISE_ID)).thenReturn(submission);
        when(submissions.getMine(submissionId)).thenReturn(submission);

        mvc.perform(post("/api/v1/exercises/{id}/submissions", EXERCISE_ID)
                        .with(user("user").roles("USER")))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "/api/v1/me/exercise-submissions/" + submissionId));
        mvc.perform(get("/api/v1/me/exercise-submissions/{id}", submissionId)
                        .with(user("user").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"0\""));
    }

    @Test
    void createdReferenceLocationCanBeResolvedByAdministrator() throws Exception {
        when(currentUsers.requireCurrentUser()).thenReturn(currentUser(true, ApplicationRole.ADMIN));
        ReferenceView created = new ReferenceView(
                MUSCLE_ID, "NEW_GROUP", "New group", "TORSO", true, 10);
        when(references.createMuscleGroup(any())).thenReturn(created);
        when(references.getMuscleGroup(MUSCLE_ID)).thenReturn(created);

        mvc.perform(post("/api/v1/admin/exercise-muscle-groups")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "NEW_GROUP",
                                  "name": "New group",
                                  "bodyPart": "TORSO",
                                  "orderIndex": 10,
                                  "active": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        HttpHeaders.LOCATION,
                        "/api/v1/admin/exercise-muscle-groups/" + MUSCLE_ID
                ));
        mvc.perform(get("/api/v1/admin/exercise-muscle-groups/{id}", MUSCLE_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NEW_GROUP"));
    }

    @Test
    void userAndUnverifiedAdminCannotUseAdminEndpoints() throws Exception {
        mvc.perform(get("/api/v1/admin/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER")))
                .andExpect(status().isForbidden());

        when(currentUsers.requireCurrentUser()).thenReturn(currentUser(false, ApplicationRole.ADMIN));
        mvc.perform(get("/api/v1/admin/exercises/{id}", EXERCISE_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void createRequiresMeasurementButUpdateAllowsItToBeAbsent() throws Exception {
        mvc.perform(post("/api/v1/exercises")
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation("null", "[]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'measurementType')]").exists());

        when(catalog.updatePersonal(eq(EXERCISE_ID), any(), eq(7L), any())).thenReturn(card(8L));
        mvc.perform(put("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .header(HttpHeaders.IF_MATCH, "\"7\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation("null", "[]")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"8\""));
    }

    @Test
    void updateMayRepeatButCannotChangeThePersistedMeasurementType() throws Exception {
        when(catalog.updatePersonal(eq(EXERCISE_ID), any(), eq(7L), any())).thenThrow(
                new BadRequestException(
                        ErrorCode.EXERCISE_MEASUREMENT_IMMUTABLE,
                        "Measurement type is immutable"
                )
        );

        mvc.perform(put("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .header(HttpHeaders.IF_MATCH, "\"7\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation("\"REPS_ONLY\"", "[]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EXERCISE_MEASUREMENT_IMMUTABLE"));
    }

    @Test
    void invalidVideoAndCrossFieldMeasurementPointAtExactProperties() throws Exception {
        mvc.perform(post("/api/v1/exercises")
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation(
                                "\"WEIGHT_REPS\"",
                                "[{\"url\":\"https://youtube.com.evil.example/watch?v=ABCdef12345\"}]"
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'videos[0].url')]").exists());

        when(references.activeEquipmentCodes(any())).thenReturn(Set.of("BARBELL"));
        mvc.perform(post("/api/v1/exercises")
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMutation("\"REPS_ONLY\"", "[]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'measurementType')]").exists());
    }

    @Test
    void mutationsEnforceStrongEtagAndMapStaleVersionTo412() throws Exception {
        String body = validMutation("null", "[]");
        mvc.perform(put("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is(428));
        mvc.perform(put("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .header(HttpHeaders.IF_MATCH, "W/\"7\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        when(catalog.updatePersonal(eq(EXERCISE_ID), any(), eq(7L), any())).thenThrow(
                new PreconditionFailedException(ErrorCode.STALE_RESOURCE_VERSION, "stale")
        );
        mvc.perform(put("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .header(HttpHeaders.IF_MATCH, "\"7\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void privacy404AndPageLimitValidationUseProblemResponses() throws Exception {
        when(catalog.getCard(eq(EXERCISE_ID), any())).thenThrow(
                new NotFoundException(ErrorCode.EXERCISE_NOT_FOUND, "Exercise was not found")
        );
        mvc.perform(get("/api/v1/exercises/{id}", EXERCISE_ID)
                        .with(user("user").roles("USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EXERCISE_NOT_FOUND"));

        mvc.perform(get("/api/v1/exercises?size=101")
                        .with(user("user").roles("USER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private static CurrentUser currentUser(boolean verified, ApplicationRole role) {
        return new CurrentUser(USER_ID, "user@example.test", verified, Set.of(role));
    }

    private static ExerciseCardView card(long version) {
        ReferenceView muscle = new ReferenceView(MUSCLE_ID, "BACK", "Back", "TORSO", true, 1);
        ReferenceView equipment = new ReferenceView(
                EQUIPMENT_ID, "BARBELL", "Barbell", null, true, 1);
        return new ExerciseCardView(
                EXERCISE_ID,
                "Deadlift",
                null,
                null,
                muscle,
                List.of(),
                List.of(equipment),
                MeasurementType.WEIGHT_REPS,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                false,
                true,
                true,
                false,
                false,
                version
        );
    }

    private static String validMutation(String measurementTypeJson, String videosJson) {
        return """
                {
                  "name": "Deadlift",
                  "description": null,
                  "commonMistakes": null,
                  "primaryMuscleGroupId": "%s",
                  "secondaryMuscleGroupIds": [],
                  "equipmentIds": ["%s"],
                  "measurementType": %s,
                  "character": null,
                  "movementType": null,
                  "difficulty": null,
                  "laterality": null,
                  "imageMediaId": null,
                  "videos": %s,
                  "alternativeExerciseIds": []
                }
                """.formatted(MUSCLE_ID, EQUIPMENT_ID, measurementTypeJson, videosJson);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    @Import({
            ExerciseCatalogController.class,
            ExerciseFavoriteController.class,
            ExerciseSubmissionController.class,
            AdminExerciseController.class,
            ExerciseReferenceController.class,
            AdminExerciseReferenceController.class,
            ExerciseWebAccess.class,
            VideoUrlResolver.class,
            YouTubeUrlParser.class,
            VimeoUrlParser.class,
            ApiVersionConfiguration.class,
            GlobalExceptionHandler.class,
            ApiProblemFactory.class
    })
    static class WebTestConfiguration {

        @Bean
        ExerciseCatalogService exerciseCatalogService() {
            return mock(ExerciseCatalogService.class);
        }

        @Bean
        FavoriteService favoriteService() {
            return mock(FavoriteService.class);
        }

        @Bean
        SubmissionService submissionService() {
            return mock(SubmissionService.class);
        }

        @Bean
        ExerciseAdminService exerciseAdminService() {
            return mock(ExerciseAdminService.class);
        }

        @Bean
        ExerciseReferenceService exerciseReferenceService() {
            return mock(ExerciseReferenceService.class);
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
                            .authenticationEntryPoint((request, response, exception) -> response.sendError(401)));
            return http.build();
        }
    }
}
