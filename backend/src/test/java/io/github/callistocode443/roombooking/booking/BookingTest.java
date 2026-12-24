package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static io.github.callistocode443.roombooking.booking.Booking.State.*;

class BookingTest {
    private final ZoneId zone = ZoneId.of("Europe/Moscow");
    private final Instant now = Instant.parse("2026-01-01T08:00:00+03:00");

    private BookingInput slot(long start, long end) {
        return new BookingInput(1L, "Встреча", null, null, now.plusSeconds(start * 60),
                now.plusSeconds(end * 60), null);
    }

    @Test
    void acceptsOpeningClosingAndDayThirtyButRejectsOffGridPastAndLongIntervals() {
        slot(0, 15).validatePeriod(now, zone);
        slot(360, 840).validatePeriod(now, zone);
        slot(43200, 43215).validatePeriod(now, zone);
        for (var input : java.util.List.of(slot(-15, 15), slot(0, 0), slot(0, 495), slot(0, 16),
                slot(1, 15), slot(825, 855), slot(1425, 1440), slot(44640, 44655), slot(30, 15))) {
            assertThatThrownBy(() -> input.validatePeriod(now, zone)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> slot(0, 15).validatePeriod(now.plusSeconds(1), zone))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lifecycleUsesHalfOpenIntervalAndTerminalStatesCannotChange() {
        var b = new Booking(1, slot(15, 30), now);
        assertThat(b.state(now)).isEqualTo(SCHEDULED);
        assertThat(b.state(b.getStartAt())).isEqualTo(IN_PROGRESS);
        assertThat(b.state(b.getEndAt())).isEqualTo(COMPLETED);
        assertThatThrownBy(() -> b.cancel(1, b.getStartAt())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> b.finish(b.getEndAt())).isInstanceOf(ApiException.class);
        b.finish(b.getStartAt().plusSeconds(30));
        assertThat(b.state(b.getEndAt())).isEqualTo(FINISHED_EARLY);
        assertThatThrownBy(() -> b.edit(slot(15, 45), now)).isInstanceOf(ApiException.class);
        var cancelled = new Booking(1, slot(15, 30), now);
        cancelled.cancel(1, now);
        assertThat(cancelled.state(now)).isEqualTo(CANCELLED);
        assertThatThrownBy(() -> cancelled.finish(b.getStartAt())).isInstanceOf(ApiException.class);
    }
}
