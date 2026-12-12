package com.pte.assessment.internal.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V83 over a database whose matrices still restart their numbers for every code. */
@Testcontainers(disabledWithoutDocker = true)
class ExamDefinitionVersionMigrationIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void matricesAreNumberedInTheOrderTheyWereCreatedForThePlatformAndForEachOrganisation() {
        DriverManagerDataSource source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("82").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(source);
        UUID tenant = UUID.randomUUID();
        insert(jdbc, "host-a", null, tenant, "2030-01-01");
        insert(jdbc, "host-b", null, tenant, "2030-01-02");
        insert(jdbc, "later-platform", null, null, "2030-01-03");

        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();

        List<Integer> platform = jdbc.queryForList(
                "select version from exam_definitions where tenant_id is null order by created_at, id", Integer.class);
        for (int index = 0; index < platform.size(); index++) {
            assertThat(platform.get(index)).isEqualTo(index + 1);
        }
        assertThat(jdbc.queryForList("select code from exam_definitions where tenant_id = ? order by version",
                String.class, tenant)).containsExactly("host-a", "host-b");
        assertThat(jdbc.queryForList("select version from exam_definitions where tenant_id = ? order by version",
                Integer.class, tenant)).containsExactly(1, 2);
        assertThatThrownBy(() -> insert(jdbc, "host-c", 2, tenant, "2030-01-04"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void insert(JdbcTemplate jdbc, String code, Integer version, UUID tenant, String createdAt) {
        jdbc.update("insert into exam_definitions (public_id, created_at, updated_at, deleted, lock_version, code, "
                        + "version, name, status, template_policy, tenant_id) "
                        + "values (gen_random_uuid(), ?::timestamptz, now(), false, 0, ?, ?, 'IT', 'DRAFT', 'CUSTOM', ?)",
                createdAt, code, version == null ? 1 : version, tenant);
    }
}
