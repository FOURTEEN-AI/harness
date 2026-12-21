package de.fourteen.notes.notizen.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import de.fourteen.notes.notizen.application.NotizenZaehlen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notes/count")
@Tag(name = "notes")
class NotizenzahlController {

    /** The number of notes, from the read model: it follows the notes a moment later. */
    record NotizenzahlResponse(@JsonProperty("count") long anzahl) {}

    private final NotizenZaehlen notizenZaehlen;

    NotizenzahlController(NotizenZaehlen notizenZaehlen) {
        this.notizenZaehlen = notizenZaehlen;
    }

    @GetMapping
    @Operation(description = "Counts the notes from the read model, which follows a moment later.")
    NotizenzahlResponse zaehlen() {
        return new NotizenzahlResponse(notizenZaehlen.anzahl().value());
    }
}
