package com.pte.reporting.internal.formula.version;

import com.pte.identity.IdentityService;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.shared.audit.AuditLogService;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.mockito.Mockito.mock;

/**
 * The formula services as the application wires them (real transactions, repository and mapping) over a migrated
 * PostgreSQL; only the audit log and the user directory are mocks.
 */
public final class SkillFormulaPostgresContext {

    public static final Instant NOW = Instant.parse("2026-12-12T08:00:00Z");

    private SkillFormulaPostgresContext() {
    }

    /** {@code extraBeans} adds the classes a test needs on top, such as the controllers. */
    public static AnnotationConfigApplicationContext start(PostgreSQLContainer postgres, Class<?>... extraBeans) {
        DriverManagerDataSource source = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.registerBean(DataSource.class, () -> source);
        context.register(Persistence.class, SkillFormulaCodec.class, SkillFormulaVersionStore.class,
                SkillFormulaDraftService.class, SkillFormulaApprovalService.class, SkillFormulaQueryService.class,
                SkillFormulaCalculationService.class, SkillFormulaResponseMapper.class,
                ActiveSkillFormulaProvider.class);
        if (extraBeans.length > 0) {
            context.register(extraBeans);
        }
        context.refresh();
        return context;
    }

    @Configuration
    // Class proxies, as Spring Boot sets them up; an interface proxy would hide IdentityService's own type.
    @EnableTransactionManagement(proxyTargetClass = true)
    @EnableMethodSecurity
    @EnableJpaRepositories(basePackageClasses = SkillFormulaVersionRepository.class)
    static class Persistence {

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource source) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(source);
            factory.setManagedTypes(PersistenceManagedTypes.of(SkillFormulaVersion.class.getName()));
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                    "hibernate.physical_naming_strategy",
                    "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
            return factory;
        }

        @Bean
        PlatformTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        AuditLogService auditLogService() {
            return mock(AuditLogService.class);
        }

        @Bean
        IdentityService identityService() {
            return mock(IdentityService.class);
        }
    }
}
