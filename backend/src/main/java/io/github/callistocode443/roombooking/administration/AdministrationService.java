package io.github.callistocode443.roombooking.administration;

import io.github.callistocode443.roombooking.auth.RefreshSessions;
import io.github.callistocode443.roombooking.booking.BookingCancellation;
import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserDirectory;
import io.github.callistocode443.roombooking.user.UserSummary;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
class AdministrationService {
    private final UserDirectory users;
    private final RefreshSessions sessions;
    private final BookingCancellation bookings;
    private final Clock clock;

    UserSummary role(long actor, long id, Role role) {
        var change = users.change(actor, id, role, null);
        if (change.changed()) {
            sessions.revokeAll(id, clock.instant());
        }
        return change.user();
    }

    UserSummary status(long actor, long id, boolean active, boolean confirmed) {
        if (!active && !confirmed) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONFIRMATION_REQUIRED",
                    "Подтвердите блокировку и отмену будущих встреч.");
        }
        var change = users.change(actor, id, null, active);
        if (change.changed() && !active) {
            var now = clock.instant();
            sessions.block(id, now);
            bookings.cancelFuture(id, actor, now);
        }
        return change.user();
    }
}
