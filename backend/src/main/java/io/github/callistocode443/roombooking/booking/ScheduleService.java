package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.room.EquipmentView;
import io.github.callistocode443.roombooking.room.RoomService;
import io.github.callistocode443.roombooking.room.RoomView;
import io.github.callistocode443.roombooking.user.UserProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ScheduleService {
    private final BookingRepository bookings;
    private final RoomService rooms;
    private final Clock clock;

    record Day(LocalDate date, List<RoomView> rooms, List<BookingView> bookings) {}

    Day calendar(LocalDate date, UserProfile actor) {
        var start = date.atStartOfDay(clock.getZone()).toInstant();
        var end = date.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        var now = clock.instant();
        var events = bookings.schedule(start, end).stream()
                .map(row -> BookingView.of(row, actor, now)).toList();
        return new Day(date, rooms.catalog(false), events);
    }

    List<RoomView> available(Instant startAt, Instant endAt, int minCapacity, Set<Long> equipmentIds) {
        new BookingPeriod(startAt, endAt).validate(clock.instant(), clock.getZone());
        var occupied = bookings.occupied(startAt, endAt);
        return rooms.catalog(false).stream()
                .filter(room -> !occupied.contains(room.id()) && room.capacity() >= minCapacity)
                .filter(room -> equipmentIds.isEmpty() || room.equipment().stream()
                        .map(EquipmentView::id).toList().containsAll(equipmentIds))
                .toList();
    }
}
