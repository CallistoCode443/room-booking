package io.github.callistocode443.roombooking.user;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository users;
    private final UserMapper mapper;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final String dummyHash;

    UserService(UserRepository users, UserMapper mapper, PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.mapper = mapper;
        this.passwords = passwords;
        this.clock = clock;
        this.dummyHash = passwords.encode("unused");
    }

    @Transactional
    public UserProfile register(String email, String password, String firstName, String lastName) {
        return create(email, password, firstName, lastName, Role.EMPLOYEE);
    }

    @Transactional
    public void initializeAdmin(String email, String password) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        if (email.isBlank() || password.isBlank() || email.length() > 255
                || !email.matches("[^@\\s]+@[^@\\s]+")) {
            throw new IllegalStateException("Set ADMIN_EMAIL and ADMIN_PASSWORD for initial startup");
        }
        create(email, password, "Администратор", "Офиса", Role.ADMIN);
    }

    private UserProfile create(String email, String password, String firstName, String lastName, Role role) {
        if (!fitsBcrypt(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Пароль должен занимать не более 72 байт в UTF-8.");
        }
        User user = new User(normalize(email), passwords.encode(password), firstName.strip(),
                lastName.strip(), role, clock.instant());
        try {
            return mapper.profile(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException error) {
            if (error.getCause() instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "users_email_unique".equals(violation.getConstraintName())) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email уже зарегистрирован.");
            }
            throw error;
        }
    }

    @Transactional
    public Optional<UserProfile> authenticate(String email, String password) {
        Optional<User> user = users.byEmail(normalize(email));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        if (!fitsBcrypt(password) || !passwords.matches(password, hash)) {
            return Optional.empty();
        }
        return user.filter(User::isActive).map(mapper::profile);
    }

    @Transactional
    UserProfile rename(long id, String firstName, String lastName) {
        if ((firstName == null && lastName == null) || (firstName != null && firstName.isBlank())
                || (lastName != null && lastName.isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Укажите имя или фамилию.");
        }
        var user = lockActive(id);
        user.rename(firstName, lastName, clock.instant());
        return mapper.profile(user);
    }

    @Transactional
    public void changePassword(long id, String currentPassword, String newPassword) {
        var user = lockActive(id);
        if (!fitsBcrypt(currentPassword) || !passwords.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Неверный текущий пароль.");
        }
        if (!fitsBcrypt(newPassword)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Пароль должен занимать не более 72 байт в UTF-8.");
        }
        user.changePassword(passwords.encode(newPassword), clock.instant());
    }

    private User lockActive(long id) {
        return users.lockActive(id).orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Доступ запрещён."));
    }

    public Optional<UserProfile> accessProfile(long id, UUID sessionId) {
        return users.activeForAccess(id, sessionId).map(mapper::profile);
    }

    public Optional<UserProfile> activeProfile(long id) {
        return users.findById(id).filter(User::isActive).map(mapper::profile);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
