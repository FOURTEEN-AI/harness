-- Data that exists when the migration V20261221_01 has run: later migrations must cope with it
-- (MigrationDryRunTest). Add a file per migration that adds tables; never change an old one.
insert into note (text) values ('Erste Notiz'), ('Zweite Notiz');
insert into creation_record_note (note_id) select id from note;
insert into note_count_entry (note_id) select id from note;
