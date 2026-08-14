package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        classes = FitnessApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true, parallel = true)
class KeycloakPostgreSqlApiSmokeIntegrationTest {

    private static final String USERNAME = "user@fitness.local";
    private static final String USER_PASSWORD = "integration-user-password";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    @Container
    private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>(
            DockerImageName.parse("quay.io/keycloak/keycloak:26.7.0"))
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "integration-admin-password")
            .withEnv("KC_HOSTNAME_STRICT", "false")
            .withEnv("FITNESS_DEV_USER_PASSWORD", USER_PASSWORD)
            .withEnv("FITNESS_DEV_TRAINER_PASSWORD", "integration-trainer-password")
            .withEnv("FITNESS_WEB_REDIRECT_URI", "http://localhost:5173/*")
            .withEnv("FITNESS_WEB_ORIGIN", "http://localhost:5173")
            .withCopyFileToContainer(
                    MountableFile.forHostPath(Path.of("infra", "keycloak", "fitness-realm.json").toAbsolutePath()),
                    "/opt/keycloak/data/import/fitness-realm.json")
            .withCommand("start-dev", "--import-realm", "--http-port=8080")
            .withExposedPorts(8080)
            .waitingFor(Wait.forHttp("/realms/fitness/.well-known/openid-configuration")
                    .forStatusCode(200)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    @DynamicPropertySource
    static void infrastructureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                KeycloakPostgreSqlApiSmokeIntegrationTest::issuer);
        registry.add("spring.security.oauth2.resourceserver.jwt.audiences[0]", () -> "fitness-api");
        registry.add("spring.docker.compose.enabled", () -> false);
    }

    @LocalServerPort
    private int serverPort;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Test
    void userFlow_realKeycloakAndPostgreSql_profileSettingsAndWeightHistoryWork() throws Exception {
        HttpResponse<String> unauthenticated = api("GET", "/api/v1/me", null, null, null, Map.of());
        assertThat(unauthenticated.statusCode()).isEqualTo(401);
        assertThat(unauthenticated.headers().firstValue("X-Request-ID")).isPresent();

        String token = accessToken();

        HttpResponse<String> me = api("GET", "/api/v1/me", token, null, null, Map.of());
        assertThat(me.statusCode()).isEqualTo(200);
        JsonNode meBody = JSON.readTree(me.body());
        assertThat(meBody.path("id").asText()).isEqualTo("11111111-1111-4111-8111-111111111111");
        assertThat(meBody.path("email").asText()).isEqualTo(USERNAME);
        assertThat(meBody.path("emailVerified").asBoolean()).isTrue();
        assertThat(meBody.path("roles").get(0).asText()).isEqualTo("USER");

        HttpResponse<String> profile = api("GET", "/api/v1/me/profile", token, null, null, Map.of());
        assertThat(profile.statusCode()).isEqualTo(200);
        String profileEtag = requiredHeader(profile, "ETag");

        HttpResponse<String> patchedProfile = api(
                "PATCH",
                "/api/v1/me/profile",
                token,
                "application/merge-patch+json",
                "{\"firstName\":\"Integration\",\"heightCm\":180.50}",
                Map.of("If-Match", profileEtag));
        assertThat(patchedProfile.statusCode()).isEqualTo(200);
        JsonNode profileBody = JSON.readTree(patchedProfile.body());
        assertThat(profileBody.path("firstName").asText()).isEqualTo("Integration");
        assertThat(profileBody.path("heightCm").decimalValue()).isEqualByComparingTo("180.50");

        HttpResponse<String> settings = api("GET", "/api/v1/me/settings", token, null, null, Map.of());
        assertThat(settings.statusCode()).isEqualTo(200);
        String settingsEtag = requiredHeader(settings, "ETag");

        HttpResponse<String> patchedSettings = api(
                "PATCH",
                "/api/v1/me/settings",
                token,
                "application/merge-patch+json",
                "{\"timezone\":\"Europe/Kyiv\",\"weightUnit\":\"LB\",\"restTimerSound\":false}",
                Map.of("If-Match", settingsEtag));
        assertThat(patchedSettings.statusCode()).isEqualTo(200);
        JsonNode settingsBody = JSON.readTree(patchedSettings.body());
        assertThat(settingsBody.path("timezone").asText()).isEqualTo("Europe/Kyiv");
        assertThat(settingsBody.path("weightUnit").asText()).isEqualTo("LB");
        assertThat(settingsBody.path("restTimerSound").asBoolean()).isFalse();

        HttpResponse<String> firstWeight = api(
                "POST",
                "/api/v1/me/weight-measurements",
                token,
                "application/json",
                "{\"weightKg\":82.500,\"measuredAt\":\"2026-01-01T10:00:00Z\"}",
                Map.of());
        assertThat(firstWeight.statusCode()).isEqualTo(201);
        assertThat(requiredHeader(firstWeight, "Location"))
                .startsWith("/api/v1/me/weight-measurements/");

        HttpResponse<String> secondWeight = api(
                "POST",
                "/api/v1/me/weight-measurements",
                token,
                "application/json",
                "{\"weightKg\":83.250,\"measuredAt\":\"2026-01-02T10:00:00Z\"}",
                Map.of());
        assertThat(secondWeight.statusCode()).isEqualTo(201);

        HttpResponse<String> history = api(
                "GET", "/api/v1/me/weight-measurements?limit=20", token, null, null, Map.of());
        assertThat(history.statusCode()).isEqualTo(200);
        JsonNode historyBody = JSON.readTree(history.body());
        assertThat(historyBody.path("items").size()).isEqualTo(2);
        assertThat(historyBody.path("items").get(0).path("weightKg").decimalValue())
                .isEqualByComparingTo("83.250");
        assertThat(historyBody.path("hasMore").asBoolean()).isFalse();

        HttpResponse<String> latest = api(
                "GET", "/api/v1/me/weight-measurements/latest", token, null, null, Map.of());
        assertThat(latest.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(latest.body()).path("weightKg").decimalValue())
                .isEqualByComparingTo("83.250");
    }

    private String accessToken() throws Exception {
        String form = "grant_type=password"
                + "&client_id=fitness-cli"
                + "&username=" + encode(USERNAME)
                + "&password=" + encode(USER_PASSWORD);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(issuer() + "/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(200);
        String token = JSON.readTree(response.body()).path("access_token").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private HttpResponse<String> api(
            String method,
            String path,
            String token,
            String contentType,
            String body,
            Map<String, String> extraHeaders
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + serverPort + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        extraHeaders.forEach(builder::header);
        builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String requiredHeader(HttpResponse<?> response, String name) {
        return response.headers().firstValue(name)
                .orElseThrow(() -> new AssertionError("Missing response header: " + name));
    }

    private static String issuer() {
        return "http://" + KEYCLOAK.getHost() + ':' + KEYCLOAK.getMappedPort(8080) + "/realms/fitness";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
