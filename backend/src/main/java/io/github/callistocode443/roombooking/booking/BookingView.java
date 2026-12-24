package io.github.callistocode443.roombooking.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserProfile;
import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
record BookingView(long id, long roomId, String roomName, String title, String organizerName,
        Instant startAt, Instant endAt, String description, Integer participantsCount,
        Booking.State state, Instant finishedAt, Instant cancelledAt, Long cancelledBy,
        Long organizerId, Long version) {

    static BookingView of(BookingRepository.Row row, UserProfile actor, Instant now) {
        var b = row.getBooking();
        boolean full = actor.id() == b.getOrganizerId() || actor.role() == Role.ADMIN;
        return new BookingView(b.getId(), b.getRoomId(), row.getRoomName(), b.getTitle(), row.getOrganizerName(),
                b.getStartAt(), full || b.getFinishedAt() == null ? b.getEndAt() : b.getFinishedAt(),
                full ? b.getDescription() : null, full ? b.getParticipantsCount() : null,
                full ? b.state(now) : null, full ? b.getFinishedAt() : null,
                full ? b.getCancelledAt() : null, full ? b.getCancelledBy() : null,
                full ? b.getOrganizerId() : null, full ? b.getVersion() : null);
    }
}
