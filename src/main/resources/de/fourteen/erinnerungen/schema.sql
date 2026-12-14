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
