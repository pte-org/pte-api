package com.pte.reporting.internal.formula.version;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V90 over a database whose versions, protected ones included, use the dropped rounding kinds. */
@Testcontainers(disabledWithoutDocker = true)
class SkillFormulaRoundingMigrationIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void droppedRoundingsBecomeHalfUpAndProtectedRowsStayProtected() {
        DriverManagerDataSource source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("89").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(source);
        insert(jdbc, 2, "RETIRED", "CEILING");
        insert(jdbc, 3, "DRAFT", "FLOOR");
        insert(jdbc, 4, "REJECTED", "HALF_EVEN");

        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();

        assertThat(jdbc.queryForList("select distinct rounding from skill_score_formulas", String.class))
                .isEqualTo(List.of("HALF_UP"));
        assertThatThrownBy(() -> jdbc.update("update skill_score_formulas set rounding = 'HALF_DOWN' "
                + "where version_no = 2")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update skill_score_formulas set rounding = 'FLOOR' "
                + "where version_no = 3")).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.update("update skill_score_formulas set rounding = 'HALF_DOWN' where version_no = 3"))
                .isEqualTo(1);
    }

    private static void insert(JdbcTemplate jdbc, int versionNo, String status, String rounding) {
        jdbc.update("""
                insert into skill_score_formulas (public_id, created_at, updated_at, version_no, status, blocks,
                                                  expression, rounding, name)
                values (gen_random_uuid(), now(), now(), ?, ?, '[]'::jsonb, '1', ?, 'v')
                """, versionNo, status, rounding);
    }
}
