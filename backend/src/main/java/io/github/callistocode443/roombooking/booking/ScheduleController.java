package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.room.RoomView;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "access")
class ScheduleController {
    private final ScheduleService service;

    @GetMapping("/calendar")
    ScheduleService.Day calendar(@RequestParam LocalDate date, @AuthenticationPrincipal UserProfile actor) {
        return service.calendar(date, actor);
    }

    @GetMapping("/rooms/available")
    List<RoomView> available(@RequestParam Instant startAt, @RequestParam Instant endAt,
            @RequestParam(defaultValue = "1") @Positive int minCapacity,
            @RequestParam(required = false) Set<@NotNull @Positive Long> equipmentIds) {
        return service.available(startAt, endAt, minCapacity, equipmentIds == null ? Set.of() : equipmentIds);
    }
}
