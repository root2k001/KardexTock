package com.example.demo.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentación de la API REST (SpringDoc OpenAPI).
 * <ul>
 *   <li>Swagger UI: /swagger-ui.html (requiere haber iniciado sesión en la aplicación).</li>
 *   <li>Especificación OpenAPI en JSON: /v3/api-docs</li>
 * </ul>
 * Para probar la API desde Swagger UI pulsa "Authorize" e ingresa usuario y contraseña.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI kardexTockOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("KardexTock API")
                        .version("1.0")
                        .description("API REST del sistema de inventarios KardexTock: productos, movimientos, "
                                + "kardex y dashboard. Autenticación HTTP Basic con los usuarios de la aplicación; "
                                + "registrar movimientos requiere ADMIN u OPERADOR y crear o editar productos, ADMIN."))
                .components(new Components().addSecuritySchemes("basicAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")))
                .addSecurityItem(new SecurityRequirement().addList("basicAuth"));
    }
}
