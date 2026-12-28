package dev.jaoow.investmentapp;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OnboardingMigrationTests {
    @Test
    void migrationKeepsExistingAccountsDismissed() throws Exception {
        String url = "jdbc:h2:mem:onboarding-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").target(MigrationVersion.fromVersion("17")).load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO _user(name, email, password) VALUES ('Existing', 'existing@example.com', 'unused')");
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT onboarding_dismissed, onboarding_portfolio FROM _user")) {
            assertTrue(result.next());
            assertTrue(result.getBoolean("onboarding_dismissed"));
            assertFalse(result.getBoolean("onboarding_portfolio"));
        }
    }
}
