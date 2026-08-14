package com.fitness.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Method;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.method.MethodValidationResult;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class GlobalExceptionHandlerTest {

    @Test
    void methodValidation_requestParameters_returnsFieldViolationsAndRedactsEmail() throws Exception {
        FixtureController target = new FixtureController();
        Method method = FixtureController.class.getDeclaredMethod("search", int.class, String.class);
        ParameterValidationResult limit = result(
                method,
                0,
                0,
                new DefaultMessageSourceResolvable(
                        new String[]{"Min.fixture.limit", "Min"},
                        null,
                        "must be greater than or equal to 1"));
        ParameterValidationResult email = result(
                method,
                1,
                "private@example.test",
                new DefaultMessageSourceResolvable(
                        new String[]{"Email.fixture.email", "Email"},
                        null,
                        "must be a well-formed email address"));
        HandlerMethodValidationException exception = new HandlerMethodValidationException(
                MethodValidationResult.create(target, method, List.of(limit, email)));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/fixture/search");
        request.setAttribute(RequestIdFilter.ATTRIBUTE_NAME, "request-method-validation");
        GlobalExceptionHandler handler = new GlobalExceptionHandler(new ApiProblemFactory());

        ResponseEntity<ProblemDetail> response = handler.methodValidation(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(response.getBody().getProperties().get("violations"))
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.list(ValidationViolation.class))
                .containsExactly(
                        new ValidationViolation(
                                "limit", "0", "Min", "must be greater than or equal to 1"),
                        new ValidationViolation(
                                "email", "[redacted]", "Email", "must be a well-formed email address"));
    }

    @Test
    void binding_invalidFields_returnsFieldViolationListWithRedaction() throws Exception {
        MockMvc mvc = mockMvc();

        mvc.perform(post("/fixture")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(jsonPath("$.violations.length()").value(2))
                .andExpect(jsonPath("$.violations[?(@.field == 'email')].rejectedValue")
                        .value(contains("[redacted]")));
    }

    @Test
    void binding_malformedJson_returnsStableMalformedRequestCode() throws Exception {
        MockMvc mvc = mockMvc();

        mvc.perform(post("/fixture")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.violations").doesNotExist());
    }

    private static ParameterValidationResult result(
            Method method,
            int parameterIndex,
            Object rejectedValue,
            DefaultMessageSourceResolvable error) {
        return new ParameterValidationResult(
                new MethodParameter(method, parameterIndex),
                rejectedValue,
                List.of(error),
                null,
                null,
                null,
                (resolvable, type) -> {
                    throw new IllegalArgumentException("No constraint violation is attached to this test result");
                });
    }

    private static MockMvc mockMvc() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        return MockMvcBuilders.standaloneSetup(new FixtureController())
                .setControllerAdvice(new GlobalExceptionHandler(new ApiProblemFactory()))
                .setValidator(validator)
                .build();
    }

    @RestController
    @RequestMapping("/fixture")
    static final class FixtureController {

        @PostMapping
        public void create(@Valid @RequestBody Payload payload) {
        }

        @SuppressWarnings("unused")
        public void search(
                @RequestParam @Min(1) int limit,
                @RequestParam @Email String email) {
        }
    }

    record Payload(@NotBlank String name, @Email String email) {
    }
}
