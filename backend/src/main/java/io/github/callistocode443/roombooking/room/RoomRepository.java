package io.github.callistocode443.roombooking.room;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RoomRepository extends JpaRepository<Room, Long> {
    @EntityGraph(attributePaths = "equipment")
    @Query("SELECT r FROM Room r WHERE r.active = true OR :includeInactive = true ORDER BY r.name")
    List<Room> catalog(boolean includeInactive);
}
