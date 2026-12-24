package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Entity
@Table(name = "bookings")
@Getter
public class Booking {
    enum Status { ACTIVE, CANCELLED }
    enum State { SCHEDULED, IN_PROGRESS, COMPLETED, FINISHED_EARLY, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    private long version;
    private long roomId;
    private long organizerId;
    private String title;
    private String description;
    private Integer participantsCount;
    private Instant startAt;
    private Instant endAt;
    private Instant finishedAt;
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;
    private Instant cancelledAt;
    private Long cancelledBy;
    private Instant createdAt;
    private Instant updatedAt;

    protected Booking() {}

    Booking(long organizerId, BookingInput input, Instant now) {
        this.organizerId = organizerId;
        createdAt = now;
        apply(input, now);
    }

    State state(Instant now) {
        if (status == Status.CANCELLED) return State.CANCELLED;
        if (finishedAt != null) return State.FINISHED_EARLY;
        if (now.isBefore(startAt)) return State.SCHEDULED;
        return now.isBefore(endAt) ? State.IN_PROGRESS : State.COMPLETED;
    }

    void edit(BookingInput input, Instant now) {
        require(State.SCHEDULED, now);
        apply(input, now);
    }

    private void apply(BookingInput input, Instant now) {
        roomId = input.roomId();
        title = input.title().strip();
        description = input.description();
        participantsCount = input.participantsCount() == null ? null : input.participantsCount().intValueExact();
        startAt = input.startAt();
        endAt = input.endAt();
        updatedAt = now;
    }

    void cancel(long actor, Instant now) {
        require(State.SCHEDULED, now);
        status = Status.CANCELLED;
        cancelledAt = now;
        cancelledBy = actor;
        updatedAt = now;
    }

    void finish(Instant now) {
        require(State.IN_PROGRESS, now);
        finishedAt = now;
        updatedAt = now;
    }

    private void require(State expected, Instant now) {
        if (state(now) != expected) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_BOOKING_STATE",
                    "В текущем состоянии встречи это действие недоступно.");
        }
    }
}
