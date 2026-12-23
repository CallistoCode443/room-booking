package io.github.callistocode443.roombooking.config;

import io.swagger.v3.oas.models.OpenAPI;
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
                .addServersItem(new Server().url("/"));
    }
}
