package io.github.callistocode443.roombooking.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {
    @Query("select u from User u where lower(u.email) = :email")
    Optional<User> byEmail(String email);

    boolean existsByRole(Role role);
}
