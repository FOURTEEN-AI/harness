package de.fourteen.notes.application;

import de.fourteen.notes.domain.Notiz;
import de.fourteen.notes.domain.NotizRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Alle Notizen, neueste zuerst. Eine Frage, kein Command: nichts ändert sich, kein Event geht raus.
 */
@Service
public class NotizenAuflisten {

    private final NotizRepository notizen;

    public NotizenAuflisten(NotizRepository notizen) {
        this.notizen = notizen;
    }

    public List<Notiz> all() {
        return notizen.newestFirst();
    }
}
