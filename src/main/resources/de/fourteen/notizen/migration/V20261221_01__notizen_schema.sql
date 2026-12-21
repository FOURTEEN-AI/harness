-- Erste Migration des Context Notizen: das Schema, wie es vor Flyway bei jedem Start angelegt wurde.
-- "if not exists", weil die Produktion die Tabellen schon hat (Flyway setzt dort die Baseline).
-- Spätere Migrationen ändern das Schema ohne "if not exists".
create table if not exists note (
    id         bigint generated always as identity primary key,
    text       text        not null,
    created_at timestamptz not null default now()
);

-- Die protokollierten Notizen (Aggregate Erstellungsprotokoll).
create table if not exists creation_record_note (
    note_id bigint primary key
);

-- Read Model Notizenzahl: eine Zeile je vorhandener Notiz.
create table if not exists note_count_entry (
    note_id bigint primary key
);
