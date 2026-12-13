package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface CreationRepository {

    Creation_record current();

    void save(Creation_record creationRecord);
}
