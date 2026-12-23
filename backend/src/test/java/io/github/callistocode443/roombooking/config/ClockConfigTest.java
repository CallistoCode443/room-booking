package io.github.callistocode443.roombooking.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(ClockConfig.class)
class ClockConfigTest {

    @Test
    void officeDateChangesAtMoscowMidnight(@Autowired Clock clock) {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Europe/Moscow"));
        Instant midnight = Instant.parse("2026-12-23T21:00:00Z");
        Clock before = Clock.fixed(midnight.minusSeconds(1), clock.getZone());
        Clock after = Clock.fixed(midnight, clock.getZone());

        assertThat(LocalDate.now(before)).isEqualTo(LocalDate.of(2026, 12, 23));
        assertThat(LocalDate.now(after)).isEqualTo(LocalDate.of(2026, 12, 24));
    }
}
