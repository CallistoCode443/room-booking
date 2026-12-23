package io.github.callistocode443.roombooking;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mapstruct.Mapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DatabaseIT {

    @Test
    void generatedMapperReadsLombokGetter(@Autowired ProbeMapper mapper) {
        assertThat(mapper.toDto(new SchemaProbe(42L))).isEqualTo(new ProbeDto(42L));
    }

    @Test
    void startupMigratesTestDatabaseAndRepeatMigrationIsNoOp(
            @Autowired JdbcTemplate jdbc, @Autowired Flyway flyway) {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class))
                .isEqualTo("room_booking_test");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE script = 'R__schema_probe.sql' AND success
                """, Integer.class)).isEqualTo(1);
    }
}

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

@Mapper
interface ProbeMapper {
    ProbeDto toDto(SchemaProbe probe);
}

record ProbeDto(Long id) {
}
