package io.github.callistocode443.roombooking.user;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class UserController {

    @SecurityRequirement(name = "access")
    @GetMapping("/api/v1/users/me")
    UserProfile me(@AuthenticationPrincipal UserProfile profile) {
        return profile;
    }
}
