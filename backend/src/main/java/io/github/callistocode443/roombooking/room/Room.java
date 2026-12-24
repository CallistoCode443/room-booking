package io.github.callistocode443.roombooking.room;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.Getter;

@Entity
@Table(name = "rooms")
@Getter
class Room {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    private long version;
    private String name;
    private int capacity;
    private int floor;
    private String location;
    private String description;
    private String imagePath;
    @Column(name = "is_active")
    private boolean active = true;
    private Instant createdAt;
    private Instant updatedAt;

    @ManyToMany
    @JoinTable(name = "room_equipment", joinColumns = @JoinColumn(name = "room_id"),
            inverseJoinColumns = @JoinColumn(name = "equipment_id"))
    @OrderBy("name")
    private Set<Equipment> equipment = new LinkedHashSet<>();

    protected Room() {}

    Room(Instant now) {
        createdAt = now;
    }

    void edit(RoomDetails data, java.util.List<Equipment> items, Instant now) {
        name = data.name().strip();
        capacity = data.capacity();
        floor = data.floor();
        location = data.location().strip();
        description = data.description() == null ? null : data.description().strip();
        equipment.clear();
        equipment.addAll(items);
        updatedAt = now;
    }

    void changeStatus(boolean active, Instant now) {
        this.active = active;
        updatedAt = now;
    }

    void changeImage(String path, Instant now) {
        imagePath = path;
        updatedAt = now;
    }
}
