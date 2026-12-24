package io.github.callistocode443.roombooking.booking;

import jakarta.persistence.LockModeType;
import java.util.Optional;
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

    interface Row {
        Booking getBooking();
        String getRoomName();
        String getOrganizerName();
    }

    @Query(DETAILS + " WHERE b.id = :id")
    Optional<Row> details(long id);

    @Query(value = DETAILS + " WHERE b.organizerId = :owner ORDER BY b.startAt DESC, b.id DESC",
            countQuery = "SELECT COUNT(b) FROM Booking b WHERE b.organizerId = :owner")
    Page<Row> mine(long owner, Pageable pageable);
}
