package com.fitness.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fitness.shared.error.ErrorCode;

class RequestIdAndProblemDetailTest {

    @Test
    void requestIdFilter_safeIncomingId_propagatesToResponseAndMdc() throws Exception {
        RequestIdFilter filter = new RequestIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        request.addHeader(RequestIdFilter.HEADER_NAME, "mobile.request-42");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInsideChain = new AtomicReference<>();
        FilterChain chain = (servletRequest, servletResponse) ->
                mdcInsideChain.set(MDC.get("requestId"));

        filter.doFilter(request, response, chain);

        assertThat(request.getAttribute(RequestIdFilter.ATTRIBUTE_NAME)).isEqualTo("mobile.request-42");
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo("mobile.request-42");
        assertThat(mdcInsideChain).hasValue("mobile.request-42");
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void requestIdFilter_unsafeIncomingId_replacesItWithGeneratedId() throws Exception {
        RequestIdFilter filter = new RequestIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        request.addHeader(RequestIdFilter.HEADER_NAME, "contains spaces");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (servletRequest, servletResponse) -> { });

        String generated = response.getHeader(RequestIdFilter.HEADER_NAME);
        assertThat(generated)
                .isNotEqualTo("contains spaces")
                .matches("[0-9a-f-]{36}");
        assertThat(request.getAttribute(RequestIdFilter.ATTRIBUTE_NAME)).isEqualTo(generated);
    }

    @Test
    void problemFactory_validationFailure_setsRfcFieldsStableCodeAndViolations() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/me/profile");
        request.setAttribute(RequestIdFilter.ATTRIBUTE_NAME, "request-456");
        ApiProblemFactory factory = new ApiProblemFactory();
        ValidationViolation violation = new ValidationViolation(
                "birthDate", "2030-01-01", "NotFutureDate", "must not be in the future");

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "One or more request fields are invalid.",
                request,
                List.of(violation));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getTitle()).isEqualTo("Bad Request");
        assertThat(problem.getDetail()).isEqualTo("One or more request fields are invalid.");
        assertThat(problem.getInstance()).hasToString("/api/v1/me/profile");
        assertThat(problem.getType()).hasToString("https://api.fitness.local/problems/validation-failed");
        assertThat(problem.getProperties())
                .containsEntry("code", "VALIDATION_FAILED")
                .containsEntry("requestId", "request-456")
                .containsEntry("violations", List.of(violation));
    }
}
