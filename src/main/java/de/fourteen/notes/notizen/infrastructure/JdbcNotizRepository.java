package de.fourteen.notes.notizen.infrastructure;

import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.NotizRepository;
import de.fourteen.notes.notizen.domain.Notiztext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcNotizRepository implements NotizRepository {

    private final JdbcClient jdbc;

    JdbcNotizRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Notiz> newestFirst() {
        return jdbc.sql("select id, text, created_at from note order by created_at desc, id desc")
                .query(JdbcNotizRepository::notiz)
                .list();
    }

    @Override
    public NotizId nextId() {
        long id =
                jdbc.sql("select nextval(pg_get_serial_sequence('note', 'id'))")
                        .query(Long.class)
                        .single();
        return new NotizId(id);
    }

    @Override
    public void add(Notiz notiz) {
        jdbc.sql(
                        "insert into note (id, text, created_at) overriding system value"
                                + " values (:id, :text, :createdAt)")
                .param("id", notiz.id().value())
                .param("text", notiz.text().value())
                .param("createdAt", notiz.erstelltAm())
                .update();
    }

    @Override
    public boolean remove(NotizId id) {
        return jdbc.sql("delete from note where id = :id").param("id", id.value()).update() > 0;
    }

    private static Notiz notiz(ResultSet row, int rowNumber) throws SQLException {
        return new Notiz(
                new NotizId(row.getLong("id")),
                new Notiztext(row.getString("text")),
                row.getObject("created_at", OffsetDateTime.class));
    }
}
