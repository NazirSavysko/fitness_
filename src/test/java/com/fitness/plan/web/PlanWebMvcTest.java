package com.fitness.plan.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.configuration.ApiVersionConfiguration;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.service.PlanBlockService;
import com.fitness.plan.internal.service.PlanBlockView;
import com.fitness.plan.internal.service.PlanDayService;
import com.fitness.plan.internal.service.PlanDayView;
import com.fitness.plan.internal.service.PlanExerciseService;
import com.fitness.plan.internal.service.PlanExerciseView;
import com.fitness.plan.internal.service.PlanService;
import com.fitness.plan.internal.service.PlanTemplateService;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.GlobalExceptionHandler;
import com.fitness.shared.web.RequestIdFilter;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PlanWebMvcTest.WebTestConfiguration.class)
@WebAppConfiguration
class PlanWebMvcTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID PLAN_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID DAY_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID BLOCK_ID = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final UUID PLAN_EXERCISE_ID = UUID.fromString("50000000-0000-4000-8000-000000000001");
    private static final UUID EXERCISE_ID = UUID.fromString("60000000-0000-4000-8000-000000000001");

    private MockMvc mvc;

    @jakarta.annotation.Resource
    private PlanService plans;

    @jakarta.annotation.Resource
    private PlanDayService days;

    @jakarta.annotation.Resource
    private PlanBlockService blocks;

    @jakarta.annotation.Resource
    private PlanExerciseService exercises;

    @jakarta.annotation.Resource
    private PlanTemplateService templates;

    @jakarta.annotation.Resource
    private ExerciseFacade catalogue;

    @jakarta.annotation.Resource
    private CurrentUserProvider currentUsers;

    @jakarta.annotation.Resource
    private WebApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(plans, days, blocks, exercises, templates, catalogue, currentUsers);
        mvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .addFilters(new RequestIdFilter())
                .build();
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                USER_ID, "user@example.test", true, Set.of(ApplicationRole.USER)));
        when(catalogue.findById(EXERCISE_ID)).thenReturn(Optional.of(new ExerciseSummary(
                EXERCISE_ID, "Bench press", "Chest", MeasurementType.WEIGHT_REPS, ExerciseCharacter.COMPOUND, null, false)));
    }

    @Test
    void addingAnExerciseToADayReturnsTheSingleBlockItCreated() throws Exception {
        when(days.addExercise(eq(DAY_ID), any())).thenReturn(block(BlockType.SINGLE));

        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exerciseId": "%s", "targetRepsMin": 8, "targetRepsMax": 10,
                                 "targetWeightKg": 80.0, "rounds": 3, "restAfterRoundSec": 120}
                                """.formatted(EXERCISE_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("SINGLE"))
                .andExpect(jsonPath("$.exercises[0].sets.length()").value(3));
    }

    /**
     * docs/05 §5.8. The body the builder actually sends when a person picks an exercise out of the
     * catalogue carries the exercise and nothing else. This used to be rejected with 400
     * MeasurementCompatibleTargets because targetRepsMin was null, which forced the three sets of
     * ten into the client — a business rule in React, which docs/24 §24.2 forbids.
     */
    @Test
    void addingAnExerciseWithNothingButItsIdentifierIsAccepted() throws Exception {
        when(days.addExercise(eq(DAY_ID), any())).thenReturn(block(BlockType.SINGLE));

        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exerciseId": "%s"}
                                """.formatted(EXERCISE_ID)))
                .andExpect(status().isCreated());
    }

    @Test
    void targetsThatDoNotMatchTheMeasurementTypeAreRejectedOnTheOffendingProperty() throws Exception {
        when(catalogue.findById(EXERCISE_ID)).thenReturn(Optional.of(new ExerciseSummary(
                EXERCISE_ID, "Plank", "Core", MeasurementType.TIME, null, null, false)));

        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exerciseId": "%s", "targetRepsMin": 8, "targetRepsMax": 10,
                                 "targetWeightKg": 80.0}
                                """.formatted(EXERCISE_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[?(@.field == 'targetWeightKg')]").exists())
                .andExpect(jsonPath("$.violations[?(@.field == 'targetRepsMin')]").exists());
    }

    @Test
    void anInvertedRepetitionRangeIsReportedOnItsOwnProperty() throws Exception {
        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exerciseId": "%s", "targetRepsMin": 12, "targetRepsMax": 8}
                                """.formatted(EXERCISE_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'targetRepsMin')]").exists());
    }

    @Test
    void aDropsetThatDoesNotDropIsRejectedOnTheOffendingStep() throws Exception {
        mvc.perform(put("/api/v1/plan-exercises/{id}/sets", PLAN_EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sets": [{"purpose": "WORKING", "technique": "DROPSET",
                                  "toFailure": true, "forcedReps": false, "cheating": false,
                                  "steps": [{"weightKg": 80.0, "reps": 8},
                                            {"weightKg": 100.0, "reps": 6}]}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'sets[0].steps[1].weightKg')]").exists());
    }

    @Test
    void aRestPauseWithDifferentWeightsIsRejected() throws Exception {
        mvc.perform(put("/api/v1/plan-exercises/{id}/sets", PLAN_EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sets": [{"purpose": "WORKING", "technique": "REST_PAUSE",
                                  "toFailure": false, "forcedReps": false, "cheating": false,
                                  "steps": [{"weightKg": 90.0, "reps": 6},
                                            {"weightKg": 80.0, "reps": 3}]}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'sets[0].steps[1].weightKg')]").exists());
    }

    @Test
    void aMalformedTempoIsRejected() throws Exception {
        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exerciseId": "%s", "targetRepsMin": 8, "targetRepsMax": 10,
                                 "tempo": "3-1-1"}
                                """.formatted(EXERCISE_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'tempo')]").exists());
    }

    @Test
    void aCircuitWithoutARestBetweenStationsIsRejected() throws Exception {
        mvc.perform(patch("/api/v1/plan-blocks/{blockId}", BLOCK_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rounds\": 3, \"circuit\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'restInsideRoundSec')]").exists());

        mvc.perform(patch("/api/v1/plan-blocks/{blockId}", BLOCK_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rounds\": 25}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[?(@.field == 'rounds')]").exists());
    }

    @Test
    void aReorderRequestCarriesTheCompleteOrderedArray() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(days.reorderBlocks(eq(DAY_ID), eq(List.of(first, second)))).thenReturn(day());

        mvc.perform(put("/api/v1/plan-days/{dayId}/blocks/order", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderedIds\": [\"%s\", \"%s\"]}".formatted(first, second)))
                .andExpect(status().isOk());
        verify(days).reorderBlocks(DAY_ID, List.of(first, second));

        mvc.perform(put("/api/v1/plan-days/{dayId}/blocks/order", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderedIds\": [\"%s\", \"%s\"]}".formatted(first, first)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void collapsingDifferingSetsReachesTheClientWithItsOwnCode() throws Exception {
        when(exercises.switchMode(PLAN_EXERCISE_ID, false)).thenThrow(new ConflictException(
                ErrorCode.PLAN_MODE_SETS_DIFFER, "Set 2 differs from the first one"));

        mvc.perform(post("/api/v1/plan-exercises/{id}/mode", PLAN_EXERCISE_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\": \"SIMPLE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAN_MODE_SETS_DIFFER"));
    }

    @Test
    void mergingTakesTheBlockIdentifiersAndReturnsTheSuperset() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(days.merge(eq(DAY_ID), any())).thenReturn(block(BlockType.SUPERSET));

        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks/merge", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIds\": [\"%s\", \"%s\"]}".formatted(first, second)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("SUPERSET"));

        mvc.perform(post("/api/v1/plan-days/{dayId}/blocks/merge", DAY_ID)
                        .with(user("user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIds\": [\"%s\"]}".formatted(first)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsArePaginatedAndTheirSizeIsBounded() throws Exception {
        when(plans.list(any())).thenAnswer(invocation ->
                org.springframework.data.domain.Page.empty(invocation.getArgument(0)));

        mvc.perform(get("/api/v1/plans").with(user("user").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20));

        mvc.perform(get("/api/v1/plans?size=101").with(user("user").roles("USER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private static PlanDayView day() {
        return new PlanDayView(DAY_ID, PLAN_ID, "Chest", 0, null, List.of(block(BlockType.SINGLE)));
    }

    private static PlanBlockView block(BlockType type) {
        return new PlanBlockView(BLOCK_ID, type, 0, 3, 120, 0, null, List.of(exercise()));
    }

    private static PlanExerciseView exercise() {
        PlanSetSnapshot set = new PlanSetSnapshot(
                0, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                List.of(new PlanStepSnapshot(0, new BigDecimal("80.00"), 8, 10, null, null)));
        return new PlanExerciseView(
                PLAN_EXERCISE_ID, EXERCISE_ID, "Bench press", MeasurementType.WEIGHT_REPS, 0,
                8, 10, new BigDecimal("80.00"), null, null, null, null, null, 120, false,
                SetTechnique.NORMAL, null, false, List.of(),
                List.of(set, set, set));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    @Import({
            PlanController.class,
            PlanDayController.class,
            PlanBlockController.class,
            PlanExerciseController.class,
            PlanTemplateController.class,
            PlanWebAccess.class,
            ApiVersionConfiguration.class,
            GlobalExceptionHandler.class,
            ApiProblemFactory.class
    })
    static class WebTestConfiguration {

        @Bean
        PlanService planService() {
            return mock(PlanService.class);
        }

        @Bean
        PlanDayService planDayService() {
            return mock(PlanDayService.class);
        }

        @Bean
        PlanBlockService planBlockService() {
            return mock(PlanBlockService.class);
        }

        @Bean
        PlanExerciseService planExerciseService() {
            return mock(PlanExerciseService.class);
        }

        @Bean
        PlanTemplateService planTemplateService() {
            return mock(PlanTemplateService.class);
        }

        @Bean
        ExerciseFacade exerciseFacade() {
            return mock(ExerciseFacade.class);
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
