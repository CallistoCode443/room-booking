package io.github.callistocode443.roombooking.room;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EquipmentRepository extends JpaRepository<Equipment, Long> {
    @Query("""
            SELECT COUNT(e) > 0 FROM Equipment e
            WHERE LOWER(e.name) = LOWER(:name) AND (:id IS NULL OR e.id <> :id)
            """)
    boolean nameTaken(String name, Long id);

    List<Equipment> findAllByOrderByName();
    List<Equipment> findByIdInOrderByName(Collection<Long> ids);
}
