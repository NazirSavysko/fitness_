package com.fitness.configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile({"local", "dev"})
public class OpenApiConfiguration {

    private static final String KEYCLOAK_SCHEME = "keycloak";

    @Bean
    OpenAPI fitnessOpenApi(
            @Value("${fitness.openapi.authorization-url:http://localhost:8180/realms/fitness/protocol/openid-connect/auth}")
            String authorizationUrl,
            @Value("${fitness.openapi.token-url:http://localhost:8180/realms/fitness/protocol/openid-connect/token}")
            String tokenUrl) {
        OAuthFlow authorizationCode = new OAuthFlow()
                .authorizationUrl(authorizationUrl)
                .tokenUrl(tokenUrl)
                .scopes(new Scopes()
                        .addString("openid", "Authenticate the current user")
                        .addString("profile", "Read standard profile claims")
                        .addString("email", "Read email claims"));
        SecurityScheme keycloak = new SecurityScheme()
                .type(SecurityScheme.Type.OAUTH2)
                .description("Keycloak Authorization Code flow with PKCE")
                .flows(new OAuthFlows().authorizationCode(authorizationCode));

        return new OpenAPI()
                .info(new Info()
                        .title("Fitness API")
                        .version("v1")
                        .description("Step 0-1 modular-monolith API"))
                .components(new Components().addSecuritySchemes(KEYCLOAK_SCHEME, keycloak))
                .addSecurityItem(new SecurityRequirement().addList(KEYCLOAK_SCHEME));
    }
}
