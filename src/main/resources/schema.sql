create table if not exists note (
    id         bigint generated always as identity primary key,
    text       text        not null,
    created_at timestamptz not null default now()
);

-- The notes that were counted (aggregate Creation record).
create table if not exists creation_record_note (
    note_id bigint primary key
);

-- Read model Note_count: one row for every note that exists.
create table if not exists note_count_entry (
    note_id bigint primary key
);
