package dev.jaoow.investmentapp;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketMigrationTests {
    @Test
    void upgradesExistingPortfoliosWithoutChangingTheirIdentityOrContents() throws Exception {
        String url = "jdbc:h2:mem:market-migration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").target("11").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO _user (id, name, email, password) VALUES (10, 'Owner', 'owner@example.test', 'unused')");
            statement.executeUpdate("INSERT INTO portfolio (id, name, user_id) VALUES (20, 'Legacy', 10)");
            statement.executeUpdate("INSERT INTO asset_movement (id, portfolio_id, ticker_symbol, quantity, price, date, type) "
                    + "VALUES (30, 20, 'PETR4', 2, 10, DATE '2026-01-01', 'BUY')");
        }

        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            try (var result = statement.executeQuery(
                    "SELECT p.id, p.name, p.market_code, m.country_code, m.currency_code "
                            + "FROM portfolio p JOIN investment_market m ON m.code = p.market_code WHERE p.id = 20")) {
                assertTrue(result.next());
                assertEquals(20, result.getLong("id"));
                assertEquals("Legacy", result.getString("name"));
                assertEquals("BR", result.getString("market_code"));
                assertEquals("BR", result.getString("country_code"));
                assertEquals("BRL", result.getString("currency_code"));
            }
            try (var result = statement.executeQuery(
                    "SELECT ticker_symbol, quantity FROM asset_movement WHERE id = 30 AND portfolio_id = 20")) {
                assertTrue(result.next());
                assertEquals("PETR4", result.getString("ticker_symbol"));
                assertEquals(0, result.getBigDecimal("quantity").compareTo(java.math.BigDecimal.valueOf(2)));
            }
            try (var result = statement.executeQuery("SELECT currency_code FROM investment_market WHERE code = 'US'")) {
                assertTrue(result.next());
                assertEquals("USD", result.getString(1));
            }
            assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE portfolio SET market_code = 'UNKNOWN' WHERE id = 20"));
            statement.executeUpdate("INSERT INTO portfolio (id, name, user_id, market_code, parent_portfolio_id) "
                    + "VALUES (40, 'Foreign', 10, 'US', 20)");
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO portfolio (id, name, user_id, market_code, parent_portfolio_id) "
                            + "VALUES (41, 'Duplicate', 10, 'US', 20)"));
            statement.executeUpdate("INSERT INTO _user (id, name, email, password) "
                    + "VALUES (11, 'Other', 'other@example.test', 'unused')");
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO portfolio (id, name, user_id, market_code, parent_portfolio_id) "
                            + "VALUES (42, 'Wrong owner', 11, 'US', 20)"));
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO portfolio (id, name, user_id, market_code, parent_portfolio_id) "
                            + "VALUES (43, 'Self parent', 10, 'US', 43)"));
        }
    }
}
