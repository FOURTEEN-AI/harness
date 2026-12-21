package de.fourteen.notes;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What the schema checks read from a database: one line per column, constraint and index (the
 * format of {@code src/test/resources/schema/schema.txt}) and the number of rows per table. The
 * tables of Flyway and of Spring Modulith (the outbox, which the library creates itself) are left
 * out.
 */
final class SchemaSnapshot {

    private static final String OWN_TABLES =
            " not in ('flyway_schema_history', 'event_publication', 'event_publication_archive')";

    private static final String COLUMNS =
            """
            select table_name || '.' || column_name || ' ' || data_type
                   || case when is_nullable = 'NO' then ' not null' else '' end
                   || coalesce(' default ' || column_default, '')
                   || case when is_identity = 'YES' then ' identity ' || identity_generation else '' end
            from information_schema.columns
            where table_schema = 'public' and table_name\
            """
                    + OWN_TABLES;

    private static final String CONSTRAINTS =
            """
            select c.conrelid::regclass || ' ' || c.conname || ' ' || pg_get_constraintdef(c.oid)
            from pg_constraint c
            where c.connamespace = 'public'::regnamespace and c.conrelid::regclass::text\
            """
                    + OWN_TABLES;

    private static final String INDEXES =
            "select indexdef from pg_indexes where schemaname = 'public' and tablename"
                    + OWN_TABLES;

    private static final String TABLES =
            "select table_name from information_schema.tables where table_schema = 'public'"
                    + " and table_name"
                    + OWN_TABLES;

    private SchemaSnapshot() {}

    /** One line per column, constraint and index, sorted. */
    static List<String> lines(Connection connection) throws SQLException {
        TreeSet<String> lines = new TreeSet<>();
        try (Statement statement = connection.createStatement()) {
            lines.addAll(query(statement, "column ", COLUMNS));
            lines.addAll(query(statement, "constraint ", CONSTRAINTS));
            lines.addAll(query(statement, "index ", INDEXES));
        }
        return List.copyOf(lines);
    }

    /** The number of rows of every table. */
    static Map<String, Long> rowCounts(Connection connection) throws SQLException {
        Map<String, Long> counts = new TreeMap<>();
        try (Statement statement = connection.createStatement()) {
            for (String table : query(statement, "", TABLES)) {
                counts.put(table, count(statement, table));
            }
        }
        return counts;
    }

    private static long count(Statement statement, String table) throws SQLException {
        try (ResultSet rows = statement.executeQuery("select count(*) from \"" + table + "\"")) {
            rows.next();
            return rows.getLong(1);
        }
    }

    /** The first column of every row, each with the prefix. */
    private static List<String> query(Statement statement, String prefix, String sql)
            throws SQLException {
        List<String> values = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(prefix + rows.getString(1));
            }
        }
        return values;
    }
}
