package de.fourteen.notes.notizen.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

/** Wo die Notizen liegen. */
@Repository
public interface NotizRepository {

    /** Alle Notizen, neueste zuerst. */
    List<Notiz> newestFirst();

    /** Die Identität der nächsten Notiz. */
    NotizId nextId();

    void add(Notiz notiz);

    /** Falsch, wenn es keine Notiz mit dieser ID gibt. */
    boolean remove(NotizId id);
}
