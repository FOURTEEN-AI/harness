package de.fourteen.erinnerungen.application;

import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.GeplanteErinnerungenSicht;
import java.util.List;
import org.springframework.stereotype.Service;

/** Die geplanten Erinnerungen, die früheste zuerst. Eine Frage, kein Command: kein Event. */
@Service
public class GeplanteErinnerungenAuflisten {

    private final GeplanteErinnerungenSicht sicht;

    public GeplanteErinnerungenAuflisten(GeplanteErinnerungenSicht sicht) {
        this.sicht = sicht;
    }

    public List<Erinnerung> all() {
        return sicht.geplant();
    }
}
