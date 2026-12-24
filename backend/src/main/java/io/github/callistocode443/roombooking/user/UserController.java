package io.github.callistocode443.roombooking.user;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class UserController {
    private final UserService users;

    record NameChange(
            @Size(max = 100, message = "Максимум 100 символов.") String firstName,
            @Size(max = 100, message = "Максимум 100 символов.") String lastName) {}

    @SecurityRequirement(name = "access")
    @PatchMapping("/api/v1/users/me")
    UserProfile update(@AuthenticationPrincipal UserProfile actor, @RequestBody @Valid NameChange input) {
        return users.rename(actor.id(), input.firstName(), input.lastName());
    }

    @SecurityRequirement(name = "access")
    @GetMapping("/api/v1/users/me")
    UserProfile me(@AuthenticationPrincipal UserProfile profile) {
        return profile;
    }
}
