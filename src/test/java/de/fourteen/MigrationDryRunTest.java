package de.fourteen;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * DB migration dry-run: the migrations run one after the other on a database that holds data, the
 * way they will run in production. After each one the data of the files in {@code
 * src/test/resources/schema/seed} is inserted (the file named like the migration, if there is one),
 * and a migration that fails on these rows, or that makes rows disappear without a {@code --
 * schema-diff:} reason, fails the test. A migration on empty tables, as in {@link SchemaDiffTest},
 * cannot show a {@code not null} on a column of rows that exist.
 */
class MigrationDryRunTest {

    private static final Path SEED = Path.of("src/test/resources/schema/seed");
    private static final String LOCATIONS = "classpath:de/fourteen/*/migration";

    @Test
    void every_migration_runs_on_the_data_of_the_one_before_and_keeps_it() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")) {
            postgres.start();
            DryRun run = new DryRun(TestDatabase.of(postgres));
            for (MigrationInfo migration : run.pending()) {
                run.step(migration);
            }
            assertThat(run.problems).isEmpty();
            assertThat(run.rows.values()).as("rows after the last migration").anyMatch(n -> n > 0);
        }
    }

    /** The state of one run: the database, the rows after the last step and what went wrong. */
    private static final class DryRun {
        private final TestDatabase database;
        private final List<String> problems = new ArrayList<>();
        private Map<String, Long> rows = Map.of();

        DryRun(TestDatabase database) {
            this.database = database;
        }

        List<MigrationInfo> pending() {
            return List.of(database.flyway(LOCATIONS, false).load().info().pending());
        }

        /** Migrates up to this migration, checks that the rows are still there, adds its data. */
        void step(MigrationInfo migration) throws SQLException, IOException {
            database.flyway(LOCATIONS, false).target(migration.getVersion()).load().migrate();
            Map<String, Long> after = rowCounts();
            if (!explainsRisk(migration)) {
                removedRows(migration, after);
            }
            seed(migration);
            rows = rowCounts();
        }

        /** Notes every table that has fewer rows after the migration than before. */
        private void removedRows(MigrationInfo migration, Map<String, Long> after) {
            rows.forEach((table, before) -> {
                long now = after.getOrDefault(table, 0L);
                if (now < before) {
                    problems.add(
                            migration.getScript()
                                    + " removed rows of "
                                    + table
                                    + ": "
                                    + before
                                    + " -> "
                                    + now);
                }
            });
        }

        private void seed(MigrationInfo migration) throws SQLException, IOException {
            String version = migration.getVersion().getVersion().replace('.', '_');
            Path file = SEED.resolve("V" + version + ".sql");
            if (Files.exists(file)) {
                try (Connection connection = database.connect()) {
                    connection.createStatement().execute(Files.readString(file));
                }
            }
        }

        private Map<String, Long> rowCounts() throws SQLException {
            try (Connection connection = database.connect()) {
                return SchemaSnapshot.rowCounts(connection);
            }
        }
    }

    /** A migration that deletes rows on purpose says why, as SchemaDiffTest demands. */
    private static boolean explainsRisk(MigrationInfo migration) {
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/de/fourteen"))) {
            return files.filter(p -> p.getFileName().toString().equals(migration.getScript()))
                    .anyMatch(MigrationDryRunTest::carriesReason);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean carriesReason(Path migration) {
        try {
            return Files.readString(migration).contains("-- schema-diff:");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
