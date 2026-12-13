package de.fourteen.notes.invariants;

import de.fourteen.notes.domain.Activity;
import de.fourteen.notes.domain.ActivityId;
import de.fourteen.notes.domain.ActivityRepository;
import de.fourteen.notes.domain.CountedNotes;
import java.util.Set;

/** The repository, for tests. */
public class InMemoryActivityRepository implements ActivityRepository {

    private Activity activity = new Activity(ActivityId.single(), new CountedNotes(Set.of()));

    @Override
    public Activity current() {
        return activity;
    }

    @Override
    public void save(Activity activity) {
        this.activity = activity;
    }
}
