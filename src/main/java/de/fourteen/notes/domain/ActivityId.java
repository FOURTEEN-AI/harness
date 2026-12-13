package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** The identity of the activity count. There is one for the whole app. */
@ValueObject
public record ActivityId(long value) {

    public static ActivityId single() {
        return new ActivityId(1);
    }
}
