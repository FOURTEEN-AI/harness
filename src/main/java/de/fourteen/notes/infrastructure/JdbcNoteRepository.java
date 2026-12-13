package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteRepository;
import de.fourteen.notes.domain.NoteText;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcNoteRepository implements NoteRepository {

    private final JdbcClient jdbc;

    JdbcNoteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Note> newestFirst() {
        return jdbc.sql("select id, text, created_at from note order by created_at desc, id desc")
                .query(JdbcNoteRepository::toNote)
                .list();
    }

    @Override
    public NoteId nextId() {
        long id =
                jdbc.sql("select nextval(pg_get_serial_sequence('note', 'id'))")
                        .query(Long.class)
                        .single();
        return new NoteId(id);
    }

    @Override
    public void add(Note note) {
        jdbc.sql(
                        "insert into note (id, text, created_at) overriding system value"
                                + " values (:id, :text, :createdAt)")
                .param("id", note.id().value())
                .param("text", note.text().value())
                .param("createdAt", note.createdAt())
                .update();
    }

    @Override
    public boolean remove(NoteId id) {
        return jdbc.sql("delete from note where id = :id").param("id", id.value()).update() > 0;
    }

    private static Note toNote(ResultSet row, int rowNumber) throws SQLException {
        return new Note(
                new NoteId(row.getLong("id")),
                new NoteText(row.getString("text")),
                row.getObject("created_at", OffsetDateTime.class));
    }
}
