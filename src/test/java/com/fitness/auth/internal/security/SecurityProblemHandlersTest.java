package com.fitness.auth.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

import com.fitness.shared.web.ApiProblemFactory;
import com.fitness.shared.web.ProblemResponseWriter;
import com.fitness.shared.web.RequestIdFilter;

class SecurityProblemHandlersTest {

    private final ApiProblemFactory problemFactory = new ApiProblemFactory();
    private final ProblemResponseWriter writer = new ProblemResponseWriter(JsonMapper.builder().build());

    @Test
    void authenticationEntryPoint_missingToken_returnsSafeProblemDetail() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(problemFactory, writer);

        entryPoint.commence(
                request,
                response,
                new AuthenticationCredentialsNotFoundException("sensitive-provider-message"));

        assertThat(response.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString())
                .contains("AUTHENTICATION_REQUIRED", "request-123")
                .doesNotContain("sensitive-provider-message");
    }

    @Test
    void accessDeniedHandler_forbiddenOperation_returnsGenericProblemDetail() throws Exception {
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProblemAccessDeniedHandler handler = new ProblemAccessDeniedHandler(problemFactory, writer);

        handler.handle(request, response, new AccessDeniedException("trainer 42 does not exist"));

        assertThat(response.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(response.getContentAsString())
                .contains("ACCESS_DENIED", "request-123")
                .doesNotContain("trainer 42");
    }

    @Test
    void corsConfiguration_configuredOrigin_isExactAndCredentialSafe() {
        // No default any more: the accepted origins differ on every machine, so they are supplied
        // by FITNESS_CORS_ALLOWED_ORIGINS and the dev profile carries the local one.
        CorsProperties properties = new CorsProperties();
        properties.setAllowedOrigins(java.util.List.of("http://localhost:5173"));
        SecurityConfiguration security = new SecurityConfiguration();
        UrlBasedCorsConfigurationSource source =
                (UrlBasedCorsConfigurationSource) security.corsConfigurationSource(properties);
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/me");

        CorsConfiguration configuration = source.getCorsConfiguration(request);

        assertThat(configuration).isNotNull();
        assertThat(configuration.getAllowedOrigins()).containsExactly("http://localhost:5173");
        assertThat(configuration.getAllowedOriginPatterns()).isNullOrEmpty();
        assertThat(configuration.getAllowCredentials()).isTrue();
        assertThat(configuration.getAllowedHeaders())
                .contains("Authorization", "Content-Type", "If-Match", "X-Request-ID")
                .doesNotContain("*");
        assertThat(configuration.getExposedHeaders()).contains("ETag", "Location", "X-Request-ID");
    }

    @Test
    void corsProperties_wildcardOrigin_rejectsConfiguration() {
        CorsProperties properties = new CorsProperties();

        assertThatThrownBy(() -> properties.setAllowedOrigins(List.of("https://*.example.test")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties.setAllowedOrigins(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        request.setAttribute(RequestIdFilter.ATTRIBUTE_NAME, "request-123");
        return request;
    }
}
