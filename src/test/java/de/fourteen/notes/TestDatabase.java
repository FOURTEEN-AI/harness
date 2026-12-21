package de.fourteen.notes;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A PostgreSQL the schema checks work on: a Testcontainers container, or a copy of production. */
record TestDatabase(String url, String user, String password) {

    static TestDatabase of(PostgreSQLContainer postgres) {
        return new TestDatabase(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * Flyway as the app runs it, on these migrations; {@code baseline}: a database without history.
     */
    FluentConfiguration flyway(String locations, boolean baseline) {
        return Flyway.configure()
                .dataSource(url, user, password)
                .locations(locations)
                .baselineOnMigrate(baseline);
    }
}
