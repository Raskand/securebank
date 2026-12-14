package com.securebank.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Gün 9: Swagger UI → http://localhost:8080/swagger-ui.html, sözleşme → /v3/api-docs. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI secureBankOpenApi() {
        return new OpenAPI().info(new Info()
                .title("SecureBank API")
                .version("v1")
                .description("Hatalar RFC 9457 ProblemDetail (application/problem+json); `code` alanı iş hata kodu. "
                        + "Tutarlar string (BigDecimal), tarihler ISO-8601."));
    }
}
