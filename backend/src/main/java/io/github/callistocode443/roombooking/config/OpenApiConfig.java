package io.github.callistocode443.roombooking.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class OpenApiConfig {

    @Bean
    OpenAPI roomBookingApi() {
        return new OpenAPI()
                .info(new Info().title("Room Booking API").version("v1")
                        .description("Сервис бронирования переговорных комнат"))
                .components(new Components()
                        .addSecuritySchemes("csrf", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                                .name("X-XSRF-TOKEN")
                                .description("Получите token через GET /api/v1/auth/csrf. Обновите после входа и выхода."))
                        .addSecuritySchemes("access", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE)
                                .name("access_token").description("Браузер отправляет cookie после входа.")))
                .addServersItem(new Server().url("/"));
    }
}
