package de.fourteen.notes.domain;

import java.time.OffsetDateTime;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public record Note(@Identity NoteId id, NoteText text, OffsetDateTime createdAt) {}
