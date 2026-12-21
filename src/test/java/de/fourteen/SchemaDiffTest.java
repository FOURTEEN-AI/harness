package de.fourteen;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Schema diff: the schema that the migrations produce is compared with the committed snapshot
 * ({@code src/test/resources/schema/schema.txt}), so every change of the schema shows up in the
 * diff of the pull request, and a schema that only exists in the tests (a change of a table that
 * "create table if not exists" leaves alone in production) cannot pass unnoticed. A migration that
 * destroys data or can fail on existing rows needs a reason in the migration itself.
 *
 * <p>After an intended change: {@code SCHEMA_ACCEPT=1 ./gradlew test --tests '*SchemaDiffTest'}
 * rewrites the snapshot; review its diff.
 */
class SchemaDiffTest {

    private static final Path SNAPSHOT = Path.of("src/test/resources/schema/schema.txt");
    private static final Path MIGRATIONS = Path.of("src/main/resources/de/fourteen");
    private static final String MIGRATION_LOCATION = "classpath:de/fourteen/*/migration";

    /**
     * The migrations whose tables production had before Flyway (the app created them at its start).
     * Only these make the database from before Flyway: a later migration runs once, after the
     * baseline, as in production.
     */
    private static final List<Path> BEFORE_FLYWAY =
            List.of(
                    MIGRATIONS.resolve("notizen/migration/V20261221_01__notizen_schema.sql"),
                    MIGRATIONS.resolve(
                            "erinnerungen/migration/V20261221_02__erinnerungen_schema.sql"));

    /** Statements that lose data or can fail on rows that exist. */
    private static final Pattern RISKY =
            Pattern.compile(
                    "(?i)\\b(drop\\s+(table|column|schema|index|constraint)|truncate|rename\\s+(to|column)"
                            + "|alter\\s+column\\s+\\S+\\s+(set\\s+not\\s+null|(set\\s+data\\s+)?type)"
                            + "|add\\s+column\\s+(?!if\\s+not\\s+exists)[^;]*\\bnot\\s+null\\b(?![^;]*\\bdefault\\b)"
                            + "|delete\\s+from|update\\s+\\S+\\s+set)\\b");

    private static final Pattern ACCEPTED = Pattern.compile("--\\s*schema-diff:\\s*\\S.*");

    @Test
    void the_schema_of_the_migrations_is_the_committed_snapshot() throws Exception {
        List<String> actual = migratedSchema();
        if (System.getenv("SCHEMA_ACCEPT") != null) {
            Files.writeString(SNAPSHOT, String.join("\n", actual) + "\n");
            return;
        }
        List<String> committed = Files.readAllLines(SNAPSHOT);
        assertThat(without(committed, actual))
                .as(
                        "lines of the snapshot that the migrations no longer produce (removed or"
                                + " changed: can break the running version); accept an intended change"
                                + " with SCHEMA_ACCEPT=1")
                .isEmpty();
        assertThat(without(actual, committed))
                .as(
                        "lines the migrations produce that the snapshot lacks; accept an intended"
                                + " change with SCHEMA_ACCEPT=1")
                .isEmpty();
    }

    @Test
    void a_database_from_before_flyway_is_baselined_and_ends_with_the_same_schema()
            throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")) {
            postgres.start();
            TestDatabase database = TestDatabase.of(postgres);
            createProductionBeforeFlyway(database);

            Flyway flyway = database.flyway(MIGRATION_LOCATION, true).load();
            flyway.migrate();
            flyway.validate();

            assertThat(noteCount(database)).isEqualTo(1);
        }
    }

    /** The tables exist, there is no history, and there is a note. */
    private static void createProductionBeforeFlyway(TestDatabase database)
            throws SQLException, IOException {
        try (Connection connection = database.connect();
                Statement statement = connection.createStatement()) {
            for (Path migration : BEFORE_FLYWAY) {
                statement.execute(Files.readString(migration));
            }
            statement.execute("insert into note (text) values ('bleibt')");
        }
    }

    private static int noteCount(TestDatabase database) throws SQLException {
        try (Connection connection = database.connect();
                ResultSet notes =
                        connection.createStatement().executeQuery("select count(*) from note")) {
            notes.next();
            return notes.getInt(1);
        }
    }

    private static List<String> without(List<String> lines, List<String> remove) {
        List<String> rest = new ArrayList<>(lines);
        rest.removeAll(remove);
        return rest;
    }

    @Test
    void a_risky_statement_in_a_migration_carries_a_reason() throws IOException {
        List<String> unexplained = new ArrayList<>();
        for (Path migration : migrationFiles()) {
            List<String> lines = Files.readAllLines(migration);
            for (int i = 0; i < lines.size(); i++) {
                if (RISKY.matcher(lines.get(i)).find()
                        && (i == 0 || !ACCEPTED.matcher(lines.get(i - 1).strip()).matches())) {
                    unexplained.add(migration + ":" + (i + 1) + ": " + lines.get(i).strip());
                }
            }
        }
        assertThat(unexplained)
                .as(
                        "risky statements without a line '-- schema-diff: <reason>' right above them"
                                + " (what happens to the data that exists, how the running version"
                                + " copes with it)")
                .isEmpty();
    }

    @Test
    void finds_a_risky_statement() {
        assertThat(RISKY.matcher("alter table note drop column text;").find()).isTrue();
        assertThat(RISKY.matcher("alter table note alter column text set not null;").find())
                .isTrue();
        assertThat(RISKY.matcher("alter table note add column x text not null;").find()).isTrue();
        assertThat(RISKY.matcher("alter table note add column x text not null default '';").find())
                .isFalse();
        assertThat(RISKY.matcher("alter table note add column x text;").find()).isFalse();
        assertThat(RISKY.matcher("create table if not exists note (id bigint);").find()).isFalse();
    }

    @Test
    void migration_versions_are_dates_and_unique() throws IOException {
        List<String> versions = new ArrayList<>();
        for (Path migration : migrationFiles()) {
            String name = migration.getFileName().toString();
            assertThat(name).matches("V\\d{8}_\\d{2}__[a-z0-9_]+\\.sql");
            versions.add(name.substring(1, name.indexOf("__")));
        }
        assertThat(versions).doesNotHaveDuplicates();
    }

    private static List<Path> migrationFiles() throws IOException {
        try (Stream<Path> files = Files.walk(MIGRATIONS)) {
            return files.filter(p -> p.getParent().getFileName().toString().equals("migration"))
                    .filter(Files::isRegularFile)
                    .sorted()
                    .toList();
        }
    }

    /** The schema that the migrations produce on an empty database. */
    private static List<String> migratedSchema() throws SQLException {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")) {
            postgres.start();
            TestDatabase database = TestDatabase.of(postgres);
            database.flyway(MIGRATION_LOCATION, false).load().migrate();
            try (Connection connection = database.connect()) {
                return SchemaSnapshot.lines(connection);
            }
        }
    }
}
