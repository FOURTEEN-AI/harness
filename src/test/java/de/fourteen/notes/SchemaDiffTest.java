package de.fourteen.notes;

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
    private static final Path MIGRATIONS = Path.of("src/main/resources/de/fourteen/notes");
    private static final String MIGRATION_LOCATION = "classpath:de/fourteen/notes/*/migration";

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

    /**
     * Text up to the end of one column of an {@code add}: no {@code ,} or {@code ;}, except inside
     * parentheses such as {@code numeric(10,2)}.
     */
    private static final String IN_ONE_COLUMN = "(?:[^,;()]|\\([^()]*\\))*";

    /**
     * Statements that lose data or can fail on rows that exist, matched against one whole statement
     * (the keyword {@code column} is optional in PostgreSQL). Every {@code drop} counts, of any
     * kind of object and in any statement, except the three that only loosen a column.
     */
    private static final Pattern RISKY =
            Pattern.compile(
                    "(?i)\\b(drop\\s+(?!default\\b|not\\s+null\\b|identity\\b)"
                            + "|truncate\\b|\\brename\\b"
                            + "|alter\\s+(column\\s+)?\\S+\\s+(set\\s+not\\s+null|(set\\s+data\\s+)?type)\\b"
                            + "|add\\s+(column\\s+)?(if\\s+not\\s+exists\\s+)?(?!constraint\\b|primary\\b|unique\\b"
                            + "|check\\b|foreign\\b)\\S+\\s"
                            + IN_ONE_COLUMN
                            + "\\bnot\\s+null\\b(?!"
                            + IN_ONE_COLUMN
                            + "\\bdefault\\b)"
                            + "|add\\s+(constraint|primary\\s+key|unique|check|foreign\\s+key)\\b"
                            + "|create\\s+unique\\s+index\\b"
                            + "|delete\\s+from\\b|update\\s+\\S+\\s+set\\b)");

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
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(PostgresImage.name())) {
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
            for (String statement : unexplainedRiskyStatements(Files.readAllLines(migration))) {
                unexplained.add(migration + ":" + statement);
            }
        }
        assertThat(unexplained)
                .as(
                        "risky statements without a line '-- schema-diff: <reason>' right above them"
                                + " (what happens to the data that exists, how the running version"
                                + " copes with it)")
                .isEmpty();
    }

    /**
     * The risky statements of a migration without a reason on the line right above their first
     * line, as "<line>: <statement>". A statement ends with {@code ;} or with the file (PostgreSQL
     * and Flyway take a last statement without {@code ;}); comments are not part of it.
     */
    static List<String> unexplainedRiskyStatements(List<String> lines) {
        List<String> unexplained = new ArrayList<>();
        StringBuilder statement = new StringBuilder();
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            String code = lines.get(i).replaceFirst("--.*", "").strip();
            if (code.isEmpty()) {
                continue;
            }
            if (start < 0) {
                start = i;
            }
            statement.append(code).append(' ');
            if (code.endsWith(";")) {
                check(lines, start, statement, unexplained);
                statement.setLength(0);
                start = -1;
            }
        }
        if (start >= 0) {
            check(lines, start, statement, unexplained);
        }
        return unexplained;
    }

    private static void check(
            List<String> lines, int start, CharSequence statement, List<String> unexplained) {
        String text = statement.toString().strip();
        if (RISKY.matcher(text).find()
                && (start == 0 || !ACCEPTED.matcher(lines.get(start - 1).strip()).matches())) {
            unexplained.add((start + 1) + ": " + text);
        }
    }

    @Test
    void finds_a_risky_statement() {
        List<String> risky =
                List.of(
                        "alter table note drop column text;",
                        "alter table note drop text;",
                        "alter table note drop constraint note_pkey;",
                        "drop table note;",
                        "truncate note;",
                        "alter table note rename column text to body;",
                        "alter table note rename text to body;",
                        "alter table note rename to notes;",
                        "alter table note alter column text set not null;",
                        "alter table note alter text set not null;",
                        "alter table note alter column id type int;",
                        "alter table note add column x text not null;",
                        "alter table note add x text not null;",
                        "alter table note add column x text default '', add y text not null;",
                        "alter table note add constraint u unique (text);",
                        "alter table note add unique (text);",
                        "alter table note add check (length(text) > 0);",
                        "alter table note add foreign key (id) references other (id);",
                        "create unique index note_text on note (text);",
                        "delete from note;",
                        "update note set text = '';",
                        "alter table note add column x numeric(10,2) not null;",
                        "alter table note add x numeric(10, 2) not null, add y text;",
                        "drop materialized view note_view;",
                        "drop domain d cascade;",
                        "drop owned by someone;",
                        "drop extension e cascade;",
                        "alter table note drop if exists text;");
        List<String> safe =
                List.of(
                        "alter table note add column x text not null default '';",
                        "alter table note add x text not null default '';",
                        "alter table note add column x text;",
                        "alter table note alter column text drop not null;",
                        "alter table note alter column text drop default;",
                        "create table if not exists note (id bigint not null primary key);",
                        "create index note_text on note (text);",
                        "alter table note add column x numeric(10,2) not null default 0;",
                        "alter table note add column x numeric(10,2), add y text not null default '';",
                        "alter table note alter column id drop identity;");
        assertThat(risky).allMatch(sql -> RISKY.matcher(sql).find());
        assertThat(safe).noneMatch(sql -> RISKY.matcher(sql).find());
    }

    @Test
    void a_statement_over_several_lines_is_one_statement() {
        assertThat(
                        unexplainedRiskyStatements(
                                List.of(
                                        "-- a new column",
                                        "alter table note",
                                        "    add column x text",
                                        "    not null;")))
                .containsExactly("2: alter table note add column x text not null;");
        assertThat(
                        unexplainedRiskyStatements(
                                List.of(
                                        "-- schema-diff: every note gets the text '' first",
                                        "alter table note",
                                        "    add column x text",
                                        "    not null;")))
                .isEmpty();
        assertThat(
                        unexplainedRiskyStatements(
                                List.of(
                                        "alter table note add column x text not null -- later",
                                        "    default '';")))
                .isEmpty();
    }

    @Test
    void a_last_statement_without_a_semicolon_is_checked() {
        assertThat(
                        unexplainedRiskyStatements(
                                List.of(
                                        "create table other (id bigint);",
                                        "alter table note",
                                        "    drop column text")))
                .containsExactly("2: alter table note drop column text");
        assertThat(
                        unexplainedRiskyStatements(
                                List.of(
                                        "-- schema-diff: the text moved to other",
                                        "alter table note drop column text")))
                .isEmpty();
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
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(PostgresImage.name())) {
            postgres.start();
            TestDatabase database = TestDatabase.of(postgres);
            database.flyway(MIGRATION_LOCATION, false).load().migrate();
            try (Connection connection = database.connect()) {
                return SchemaSnapshot.lines(connection);
            }
        }
    }
}
