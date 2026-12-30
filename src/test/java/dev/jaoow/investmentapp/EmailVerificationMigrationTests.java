package dev.jaoow.investmentapp;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmailVerificationMigrationTests {
    @Test
    void migrationAssumesExistingEmailsButNotNewOnes() {
        String database = "jdbc:h2:mem:email-migration-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        DriverManagerDataSource dataSource = new DriverManagerDataSource(database, "sa", "");
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("18").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("insert into _user (name, email, password) values (?, ?, ?)", "Existing", "existing@example.com", "encoded");
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("19").load().migrate();
        jdbc.update("insert into _user (name, email, password) values (?, ?, ?)", "New", "new@example.com", "encoded");
        assertEquals("LEGACY_ASSUMED", jdbc.queryForObject("select email_verification from _user where email = ?", String.class, "existing@example.com"));
        assertEquals("UNVERIFIED", jdbc.queryForObject("select email_verification from _user where email = ?", String.class, "new@example.com"));
    }
}