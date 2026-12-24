package io.github.callistocode443.roombooking.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String email;
    private String passwordHash;
    private String firstName;
    private String lastName;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Column(name = "is_active")
    private boolean active;
    private Instant createdAt;
    private Instant updatedAt;

    void changeAccess(Role role, boolean active, Instant now) {
        this.role = role;
        this.active = active;
        updatedAt = now;
    }

    void rename(String firstName, String lastName, Instant now) {
        if (firstName != null) this.firstName = firstName.strip();
        if (lastName != null) this.lastName = lastName.strip();
        updatedAt = now;
    }

    void changePassword(String hash, Instant now) {
        passwordHash = hash;
        updatedAt = now;
    }

    User(String email, String hash, String firstName, String lastName, Role role, Instant now) {
        this.email = email;
        this.passwordHash = hash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }
}
