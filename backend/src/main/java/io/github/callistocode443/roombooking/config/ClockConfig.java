package io.github.callistocode443.roombooking.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock officeClock() {
        return Clock.system(ZoneId.of("Europe/Moscow"));
    }
}
