package io.github.callistocode443.roombooking.room;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface EquipmentRepository extends JpaRepository<Equipment, Long> {
    List<Equipment> findAllByOrderByName();
    List<Equipment> findByIdInOrderByName(Collection<Long> ids);
}
