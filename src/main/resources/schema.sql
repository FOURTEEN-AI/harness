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

-- Aggregate Erinnerung (Context Erinnerungen).
create table if not exists reminder (
    id      bigint generated always as identity primary key,
    note_id bigint      not null,
    due_at  timestamptz not null
);

-- Read Model Geplante Erinnerungen: eine Zeile je geplanter Erinnerung.
create table if not exists planned_reminder (
    reminder_id bigint primary key,
    note_id     bigint      not null,
    due_at      timestamptz not null
);
