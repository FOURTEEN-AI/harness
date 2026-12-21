package de.fourteen.notes.notizen.domain;

import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface ErstellungsprotokollRepository {

    Erstellungsprotokoll current();

    void save(Erstellungsprotokoll erstellungsprotokoll);
}
