package io.github.callistocode443.roombooking;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@Entity
@Table(name = "schema_probe")
class SchemaProbe {
    @Id
    private Long id;

    SchemaProbe(Long id) {
        this.id = id;
    }

    protected SchemaProbe() {
    }
}
