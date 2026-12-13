package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.Erstellungsprotokoll;
import de.fourteen.notes.domain.ErstellungsprotokollId;
import de.fourteen.notes.domain.ErstellungsprotokollRepository;
import de.fourteen.notes.domain.NotizId;
import de.fourteen.notes.domain.ProtokollierteNotizen;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcErstellungsprotokollRepository implements ErstellungsprotokollRepository {

    private final JdbcClient jdbc;

    JdbcErstellungsprotokollRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Erstellungsprotokoll current() {
        Set<NotizId> notizen =
                jdbc
                        .sql("select note_id from creation_record_note")
                        .query(Long.class)
                        .list()
                        .stream()
                        .map(NotizId::new)
                        .collect(Collectors.toSet());
        return new Erstellungsprotokoll(
                new ErstellungsprotokollId(1), new ProtokollierteNotizen(notizen));
    }

    @Override
    public void save(Erstellungsprotokoll protokoll) {
        for (NotizId note : protokoll.erstellteNotizen()) {
            jdbc.sql(
                            "insert into creation_record_note (note_id) values (:id) on conflict do nothing")
                    .param("id", note.value())
                    .update();
        }
    }
}
