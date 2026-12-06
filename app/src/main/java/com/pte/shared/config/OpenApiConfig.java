package com.pte.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Describes the whole API for springdoc (Swagger UI at /swagger-ui.html, spec at /v3/api-docs).
 * Both are off unless {@code springdoc.api-docs.enabled} / {@code springdoc.swagger-ui.enabled}
 * are set (see application.yml), so production does not publish its endpoint list.
 *
 * <p>The Bearer scheme lets the Authorize button send the access token from POST /api/v1/auth/login.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI pteOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("PTEPrep API")
                        .version("v1")
                        .description("""
                                REST API of the PTE platform (modular monolith). All paths start with `/api/v1`.

                                **Signing in.** Call `POST /api/v1/auth/login`, then press **Authorize** and paste the \
                                access token (Bearer JWT). Tokens are short-lived; renew with `POST /api/v1/auth/refresh`.

                                **Response envelope.** Every response, success or error, has the same shape: \
                                `success` (boolean), `data` (the result), `message`, and for errors a stable `code` and \
                                a `userMessage` that is safe to show. Errors use the `ApiError` schema.

                                **Access.** Each endpoint lists the roles allowed to call it. A role that passes the check \
                                can still be refused by the service (for example another tenant's data gives 404 or 403).

                                **Rate limits.** Per signed-in user, per tenant (a multiple of the user limit) and per \
                                anonymous client address; over the limit gives 429.

                                **Groups.** Endpoints are grouped as `Module - Resource`, for example `Session - Exam sessions`.
                                """))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
