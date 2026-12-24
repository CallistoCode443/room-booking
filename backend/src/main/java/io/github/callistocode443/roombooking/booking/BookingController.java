package io.github.callistocode443.roombooking.booking;

import io.github.callistocode443.roombooking.user.UserProfile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@SecurityRequirement(name = "access")
class BookingController {
    private final BookingService service;
    record Revision(@NotNull @PositiveOrZero Long version) {}

    @GetMapping
    BookingService.Results all(@AuthenticationPrincipal UserProfile actor,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Booking.State state,
            @RequestParam(required = false) @Positive Long roomId,
            @RequestParam(required = false) @Positive Long organizerId) {
        return service.list(actor, page, size, state, roomId, organizerId);
    }

    @GetMapping("/me")
    BookingService.Results mine(@AuthenticationPrincipal UserProfile actor,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Booking.State state) {
        return service.list(actor, page, size, state, null, actor.id());
    }

    @GetMapping("/{id}")
    BookingView details(@PathVariable long id, @AuthenticationPrincipal UserProfile actor) {
        return service.details(id, actor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BookingView create(@Valid @RequestBody BookingInput input, @AuthenticationPrincipal UserProfile actor) {
        return service.create(input, actor);
    }

    @PutMapping("/{id}")
    BookingView edit(@PathVariable long id, @Valid @RequestBody BookingInput input,
            @AuthenticationPrincipal UserProfile actor) {
        return service.edit(id, input, actor);
    }

    @PostMapping("/{id}/cancel")
    BookingView cancel(@PathVariable long id, @Valid @RequestBody Revision revision,
            @AuthenticationPrincipal UserProfile actor) {
        return service.cancel(id, revision.version(), actor);
    }

    @PostMapping("/{id}/finish")
    BookingView finish(@PathVariable long id, @Valid @RequestBody Revision revision,
            @AuthenticationPrincipal UserProfile actor) {
        return service.finish(id, revision.version(), actor);
    }
}
