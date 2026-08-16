package com.example.fineract.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The OpenAPI document served at {@code /v3/api-docs} and rendered by Swagger UI.
 *
 * <p>Declares the bearer scheme so the UI can actually exercise the endpoints,
 * and spells out the idempotency contract, which is the part of this API a
 * client is most likely to get wrong.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    OpenAPI onboardingApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Fineract Onboarding API")
                        .version("v1")
                        .description("""
                                Drives Apache Fineract to onboard a customer: products, client, \
                                funded savings account, disbursed loan.

                                Write endpoints require an `Idempotency-Key` header. Keys are \
                                scoped to the authenticated caller, so two clients may use the \
                                same key string without colliding. Repeating a key with the same \
                                payload replays the stored result; repeating it with a different \
                                payload is refused with 422; using it while the original is still \
                                running is refused with 409.

                                A run that failed part-way resumes from where it stopped rather \
                                than starting over."""))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Roles travel in the token's `roles` claim.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
