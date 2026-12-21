package de.fourteen.notes.erinnerungen.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

/** Die Lesesicht auf die geplanten Erinnerungen: eine Frage, kein Command. */
@Repository
public interface GeplanteErinnerungenSicht {

    /** Alle geplanten Erinnerungen, die früheste zuerst. */
    List<Erinnerung> geplant();
}
