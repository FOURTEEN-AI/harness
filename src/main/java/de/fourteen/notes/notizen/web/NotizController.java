package de.fourteen.notes.notizen.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import de.fourteen.notes.notizen.application.NotizEntfernen;
import de.fourteen.notes.notizen.application.NotizErstellen;
import de.fourteen.notes.notizen.application.NotizenAuflisten;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notiztext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notes")
@Tag(name = "notes", description = "Write and read notes.")
class NotizController {

    record NeueNotiz(@Nullable String text) {}

    /** A note as the frontend reads it. */
    record NotizResponse(
            long id, String text, @JsonProperty("createdAt") OffsetDateTime erstelltAm) {

        static NotizResponse of(Notiz notiz) {
            return new NotizResponse(notiz.id().value(), notiz.text().value(), notiz.erstelltAm());
        }
    }

    private final NotizenAuflisten notizenAuflisten;
    private final NotizErstellen notizErstellen;
    private final NotizEntfernen notizEntfernen;

    NotizController(
            NotizenAuflisten notizenAuflisten,
            NotizErstellen notizErstellen,
            NotizEntfernen notizEntfernen) {
        this.notizenAuflisten = notizenAuflisten;
        this.notizErstellen = notizErstellen;
        this.notizEntfernen = notizEntfernen;
    }

    @GetMapping
    @Operation(description = "Lists all notes.")
    List<NotizResponse> auflisten() {
        return notizenAuflisten.all().stream().map(NotizResponse::of).toList();
    }

    // JSON only: a cross-site form cannot send it, which is the CSRF protection (see
    // SecurityConfiguration).
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(description = "Creates a note from its text.")
    NotizResponse erstellen(@RequestBody NeueNotiz notiz) {
        return NotizResponse.of(notizErstellen.Notiz_erstellen(Notiztext.of(notiz.text())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Deletes a note.")
    void entfernen(@PathVariable long id) {
        notizEntfernen.Notiz_entfernen(new NotizId(id));
    }
}
