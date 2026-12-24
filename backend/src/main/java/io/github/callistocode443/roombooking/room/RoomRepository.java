package io.github.callistocode443.roombooking.room;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RoomRepository extends JpaRepository<Room, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.id = :id")
    Optional<Room> lock(long id);

    @EntityGraph(attributePaths = "equipment")
    @Query("SELECT r FROM Room r WHERE r.active = true OR :includeInactive = true ORDER BY r.name")
    List<Room> catalog(boolean includeInactive);
}
