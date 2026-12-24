package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;

record BookingPeriod(Instant startAt, Instant endAt) {
    void validate(Instant now, ZoneId zone) {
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
