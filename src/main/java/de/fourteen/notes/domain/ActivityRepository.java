package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.Repository;

/** Where the activity count is kept. */
@Repository
public interface ActivityRepository {

    Activity current();

    void save(Activity activity);
}
