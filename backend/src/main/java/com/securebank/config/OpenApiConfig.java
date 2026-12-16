package com.securebank.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Gün 9: Swagger UI → http://localhost:8080/swagger-ui.html, sözleşme → /v3/api-docs. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI secureBankOpenApi() {
        // Gün 13 denetimi: Swagger UI'da "Authorize" (Bearer token) düğmesi; korumalı uçlar oradan denenebilsin
        return new OpenAPI()
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"))
                .info(new Info()
                .title("SecureBank API")
                .version("v1")
                .description("Hatalar RFC 9457 ProblemDetail (application/problem+json); `code` alanı iş hata kodu. "
                        + "Tutarlar string (BigDecimal), tarihler ISO-8601."));
    }
}
