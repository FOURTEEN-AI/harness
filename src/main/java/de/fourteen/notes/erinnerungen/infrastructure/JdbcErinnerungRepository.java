package de.fourteen.notes.erinnerungen.infrastructure;

import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungId;
import de.fourteen.notes.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcErinnerungRepository implements ErinnerungRepository {

    private final JdbcClient jdbc;

    JdbcErinnerungRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ErinnerungId nextId() {
        long id =
                jdbc.sql("select nextval(pg_get_serial_sequence('reminder', 'id'))")
                        .query(Long.class)
                        .single();
        return new ErinnerungId(id);
    }

    @Override
    public void add(Erinnerung erinnerung) {
        jdbc.sql(
                        "insert into reminder (id, note_id, due_at) overriding system value"
                                + " values (:id, :noteId, :dueAt)")
                .param("id", erinnerung.id().value())
                .param("noteId", erinnerung.ziel().notiz().value())
                .param("dueAt", java.sql.Timestamp.from(erinnerung.ziel().zeitpunkt().wert()))
                .update();
    }

    @Override
    public List<Erinnerung> removeOf(NotizId notiz) {
        return jdbc.sql(
                        "delete from reminder where note_id = :noteId returning id, note_id, due_at")
                .param("noteId", notiz.value())
                .query(JdbcErinnerungRepository::toErinnerung)
                .list();
    }

    private static Erinnerung toErinnerung(ResultSet row, int rowNumber) throws SQLException {
        return new Erinnerung(
                new ErinnerungId(row.getLong("id")),
                new Erinnerungsziel(
                        new NotizId(row.getLong("note_id")),
                        new Zeitpunkt(
                                row.getObject("due_at", java.time.OffsetDateTime.class)
                                        .toInstant())));
    }
}
