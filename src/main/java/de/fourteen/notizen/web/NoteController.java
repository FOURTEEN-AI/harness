package de.fourteen.notizen.web;

import de.fourteen.notizen.application.NotizEntfernen;
import de.fourteen.notizen.application.NotizErstellen;
import de.fourteen.notizen.application.NotizenAuflisten;
import de.fourteen.notizen.domain.Notiz;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notiztext;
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
class NoteController {

    record NewNote(@Nullable String text) {}

    /** A note as the frontend reads it. */
    record NoteResponse(long id, String text, OffsetDateTime createdAt) {

        static NoteResponse of(Notiz note) {
            return new NoteResponse(note.id().value(), note.text().value(), note.erstelltAm());
        }
    }

    private final NotizenAuflisten listNotes;
    private final NotizErstellen createNote;
    private final NotizEntfernen deleteNote;

    NoteController(
            NotizenAuflisten listNotes, NotizErstellen createNote, NotizEntfernen deleteNote) {
        this.listNotes = listNotes;
        this.createNote = createNote;
        this.deleteNote = deleteNote;
    }

    @GetMapping
    @Operation(description = "Lists all notes.")
    List<NoteResponse> list() {
        return listNotes.all().stream().map(NoteResponse::of).toList();
    }

    // JSON only: a cross-site form cannot send it, which is the CSRF protection (see
    // SecurityConfiguration).
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(description = "Creates a note from its text.")
    NoteResponse create(@RequestBody NewNote note) {
        return NoteResponse.of(createNote.Notiz_erstellen(Notiztext.of(note.text())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Deletes a note.")
    void delete(@PathVariable long id) {
        deleteNote.Notiz_entfernen(new NotizId(id));
    }
}
