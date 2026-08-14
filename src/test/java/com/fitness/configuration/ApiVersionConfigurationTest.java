package com.fitness.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.accept.ApiVersionStrategy;
import org.springframework.web.accept.InvalidApiVersionException;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.util.ServletRequestPathUtils;

class ApiVersionConfigurationTest {

    @Test
    void apiV1Path_resolvesAndValidatesVersion() {
        ApiVersionStrategy strategy = strategy();
        MockHttpServletRequest request = request("/api/v1/me");

        String rawVersion = strategy.resolveVersion(request);

        assertThat(rawVersion).isEqualTo("v1");
        assertThatCode(() -> strategy.validateVersion(strategy.parseVersion(rawVersion), request))
                .doesNotThrowAnyException();
    }

    @Test
    void apiV2Path_isRejectedAsUnsupported() {
        ApiVersionStrategy strategy = strategy();
        MockHttpServletRequest request = request("/api/v2/me");
        String rawVersion = strategy.resolveVersion(request);

        assertThatThrownBy(() -> strategy.validateVersion(strategy.parseVersion(rawVersion), request))
                .isInstanceOf(InvalidApiVersionException.class);
    }

    @Test
    void actuatorPath_isOutsideApiVersionResolution() {
        ApiVersionStrategy strategy = strategy();
        MockHttpServletRequest request = request("/actuator/health");

        assertThat(strategy.resolveVersion(request)).isNull();
    }

    private static ApiVersionStrategy strategy() {
        ExposedApiVersionConfigurer configurer = new ExposedApiVersionConfigurer();
        new ApiVersionConfiguration().configureApiVersioning(configurer);
        return configurer.strategy();
    }

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        ServletRequestPathUtils.parseAndCache(request);
        return request;
    }

    private static final class ExposedApiVersionConfigurer extends ApiVersionConfigurer {

        ApiVersionStrategy strategy() {
            ApiVersionStrategy strategy = getApiVersionStrategy();
            if (strategy == null) {
                throw new AssertionError("API version strategy was not configured");
            }
            return strategy;
        }
    }
}
