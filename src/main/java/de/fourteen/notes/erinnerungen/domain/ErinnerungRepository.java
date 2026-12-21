package de.fourteen.notes.erinnerungen.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

/** Wo die Erinnerungen liegen. */
@Repository
public interface ErinnerungRepository {

    /** Die Identität der nächsten Erinnerung. */
    ErinnerungId nextId();

    void add(Erinnerung erinnerung);

    /** Nimmt die Erinnerungen der Notiz heraus und gibt sie zurück; leer, wenn es keine gibt. */
    List<Erinnerung> removeOf(NotizId notiz);
}
