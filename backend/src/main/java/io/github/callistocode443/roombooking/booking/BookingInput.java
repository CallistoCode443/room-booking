package io.github.callistocode443.roombooking.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import java.time.Instant;
import java.time.ZoneId;

record BookingInput(@NotNull @Positive Long roomId, @NotBlank String title, String description,
        @Positive @Digits(integer = 10, fraction = 0) @Max(Integer.MAX_VALUE) BigDecimal participantsCount,
        @NotNull Instant startAt, @NotNull Instant endAt,
        @PositiveOrZero Long version) {

    void validatePeriod(Instant now, ZoneId zone) {
        new BookingPeriod(startAt, endAt).validate(now, zone);
    }
}
