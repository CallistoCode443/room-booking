package io.github.callistocode443.roombooking.administration;

import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserDirectory;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.github.callistocode443.roombooking.user.UserSummary;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@SecurityRequirement(name = "access")
class AdminUserController {
    private final UserDirectory users;
    private final AdministrationService service;

    record RoleChange(@NotNull Role role) {}
    record StatusChange(@NotNull Boolean active, Boolean confirmed) {}

    @GetMapping
    UserDirectory.Results list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return users.list(page, size);
    }

    @GetMapping("/{id}")
    UserSummary details(@PathVariable long id) {
        return users.details(id);
    }

    @PatchMapping("/{id}/role")
    UserSummary role(@AuthenticationPrincipal UserProfile actor, @PathVariable long id,
            @Valid @RequestBody RoleChange input) {
        return service.role(actor.id(), id, input.role());
    }

    @PatchMapping("/{id}/status")
    UserSummary status(@AuthenticationPrincipal UserProfile actor, @PathVariable long id,
            @Valid @RequestBody StatusChange input) {
        return service.status(actor.id(), id, input.active(), Boolean.TRUE.equals(input.confirmed()));
    }
}
