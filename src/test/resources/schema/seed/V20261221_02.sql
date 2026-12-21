-- Data that exists when the migration V20261221_02 has run (see V20261221_01.sql).
insert into reminder (note_id, due_at) select id, now() + interval '1 day' from note;
insert into planned_reminder (reminder_id, note_id, due_at) select id, note_id, due_at from reminder;
