package io.github.callistocode443.roombooking.user;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id AND u.active = true")
    Optional<User> lockActive(long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select u from User u where lower(u.email) = :email")
    Optional<User> byEmail(String email);

    boolean existsByRole(Role role);
}
