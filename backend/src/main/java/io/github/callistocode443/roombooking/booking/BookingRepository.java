package io.github.callistocode443.roombooking.booking;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface BookingRepository extends JpaRepository<Booking, Long> {
    interface Keys {
        long getOrganizerId();
        long getRoomId();
    }

    Optional<Keys> findKeysById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> lock(long id);

    String DETAILS = """
            SELECT b AS booking, r.name AS roomName,
                   CONCAT(u.firstName, ' ', u.lastName) AS organizerName
            FROM Booking b JOIN Room r ON r.id = b.roomId JOIN User u ON u.id = b.organizerId
            """;

    String OVERLAP = """
            WHERE b.status = ACTIVE AND b.startAt < :endAt
            AND COALESCE(b.finishedAt, b.endAt) > :startAt
            AND (b.finishedAt IS NULL OR b.finishedAt > b.startAt)
            """;

    @Query("SELECT DISTINCT b.roomId FROM Booking b " + OVERLAP)
    Set<Long> occupied(Instant startAt, Instant endAt);

    @Query(DETAILS + OVERLAP + " AND r.active = true ORDER BY b.startAt, b.id")
    List<Row> schedule(Instant startAt, Instant endAt);

    interface Row {
        Booking getBooking();
        String getRoomName();
        String getOrganizerName();
    }

    @Query(DETAILS + " WHERE b.id = :id")
    Optional<Row> details(long id);

    @Query(DETAILS + " WHERE b.startAt >= :start AND b.startAt < :end ORDER BY b.startAt, b.id")
    Page<Row> report(Instant start, Instant end, Pageable pageable);

    String FILTERS = """
            WHERE (:owner IS NULL OR b.organizerId = :owner)
            AND (:roomId IS NULL OR b.roomId = :roomId)
            AND (:state IS NULL OR :state = CASE
                WHEN b.status = CANCELLED THEN 'CANCELLED'
                WHEN b.finishedAt IS NOT NULL THEN 'FINISHED_EARLY'
                WHEN b.startAt > :now THEN 'SCHEDULED'
                WHEN b.endAt > :now THEN 'IN_PROGRESS'
                ELSE 'COMPLETED' END)
            """;

    @Query(value = DETAILS + FILTERS + " ORDER BY b.startAt DESC, b.id DESC",
            countQuery = "SELECT COUNT(b) FROM Booking b " + FILTERS)
    Page<Row> list(Long owner, Long roomId, String state, Instant now, Pageable pageable);
}
