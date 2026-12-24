package io.github.callistocode443.roombooking;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class DatabaseIT {

    @Test
    void healthProbesReportUpWithoutInternalDetails(@Autowired MockMvc mvc) throws Exception {
        for (String probe : new String[]{"liveness", "readiness"}) {
            mvc.perform(get("/api/v1/health/" + probe))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotExist())
                    .andExpect(jsonPath("$.details").doesNotExist());
        }
    }

    @Test
    void generatedMapperReadsLombokGetter(@Autowired ProbeMapper mapper) {
        assertThat(mapper.toDto(new SchemaProbe(42L))).isEqualTo(new ProbeDto(42L));
    }

    @Test
    void startupMigratesTestDatabaseAndRepeatMigrationIsNoOp(
            @Autowired JdbcTemplate jdbc, @Autowired Flyway flyway) {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class))
                .isEqualTo("room_booking_test");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM rooms", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role='EMPLOYEE'", Integer.class)).isZero();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE script = 'R__schema_probe.sql' AND success
                """, Integer.class)).isEqualTo(1);
    }
}
