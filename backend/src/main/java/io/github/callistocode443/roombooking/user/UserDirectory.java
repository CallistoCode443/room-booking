package io.github.callistocode443.roombooking.user;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserDirectory {
    private final UserRepository users;
    private final UserMapper mapper;
    private final Clock clock;

    public record Results(List<UserSummary> content, int page, int size, long totalElements, int totalPages) {}
    public record Change(UserSummary user, boolean changed) {}

    public Results list(int page, int size) {
        var rows = users.findAll(PageRequest.of(page, size, Sort.by("lastName", "firstName", "id")));
        return new Results(rows.map(mapper::summary).getContent(), page, size,
                rows.getTotalElements(), rows.getTotalPages());
    }

    public UserSummary details(long id) {
        return mapper.summary(users.findById(id).orElseThrow(this::missing));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Change change(long actorId, long id, Role role, Boolean active) {
        // Блокировки берутся в порядке id. После ожидания инициатор мог потерять права.
        var locked = users.lockForAdministration(id);
        var admins = locked.stream().filter(u -> u.isActive() && u.getRole() == Role.ADMIN).toList();
        if (admins.stream().noneMatch(u -> u.getId() == actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Недостаточно прав.");
        }
        var target = locked.stream().filter(u -> u.getId() == id).findFirst().orElseThrow(this::missing);
        var nextRole = role == null ? target.getRole() : role;
        boolean nextActive = active == null ? target.isActive() : active;
        if (target.getRole() == nextRole && target.isActive() == nextActive) {
            return new Change(mapper.summary(target), false);
        }
        if (target.isActive() && target.getRole() == Role.ADMIN && admins.size() == 1
                && (!nextActive || nextRole != Role.ADMIN)) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_ACTIVE_ADMIN",
                    "Сначала назначьте другого активного администратора.");
        }
        target.changeAccess(nextRole, nextActive, clock.instant());
        return new Change(mapper.summary(target), true);
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Пользователь не найден.");
    }
}
