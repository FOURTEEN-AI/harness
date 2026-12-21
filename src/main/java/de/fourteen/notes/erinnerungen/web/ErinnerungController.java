package de.fourteen.notes.erinnerungen.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import de.fourteen.notes.erinnerungen.application.ErinnerungPlanen;
import de.fourteen.notes.erinnerungen.application.GeplanteErinnerungenAuflisten;
import de.fourteen.notes.erinnerungen.domain.DomainException;
import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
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
class ErinnerungController {

    record NeueErinnerung(@Nullable @JsonProperty("dueAt") Instant faelligAm) {}

    /** A planned reminder as the frontend reads it. */
    record ErinnerungResponse(
            long id,
            @JsonProperty("noteId") long notizId,
            @JsonProperty("dueAt") Instant faelligAm) {

        static ErinnerungResponse of(Erinnerung erinnerung) {
            return new ErinnerungResponse(
                    erinnerung.id().value(),
                    erinnerung.ziel().notiz().value(),
                    erinnerung.ziel().zeitpunkt().wert());
        }
    }

    private final ErinnerungPlanen erinnerungPlanen;
    private final GeplanteErinnerungenAuflisten geplanteErinnerungenAuflisten;

    ErinnerungController(
            ErinnerungPlanen erinnerungPlanen,
            GeplanteErinnerungenAuflisten geplanteErinnerungenAuflisten) {
        this.erinnerungPlanen = erinnerungPlanen;
        this.geplanteErinnerungenAuflisten = geplanteErinnerungenAuflisten;
    }

    @GetMapping("/reminders")
    @Operation(description = "Lists all planned reminders.")
    List<ErinnerungResponse> geplanteErinnerungen() {
        return geplanteErinnerungenAuflisten.all().stream().map(ErinnerungResponse::of).toList();
    }

    // JSON only: a cross-site form cannot send it, which is the CSRF protection (see
    // SecurityConfiguration).
    @PostMapping(value = "/notes/{id}/reminders", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(description = "Plans a reminder for a note at a point in time.")
    void erinnerungPlanen(@PathVariable long id, @RequestBody NeueErinnerung erinnerung) {
        Instant faelligAm = erinnerung.faelligAm();
        if (faelligAm == null) {
            throw new DomainException("Der Zeitpunkt der Erinnerung fehlt");
        }
        erinnerungPlanen.Erinnerung_planen(
                new Erinnerungsziel(new NotizId(id), new Zeitpunkt(faelligAm)));
    }
}
