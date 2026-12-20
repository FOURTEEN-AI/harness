package de.fourteen.erinnerungen.web;

import de.fourteen.erinnerungen.application.ErinnerungPlanen;
import de.fourteen.erinnerungen.application.GeplanteErinnerungenAuflisten;
import de.fourteen.erinnerungen.domain.DomainException;
import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "reminders", description = "Plan and read reminders of notes.")
class ReminderController {

    record NewReminder(@Nullable Instant dueAt) {}

    /** A planned reminder as the frontend reads it. */
    record ReminderResponse(long id, long noteId, Instant dueAt) {

        static ReminderResponse of(Erinnerung reminder) {
            return new ReminderResponse(
                    reminder.id().value(),
                    reminder.ziel().notiz().value(),
                    reminder.ziel().zeitpunkt().wert());
        }
    }

    private final ErinnerungPlanen plan;
    private final GeplanteErinnerungenAuflisten listReminders;

    ReminderController(ErinnerungPlanen planReminder, GeplanteErinnerungenAuflisten listReminders) {
        this.plan = planReminder;
        this.listReminders = listReminders;
    }

    @GetMapping("/reminders")
    @Operation(description = "Lists all planned reminders.")
    List<ReminderResponse> listReminders() {
        return listReminders.all().stream().map(ReminderResponse::of).toList();
    }

    // JSON only: a cross-site form cannot send it, which is the CSRF protection (see
    // SecurityConfiguration).
    @PostMapping(value = "/notes/{id}/reminders", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(description = "Plans a reminder for a note at a point in time.")
    void planReminder(@PathVariable long id, @RequestBody NewReminder reminder) {
        Instant dueAt = reminder.dueAt();
        if (dueAt == null) {
            throw new DomainException("Der Zeitpunkt der Erinnerung fehlt");
        }
        plan.Erinnerung_planen(new Erinnerungsziel(new NotizId(id), new Zeitpunkt(dueAt)));
    }
}
