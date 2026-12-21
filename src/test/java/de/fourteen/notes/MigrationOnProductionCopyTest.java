package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * The migrations on a copy of the production database, before the deploy: {@code
 * infra/restore-check.sh} restores the latest snapshot into a scratch database and dumps it, and
 * {@code infra/migrate-check.sh} loads the dump into a Postgres in Docker and runs this test
 * against it ({@code MIGRATION_COPY_URL}, {@code MIGRATION_COPY_USER}, {@code
 * MIGRATION_COPY_PASSWORD}). Without them the test is skipped. It migrates the way the app does at
 * its start (baseline on a database without history), keeps its rows, and the schema that results
 * must be the committed snapshot: a table that someone changed in production by hand shows up here
 * and not in the deploy.
 *
 * <p>Only a database on this machine is accepted, so the test cannot run against production by
 * mistake.
 */
@EnabledIfEnvironmentVariable(named = "MIGRATION_COPY_URL", matches = ".+")
class MigrationOnProductionCopyTest {

    private static final Path SNAPSHOT = Path.of("src/test/resources/schema/schema.txt");

    @Test
    void the_migrations_run_on_the_copy_keep_its_rows_and_end_in_the_committed_schema()
            throws Exception {
        TestDatabase copy = copyFromEnvironment();
        Map<String, Long> before = rowCounts(copy);

        Flyway flyway = copy.flyway(locations(), true).load();
        flyway.migrate();
        flyway.validate();

        assertThat(rowsLost(before, rowCounts(copy)))
                .as("rows that the migrations removed from the copy")
                .isEmpty();
        assertSchemaIsCommitted(copy);
    }

    private static TestDatabase copyFromEnvironment() {
        String url = System.getenv("MIGRATION_COPY_URL");
        assertThat(url)
                .as("only a database on this machine")
                .matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*");
        return new TestDatabase(
                url,
                System.getenv().getOrDefault("MIGRATION_COPY_USER", "postgres"),
                System.getenv().getOrDefault("MIGRATION_COPY_PASSWORD", ""));
    }

    private static String locations() {
        return System.getenv()
                .getOrDefault(
                        "MIGRATION_COPY_LOCATIONS", "classpath:de/fourteen/notes/*/migration");
    }

    private static Map<String, Long> rowCounts(TestDatabase database) throws SQLException {
        try (Connection connection = database.connect()) {
            return SchemaSnapshot.rowCounts(connection);
        }
    }

    private static List<String> rowsLost(Map<String, Long> before, Map<String, Long> after) {
        List<String> lost = new ArrayList<>();
        before.forEach((table, rows) -> {
            if (after.getOrDefault(table, 0L) < rows) {
                lost.add(table + ": " + rows + " -> " + after.getOrDefault(table, 0L));
            }
        });
        return lost;
    }

    private static void assertSchemaIsCommitted(TestDatabase copy)
            throws SQLException, IOException {
        List<String> committed = Files.readAllLines(SNAPSHOT);
        List<String> actual;
        try (Connection connection = copy.connect()) {
            actual = SchemaSnapshot.lines(connection);
        }
        List<String> missing = new ArrayList<>(committed);
        missing.removeAll(actual);
        List<String> unexpected = new ArrayList<>(actual);
        unexpected.removeAll(committed);
        if (!missing.isEmpty() || !unexpected.isEmpty()) {
            fail(
                    "the copy of production differs from the schema of the migrations (changed by"
                            + " hand?)%n  in the migrations, not in the copy: %s%n  in the copy, not in"
                            + " the migrations: %s",
                    missing, unexpected);
        }
    }
}
