package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KeycloakRealmConfigurationTest {

    private static final Path REALM_FILE = Path.of("infra", "keycloak", "fitness-realm.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void realmDefinition_securityCriticalDefaults_expectedConfiguration() throws Exception {
        JsonNode realm = JSON.readTree(Files.readString(REALM_FILE));

        assertThat(realm.path("realm").asText()).isEqualTo("fitness");
        assertThat(realm.path("enabled").asBoolean()).isTrue();
        assertThat(realm.path("registrationAllowed").asBoolean()).isTrue();
        assertThat(realm.path("registrationEmailAsUsername").asBoolean()).isTrue();
        assertThat(realm.path("verifyEmail").asBoolean()).isTrue();
        assertThat(textValues(realm.path("defaultRoles"))).containsExactly("USER");
        assertThat(textValues(realm.path("roles").path("realm"), "name"))
                .containsExactlyInAnyOrder("USER", "TRAINER", "ADMIN");
        assertThat(textValues(realm.path("defaultRoles"))).doesNotContain("TRAINER", "ADMIN");
    }

    @Test
    void realmDefinition_clients_expectedFlowsAudienceAndPkce() throws Exception {
        JsonNode realm = JSON.readTree(Files.readString(REALM_FILE));

        JsonNode api = client(realm, "fitness-api");
        assertThat(api.path("bearerOnly").asBoolean()).isTrue();

        JsonNode web = client(realm, "fitness-web");
        assertThat(web.path("publicClient").asBoolean()).isTrue();
        assertThat(web.path("standardFlowEnabled").asBoolean()).isTrue();
        assertThat(web.path("directAccessGrantsEnabled").asBoolean()).isFalse();
        assertThat(web.path("attributes").path("pkce.code.challenge.method").asText()).isEqualTo("S256");
        assertAudienceMapper(web);

        JsonNode cli = client(realm, "fitness-cli");
        assertThat(cli.path("publicClient").asBoolean()).isTrue();
        assertThat(cli.path("standardFlowEnabled").asBoolean()).isFalse();
        assertThat(cli.path("directAccessGrantsEnabled").asBoolean()).isTrue();
        assertAudienceMapper(cli);
    }

    @Test
    void realmDefinition_developmentUsers_useEnvironmentBackedCredentials() throws Exception {
        JsonNode realm = JSON.readTree(Files.readString(REALM_FILE));

        JsonNode user = user(realm, "user@fitness.local");
        assertThat(user.path("id").asText()).isEqualTo("11111111-1111-4111-8111-111111111111");
        assertThat(user.path("emailVerified").asBoolean()).isTrue();
        assertThat(textValues(user.path("realmRoles"))).containsExactly("USER");
        assertThat(credentialValue(user)).isEqualTo("${FITNESS_DEV_USER_PASSWORD}");

        JsonNode trainer = user(realm, "trainer@fitness.local");
        assertThat(trainer.path("id").asText()).isEqualTo("22222222-2222-4222-8222-222222222222");
        assertThat(trainer.path("emailVerified").asBoolean()).isTrue();
        assertThat(textValues(trainer.path("realmRoles"))).containsExactly("USER", "TRAINER");
        assertThat(credentialValue(trainer)).isEqualTo("${FITNESS_DEV_TRAINER_PASSWORD}");
    }

    private static JsonNode client(JsonNode realm, String clientId) {
        return elements(realm.path("clients"))
                .filter(client -> clientId.equals(client.path("clientId").asText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing client: " + clientId));
    }

    private static JsonNode user(JsonNode realm, String username) {
        return elements(realm.path("users"))
                .filter(user -> username.equals(user.path("username").asText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing user: " + username));
    }

    private static void assertAudienceMapper(JsonNode client) {
        JsonNode mapper = elements(client.path("protocolMappers"))
                .filter(candidate -> "oidc-audience-mapper".equals(candidate.path("protocolMapper").asText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing audience mapper"));
        assertThat(mapper.path("config").path("included.client.audience").asText())
                .isEqualTo("fitness-api");
        assertThat(mapper.path("config").path("access.token.claim").asText()).isEqualTo("true");
    }

    private static String credentialValue(JsonNode user) {
        List<JsonNode> credentials = elements(user.path("credentials")).toList();
        assertThat(credentials).hasSize(1);
        assertThat(credentials.getFirst().path("temporary").asBoolean()).isFalse();
        return credentials.getFirst().path("value").asText();
    }

    private static List<String> textValues(JsonNode array) {
        return elements(array).map(JsonNode::asText).toList();
    }

    private static List<String> textValues(JsonNode array, String field) {
        return elements(array)
                .map(element -> element.path(field).asText())
                .toList();
    }

    private static java.util.stream.Stream<JsonNode> elements(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false);
    }
}
