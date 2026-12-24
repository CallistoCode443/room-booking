package io.github.callistocode443.roombooking.user;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT u FROM User u WHERE u.id = :id OR (u.active = true AND u.role = ADMIN)
            ORDER BY u.id
            """)
    List<User> lockForAdministration(long id);

    @Query(value = """
            SELECT u.* FROM users u WHERE u.id = :id AND u.is_active
            AND EXISTS (SELECT 1 FROM refresh_sessions s
                WHERE s.id = :sessionId AND s.user_id = u.id AND NOT s.access_revoked)
            """, nativeQuery = true)
    Optional<User> activeForAccess(long id, UUID sessionId);

    boolean existsByRole(Role role);
}
