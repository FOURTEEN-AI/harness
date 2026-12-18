package de.fourteen.fixture.sprache;

/**
 * Names for the check of the ubiquitous language: English domain terms, and German ones that pass.
 */
class ReminderPlaner {

    record Erinnerungsziel(long notizId) {}

    static class ErinnerungPlanen {}

    void planReminder(long id, java.time.Instant dueAt) {}
}
