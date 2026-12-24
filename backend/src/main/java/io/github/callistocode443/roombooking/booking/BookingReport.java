package io.github.callistocode443.roombooking.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingReport {
    private final BookingRepository bookings;
    private final Clock clock;

    public record Entry(long id, String title, String roomName, String organizerName,
            Instant startAt, Instant endAt, Instant finishedAt, String state) {}
    public record Results(List<Entry> content, int page, int size, long totalElements, int totalPages) {}

    @Transactional(readOnly = true)
    public Results list(Instant start, Instant end, int page, int size) {
        var now = clock.instant();
        var rows = bookings.report(start, end, PageRequest.of(page, size));
        var entries = rows.map(row -> {
            var b = row.getBooking();
            return new Entry(b.getId(), b.getTitle(), row.getRoomName(), row.getOrganizerName(),
                    b.getStartAt(), b.getEndAt(), b.getFinishedAt(), b.state(now).name());
        });
        return new Results(entries.getContent(), page, size, entries.getTotalElements(), entries.getTotalPages());
    }
}
