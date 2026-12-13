package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface ErstellungsprotokollRepository {

    Erstellungsprotokoll current();

    void save(Erstellungsprotokoll creationRecord);
}
