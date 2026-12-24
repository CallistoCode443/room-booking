package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class BookingService {
    private final BookingRepository bookings;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    record Results(List<BookingView> content, int page, int size, long totalElements, int totalPages) {}

    Results mine(UserProfile actor, int page, int size, Booking.State state) {
        var now = clock.instant();
        var rows = bookings.mine(actor.id(), state == null ? null : state.name(), now, PageRequest.of(page, size));
        return new Results(rows.stream().map(row -> BookingView.of(row, actor, now)).toList(),
                page, size, rows.getTotalElements(), rows.getTotalPages());
    }

    BookingView details(long id, UserProfile actor) {
        return BookingView.of(bookings.details(id).orElseThrow(this::missing), actor, clock.instant());
    }

    @Transactional
    BookingView create(BookingInput input, UserProfile actor) {
        lockResources(actor.id(), input.roomId(), input.roomId());
        var now = now();
        input.validatePeriod(now, clock.getZone());
        return persist(new Booking(actor.id(), input, now), actor);
    }

    @Transactional
    BookingView edit(long id, BookingInput input, UserProfile actor) {
        if (input.version() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Укажите версию встречи.");
        }
        var booking = current(id, input.version(), input.roomId(), actor);
        var now = now();
        input.validatePeriod(now, clock.getZone());
        booking.edit(input, now);
        return persist(booking, actor);
    }

    @Transactional
    BookingView cancel(long id, long version, UserProfile actor) {
        var booking = current(id, version, null, actor);
        booking.cancel(actor.id(), now());
        return persist(booking, actor);
    }

    @Transactional
    BookingView finish(long id, long version, UserProfile actor) {
        var booking = current(id, version, null, actor);
        booking.finish(now());
        return persist(booking, actor);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private Booking current(long id, long version, Long target, UserProfile actor) {
        var keys = bookings.findKeysById(id).orElseThrow(this::missing);
        if (keys.getOrganizerId() != actor.id() && actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Нельзя изменять чужую встречу.");
        }
        lockResources(keys.getOrganizerId(), keys.getRoomId(), target);
        var booking = bookings.lock(id).orElseThrow(this::missing);
        if (booking.getVersion() != version || booking.getRoomId() != keys.getRoomId()) {
            throw new ApiException(HttpStatus.CONFLICT, "OPTIMISTIC_LOCK_CONFLICT",
                    "Встреча уже изменена. Обновите страницу и повторите действие.");
        }
        return booking;
    }

    // Всегда блокируем владельца, затем обе комнаты по id, затем саму встречу.
    private void lockResources(long owner, long source, Long target) {
        var active = jdbc.queryForObject("SELECT is_active FROM users WHERE id = ? FOR UPDATE",
                Boolean.class, owner);
        if (!Boolean.TRUE.equals(active) && target != null) {
            throw new ApiException(HttpStatus.CONFLICT, "INACTIVE_ORGANIZER", "Организатор заблокирован.");
        }
        var rooms = jdbc.query("""
                SELECT id, is_active FROM rooms WHERE id IN (?, ?) ORDER BY id FOR UPDATE
                """, (rs, i) -> new LockedRoom(rs.getLong(1), rs.getBoolean(2)), source, target == null ? source : target);
        if (target != null) {
            var room = rooms.stream().filter(r -> r.id() == target).findFirst().orElseThrow(() ->
                    new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Комната не найдена."));
            if (!room.active()) {
                throw new ApiException(HttpStatus.CONFLICT, "ROOM_INACTIVE", "Комната отключена.");
            }
        }
    }

    private record LockedRoom(long id, boolean active) {}

    private BookingView persist(Booking booking, UserProfile actor) {
        try {
            bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof PSQLException failure
                    && "23P01".equals(failure.getSQLState()) && failure.getServerErrorMessage() != null) {
                String constraint = failure.getServerErrorMessage().getConstraint();
                if ("bookings_room_overlap".equals(constraint)) {
                    throw new ApiException(HttpStatus.CONFLICT, "ROOM_ALREADY_BOOKED",
                            "Комната занята. Выберите другую комнату или время.");
                }
                if ("bookings_organizer_overlap".equals(constraint)) {
                    throw new ApiException(HttpStatus.CONFLICT, "ORGANIZER_ALREADY_BOOKED",
                            "У организатора уже есть встреча в это время.");
                }
            }
            throw e;
        }
        return details(booking.getId(), actor);
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Встреча не найдена.");
    }
}
