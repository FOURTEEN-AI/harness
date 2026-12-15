package de.fourteen.notizen.web;

import de.fourteen.notizen.application.NotizenZaehlen;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notes/count")
class NoteCountController {

    /** The number of notes, from the read model: it follows the notes a moment later. */
    record NoteCount(long count) {}

    private final NotizenZaehlen countNotes;

    NoteCountController(NotizenZaehlen countNotes) {
        this.countNotes = countNotes;
    }

    @GetMapping
    NoteCount count() {
        return new NoteCount(countNotes.anzahl().value());
    }
}
