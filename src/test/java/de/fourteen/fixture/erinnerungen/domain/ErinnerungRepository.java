package de.fourteen.fixture.erinnerungen.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface ErinnerungRepository {

    ErinnerungId nextId();

    void add(Erinnerung erinnerung);

    /** Removes the reminders of a note and returns them. */
    List<Erinnerung> removeOf(NotizId notiz);
}
