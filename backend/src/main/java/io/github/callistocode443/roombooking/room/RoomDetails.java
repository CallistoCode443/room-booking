package io.github.callistocode443.roombooking.room;

import jakarta.validation.constraints.*;
import java.util.Set;

record RoomDetails(
        @NotBlank @Size(max = 120) String name,
        @NotNull @Positive Integer capacity,
        @NotNull Integer floor,
        @NotBlank @Size(max = 200) String location,
        String description,
        Set<@NotNull @Positive Long> equipmentIds,
        @PositiveOrZero Long version) {

    RoomDetails {
        if (equipmentIds == null) {
            equipmentIds = Set.of();
        }
    }
}
