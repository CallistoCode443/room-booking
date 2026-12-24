package io.github.callistocode443.roombooking.room;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Getter
class Equipment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;

    protected Equipment() {}

    Equipment(String name) {
        rename(name);
    }

    void rename(String name) {
        this.name = name.strip();
    }
}
