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

/** V81 over a database that already has versions, including ones the V80 trigger protects. */
@Testcontainers(disabledWithoutDocker = true)
class SkillFormulaNameMigrationIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void existingVersionsGetANameAndStayProtected() {
        DriverManagerDataSource source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("80").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(source);
        jdbc.update("""
                insert into skill_score_formulas (public_id, created_at, updated_at, version_no, status, blocks,
                                                  expression, rounding)
                values (gen_random_uuid(), now(), now(), 3, 'REJECTED', '[]'::jsonb, '1', 'HALF_UP')
                """);

        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();

        assertThat(jdbc.queryForList("select name from skill_score_formulas order by version_no", String.class))
                .isEqualTo(List.of("Công thức PTE chuẩn", "Công thức v3"));
        assertThatThrownBy(() -> jdbc.update("update skill_score_formulas set name = 'x' where version_no = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
