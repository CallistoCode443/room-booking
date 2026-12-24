package io.github.callistocode443.roombooking.room;

import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "access")
class RoomController {
    private final RoomService service;

    record EquipmentName(@NotBlank @Size(max = 120) String name) {}
    record Availability(@NotNull Boolean active, @NotNull @PositiveOrZero Long version) {}

    @GetMapping("/equipment")
    List<EquipmentView> equipment() {
        return service.equipment();
    }

    @PostMapping("/equipment")
    @ResponseStatus(HttpStatus.CREATED)
    EquipmentView createEquipment(@Valid @RequestBody EquipmentName data) {
        return service.saveEquipment(null, data.name());
    }

    @PutMapping("/equipment/{id}")
    EquipmentView updateEquipment(@PathVariable long id, @Valid @RequestBody EquipmentName data) {
        return service.saveEquipment(id, data.name());
    }

    @DeleteMapping("/equipment/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteEquipment(@PathVariable long id) {
        service.deleteEquipment(id);
    }

    @GetMapping("/rooms")
    List<RoomView> catalog(@AuthenticationPrincipal UserProfile user,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return service.catalog(includeInactive && user.role() == Role.ADMIN);
    }

    @GetMapping("/rooms/{id}")
    RoomView details(@AuthenticationPrincipal UserProfile user, @PathVariable long id) {
        return service.details(id, user.role() == Role.ADMIN);
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    RoomView create(@Valid @RequestBody RoomDetails data) {
        return service.save(null, data);
    }

    @PutMapping("/rooms/{id}")
    RoomView update(@PathVariable long id, @Valid @RequestBody RoomDetails data) {
        return service.save(id, data);
    }

    @PatchMapping("/rooms/{id}/status")
    RoomView status(@PathVariable long id, @Valid @RequestBody Availability data) {
        return service.status(id, data.version(), data.active());
    }

    @GetMapping("/rooms/{id}/image")
    ResponseEntity<byte[]> image(@AuthenticationPrincipal UserProfile user, @PathVariable long id) throws IOException {
        var photo = service.image(id, user.role() == Role.ADMIN);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.mediaType())).body(photo.bytes());
    }

    @PutMapping(value = "/rooms/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    RoomView upload(@PathVariable long id, @RequestParam long version,
            @RequestPart MultipartFile file) throws IOException {
        return service.changeImage(id, version, file);
    }

    @DeleteMapping("/rooms/{id}/image")
    RoomView remove(@PathVariable long id, @RequestParam long version) throws IOException {
        return service.changeImage(id, version, null);
    }
}
