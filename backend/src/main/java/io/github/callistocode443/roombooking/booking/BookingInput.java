package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;

record BookingInput(@NotNull @Positive Long roomId, @NotBlank String title, String description,
        @Positive @Digits(integer = 10, fraction = 0) @Max(Integer.MAX_VALUE) BigDecimal participantsCount,
        @NotNull Instant startAt, @NotNull Instant endAt,
        @PositiveOrZero Long version) {

    void validatePeriod(Instant now, ZoneId zone) {
        var start = startAt.atZone(zone);
        var end = endAt.atZone(zone);
        var length = Duration.between(startAt, endAt);
        if (startAt.isBefore(now) || start.toLocalDate().isAfter(now.atZone(zone).toLocalDate().plusDays(30))
                || !start.toLocalDate().equals(end.toLocalDate())
                || start.getHour() < 8 || end.toLocalTime().isAfter(LocalTime.of(22, 0))
                || !quarter(start.toLocalTime()) || !quarter(end.toLocalTime())
                || length.compareTo(Duration.ofMinutes(15)) < 0 || length.compareTo(Duration.ofHours(8)) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_BOOKING_PERIOD",
                    "Выберите время в ближайшие 30 дней. Начало встречи не может быть в прошлом. "
                    + "Часы работы 08:00–22:00 по Москве, шаг 15 минут, длительность до 8 часов.");
        }
    }

    private boolean quarter(LocalTime time) {
        return time.getMinute() % 15 == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }
}
